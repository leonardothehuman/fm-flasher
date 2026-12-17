package com.heavyplume.fmflasher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val assets = LocalContext.current.assets
    val paragraphs = remember(assets) {
        assets.open("PRIVACY_POLICY.md").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("# ") }.toList()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.privacy_policy)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (paragraph in paragraphs) {
                    if (paragraph.startsWith("## ")) {
                        Text(
                            paragraph.removePrefix("## "),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleSmall
                        )
                    } else {
                        Text(paragraph.replace("`", ""), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}
