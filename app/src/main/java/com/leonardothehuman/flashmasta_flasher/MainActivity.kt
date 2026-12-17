package com.leonardothehuman.flashmasta_flasher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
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
        enableEdgeToEdge(SystemBarStyle.light(0, 0), SystemBarStyle.light(0, 0))
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    model.scan()
                    delay(1500)
                }
            }
        }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xff0067b8), surface = Color.White)) {
                FlashMasta(model)
            }
        }
    }
}

@Composable
private fun FlashMasta(model: FlashViewModel) {
    val view = LocalView.current
    DisposableEffect(model.busy) {
        view.keepScreenOn = model.busy
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(model.busy) {}
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), model::fileChosen)
    val create = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"), model::fileChosen
    )
    var spanning by remember(model.device, model.cart) { mutableStateOf<Action?>(null) }
    fun choose(action: Action, entire: Boolean) {
        if (!model.begin(action, entire)) return
        try {
            if (action.backup) create.launch(if (action.save) "save_backup.ngf" else "backup.ngp")
            else open.launch(arrayOf("*/*"))
        } catch (_: android.content.ActivityNotFoundException) {
            model.fileChosen(null)
            model.message = "No Android document picker is installed."
        }
    }

    DesktopWindow(model) { action ->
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
            shape = RoundedCornerShape(6.dp)
        )
    }
    model.confirmation?.let { request ->
        AlertDialog(
            onDismissRequest = model::dismiss,
            title = { Text(if (request.selection.action.save) "Restore save data?" else "Flash ROM?") },
            text = { Text(request.description, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = model::confirm) {
                Text(if (request.selection.slot == ALL) "Write to cartridge" else "Write to ${request.selection.target}")
            } },
            dismissButton = { TextButton(onClick = model::dismiss) { Text("Cancel") } },
            shape = RoundedCornerShape(6.dp)
        )
    }
    model.message?.let { message ->
        AlertDialog(
            onDismissRequest = model::dismiss,
            title = { Text("Flash Masta") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = model::dismiss) { Text("OK") } },
            shape = RoundedCornerShape(6.dp)
        )
    }
    if (model.busy) {
        AlertDialog(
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
            shape = RoundedCornerShape(6.dp)
        )
    }
}
