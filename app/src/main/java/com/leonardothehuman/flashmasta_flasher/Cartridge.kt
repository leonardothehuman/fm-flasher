package com.leonardothehuman.flashmasta_flasher

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class Game(val name: String, val size: Int)

data class Block(val chip: Int, val address: Int, val size: Int, val protected: Boolean = false)

fun layout(chip: Int, id: Int): List<Block> {
    val size = when (id) {
        0x2F -> 0x200000
        0x2C -> 0x100000
        0xAB -> 0x80000
        else -> error("Unsupported chip ID 0x${id.toString(16)}.")
    }
    val sizes = List(size / 65536 - 1) { 65536 } + listOf(32768, 8192, 8192, 16384)
    var address = 0
    return sizes.map { length -> Block(chip, address, length).also { address += length } }
}

data class Chip(
    val manufacturer: Int, val id: Int, val factory: Int, val blocks: List<Block>,
    val header: String, val title: String?, val game: Game?, val isColor: Boolean
) {
    val size = blocks.sumOf { it.size }
    val bypass = factory == 0x83 || factory == 0x85
    val gameName = game?.name?.takeIf { it.isNotBlank() } ?: title?.takeIf { it.isNotBlank() }
}

enum class Action(val label: String, val save: Boolean = false, val writes: Boolean = false) {
    BACKUP("Backup ROM"), FLASH("Flash ROM", writes = true), VERIFY("Verify ROM"),
    BACKUP_SAVE("Backup Save", true), RESTORE_SAVE("Restore Save", true, true),
    VERIFY_SAVE("Verify Save", true);

    val backup get() = this == BACKUP || this == BACKUP_SAVE
}

const val ALL = -1

data class Cartridge(val chips: List<Chip>, val flash: Boolean) {
    val spansSlots = chips.size > 1 && (chips.first().game?.size ?: 0) > chips.first().size

    fun blocks(slot: Int): List<Block> {
        require(slot == ALL || (flash && slot in chips.indices)) { "Invalid slot." }
        return if (slot == ALL) chips.flatMap { it.blocks } else chips[slot].blocks
    }

    fun capacity(slot: Int) = blocks(slot).sumOf { it.size }

    fun backupFileName(action: Action, slot: Int): String {
        require(action.backup)
        // A game spanning both chips has only one ROM header, on chip 1.
        val games = when {
            spansSlots || !flash -> listOf(chips.first())
            slot == ALL -> chips
            else -> listOf(chips[slot])
        }
        val name = games.mapNotNull { it.gameName }.distinct().joinToString(" + ")
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
            .take(100).trim { it.isWhitespace() || it == '.' }
            .ifBlank { if (slot == ALL) "Cartridge" else "Slot ${slot + 1}" }
        val suffix = if (spansSlots && slot != ALL) " - Slot ${slot + 1}" else ""
        val first = games.firstOrNull { it.gameName != null } ?: games.first()
        val extension = when {
            action.save -> "ngf"
            first.isColor -> "ngc"
            else -> "ngp"
        }
        return "$name$suffix.$extension"
    }

    fun allows(action: Action, slot: Int) = when (action) {
        // Desktop ROM flashing checks the cartridge type, not the save-sector map.
        Action.FLASH -> flash && (slot == ALL || slot in chips.indices)
        Action.BACKUP_SAVE -> !flash && blocks(slot).any { !it.protected }
        Action.RESTORE_SAVE -> blocks(slot).any { !it.protected }
        else -> true
    }

    internal fun requireWritable(action: Action, block: Block) {
        require(block in chips[block.chip].blocks) { "Sector does not belong to this cartridge." }
        when (action) {
            Action.FLASH -> require(flash) { "ROM writing requires a Flash Masta." }
            Action.RESTORE_SAVE -> require(!block.protected) {
                "Cannot restore save data to a protected sector on chip ${block.chip + 1} at 0x${block.address.toString(16)}."
            }
            else -> error("This operation cannot write to the cartridge.")
        }
    }
}

private const val NGF_VERSION = 0x53
private const val NGF_BASE = 0x200000
private const val NGF_STRIDE = 0x600000
const val MAX_INPUT = 0x400000 + 8 + 70 * 8

internal fun romInputWarning(name: String, bytes: ByteArray): String? {
    val extension = name.substringAfterLast('.', "").lowercase()
    require(extension != "ngf") { "Use Restore Save to open an NGF file." }
    if (bytes.size >= 64 && bytes[35].toInt() in listOf(0, 0x10) && bytes[30].toInt() == 0x20) {
        return null
    }
    require(extension in setOf("ngp", "ngc", "ngpc", "bin", "npc")) {
        "Unrecognized Neo Geo Pocket ROM. Check the file and its extension."
    }
    return "Unrecognized ROM header. Check the file before flashing."
}

// NGF addresses are relative to the first selected chip, even for slot 2.
private fun Block.ngfAddress(slot: Int) =
    NGF_BASE + (chip - maxOf(slot, 0)) * NGF_STRIDE + address

data class Part(val block: Block, val offset: Int, val data: ByteArray)

private fun decodeSave(bytes: ByteArray, blocks: List<Block>, slot: Int): List<Part> {
    val input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    require(input.remaining() >= 8 && input.short.toInt() == NGF_VERSION) { "Invalid NGF header." }
    val count = input.short.toInt() and 0xffff
    require(count > 0 && input.int == bytes.size) { "Invalid NGF length." }
    val parts = mutableListOf<Part>()
    repeat(count) {
        require(input.remaining() >= 8) { "Incomplete NGF block." }
        var address = input.int
        var length = input.int
        require(length in 1..input.remaining()) { "Invalid NGF block size." }
        while (length > 0) {
            val block = blocks.firstOrNull { address in it.ngfAddress(slot) until it.ngfAddress(slot) + it.size }
                ?: error("Save data does not fit the selected cartridge or slot.")
            val offset = address - block.ngfAddress(slot)
            val size = minOf(length, block.size - offset)
            parts += Part(block, offset, ByteArray(size).also { input.get(it) })
            address += size
            length -= size
        }
    }
    require(!input.hasRemaining()) { "Unexpected data after NGF blocks." }
    return parts.sortedBy { it.block.ngfAddress(slot) + it.offset }.also { sorted ->
        sorted.zipWithNext { a, b ->
            require(a.block != b.block || a.offset + a.data.size <= b.offset) { "Overlapping NGF blocks." }
        }
    }
}

fun Cartridge.prepare(action: Action, slot: Int, bytes: ByteArray): List<Part> {
    require(!action.backup && allows(action, slot)) { "Operation unavailable for this cartridge." }
    val blocks = blocks(slot)
    val parts = if (action.save) {
        decodeSave(bytes, blocks, slot)
    } else {
        require(bytes.size in 64..capacity(slot)) { "Invalid ROM size for this selection." }
        if (action.writes) {
            val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(header.getShort(0).toInt() != NGF_VERSION || header.getInt(4) != bytes.size) {
                "Use Restore Save for NGF files."
            }
            require(header.getInt(0) != 0x04034b50 && header.getShort(0).toInt() != 0x8b1f.toShort().toInt()) {
                "Extract the ROM from the archive before flashing."
            }
        }
        var position = 0
        blocks.mapNotNull { block ->
            if (position >= bytes.size) null else {
                val end = minOf(position + block.size, bytes.size)
                Part(block, 0, bytes.copyOfRange(position, end)).also { position = end }
            }
        }
    }
    if (action.writes) parts.forEach { requireWritable(action, it.block) }
    return parts
}

typealias Progress = (done: Int, total: Int) -> Unit

fun LinkMasta.backup(cart: Cartridge, action: Action, slot: Int, progress: Progress): ByteArray {
    require(action.backup && cart.allows(action, slot))
    val blocks = cart.blocks(slot).filter { !action.save || !it.protected }
    val size = blocks.sumOf { it.size } + if (action.save) 8 + 8 * blocks.size else 0
    val output = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    if (action.save) output.putShort(NGF_VERSION.toShort()).putShort(blocks.size.toShort()).putInt(size)
    for (block in blocks) {
        progress(output.position(), size)
        if (action.save) output.putInt(block.ngfAddress(slot)).putInt(block.size)
        output.put(read(block.chip, block.address, block.size))
    }
    progress(size, size)
    return output.array()
}

fun LinkMasta.transfer(cart: Cartridge, action: Action, parts: List<Part>, progress: Progress) {
    val total = parts.sumOf { it.data.size }
    var done = 0
    for ((block, group) in parts.groupBy { it.block }) {
        progress(done, total)
        val data = when {
            !action.writes || action.save -> read(block.chip, block.address, block.size)
            else -> ByteArray(block.size) { 0xff.toByte() }
        }
        for (part in group) {
            if (action.writes) {
                part.data.copyInto(data, part.offset)
            } else {
                val mismatch = part.data.indices.firstOrNull { data[part.offset + it] != part.data[it] }
                check(mismatch == null) {
                    val address = block.address + part.offset + mismatch!!
                    "File differs from chip ${block.chip + 1} at 0x${address.toString(16)}."
                }
            }
            done += part.data.size
        }
        if (action.writes) replace(cart, action, block, data)
    }
    progress(total, total)
}
