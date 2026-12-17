package com.leonardothehuman.flashmasta_flasher

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val panel = Color(0xfff0f0f0)
private val line = Color(0xffbdbdbd)
private val muted = Color(0xff606060)
private val ink = Color(0xff191919)
private val disabled = Color(0xff828282)
private val selection = Color(0xff0078d4)
private val edge = RoundedCornerShape(3.dp)

@Composable
fun DesktopWindow(model: FlashViewModel, run: (Action) -> Unit) {
    Column(Modifier.fillMaxSize().background(panel).safeDrawingPadding()) {
        MenuBar(model, run)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 680.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) {
                    Column(Modifier.width(205.dp).fillMaxHeight().background(Color.White)
                        .verticalScroll(rememberScrollState())) { Devices(model) }
                    VerticalDivider(color = line)
                }
                Column(Modifier.weight(1f)) {
                    if (!wide && model.devices.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().heightIn(max = 100.dp).background(Color.White)
                            .verticalScroll(rememberScrollState())) { Devices(model) }
                        HorizontalDivider(color = line)
                    }
                    val device = model.device
                    if (device == null) {
                        Column(Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            Text("Connect a Flash Masta or Link Masta\nto your Android device",
                                color = Color(0xff737373), fontSize = 22.sp, lineHeight = 29.sp, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(16.dp))
                            Text("Neo Geo Pocket / Neo Geo Pocket Color · USB OTG", fontSize = 13.sp,
                                color = muted, textAlign = TextAlign.Center)
                        }
                    } else {
                        key(device.deviceId, model.slot) {
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                    .heightIn(min = maxHeight).padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(device.label, Modifier.weight(1f), color = ink,
                                            fontSize = if (wide) 29.sp else 22.sp, lineHeight = 32.sp)
                                        Text(model.firmware, color = muted, fontSize = 14.sp)
                                    }
                                    HorizontalDivider(color = line)
                                    val cart = model.cart
                                    if (cart == null) {
                                        Text(model.status, Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                            color = muted, textAlign = TextAlign.Center, fontSize = 19.sp)
                                        if (model.needsPermission) {
                                            DesktopButton("Allow USB access", true, Modifier.align(Alignment.CenterHorizontally),
                                                model::requestPermission)
                                        }
                                    } else {
                                        CartridgePanel(cart, device.integrated, model.slot, model::chooseSlot, run)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Devices(model: FlashViewModel) {
    for (device in model.devices) {
        val selected = device == model.device
        val suffix = if (model.devices.count { it.label == device.label } > 1) " · ${device.deviceId}" else ""
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (selected) selection else Color.White)
            .clickable(enabled = !model.locked) { model.select(device) }.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterStart) {
            Text(device.label + suffix, color = if (selected) Color.White else ink, fontSize = 14.sp)
        }
    }
}

@Composable
private fun MenuBar(model: FlashViewModel, run: (Action) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    fun enabled(action: Action) = !model.locked && model.cart?.allows(action, model.slot) == true
    Row(Modifier.fillMaxWidth().background(Color.White), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Text("Cartridge  ▾", Modifier.clickable { expanded = true }.padding(14.dp, 12.dp), fontSize = 15.sp)
            DropdownMenu(expanded, { expanded = false }, containerColor = Color.White) {
                for (action in Action.entries) {
                    if (action == Action.BACKUP_SAVE) HorizontalDivider()
                    DropdownMenuItem(text = { Text(action.label) }, enabled = enabled(action),
                        onClick = { expanded = false; run(action) })
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("Refresh", Modifier.clickable(enabled = !model.locked) {
            if (model.device == null) model.scan() else model.select(model.device)
        }.padding(16.dp, 12.dp), fontSize = 14.sp, color = muted)
    }
    HorizontalDivider(color = line)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        for (action in Action.entries) {
            if (action == Action.BACKUP_SAVE) VerticalDivider(Modifier.height(26.dp), color = line)
            Text(action.label, Modifier.clickable(enabled(action), role = Role.Button) { run(action) }
                .padding(horizontal = 12.dp, vertical = 13.dp),
                color = if (enabled(action)) ink else disabled, fontSize = 14.sp)
        }
    }
    HorizontalDivider(color = line)
}

@Composable
internal fun ColumnScope.CartridgePanel(
    cart: Cartridge, integrated: Boolean, slot: Int, choose: (Int) -> Unit, run: (Action) -> Unit
) {
    if (!integrated) {
        Text(if (cart.flash) "Neo Geo Pocket Flash Masta" else cart.chips.first().game?.name ?: "Unrecognized Game",
            fontSize = 21.sp, color = muted)
        if (!cart.flash) Text("Official Cartridge", fontSize = 14.sp, color = muted)
    }
    if (cart.flash) {
        var open by remember { mutableStateOf(false) }
        fun label(index: Int) = if (index == ALL) "Cartridge Info" else
            "Slot ${index + 1} - ${cart.chips[index].game?.name ?: "Unknown"}"
        Box(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().clip(edge).background(Color.White).border(1.dp, Color.Gray, edge)
                .clickable { open = true }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label(slot), Modifier.weight(1f), fontSize = 15.sp)
                Text("▾", color = muted)
            }
            DropdownMenu(open, { open = false }, containerColor = Color.White) {
                for (index in ALL..cart.chips.lastIndex) {
                    DropdownMenuItem(text = { Text(label(index)) }, onClick = { open = false; choose(index) })
                }
            }
        }
    }
    if (slot == ALL) {
        if (cart.flash) {
            Text("Select a game slot above to get started!", Modifier.fillMaxWidth(),
                color = muted, fontSize = 19.sp, textAlign = TextAlign.Center)
        }
        Column {
            if (cart.flash) Field("Game Slots", cart.chips.size.toString())
            Field("Cartridge Size", capacity(cart.capacity(ALL)))
            cart.chips.forEachIndexed { i, chip ->
                Field(if (cart.chips.size > 1) "Flash chip ${i + 1} size" else "Flash chip size", capacity(chip.size))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0..1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Capability(if (i == 0) "Backup game data" else "Flash game data", cart.allows(Action.entries[i], slot))
                    Capability(if (i == 0) "Backup save data" else "Restore save data", cart.allows(Action.entries[i + 3], slot))
                }
            }
        }
    } else {
        val chip = cart.chips[slot]
        Column {
            Field("Slot Size", capacity(chip.size))
            Field("Game Installed", chip.game?.name ?: "Unknown")
            Field("Cartridge Name", chip.title ?: "Unknown")
            chip.game?.takeIf { it.size > 0 }?.let { Field("Game Size", capacity(it.size)) }
        }
    }
    Spacer(Modifier.weight(1f))
    HorizontalDivider(color = line)
    val target = if (slot == ALL) "Entire Cartridge" else "Game Data"
    Column(Modifier.widthIn(max = 540.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (i in 0..2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val game = Action.entries[i]
                val save = Action.entries[i + 3]
                val verb = listOf("Backup", "Flash", "Verify")[i]
                DesktopButton("$verb $target", cart.allows(game, slot), Modifier.weight(1f)) { run(game) }
                DesktopButton("${save.label} Data", cart.allows(save, slot), Modifier.weight(1f)) { run(save) }
            }
        }
    }
}

private fun capacity(bytes: Int) = if (bytes % 131072 == 0) "${bytes / 131072} Mib" else "${bytes / 128} Kib"

@Composable
private fun Field(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("$label:", Modifier.weight(0.46f), fontSize = 14.sp, color = ink)
        Text(value, Modifier.weight(0.54f), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink)
    }
}

@Composable
private fun RowScope.Capability(label: String, available: Boolean) {
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        Text(if (available) "✓" else "✕", color = if (available) Color(0xff009b00) else Color(0xffc80000),
            fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 13.sp, lineHeight = 17.sp, color = ink)
    }
}

@Composable
private fun DesktopButton(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fill = if (enabled) listOf(Color(0xfffafafa), Color(0xffdedede)) else listOf(panel, panel)
    Box(modifier.heightIn(min = 48.dp).clip(edge).background(Brush.verticalGradient(fill))
        .border(1.dp, if (enabled) Color(0xff989898) else line, edge)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(6.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) ink else disabled, textAlign = TextAlign.Center,
            fontSize = 14.sp, lineHeight = 18.sp)
    }
}
