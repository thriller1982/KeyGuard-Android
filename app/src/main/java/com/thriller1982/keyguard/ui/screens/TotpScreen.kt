package com.thriller1982.keyguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thriller1982.keyguard.core.crypto.CryptoUtils
import com.thriller1982.keyguard.core.crypto.TotpStatus
import com.thriller1982.keyguard.core.i18n.I18n
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TotpScreen(
    initialSecret: String,
    onSecretChanged: (String) -> Unit,
    onBack: () -> Unit,
    onCopyCode: (String) -> Unit,
) {
    var secret by remember { mutableStateOf(initialSecret) }
    var tick by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    var copiedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis() / 1000L
            delay(1000L)
        }
    }

    LaunchedEffect(copiedBanner) {
        if (copiedBanner) {
            delay(1500L)
            copiedBanner = false
        }
    }

    val totpResult = remember(secret, tick) {
        CryptoUtils.generateTotp(secret, forTimeSeconds = tick.toDouble())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(I18n.t("totp_title")) },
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
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = secret,
                onValueChange = {
                    secret = it
                    onSecretChanged(it.trim())
                },
                label = { Text(I18n.t("totp_secret_label")) },
                placeholder = { Text(I18n.t("totp_secret_placeholder")) },
                trailingIcon = {
                    if (secret.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                secret = ""
                                onSecretChanged("")
                            },
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val formattedCode = if (totpResult.status == TotpStatus.OK && totpResult.code.length == 6) {
                        "${totpResult.code.substring(0, 3)} ${totpResult.code.substring(3)}"
                    } else {
                        "------"
                    }
                    Text(
                        text = formattedCode,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    val barColor = if (totpResult.remainingSeconds <= 5) {
                        Color(0xFFE74C3C)
                    } else {
                        Color(0xFF3498DB)
                    }
                    LinearProgressIndicator(
                        progress = { totpResult.remainingSeconds / 30f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = barColor,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val statusText = when (totpResult.status) {
                        TotpStatus.OK -> I18n.tNamed("totp_countdown", "sec" to totpResult.remainingSeconds)
                        TotpStatus.INVALID -> I18n.t("totp_invalid_secret")
                        TotpStatus.EMPTY -> I18n.t("totp_empty_hint")
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (totpResult.status == TotpStatus.INVALID) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Button(
                onClick = {
                    if (totpResult.status == TotpStatus.OK) {
                        onCopyCode(totpResult.code)
                        copiedBanner = true
                    }
                },
                enabled = totpResult.status == TotpStatus.OK,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(I18n.t(if (copiedBanner) "totp_copied" else "totp_copy_btn"))
            }
        }
    }
}
