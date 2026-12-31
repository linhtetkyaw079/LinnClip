package com.linn.linnclip.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.linn.linnclip.domain.model.RecapScript
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText
import com.linn.linnclip.presentation.theme.NavyDeep
import com.linn.linnclip.presentation.theme.ErrorRed

/**
 * Edit narration script / summary / key points, then re-render
 * (Linn, 2026-12-24). The edited text is used exactly as typed —
 * the server does not proofread or rewrite user edits.
 *
 * Credit rule shown before submitting: the first re-render of an
 * original job is free; later ones cost the Recap price. The server
 * decides and reports both values in [RecapScript].
 *
 * Voiceover reuses this dialog with [showSummaryAndKeyPoints] false:
 * its script is one segment holding the whole text (speaker labels
 * included), so only the script field + price confirm are shown.
 */
@Composable
fun EditScriptDialog(
    script: RecapScript?,
    isLoading: Boolean,
    error: String?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (RecapScript) -> Unit,
    showSummaryAndKeyPoints: Boolean = true,
) {
    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NavyDeep)
                .padding(16.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = AppStrings.t("စာသား ပြင်ရန်", "Edit text"),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = AppText,
                        modifier = Modifier.weight(1f),
                    )
                    AppIcon(symbol = "✕", size = 24.dp, tint = AppText )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = AppStrings.t(
                        "ပြင်ထားတဲ့ စာသားအတိုင်း အသံနဲ့ စာတန်းထိုး အသစ် ပြန်လုပ်ပေးပါမယ်။",
                        "Narration and subtitles are remade exactly from your edited text.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
                Spacer(Modifier.height(12.dp))

                when {
                    isLoading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(color = BrandLavender)
                            Text(
                                text = AppStrings.t(
                                    "စာသား ဖွင့်နေပါတယ်…",
                                    "Loading text…",
                                ),
                                color = MutedText,
                            )
                        }
                    }
                    script == null -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = error ?: AppStrings.t(
                                "စာသား ဖွင့်လို့ မရပါ။",
                                "Could not load the text.",
                            ),
                            color = ErrorRed,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    else -> key(script) {
                        EditScriptForm(
                            script = script,
                            error = error,
                            isSubmitting = isSubmitting,
                            onSubmit = onSubmit,
                            showSummaryAndKeyPoints = showSummaryAndKeyPoints,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditScriptForm(
    script: RecapScript,
    error: String?,
    isSubmitting: Boolean,
    onSubmit: (RecapScript) -> Unit,
    showSummaryAndKeyPoints: Boolean = true,
) {
    var summary by remember { mutableStateOf(script.summary) }
    val keyPoints = remember {
        mutableStateListOf<String>().apply { addAll(script.keyPoints) }
    }
    val segments = remember {
        mutableStateListOf<String>().apply {
            addAll(script.segments.map { it.narrationText })
        }
    }
    var showConfirm by remember { mutableStateOf(false) }

    val hasEmptySegment = segments.any { it.isBlank() }
    val edited = RecapScript(
        summary = summary.trim(),
        keyPoints = keyPoints.map { it.trim() }.filter { it.isNotEmpty() },
        segments = script.segments.mapIndexed { index, segment ->
            segment.copy(narrationText = segments[index].trim())
        },
        freeRerenderAvailable = script.freeRerenderAvailable,
        rerenderCost = script.rerenderCost,
    )

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = {
                Text(AppStrings.t("အသစ် ပြန်လုပ်မလား?", "Re-render now?"))
            },
            text = {
                Text(
                    if (script.freeRerenderAvailable) {
                        AppStrings.t(
                            "ဒီဗီဒီယိုအတွက် ပထမအကြိမ် ပြင်ဆင်မှုက အခမဲ့ပါ။ " +
                                "Credit မဖြတ်ပါ။",
                            "The first edit of this video is free. " +
                                "No credits are charged.",
                        )
                    } else {
                        AppStrings.t(
                            "Credit " + script.rerenderCost +
                                " ဖြတ်ပါမယ်။ မအောင်မြင်ရင် ပြန်ပေးပါမယ်။",
                            script.rerenderCost.toString() +
                                " credits will be charged. " +
                                "Refunded if it fails.",
                        )
                    },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = {
                        showConfirm = false
                        onSubmit(edited)
                    },
                ) {
                    Text(AppStrings.t("ပြန်လုပ်မယ်", "Re-render"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(AppStrings.t("မလုပ်သေးပါ", "Not yet"))
                }
            },
        )
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (showSummaryAndKeyPoints) {
        item {
            AppMultilineTextField(
                value = summary,
                onValueChange = { summary = it },
                label = AppStrings.t("အကျဉ်းချုပ်", "Summary"),
                minLines = 2,
                maxLines = 5,
            )
        }

        item {
            Text(
                text = AppStrings.t("အဓိက အချက်များ", "Key points"),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = AppText,
            )
        }
        itemsIndexed(keyPoints) { index, point ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AppMultilineTextField(
                        value = point,
                        onValueChange = { keyPoints[index] = it },
                        label = AppStrings.t(
                            "အချက် " + (index + 1),
                            "Point " + (index + 1),
                        ),
                        minLines = 1,
                        maxLines = 3,
                    )
                }
                AppIcon(symbol = "✕", size = 24.dp, tint = MutedText )
            }
        }
        if (keyPoints.size < 7) {
            item {
                Text(
                    text = AppStrings.t("+ အချက် ထည့်ရန်", "+ Add point"),
                    color = BrandLavender,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isSubmitting) { keyPoints.add("") }
                        .padding(8.dp),
                )
            }
        }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (showSummaryAndKeyPoints) {
                        AppStrings.t(
                            "အသံထွက် စာသား (စာတန်းထိုးလည်း ဒါပဲ)",
                            "Narration text (also the subtitles)",
                        )
                    } else {
                        AppStrings.t(
                            "အသံထွက် စာသား",
                            "Voiceover script",
                        )
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = AppText,
                )
                Text(
                    text = if (showSummaryAndKeyPoints) {
                        AppStrings.t(
                            "အပိုင်းတိုင်းက မူရင်း video ရဲ့ သူ့အချိန်နဲ့ ကိုက်ညီပါတယ်။ " +
                                "အပိုင်း ဖျက်လို့/ထည့်လို့ မရပါ၊ စာသားပဲ ပြင်ပါ။",
                            "Each part matches its time in the original video. " +
                                "Parts cannot be added or removed — edit the text only.",
                        )
                    } else {
                        AppStrings.t(
                            "ပြင်ထားတဲ့ စာသားအတိုင်း အသံ အသစ် ပြန်ထုတ်ပါမယ်။ " +
                                "အဖေ: အမေ: လို speaker label တွေ ဒီအတိုင်း " +
                                "ထားရင် အသံခွဲပြောတာ ဆက်ပါပါမယ်။",
                            "The voice is remade exactly from your edited " +
                                "text. Keep speaker labels like Father: / " +
                                "Mother: to keep character voices.",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
        }
        itemsIndexed(segments) { index, text ->
            val segment = script.segments[index]
            AppMultilineTextField(
                value = text,
                onValueChange = { segments[index] = it },
                label = if (showSummaryAndKeyPoints) {
                    AppStrings.t(
                        "အပိုင်း " + (index + 1) + " · " +
                            formatSegmentClock(segment.sourceStart) + "–" +
                            formatSegmentClock(segment.sourceEnd),
                        "Part " + (index + 1) + " · " +
                            formatSegmentClock(segment.sourceStart) + "–" +
                            formatSegmentClock(segment.sourceEnd),
                    )
                } else {
                    AppStrings.t("စာသား", "Script")
                },
                minLines = if (showSummaryAndKeyPoints) 2 else 8,
                maxLines = if (showSummaryAndKeyPoints) 6 else 16,
            )
        }

        if (hasEmptySegment) {
            item {
                Text(
                    text = AppStrings.t(
                        "အပိုင်းတိုင်းမှာ စာသား ရှိရပါမယ်။",
                        "Every part needs some text.",
                    ),
                    color = ErrorRed,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (error != null) {
            item {
                Text(
                    text = error,
                    color = ErrorRed,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (script.freeRerenderAvailable) {
                        AppStrings.t(
                            "ဒီဗီဒီယိုအတွက် ပထမအကြိမ် ပြင်ဆင်မှု အခမဲ့",
                            "First edit of this video is free",
                        )
                    } else {
                        AppStrings.t(
                            "Credit " + script.rerenderCost + " ဖြတ်ပါမယ်",
                            "Costs " + script.rerenderCost + " credits",
                        )
                    },
                    color = BrandLavender,
                    style = MaterialTheme.typography.labelLarge,
                )
                GradientButton(
                    text = if (isSubmitting) {
                        AppStrings.t("ပို့နေပါတယ်…", "Sending…")
                    } else {
                        AppStrings.t("ပြင်ပြီး အသစ် ပြန်လုပ်မယ်", "Re-render with edits")
                    },
                    onClick = { showConfirm = true },
                    enabled = !isSubmitting && !hasEmptySegment,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private fun formatSegmentClock(seconds: Double): String {
    val total = seconds.toLong().coerceAtLeast(0L)
    return "%d:%02d".format(total / 60, total % 60)
}
