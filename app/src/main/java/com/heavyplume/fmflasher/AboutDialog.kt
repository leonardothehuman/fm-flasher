package com.heavyplume.fmflasher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun AboutDialog(onDismiss: () -> Unit) {
    var licenseOpen by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (licenseOpen) licenseOpen = false else onDismiss() },
        title = {
            Text(stringResource(if (licenseOpen) R.string.license_name else R.string.about_and_license))
        },
        text = {
            if (licenseOpen) {
                val assets = LocalContext.current.assets
                val paragraphs = remember(assets) {
                    assets.open("LICENSE.txt").bufferedReader().use {
                        it.readText().trim().split(Regex("\\r?\\n[ \\t]*\\r?\\n"))
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(paragraphs) { paragraph ->
                        Text(paragraph, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(stringResource(R.string.upstream_credit))
                    Text(stringResource(R.string.independent_utility))
                    Text(stringResource(R.string.license_summary))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (licenseOpen) licenseOpen = false else onDismiss() }) {
                Text(stringResource(if (licenseOpen) R.string.back else R.string.close))
            }
        },
        dismissButton = {
            if (!licenseOpen) {
                TextButton(onClick = { licenseOpen = true }) { Text(stringResource(R.string.read_license)) }
            }
        }
    )
}
