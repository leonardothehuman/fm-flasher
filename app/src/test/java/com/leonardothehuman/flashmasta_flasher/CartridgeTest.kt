package com.leonardothehuman.flashmasta_flasher

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

private val ignoreProgress: Progress = { _, _ -> }

// Emulates the packet exchanges independently of the app's command builder.
private class FakePort(val count: Int = 2, val factory: Int = 0x85) : PacketPort {
    var secondFactory = factory
    var protectedUntil = if (factory == 0) 0x7c000 else 0
    val memory = List(count) { ByteArray(0x80000) }
    var corrupt = false
    var badAck = false
    var erases = 0
    var ignoreErase = false
    var programCommands = 0
    private var autoselect = false
    private val responses = ArrayDeque<ByteArray>()
    private var programming = 0
    private var position = 0
    private var selected = 0
    private var packets = 0
    private var sequence = 0

    override fun send(data: ByteArray, offset: Int) {
        if (programming > 0) {
            data.copyInto(memory[selected], position, offset, offset + 64)
            if (corrupt) memory[selected][position]++
            position += 64
            if (--programming == 0) responses += ByteArray(64).apply {
                this[0] = 8
                this[6] = if (badAck) 0 else packets.toByte()
            }
            return
        }
        check(responses.isEmpty())
        val packet = data.copyOfRange(offset, offset + 64)
        fun byte(i: Int) = packet[i].toInt() and 255
        val chip = byte(5)
        val address = byte(1) * 65536 + byte(2) * 256 + byte(3)
        when (byte(0)) {
            0 -> responses += ByteArray(64).apply { this[1] = 1; this[2] = 9 }
            1 -> {
                packet[0] = 3
                packet[4] = when {
                    chip >= count -> 0x90.toByte()
                    !autoselect -> memory[chip][address]
                    address == 0 -> 0x98.toByte()
                    address == 1 -> 0xAB.toByte()
                    address == 3 -> (if (chip == 0) factory else secondFactory).toByte()
                    address % 8192 == 2 -> if (address < protectedUntil) 1 else 0
                    else -> error("unexpected ID address")
                }
                responses += packet
            }
            2 -> {
                when (sequence++) {
                    0, 3 -> check(address == 0x5555 && byte(4) == 0xaa)
                    1, 4 -> check(address == 0x2aaa && byte(4) == 0x55)
                    2 -> {
                        check(address == 0x5555)
                        if (byte(4) != 0x80) {
                            check(byte(4) == 0xf0 || byte(4) == 0x90)
                            autoselect = byte(4) == 0x90
                            sequence = 0
                        }
                    }
                    5 -> {
                        check(byte(4) == 0x30 && !autoselect)
                        val length = when (address) {
                            0x70000 -> 32768
                            0x78000, 0x7a000 -> 8192
                            0x7c000 -> 16384
                            else -> 65536
                        }
                        if (!ignoreErase) memory[chip].fill(-1, address, address + length)
                        erases++
                        sequence = 0
                    }
                    else -> error("unexpected command")
                }
                responses += ByteArray(64).apply { this[0] = 0x11 }
            }
            4 -> {
                check(!autoselect && byte(6) > 0)
                repeat(byte(6)) {
                    val start = address + it * 64
                    responses += memory[chip].copyOfRange(start, start + 64)
                }
            }
            7 -> {
                programCommands++
                val signature = if (chip == 0) factory else secondFactory
                check(!autoselect && byte(6) > 0 && byte(8) == if (signature in listOf(0x83, 0x85)) 1 else 0)
                selected = chip
                programming = byte(6)
                packets = programming
                position = address
            }
            else -> error("unexpected packet")
        }
    }

    override fun receive(data: ByteArray, offset: Int) {
        responses.removeFirst().copyInto(data, offset)
    }
}

class CartridgeTest {
    private val port = FakePort()
    private val link = LinkMasta(port)
    private val cart = link.inspect(true, emptyMap())!!

    @Test fun linkMastaEnablesFlashForNeoGeoPocketSignature() {
        val external = LinkMasta(FakePort(1, 0x83))
        val card = external.inspect(false, emptyMap())!!
        assertTrue(card.allows(Action.FLASH, 0))
        val rom = ByteArray(64) { 7 }
        external.transfer(card, Action.FLASH, card.prepare(Action.FLASH, 0, rom), ignoreProgress)
        assertArrayEquals(rom, external.read(0, 0, 64))
    }

    @Test fun integratedDeviceCanWriteWithoutBypass() {
        val usb = LinkMasta(FakePort(1, 0x42))
        val card = usb.inspect(true, emptyMap())!!
        assertFalse(card.chips.first().bypass)
        val rom = ByteArray(256) { it.toByte() }
        usb.transfer(card, Action.FLASH, card.prepare(Action.FLASH, ALL, rom), ignoreProgress)
        assertArrayEquals(rom, usb.read(0, 0, rom.size))
        assertFalse(usb.inspect(false, emptyMap())!!.allows(Action.FLASH, ALL))
    }

    @Test fun secondChipCanUseNormalProgrammingIndependently() {
        port.secondFactory = 0
        val mixed = link.inspect(true, emptyMap())!!
        assertTrue(mixed.allows(Action.FLASH, ALL))
        val rom = ByteArray(128) { 55 }
        link.transfer(mixed, Action.FLASH, mixed.prepare(Action.FLASH, 1, rom), ignoreProgress)
        assertArrayEquals(rom, port.memory[1].copyOf(rom.size))
        assertEquals(1, port.erases)
    }

    @Test fun flashMastaProgramsAddressZeroOnEitherChipDespiteProtectionReport() {
        port.protectedUntil = 0x80000
        for (slot in 0..1) {
            val card = link.inspect(true, emptyMap())!!
            assertTrue(card.blocks(slot).first().protected)
            val rom = ByteArray(65537) { (it + 1 + slot).toByte() }
            val other = port.memory[1 - slot].copyOf()
            link.transfer(card, Action.FLASH, card.prepare(Action.FLASH, slot, rom), ignoreProgress)
            assertArrayEquals(rom, port.memory[slot].copyOf(rom.size))
            assertArrayEquals(other, port.memory[1 - slot])
        }
        assertEquals(4, port.erases)
    }

    @Test fun failedEraseStopsBeforeProgrammingEvenWhenFirstByteIsBlank() {
        port.protectedUntil = 0x10000
        port.ignoreErase = true
        port.memory[0][0] = -1
        val card = link.inspect(true, emptyMap())!!
        val parts = card.prepare(Action.FLASH, ALL, ByteArray(65537))
        val failure = assertThrows(IllegalStateException::class.java) {
            link.transfer(card, Action.FLASH, parts, ignoreProgress)
        }
        assertTrue(failure.message!!.contains("0x0"))
        assertEquals(1, port.erases)
        assertEquals(0, port.programCommands)
    }

    @Test fun protectionReportStillRestrictsSaveRestoresOnFlashMasta() {
        port.protectedUntil = 0x10000
        val card = link.inspect(true, emptyMap())!!
        assertThrows(IllegalArgumentException::class.java) {
            card.prepare(Action.RESTORE_SAVE, 0, save(0x200000))
        }
        assertEquals(0, port.erases)
    }

    @Test fun geometryCoversEachChipExactly() {
        for ((id, size) in mapOf(0x2f to 0x200000, 0x2c to 0x100000, 0xab to 0x80000)) {
            val blocks = layout(1, id)
            assertEquals(size, blocks.sumOf { it.size })
            assertEquals(listOf(32768, 8192, 8192, 16384), blocks.takeLast(4).map { it.size })
            blocks.zipWithNext { a, b -> assertEquals(a.address + a.size, b.address) }
        }
        assertThrows(IllegalStateException::class.java) { layout(0, 0xff) }
    }

    @Test fun detectsFirmwareAndGameHeader() {
        assertEquals("v1.9", link.firmware())
        byteArrayOf(0x46, 0, 0x20, 0, 7, 0, 3, 0).copyInto(port.memory[0], 28)
        "BASEBALL1.10".toByteArray().copyInto(port.memory[0], 36)
        val game = Game("Baseball Stars", 1048576)
        val found = link.inspect(true, mapOf("4600200007000300" to game))!!
        assertEquals(game, found.chips[0].game)
        assertEquals("BASEBALL1.10", found.chips[0].title)
        assertTrue(found.spansSlots)
        assertEquals("Baseball Stars.ngp", found.backupFileName(Action.BACKUP, ALL))
        assertEquals("Baseball Stars - Slot 2.ngp", found.backupFileName(Action.BACKUP, 1))
        assertNull(LinkMasta(FakePort(0)).inspect(false, emptyMap()))
    }

    @Test fun colorBackupCanBeFlashedAndVerifiedOnAnotherSlot() {
        byteArrayOf(0x45, 0, 0x20, 0, 0x25, 0, 7, 0x10).copyInto(port.memory[1], 28)
        "BASEBALL".toByteArray().copyInto(port.memory[1], 36)
        val found = link.inspect(true, mapOf("4500200025000710" to Game("Baseball Stars Color", 524288)))!!
        val name = found.backupFileName(Action.BACKUP, 1)
        assertEquals("Baseball Stars Color.ngc", name)
        assertEquals(name, found.backupFileName(Action.BACKUP, ALL))
        val rom = link.backup(found, Action.BACKUP, 1, ignoreProgress)
        assertNull(romInputWarning(name, rom))
        link.transfer(found, Action.FLASH, found.prepare(Action.FLASH, 0, rom), ignoreProgress)
        link.transfer(found, Action.VERIFY, found.prepare(Action.VERIFY, 0, rom), ignoreProgress)
        assertArrayEquals(port.memory[1], port.memory[0])
    }

    @Test fun acceptsColorExtensionRegardlessOfCaseForNonstandardHeaders() {
        for (name in listOf("game.ngc", "Game.NGC", "Game.NgC")) {
            assertNotNull(romInputWarning(name, ByteArray(64)))
        }
        assertThrows(IllegalArgumentException::class.java) { romInputWarning("game.ngf", ByteArray(64)) }
    }

    @Test fun internalNamesAreSafeForFilesAndSaveDataKeepsNgf() {
        val officialPort = FakePort(1, 0)
        "GAME: A/B".toByteArray().copyInto(officialPort.memory[0], 36)
        officialPort.memory[0][35] = 0x10
        val official = LinkMasta(officialPort).inspect(false, emptyMap())!!
        assertEquals("GAME_ A_B.ngc", official.backupFileName(Action.BACKUP, ALL))
        assertEquals("GAME_ A_B.ngf", official.backupFileName(Action.BACKUP_SAVE, ALL))
    }

    @Test fun namesRespectSelectedSlotAndFullCartridge() {
        assertEquals("Slot 2.ngp", cart.backupFileName(Action.BACKUP, 1))
        assertEquals("Cartridge.ngp", cart.backupFileName(Action.BACKUP, ALL))
        "MONO".toByteArray().copyInto(port.memory[0], 36)
        "COLOR".toByteArray().copyInto(port.memory[1], 36)
        port.memory[1][35] = 0x10
        val found = link.inspect(true, emptyMap())!!
        assertEquals("MONO.ngp", found.backupFileName(Action.BACKUP, 0))
        assertEquals("COLOR.ngc", found.backupFileName(Action.BACKUP, 1))
        assertEquals("MONO + COLOR.ngp", found.backupFileName(Action.BACKUP, ALL))
    }

    @Test fun secondSlotFlashAndVerifyRespectPartialLength() {
        val rom = ByteArray(65539) { (it * 13).toByte() }
        link.transfer(cart, Action.FLASH, cart.prepare(Action.FLASH, 1, rom), ignoreProgress)
        assertEquals(2, port.erases)
        assertTrue(port.memory.first().all { it == 0.toByte() })
        assertArrayEquals(rom, port.memory[1].copyOf(rom.size))
        assertEquals(-1, port.memory[1][rom.size].toInt())
        assertEquals(0, port.memory[1][131072].toInt())
        val verification = cart.prepare(Action.VERIFY, 1, rom)
        link.transfer(cart, Action.VERIFY, verification, ignoreProgress)
        port.memory[1][65538]++
        assertThrows(IllegalStateException::class.java) {
            link.transfer(cart, Action.VERIFY, verification, ignoreProgress)
        }
    }

    @Test fun entireRomCrossesChipBoundaryAndRoundTrips() {
        val rom = ByteArray(cart.capacity(ALL)) { (it / 127).toByte() }
        link.transfer(cart, Action.FLASH, cart.prepare(Action.FLASH, ALL, rom), ignoreProgress)
        assertArrayEquals(rom, link.backup(cart, Action.BACKUP, ALL, ignoreProgress))
        assertEquals(22, port.erases)
    }

    @Test fun rejectOversizeEmptyAndTruncatedInputBeforeErasing() {
        for (size in listOf(0, 63, 524289)) {
            assertThrows(IllegalArgumentException::class.java) { cart.prepare(Action.FLASH, 0, ByteArray(size)) }
        }
        for (bad in listOf(ByteArray(7), ByteArray(100), save(0x200000).copyOf(20))) {
            assertThrows(IllegalArgumentException::class.java) { cart.prepare(Action.RESTORE_SAVE, ALL, bad) }
        }
        assertEquals(0, port.erases)
    }

    private fun save(address: Int) = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        .putShort(0x53).putShort(1).putInt(24).putInt(address).putInt(8).putLong(-1L).array()

    @Test fun partialSavePreservesSurroundingBytesAndUsesRelativeSlot() {
        port.memory[1].fill(42)
        val parts = cart.prepare(Action.RESTORE_SAVE, 1, save(0x200004))
        link.transfer(cart, Action.RESTORE_SAVE, parts, ignoreProgress)
        assertEquals(42, port.memory[1][3].toInt())
        assertEquals(42, port.memory[1][12].toInt())
        assertEquals(0, port.memory[0][4].toInt())
        assertArrayEquals(ByteArray(8) { -1 }, port.memory[1].copyOfRange(4, 12))
        link.transfer(cart, Action.VERIFY_SAVE, cart.prepare(Action.VERIFY_SAVE, ALL, save(0x800004)), ignoreProgress)
        assertThrows(IllegalStateException::class.java) { cart.prepare(Action.RESTORE_SAVE, 1, save(0x800000)) }
        assertFalse(cart.allows(Action.BACKUP_SAVE, ALL))
    }

    @Test fun officialCartridgeOnlyAllowsSavesOnUnprotectedSectors() {
        val official = LinkMasta(FakePort(1, 0))
        val found = official.inspect(false, emptyMap())!!
        assertFalse(found.allows(Action.FLASH, ALL))
        assertThrows(IllegalArgumentException::class.java) {
            found.prepare(Action.FLASH, ALL, ByteArray(64))
        }
        val first = found.blocks(ALL).first()
        assertThrows(IllegalArgumentException::class.java) {
            official.replace(found, Action.FLASH, first, ByteArray(first.size))
        }
        assertThrows(IllegalArgumentException::class.java) { found.prepare(Action.RESTORE_SAVE, ALL, save(0x200000)) }
        val backup = official.backup(found, Action.BACKUP_SAVE, ALL, ignoreProgress)
        assertEquals(16384 + 16, backup.size)
        assertArrayEquals(byteArrayOf(0x53, 0, 1, 0, 16, 64, 0, 0, 0, -64, 39, 0, 0, 64, 0, 0), backup.copyOf(16))
        official.transfer(found, Action.RESTORE_SAVE, found.prepare(Action.RESTORE_SAVE, ALL, backup), ignoreProgress)
    }

    @Test fun badAcknowledgementOrReadBackStopsBeforeNextErase() {
        val parts = cart.prepare(Action.FLASH, 0, ByteArray(131072))
        port.badAck = true
        assertThrows(IllegalStateException::class.java) { link.transfer(cart, Action.FLASH, parts, ignoreProgress) }
        assertEquals(1, port.erases)
        port.badAck = false
        port.corrupt = true
        assertThrows(IllegalStateException::class.java) { link.transfer(cart, Action.FLASH, parts, ignoreProgress) }
        assertEquals(2, port.erases)
    }

    @Test fun cancellationStopsBetweenCompletedSectors() {
        val rom = ByteArray(131072) { 5 }
        assertThrows(IllegalStateException::class.java) {
            link.transfer(cart, Action.FLASH, cart.prepare(Action.FLASH, 0, rom)) { done, _ ->
                if (done >= 65536) error("cancel")
            }
        }
        assertEquals(1, port.erases)
        assertArrayEquals(rom.copyOf(65536), port.memory[0].copyOf(65536))
        assertEquals(0, port.memory[0][65536].toInt())
    }

    @Test fun rejectsArchivesAndSavesAsRoms() {
        for (header in listOf(byteArrayOf(80, 75, 3, 4), byteArrayOf(31, -117), byteArrayOf(83, 0, 1, 0, 64))) {
            assertThrows(IllegalArgumentException::class.java) { cart.prepare(Action.FLASH, 0, header.copyOf(64)) }
        }
    }

    @Test fun rejectsOverlappingSaveEntriesBeforeErasing() {
        val bytes = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(0x53).putShort(2).putInt(40)
        repeat(2) { bytes.putInt(0x200100).putInt(8).putLong(0) }
        assertThrows(IllegalArgumentException::class.java) {
            cart.prepare(Action.RESTORE_SAVE, ALL, bytes.array())
        }
        assertEquals(0, port.erases)
    }
}
