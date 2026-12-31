package com.linn.linnclip.presentation.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.linn.linnclip.data.local.AppErrorLog
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.ChoicePill
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.ErrorRed
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.AppText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private enum class FeedbackCategory(
    val id: String,
    val labelMy: String,
    val labelEn: String,
) {
    BUG("bug", "အမှား", "Bug"),
    FEATURE("feature", "အကြံပြု", "Feature"),
    OTHER("other", "အခြား", "Other"),
}

private const val MAX_MESSAGE_CHARS = 2000

/**
 * Feedback form: category + message → server → admin bot DM.
 * Success shows a toast and returns to Settings.
 */
@Composable
fun FeedbackScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(FeedbackCategory.BUG) }
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val versionName = remember {
        runCatching {
            context.packageManager
                .getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
    }

    AppScaffold(
        title = AppStrings.t("အကြံပြုချက်", "Feedback"),
        onBack = onBack,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = AppStrings.t(
                    "အမှားတွေ့ရင် ဒါမှမဟုတ် အကြံပြုချင်ရင် ရေးပို့ပါ — Admin ဆီ တိုက်ရိုက် ရောက်ပါမယ်။",
                    "Found a bug or have an idea? Send it here — it goes straight to the admin.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MutedText,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FeedbackCategory.entries.forEach { item ->
                    ChoicePill(
                        label = AppStrings.t(item.labelMy, item.labelEn),
                        selected = category == item,
                        onSelect = { category = item },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            OutlinedTextField(
                value = message,
                onValueChange = {
                    if (it.length <= MAX_MESSAGE_CHARS) message = it
                },
                placeholder = {
                    Text(
                        AppStrings.t(
                            "ဘာဖြစ်သွားလဲ၊ ဘာလိုချင်လဲ ရေးပါ…",
                            "What happened, or what would you like?…",
                        ),
                        color = MutedText,
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = AppText,
                    unfocusedTextColor = AppText,
                    focusedBorderColor = BrandLavender,
                    unfocusedBorderColor = NavyOutline,
                    cursorColor = BrandLavender,
                    focusedContainerColor = NavyCard,
                    unfocusedContainerColor = NavyCard,
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp),
            )
            Text(
                text = "${message.length} / $MAX_MESSAGE_CHARS",
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )
            errorText?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ErrorRed,
                )
            }
            GradientButton(
                text = if (sending) {
                    AppStrings.t("ပို့နေပါတယ်…", "Sending…")
                } else {
                    AppStrings.t("ပို့မယ်", "Send")
                },
                enabled = !sending && message.isNotBlank(),
                onClick = {
                    sending = true
                    errorText = null
                    scope.launch {
                        try {
                            viewModel.submitFeedback(
                                category = category.id,
                                message = message.trim(),
                                appVersion = versionName,
                            )
                            Toast.makeText(
                                context,
                                AppStrings.t(
                                    "ကျေးဇူးတင်ပါတယ်! Feedback ရောက်ပါပြီ",
                                    "Thank you! Feedback received",
                                ),
                                Toast.LENGTH_LONG,
                            ).show()
                            onBack()
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            AppErrorLog.record(error.message)
                            errorText = error.message ?: AppStrings.t(
                                "ပို့မရပါ။ ပြန်စမ်းပါ။",
                                "Could not send. Please retry.",
                            )
                            sending = false
                        }
                    }
                },
            )
        }
    }
}
