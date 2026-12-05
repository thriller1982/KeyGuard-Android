package com.thriller1982.keyguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.thriller1982.keyguard.core.i18n.I18n
import com.thriller1982.keyguard.core.importexport.DataFormat

@Composable
fun FormatChooserDialog(
    title: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onSelected: (DataFormat) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DataFormat.entries.forEach { fmt ->
                    val label = when (fmt) {
                        DataFormat.MARKDOWN -> I18n.t("format_markdown")
                        DataFormat.CSV -> I18n.t("format_csv")
                        DataFormat.JSON -> I18n.t("format_json")
                    }
                    OutlinedButton(
                        onClick = { onSelected(fmt) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("$confirmText · $label")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(I18n.t("entry_cancel"))
            }
        },
    )
}
