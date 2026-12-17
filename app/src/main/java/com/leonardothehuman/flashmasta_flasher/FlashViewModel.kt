package com.leonardothehuman.flashmasta_flasher

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.PowerManager
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Selection(val device: UsbDevice, val cart: Cartridge, val slot: Int, val action: Action) {
    val target get() = if (slot == ALL) "entire cartridge" else "slot ${slot + 1}"
}

data class Confirmation(val selection: Selection, val parts: List<Part>, val description: String)

// The timeout is a safeguard for a stalled USB device or document provider.
private const val TRANSFER_TIMEOUT_MS = 30 * 60 * 1000L

internal suspend fun <T> PowerManager.WakeLock.duringTransfer(work: () -> T): T =
    withContext(Dispatchers.IO) {
        acquire(TRANSFER_TIMEOUT_MS)
        try {
            work()
        } finally {
            if (isHeld) release()
        }
    }

class FlashViewModel(private val app: Application) : AndroidViewModel(app) {
    private val usb = app.getSystemService(UsbManager::class.java)
    private val transferLock = app.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FlashMasta:Transfer")
    private val catalog by lazy {
        buildMap {
            app.assets.open("games.tsv").bufferedReader().useLines { lines ->
                lines.forEach {
                    val (key, size, name) = it.split('\t', limit = 3)
                    putIfAbsent(key, Game(name, size.toInt()))
                }
            }
        }
    }
    var devices by mutableStateOf(emptyList<UsbDevice>())
        private set
    var device by mutableStateOf<UsbDevice?>(null)
        private set
    var firmware by mutableStateOf("")
        private set
    var cart by mutableStateOf<Cartridge?>(null)
        private set
    var slot by mutableStateOf(ALL)
        private set
    var status by mutableStateOf("")
        private set
    var needsPermission by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var confirmation by mutableStateOf<Confirmation?>(null)
        private set
    var progress by mutableStateOf<Int?>(null)
        private set
    var operation by mutableStateOf("")
        private set
    private var picker by mutableStateOf<Selection?>(null)
    var cancelled by mutableStateOf(false)
        private set
    private var inspecting = false
    private var refresh = false

    val busy get() = operation.isNotEmpty()
    val locked get() = busy || picker != null || confirmation != null

    fun scan() {
        if (busy || inspecting) return
        devices = usb.deviceList.values.filter { it.supported }.sortedBy { it.deviceId }
        val current = device
        if (current == null || devices.none { it.deviceId == current.deviceId }) {
            if (current != null || devices.isNotEmpty()) select(devices.firstOrNull())
            return
        }
        if (locked) return
        if (!usb.hasPermission(current)) {
            needsPermission = true
            cart = null
            status = "Allow USB access to read the cartridge."
        } else if (needsPermission || refresh || (!current.integrated && firmware.isNotEmpty())) {
            inspect(current)
        }
    }

    fun select(next: UsbDevice?) {
        if (busy || inspecting) return
        device = next
        slot = ALL
        cart = null
        confirmation = null
        picker = null
        firmware = ""
        status = ""
        needsPermission = false
        if (next == null) return
        if (usb.hasPermission(next)) inspect(next) else requestPermission()
    }

    fun requestPermission() {
        val current = device ?: return
        needsPermission = true
        status = "Allow USB access to read the cartridge."
        val intent = Intent(app.packageName + ".USB_ACCESS").setPackage(app.packageName)
        val result = PendingIntent.getBroadcast(app, current.deviceId, intent, PendingIntent.FLAG_IMMUTABLE)
        runCatching { usb.requestPermission(current, result) }
            .onFailure { status = "Could not request USB access. Reconnect the device." }
    }

    private fun inspect(current: UsbDevice) {
        inspecting = true
        needsPermission = false
        refresh = false
        if (cart == null) status = "Reading cartridge…"
        viewModelScope.launch {
            try {
                val (version, found) = withContext(Dispatchers.IO) {
                    usb.connect(current) { it.firmware() to it.inspect(current.integrated, catalog) }
                }
                firmware = version
                if (cart != found && !locked) {
                    if (found?.flash != true || slot !in found.chips.indices) slot = ALL
                    cart = found
                }
                status = if (found == null) "No cartridge connected" else ""
            } catch (e: Exception) {
                firmware = ""
                cart = null
                status = e.message ?: "Unable to read cartridge."
            } finally {
                inspecting = false
            }
        }
    }

    fun chooseSlot(index: Int) {
        if (!locked) slot = index
    }

    fun begin(action: Action, entire: Boolean): Selection? {
        val current = device ?: return null
        val found = cart ?: return null
        val index = if (entire) ALL else slot
        if (locked || !found.allows(action, index)) return null
        return Selection(current, found, index, action).also { picker = it }
    }

    fun fileChosen(uri: Uri?) {
        val selection = picker ?: return
        picker = null
        if (uri == null) return
        if (selection.action.backup) {
            execute(selection, emptyList(), uri)
            return
        }
        operation = "Reading file…"
        viewModelScope.launch {
            try {
                val prepared = transferLock.duringTransfer { prepareFile(selection, uri) }
                operation = ""
                if (selection.action.writes) confirmation = prepared
                else execute(selection, prepared.parts, null)
            } catch (e: Exception) {
                operation = ""
                message = e.message ?: "Unable to open file."
            }
        }
    }

    private fun prepareFile(original: Selection, uri: Uri): Confirmation {
        val resolver = app.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Selected file"
        val bytes = checkNotNull(resolver.openInputStream(uri)) { "Cannot read file." }.use { input ->
            val buffer = ByteArray(8192)
            val result = ByteArrayOutputStream()
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(result.size() + count <= MAX_INPUT) { "File too large for a Neo Geo Pocket cartridge." }
                result.write(buffer, 0, count)
            }
            result.toByteArray()
        }
        val (device, cart, slot, action) = original
        val expand = action == Action.FLASH && slot != ALL && bytes.size > cart.capacity(slot)
        val selected = if (expand) original.copy(slot = ALL) else original
        val parts = cart.prepare(action, selected.slot, bytes)
        val description = buildString {
            append("${device.label} · ${selected.target}\n$name (${bytes.size} bytes)\n\n")
            if (action == Action.FLASH) {
                if (expand) append("Too large for slot ${slot + 1}. Writing will start at slot 1.\n")
                val targets = parts.map { it.block.chip }.distinct()
                for (chip in targets) {
                    val installed = cart.chips[chip]
                    append("Slot ${chip + 1} · ${installed.gameName ?: "Unknown"}\n")
                }
                append("\n")
                if (parts.any { it.block.protected }) {
                    append("The chip reports sector protection. The app will attempt erasure and verify those sectors before programming.\n\n")
                }
                romInputWarning(name, bytes)?.let { append("$it\n\n") }
                if (bytes.size < cart.capacity(selected.slot)) {
                    append("The ROM is smaller than the destination. It may not play correctly.\n\n")
                }
                if (cart.spansSlots && bytes.size < cart.capacity(ALL)) {
                    append("The installed game uses both slots and may stop working.\n\n")
                }
            }
            append("Existing data in the affected sectors will be overwritten. Keep USB connected until verification finishes.")
        }
        return Confirmation(selected, parts, description)
    }

    fun confirm() {
        val request = confirmation ?: return
        confirmation = null
        execute(request.selection, request.parts, null)
    }

    fun dismiss() {
        confirmation = null
        message = null
    }

    fun cancel() { cancelled = true }

    private fun execute(selection: Selection, parts: List<Part>, output: Uri?) {
        val (current, expected, index, action) = selection
        operation = "${action.label} · ${selection.target}"
        cancelled = false
        progress = 0
        viewModelScope.launch {
            try {
                transferLock.duringTransfer {
                    val update: Progress = { done, total ->
                        if (cancelled && done < total) error("Operation cancelled.")
                        progress = done * 100 / total
                    }
                    val backup = usb.connect(current) { link ->
                        check(link.inspect(current.integrated, catalog) == expected) {
                            "Cartridge changed. Check the selection and try again."
                        }
                        if (action.backup) link.backup(expected, action, index, update)
                        else {
                            link.transfer(expected, action, parts, update)
                            null
                        }
                    }
                    if (backup != null) {
                        checkNotNull(app.contentResolver.openOutputStream(checkNotNull(output), "wt")) {
                            "Unable to open destination file."
                        }.use { it.write(backup) }
                    }
                }
                message = when {
                    action.backup -> "Backup saved."
                    action.writes -> "Write complete. All written sectors verified."
                    else -> "Cartridge and file match."
                }
            } catch (e: Exception) {
                message = (e.message ?: "Operation failed.") +
                    if (action.writes) "\nCheck the cartridge before playing. The write may be incomplete." else ""
            } finally {
                progress = null
                operation = ""
                if (action.writes) cart = null
                refresh = true
                scan()
            }
        }
    }
}
