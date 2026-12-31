package com.linn.linnclip.presentation.common


import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.GlassBrush
import com.linn.linnclip.presentation.theme.AppText

/** Default maintenance text when the admin set no message. */
@Composable
fun maintenanceText(adminMessage: String): String =
    adminMessage.ifBlank {
        AppStrings.t(
            "LinnClip ကို ခဏတာ ပြင်ဆင်နေပါတယ်။ ခဏနေ ပြန်စမ်းပါ။",
            "LinnClip is under maintenance. Please try again soon.",
        )
    }

/**
 * Persistent top banner while maintenance is ON (Linn's choice over a
 * full-screen block): main screens stay visible, tools are dimmed and
 * untappable. Tapping the banner re-checks app-status.
 */
@Composable
fun MaintenanceBanner(
    adminMessage: String,
    checking: Boolean,
    onRetry: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(GlassBrush)
            .border(1.dp, GlassBorderBrush, RoundedCornerShape(16.dp))
            .clickable(enabled = !checking, onClick = onRetry)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        AppIcon(symbol = "🛠", size = 22.dp)
        Text(
            text = maintenanceText(adminMessage),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = AppText,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (checking) {
                AppStrings.t("စစ်နေပါတယ်…", "Checking…")
            } else {
                AppStrings.t("ပြန်စမ်းမယ်", "Retry")
            },
            style = MaterialTheme.typography.labelLarge,
            color = BrandLavender,
        )
    }
}

/** Shown when a dimmed tool is tapped during maintenance. */
@Composable
fun MaintenanceDialog(adminMessage: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = AppStrings.t(
                    "ပြင်ဆင်နေပါတယ်",
                    "Under maintenance",
                ),
            )
        },
        text = { Text(text = maintenanceText(adminMessage)) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = AppStrings.t("ဟုတ်ပြီ", "OK"))
            }
        },
    )
}
