package com.linn.linnclip.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linn.linnclip.domain.model.InsufficientCredits
import com.linn.linnclip.domain.model.UserAccount
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.GlassBrush
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText
import com.linn.linnclip.presentation.theme.InsetSurface
import java.util.Locale

/** "5,000" style grouping for MMK amounts and credit counts. */
fun formatGrouped(value: Int): String = String.format(Locale.US, "%,d", value)

/** "2027-01-14T..." -> "2027-01-14"; anything else is shown as sent. */
fun formatExpiryDate(iso: String?): String {
    if (iso.isNullOrBlank()) return "—"
    val datePart = iso.substringBefore('T').substringBefore(' ')
    return if (datePart.length == 10) datePart else iso
}

/**
 * Credit balance + plan pill for the Home header. Shows the real balance
 * once GET me has answered; before that (or if it failed) it shows no
 * number at all rather than a made-up one. Tapping opens Plans.
 */
@Composable
fun CreditPill(
    account: UserAccount?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(GlassBrush)
            .border(1.dp, GlassBorderBrush, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(InsetSurface)
                .border(1.5.dp, AppGradientDiagonal, CircleShape)
                .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            AppIcon(symbol = "🪙", size = 24.dp, tint = AppText)
        }
        Text(
            text = if (account != null) {
                "${formatGrouped(account.credits)} · ${account.planDisplayName}"
            } else {
                "Credits"
            },
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = AppText,
            maxLines = 1,
        )
        AppIcon(symbol = "›", size = 24.dp, tint = MutedText)
    }
}

/**
 * Estimated credits for [baseCredits]: base up to 5 min, then +base for
 * every started 10-min block past 5 min (6-15 min = 2x, 16-25 = 3x...).
 * Null when the duration is not known yet (e.g. a pasted link).
 */
fun estimatedCredits(baseCredits: Int, durationMs: Long?): Int? {
    if (durationMs == null || durationMs <= 0L) return null
    if (durationMs <= 300_000L) return baseCredits
    val extraBlocks = ((durationMs - 300_000L - 1L) / 600_000L) + 1L
    return baseCredits * (1L + extraBlocks).toInt()
}

/**
 * Pre-start cost note in the selected language only. Shows the estimate
 * when the picked video's duration is known; for links (duration unknown
 * until the server fetches it) explains the tiers and the 120-min limit.
 */
@Composable
fun CreditEstimateNote(
    baseCredits: Int,
    durationMs: Long?,
    isLink: Boolean,
    modifier: Modifier = Modifier,
) {
    val estimate = estimatedCredits(baseCredits, durationMs)
    val text = when {
        estimate != null && (durationMs ?: 0L) > 300_000L -> AppStrings.t(
            "ခန့်မှန်း $estimate credits ကုန်ပါမယ်။ " +
                "ဗီဒီယို ရှည်လို့ လုပ်ဆောင်ချိန် ပိုကြာပါမယ်။",
            "Estimated cost: $estimate credits. " +
                "Long videos take longer to process.",
        )
        estimate != null -> AppStrings.t(
            "ခန့်မှန်း $estimate credits ကုန်ပါမယ်။",
            "Estimated cost: $estimate credits.",
        )
        isLink -> AppStrings.t(
            "5 မိနစ်အထိ $baseCredits credits၊ 5 မိနစ်ကျော်ရင် " +
                "စတင်တဲ့ 10 မိနစ်တိုင်းအတွက် $baseCredits credits " +
                "ထပ်တိုးပါမယ်။ လင့်ခ်က 120 မိနစ်အထိ ရပြီး " +
                "ဗီဒီယိုရှည်ရင် ပိုကြာပါမယ်။",
            "Up to 5 min: $baseCredits credits. Over 5 min, " +
                "+$baseCredits credits per started 10-min block. " +
                "Links up to 120 min; long videos take longer.",
        )
        else -> AppStrings.t(
            "5 မိနစ်အထိ $baseCredits credits၊ 5 မိနစ်ကျော်ရင် " +
                "စတင်တဲ့ 10 မိနစ်တိုင်းအတွက် $baseCredits credits " +
                "ထပ်တိုးပါမယ်။ ဗီဒီယိုရှည်ရင် ပိုကြာပါမယ်။",
            "Up to 5 min: $baseCredits credits. Over 5 min, " +
                "+$baseCredits credits per started 10-min block. " +
                "Long videos take longer.",
        )
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MutedText,
        modifier = modifier,
    )
}

/**
 * Shown when a job submit is rejected with HTTP 402: needed vs balance
 * in the selected language only, with a button straight to Plans.
 */
@Composable
fun InsufficientCreditsDialog(
    info: InsufficientCredits,
    onDismiss: () -> Unit,
    onOpenPlans: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = AppStrings.t("Credits မလုံလောက်ပါ", "Not enough credits"))
        },
        text = {
            // Only the selected language's server message, never both.
            val serverMessage = (
                if (AppStrings.isMyanmar) info.messageMy else info.messageEn
                )?.takeIf { it.isNotBlank() }.orEmpty()
            Text(
                text = buildString {
                    append(
                        AppStrings.t(
                            "ဒီအလုပ်အတွက် ${formatGrouped(info.needed)} credits " +
                                "လိုပါတယ်၊ လက်ကျန်က " +
                                "${formatGrouped(info.balance)} credits ပါ။",
                            "This job needs ${formatGrouped(info.needed)} credits; " +
                                "your balance is ${formatGrouped(info.balance)}.",
                        ),
                    )
                    if (serverMessage.isNotBlank()) {
                        append("\n\n")
                        append(serverMessage)
                    }
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onOpenPlans) {
                Text(text = AppStrings.t("Plans ကြည့်မယ်", "View Plans"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = AppStrings.t("ပိတ်မယ်", "Close"))
            }
        },
    )
}
