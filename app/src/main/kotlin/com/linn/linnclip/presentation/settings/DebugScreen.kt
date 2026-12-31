package com.linn.linnclip.presentation.settings

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.data.local.AppErrorLog
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/**
 * Debug screen: app version, server connection + latency, maintenance
 * and update status, account summary, device info and the recent
 * in-app error log. Copy button copies the whole report (no tokens).
 */
@Composable
fun DebugScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val packageInfo = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
    }
    val versionName = packageInfo?.versionName ?: "—"
    val versionCode = packageInfo?.let { info ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    } ?: 0L

    var checking by remember { mutableStateOf(false) }
    var serverLine by remember { mutableStateOf<String?>(null) }
    var statusLine by remember { mutableStateOf<String?>(null) }
    var errors by remember { mutableStateOf(AppErrorLog.snapshot()) }

    fun checkServer() {
        if (checking) return
        checking = true
        scope.launch {
            serverLine = try {
                val millis = viewModel.debugPing()
                AppStrings.t(
                    "ချိတ်ဆက်နေပါတယ် · ${millis}ms",
                    "Connected · ${millis}ms",
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppErrorLog.record(error.message)
                AppStrings.t(
                    "ချိတ်ဆက်မရပါ: ${error.message ?: ""}",
                    "Cannot connect: ${error.message ?: ""}",
                )
            }
            statusLine = try {
                val status = viewModel.debugAppStatus()
                val maintenance = if (status.maintenance) {
                    AppStrings.t("Maintenance ဖွင့်ထားတယ်", "Maintenance ON")
                } else {
                    AppStrings.t("Maintenance ပိတ်ထားတယ်", "Maintenance OFF")
                }
                val latest = status.update.latestVersionName
                val update = if (latest.isNullOrBlank()) {
                    AppStrings.t("Update မရှိပါ", "No update set")
                } else {
                    AppStrings.t(
                        "နောက်ဆုံး version: $latest",
                        "Latest version: $latest",
                    )
                }
                "$maintenance · $update"
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppErrorLog.record(error.message)
                AppStrings.t(
                    "အခြေအနေ စစ်မရပါ",
                    "Could not check status",
                )
            }
            errors = AppErrorLog.snapshot()
            checking = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshAccount()
        checkServer()
    }

    val account = state.account
    val rows = listOf(
        AppStrings.t("App version", "App version") to
            "$versionName (code $versionCode)",
        AppStrings.t("Server", "Server") to
            (serverLine ?: AppStrings.t("စစ်နေပါတယ်…", "Checking…")),
        AppStrings.t("အခြေအနေ", "Status") to
            (statusLine ?: AppStrings.t("စစ်နေပါတယ်…", "Checking…")),
        "LinnClip ID" to (account?.linnclipId ?: "—"),
        AppStrings.t("Plan", "Plan") to (account?.plan ?: "—"),
        "Credits" to (account?.credits?.toString() ?: "—"),
        AppStrings.t("ဖုန်း", "Device") to
            "${Build.MANUFACTURER} ${Build.MODEL}",
        "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    )

    AppScaffold(
        title = AppStrings.t("Debug", "Debug"),
        onBack = onBack,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { (label, value) ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedText,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodyMedium
                                    .copy(fontWeight = FontWeight.Bold),
                                color = AppText,
                            )
                        }
                    }
                }
            }

            OutlineButton(
                text = if (checking) {
                    AppStrings.t("စစ်နေပါတယ်…", "Checking…")
                } else {
                    AppStrings.t("Server ပြန်စစ်မယ်", "Check server again")
                },
                onClick = { checkServer() },
            )

            Text(
                text = AppStrings.t(
                    "နောက်ဆုံး error များ (${errors.size})",
                    "Recent errors (${errors.size})",
                ),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = AppText,
            )
            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (errors.isEmpty()) {
                        Text(
                            text = AppStrings.t(
                                "Error မရှိသေးပါ",
                                "No errors yet",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedText,
                        )
                    } else {
                        errors.forEach { entry ->
                            Text(
                                text = entry.formatted(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText,
                            )
                        }
                    }
                }
            }

            GradientButton(
                text = AppStrings.t(
                    "Debug အချက်အလက် ကူးမယ်",
                    "Copy debug info",
                ),
                onClick = {
                    val report = buildString {
                        appendLine("LinnClip debug")
                        rows.forEach { (label, value) ->
                            appendLine("$label: $value")
                        }
                        appendLine("Recent errors (${errors.size}):")
                        errors.forEach { appendLine(it.formatted()) }
                    }
                    clipboard.setText(AnnotatedString(report))
                    Toast.makeText(
                        context,
                        AppStrings.t("ကူးပြီးပါပြီ", "Copied"),
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
            if (errors.isNotEmpty()) {
                OutlineButton(
                    text = AppStrings.t(
                        "Error မှတ်တမ်း ရှင်းမယ်",
                        "Clear error log",
                    ),
                    onClick = {
                        AppErrorLog.clear()
                        errors = AppErrorLog.snapshot()
                    },
                )
            }
        }
    }
}
