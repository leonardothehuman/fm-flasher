package com.heavyplume.fmflasher

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun FlashMastaScreen(model: FlashViewModel, run: (Action) -> Unit) {
    CartridgeScaffold(
        cart = model.cart,
        slot = model.slot,
        locked = model.locked,
        refresh = { if (model.device == null) model.scan() else model.select(model.device) },
        run = run
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 680.dp
            Row(Modifier.fillMaxSize()) {
                if (wide && model.devices.isNotEmpty()) {
                    Devices(model, Modifier.width(224.dp).fillMaxHeight())
                    VerticalDivider()
                }
                Column(Modifier.weight(1f)) {
                    if (!wide && model.devices.isNotEmpty()) {
                        Devices(model, Modifier.fillMaxWidth().heightIn(max = 120.dp))
                    }
                    val device = model.device
                    if (device == null) {
                        ConnectionPrompt()
                    } else {
                        key(device.deviceId, model.slot) {
                            DeviceDetails(device.label, model.firmware) {
                                val cart = model.cart
                                if (cart == null) {
                                    Text(model.status, Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                                    if (model.needsPermission) {
                                        Button(onClick = model::requestPermission, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                            Text("Allow USB access")
                                        }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CartridgeScaffold(
    cart: Cartridge?,
    slot: Int,
    locked: Boolean,
    refresh: () -> Unit,
    run: (Action) -> Unit,
    content: @Composable () -> Unit
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var policyOpen by rememberSaveable { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = !locked,
        drawerContent = {
            ModalDrawerSheet(
                drawerState = drawer,
                windowInsets = WindowInsets.safeDrawing
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
                    Text("Cartridge", Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.headlineSmall)
                    if (cart != null) {
                        Text(if (slot == ALL) "Entire cartridge" else "Slot ${slot + 1}",
                            Modifier.padding(start = 24.dp, bottom = 12.dp),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    for (action in Action.entries) {
                        if (action == Action.BACKUP_SAVE) HorizontalDivider(Modifier.padding(16.dp))
                        val icon = when (action) {
                            Action.BACKUP, Action.BACKUP_SAVE -> R.drawable.ic_backup
                            Action.FLASH, Action.RESTORE_SAVE -> R.drawable.ic_write
                            Action.VERIFY, Action.VERIFY_SAVE -> R.drawable.ic_verify
                        }
                        DropdownMenuItem(
                            text = { Text(action.label, style = MaterialTheme.typography.titleSmall) },
                            leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
                            enabled = !locked && cart?.allows(action, slot) == true,
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                            onClick = {
                                scope.launch {
                                    drawer.close()
                                    run(action)
                                }
                            }
                        )
                    }
                    HorizontalDivider(Modifier.padding(16.dp))
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.privacy_policy)) },
                        onClick = {
                            scope.launch {
                                drawer.close()
                                policyOpen = true
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 24.dp)
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.about_and_license)) },
                        onClick = {
                            scope.launch {
                                drawer.close()
                                aboutOpen = true
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 24.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name)) },
                    windowInsets = WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }, enabled = !locked) {
                            Icon(painterResource(R.drawable.ic_menu), "Open cartridge menu")
                        }
                    },
                    actions = {
                        IconButton(onClick = refresh, enabled = !locked) {
                            Icon(painterResource(R.drawable.ic_refresh), "Refresh")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) { content() }
        }
    }
    if (policyOpen) PrivacyPolicyDialog { policyOpen = false }
    if (aboutOpen) AboutDialog { aboutOpen = false }
}

@Composable
internal fun ConnectionPrompt() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(painterResource(R.drawable.ic_usb), null, Modifier.padding(20.dp).size(40.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("Connect your cartridge", style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text("Connect a Flash Masta or Link Masta via USB OTG.",
            Modifier.widthIn(max = 320.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text("Neo Geo Pocket / Neo Geo Pocket Color", textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Devices(model: FlashViewModel, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.verticalScroll(rememberScrollState())) {
        for (device in model.devices) {
            val selected = device == model.device
            val suffix = if (model.devices.count { it.label == device.label } > 1) " · ${device.deviceId}" else ""
            val foreground = if (selected) colors.onSecondaryContainer else colors.onSurface
            ListItem(
                headlineContent = { Text(device.label + suffix, style = MaterialTheme.typography.titleSmall) },
                leadingContent = { Icon(painterResource(R.drawable.ic_usb), null) },
                colors = ListItemDefaults.colors(
                    containerColor = if (selected) colors.secondaryContainer else colors.surface,
                    headlineColor = foreground, leadingIconColor = foreground
                ),
                modifier = Modifier.selectable(selected, enabled = !model.locked, role = Role.RadioButton) {
                    model.select(device)
                }
            )
        }
    }
}

@Composable
internal fun DeviceDetails(name: String, firmware: String, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Text(firmware, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
internal fun ColumnScope.CartridgePanel(
    cart: Cartridge, integrated: Boolean, slot: Int, choose: (Int) -> Unit, run: (Action) -> Unit
) {
    if (!integrated) {
        Text(if (cart.flash) "Neo Geo Pocket Flash Masta" else cart.chips.first().game?.name ?: "Unrecognized Game",
            style = MaterialTheme.typography.titleMedium)
        if (!cart.flash) Text("Official Cartridge", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (cart.flash) SlotSelector(cart, slot, choose)

    CartridgeDetails(cart, slot)
    if (slot == ALL) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Capability("Backup game data", cart.allows(Action.BACKUP, slot))
                Capability("Backup save data", cart.allows(Action.BACKUP_SAVE, slot))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Capability("Flash game data", cart.allows(Action.FLASH, slot))
                Capability("Restore save data", cart.allows(Action.RESTORE_SAVE, slot))
            }
        }
    }
    Spacer(Modifier.weight(1f))
    HorizontalDivider()
    val target = if (slot == ALL) "Entire Cartridge" else "Game Data"
    Column(
        Modifier.widthIn(max = 540.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for ((game, save, verb) in listOf(
            Triple(Action.BACKUP, Action.BACKUP_SAVE, "Backup"),
            Triple(Action.FLASH, Action.RESTORE_SAVE, "Flash"),
            Triple(Action.VERIFY, Action.VERIFY_SAVE, "Verify")
        )) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("$verb $target", game, cart.allows(game, slot), run)
                ActionButton("${save.label} Data", save, cart.allows(save, slot), run)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlotSelector(cart: Cartridge, slot: Int, choose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun label(index: Int) = if (index == ALL) "Cartridge Info" else
        "Slot ${index + 1} - ${cart.chips[index].game?.name ?: "Unknown"}"

    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = label(slot),
            onValueChange = {},
            readOnly = true,
            label = { Text("Game slot") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (index in ALL..cart.chips.lastIndex) {
                DropdownMenuItem(
                    text = { Text(label(index)) },
                    onClick = { open = false; choose(index) }
                )
            }
        }
    }
}

@Composable
private fun CartridgeDetails(cart: Cartridge, slot: Int) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (slot == ALL) {
                if (cart.flash) Field("Game Slots", cart.chips.size.toString())
                Field("Cartridge Size", capacity(cart.capacity(ALL)))
                cart.chips.forEachIndexed { i, chip ->
                    Field(if (cart.chips.size > 1) "Flash chip ${i + 1} size" else "Flash chip size", capacity(chip.size))
                }
            } else {
                val chip = cart.chips[slot]
                Field("Slot Size", capacity(chip.size))
                Field("Game Installed", chip.game?.name ?: "Unknown")
                Field("Cartridge Name", chip.title ?: "Unknown")
                chip.game?.takeIf { it.size > 0 }?.let { Field("Game Size", capacity(it.size)) }
            }
        }
    }
}

private fun capacity(bytes: Int) = if (bytes % 131072 == 0) "${bytes / 131072} Mib" else "${bytes / 128} Kib"

@Composable
private fun Field(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(0.46f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.54f), style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RowScope.Capability(label: String, available: Boolean) {
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(if (available) R.drawable.ic_verify else R.drawable.ic_close),
            contentDescription = if (available) "Available" else "Unavailable",
            modifier = Modifier.size(20.dp),
            tint = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RowScope.ActionButton(label: String, action: Action, enabled: Boolean, run: (Action) -> Unit) {
    val modifier = Modifier.weight(1f).heightIn(min = 48.dp).fillMaxHeight()
    val padding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
    val click = { run(action) }
    val content: @Composable RowScope.() -> Unit = { Text(label, textAlign = TextAlign.Center) }
    when (action) {
        Action.VERIFY, Action.VERIFY_SAVE ->
            OutlinedButton(click, modifier, enabled, contentPadding = padding, content = content)
        else -> FilledTonalButton(click, modifier, enabled, contentPadding = padding, content = content)
    }
}
