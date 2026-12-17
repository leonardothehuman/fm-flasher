package com.leonardothehuman.flashmasta_flasher

// NGP USB protocol and flash commands ported from Flash Masta (7400 Circuits).
interface PacketPort {
    fun send(data: ByteArray, offset: Int = 0)
    fun receive(data: ByteArray, offset: Int = 0)
}

private fun Byte.unsigned() = toInt() and 255

private fun command(op: Int, chip: Int = 0, address: Int = 0) = ByteArray(64).apply {
    this[0] = op.toByte()
    this[1] = (address ushr 16).toByte()
    this[2] = (address ushr 8).toByte()
    this[3] = address.toByte()
    this[5] = chip.toByte()
}

class LinkMasta(private val port: PacketPort) {
    private fun reply(type: Int) = ByteArray(64).also {
        port.receive(it)
        check(it[0].unsigned() == type) { "Unexpected USB reply. Reconnect the device." }
    }

    fun firmware(): String {
        port.send(command(0))
        val data = reply(0)
        return "v${data[1].unsigned()}.${data[2].unsigned()}"
    }

    private fun write(chip: Int, address: Int, value: Int) {
        port.send(command(2, chip, address).apply { this[4] = value.toByte() })
        reply(0x11)
    }

    private fun readByte(chip: Int, address: Int): Int {
        port.send(command(1, chip, address))
        val data = reply(3)
        val echoed = (data[1].unsigned() shl 16) or (data[2].unsigned() shl 8) or data[3].unsigned()
        check(echoed == address) { "Unexpected address in USB reply." }
        return data[4].unsigned()
    }

    private fun unlock(chip: Int, code: Int, address: Int = 0x5555) {
        write(chip, 0x5555, 0xAA)
        write(chip, 0x2AAA, 0x55)
        write(chip, address, code)
    }

    fun inspect(integrated: Boolean, catalog: Map<String, Game>): Cartridge? {
        val chips = mutableListOf<Chip>()
        for (index in 0..1) {
            unlock(index, 0xF0)
            unlock(index, 0x90)
            val manufacturer: Int
            val id: Int
            val factory: Int
            val blocks: List<Block>
            try {
                manufacturer = readByte(index, 0)
                id = readByte(index, 1)
                if (manufacturer == 0x90 && id == 0x90) break
                factory = readByte(index, 3)
                blocks = layout(index, id).map {
                    it.copy(protected = readByte(index, it.address + 2) != 0)
                }
            } finally {
                unlock(index, 0xF0)
            }
            val header = read(index, 0, 64)
            val title = String(header, 36, 12, Charsets.US_ASCII)
                .substringBefore('\u0000').trim().takeIf { it.isNotEmpty() && it.all { c -> c in ' '..'~' } }
            val hex = header.joinToString("") { "%02X".format(it) }
            chips += Chip(manufacturer, id, factory, blocks, hex, title, catalog[hex.substring(56, 72)],
                isColor = header[35].toInt() == 0x10)
        }
        if (chips.isEmpty()) return null
        // USB 20A0:4256 includes the flash cartridge. The external Link Masta
        // needs a cartridge signature. Bypass is selected separately per chip.
        val flash = integrated || chips.first().factory in setOf(0x83, 0x85)
        return Cartridge(chips, flash)
    }

    fun read(chip: Int, start: Int, size: Int): ByteArray {
        val data = ByteArray(size)
        var offset = 0
        while (size - offset >= 64) {
            val count = minOf(128, (size - offset) / 64)
            port.send(command(4, chip, start + offset).apply { this[6] = count.toByte() })
            repeat(count) {
                port.receive(data, offset)
                offset += 64
            }
        }
        for (i in offset until size) data[i] = readByte(chip, start + i).toByte()
        return data
    }

    // Once erase begins, finish this sector and its read-back before honoring cancellation.
    internal fun replace(cart: Cartridge, action: Action, block: Block, data: ByteArray) {
        cart.requireWritable(action, block)
        require(data.size == block.size && data.size % 64 == 0)
        val chip = block.chip
        val bypass = cart.chips[chip].bypass
        val location = "chip ${chip + 1} at 0x${block.address.toString(16)}"
        unlock(chip, 0x80)
        unlock(chip, 0x30, block.address)
        val started = System.nanoTime()
        while (readByte(chip, block.address) != 0xFF) {
            check(System.nanoTime() - started < 30_000_000_000L) { "Erase timed out on $location." }
            Thread.sleep(5)
        }
        // A protected sector can already start with FF even if erase was refused.
        if (block.protected) {
            check(read(chip, block.address, block.size).all { it == 0xFF.toByte() }) {
                "Erase verification failed on $location. Programming stopped."
            }
        }
        var offset = 0
        while (offset < data.size) {
            val count = minOf(128, (data.size - offset) / 64)
            port.send(command(7, chip, block.address + offset).apply {
                this[6] = count.toByte()
                this[8] = if (bypass) 1 else 0
            })
            repeat(count) {
                port.send(data, offset)
                offset += 64
            }
            check(reply(8)[6].unsigned() == count) { "Incomplete flash write." }
        }
        check(read(chip, block.address, block.size).contentEquals(data)) {
            "Read-back failed on $location."
        }
    }
}
