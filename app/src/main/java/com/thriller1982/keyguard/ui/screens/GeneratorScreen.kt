package com.thriller1982.keyguard.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.thriller1982.keyguard.core.crypto.CryptoUtils
import com.thriller1982.keyguard.core.i18n.I18n

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneratorScreen(
    onBack: () -> Unit,
    onCopyPassword: (String) -> Unit,
) {
    var lengthText by remember { mutableStateOf("16") }
    var useUpper by remember { mutableStateOf(true) }
    var useLower by remember { mutableStateOf(true) }
    var useDigits by remember { mutableStateOf(true) }
    var useSymbols by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val strengthResult = remember(result) {
        if (result.isEmpty()) null else CryptoUtils.evaluatePasswordStrength(result)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(I18n.t("gen_title")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = I18n.t("btn_ok"))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = lengthText,
                onValueChange = {
                    lengthText = it
                    errorMsg = null
                },
                label = { Text(I18n.t("gen_length")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            CheckOptionRow(I18n.t("gen_uppercase"), useUpper) { useUpper = it }
            CheckOptionRow(I18n.t("gen_lowercase"), useLower) { useLower = it }
            CheckOptionRow(I18n.t("gen_digits"), useDigits) { useDigits = it }
            CheckOptionRow(I18n.t("gen_symbols"), useSymbols) { useSymbols = it }

            OutlinedTextField(
                value = result,
                onValueChange = {},
                readOnly = true,
                label = { Text(I18n.t("gen_result")) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )

            if (strengthResult != null) {
                Text(
                    text = I18n.t("strength_score", strengthResult.score),
                    style = MaterialTheme.typography.bodyMedium,
                    color = strengthColor(strengthResult.strength),
                )
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        val len = lengthText.trim().toIntOrNull()
                        if (len == null || len < 1 || len > 128) {
                            errorMsg = I18n.t("gen_invalid_len")
                            return@Button
                        }
                        if (!useUpper && !useLower && !useDigits && !useSymbols) {
                            errorMsg = I18n.t("gen_no_charset")
                            return@Button
                        }
                        errorMsg = null
                        result = CryptoUtils.generateRandomPassword(
                            length = len,
                            includeUppercase = useUpper,
                            includeLowercase = useLower,
                            includeDigits = useDigits,
                            includeSymbols = useSymbols,
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("gen_btn"))
                }
                OutlinedButton(
                    onClick = { if (result.isNotEmpty()) onCopyPassword(result) },
                    enabled = result.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(I18n.t("gen_copy"))
                }
            }
        }
    }
}

@Composable
private fun CheckOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}
