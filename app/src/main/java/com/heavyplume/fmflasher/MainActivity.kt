package com.heavyplume.fmflasher

import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.content.res.Configuration
import android.view.Window
import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model by viewModels<FlashViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        configureEdgeToEdge(window)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    model.scan()
                    delay(1500)
                }
            }
        }
        setContent {
            FlashMastaTheme {
                if (model.busy) KeepScreenOn(window)
                FlashMasta(model)
            }
        }
    }
}

internal fun configureEdgeToEdge(window: Window) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.attributes = window.attributes.apply {
        layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }
    val config = window.context.resources.configuration
    val lightBars = config.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = lightBars
        isAppearanceLightNavigationBars = lightBars
    }
    window.isStatusBarContrastEnforced = false
    window.isNavigationBarContrastEnforced = true
}

@Composable
internal fun FlashMastaTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
internal fun KeepScreenOn(window: Window) {
    DisposableEffect(window) {
        val alreadyOn = window.attributes.flags and FLAG_KEEP_SCREEN_ON != 0
        if (!alreadyOn) window.addFlags(FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (!alreadyOn) window.clearFlags(FLAG_KEEP_SCREEN_ON)
        }
    }
}

@Composable
private fun FlashMasta(model: FlashViewModel) {
    BackHandler(model.busy) {}
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), model::fileChosen)
    val create = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"), model::fileChosen
    )
    var spanning by remember(model.device, model.cart) { mutableStateOf<Action?>(null) }
    fun choose(action: Action, entire: Boolean) {
        val selection = model.begin(action, entire) ?: return
        try {
            if (action.backup) create.launch(selection.cart.backupFileName(action, selection.slot))
            else open.launch(arrayOf("*/*"))
        } catch (_: android.content.ActivityNotFoundException) {
            model.fileChosen(null)
            model.message = "No Android document picker is installed."
        }
    }

    FlashMastaScreen(model) { action ->
        if (model.slot != ALL && model.cart?.spansSlots == true &&
            (action == Action.BACKUP || action == Action.VERIFY)
        ) spanning = action else choose(action, false)
    }

    spanning?.let { action ->
        AlertDialog(
            onDismissRequest = { spanning = null },
            title = { Text(action.label) },
            text = { Text("The installed game uses both slots. Select the data to include.") },
            confirmButton = { TextButton(onClick = { spanning = null; choose(action, true) }) { Text("Entire cartridge") } },
            dismissButton = { TextButton(onClick = { spanning = null; choose(action, false) }) { Text("Selected slot") } },
        )
    }
    model.confirmation?.let { request ->
        AlertDialog(
            onDismissRequest = model::dismiss,
            title = { Text(if (request.selection.action.save) "Restore save data?" else "Flash ROM?") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(stringResource(R.string.cartridge_write_warning))
                    Text(request.description)
                }
            },
            confirmButton = { TextButton(onClick = model::confirm) {
                Text(if (request.selection.slot == ALL) "Write to cartridge" else "Write to ${request.selection.target}")
            } },
            dismissButton = { TextButton(onClick = model::dismiss) { Text("Cancel") } },
        )
    }
    model.message?.let { message ->
        AlertDialog(
            onDismissRequest = model::dismiss,
            title = { Text(stringResource(R.string.app_name)) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = model::dismiss) { Text("OK") } },
        )
    }
    if (model.busy) {
        AlertDialog(
            modifier = Modifier.keepScreenOn(),
            onDismissRequest = {},
            title = { Text(model.operation) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val percent = model.progress
                    if (percent == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else {
                        LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("$percent%  ·  Keep the USB cable connected.")
                    }
                }
            },
            confirmButton = {
                if (model.progress != null) TextButton(onClick = model::cancel, enabled = !model.cancelled) {
                    Text(if (model.cancelled) "Finishing sector…" else "Cancel")
                }
            },
        )
    }
}
