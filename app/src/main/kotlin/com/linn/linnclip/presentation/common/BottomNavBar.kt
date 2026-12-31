package com.linn.linnclip.presentation.common


import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.BrandPurple
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.GlassBrush

/** The four top-level destinations shown in the bottom bar. */
enum class BottomTab(val labelMy: String, val labelEn: String, val symbol: String) {
    HOME(labelMy = "ပင်မ", labelEn = "Home", symbol = "⌂"),
    EDITOR(labelMy = "Editor", labelEn = "Editor", symbol = "✂"),
    LIBRARY(labelMy = "Library", labelEn = "Library", symbol = "▤"),
    SETTINGS(labelMy = "Settings", labelEn = "Settings", symbol = "⚙");

    val label: String get() = AppStrings.t(labelMy, labelEn)
}

/** Floating glass pill navigation; the selected tab gets the brand gradient. */
@Composable
fun BottomNavBar(
    selected: BottomTab,
    onSelect: (BottomTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(16.dp, RoundedCornerShape(50), ambientColor = BrandPurple, spotColor = BrandPurple)
                .clip(RoundedCornerShape(50))
                .background(GlassBrush)
                .border(1.dp, GlassBorderBrush, RoundedCornerShape(50))
                .padding(6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomTab.entries.forEach { tab ->
                val isSelected = tab == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (isSelected) {
                                Modifier.background(AppGradient)
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(tab) }
                        .padding(vertical = 7.dp),
                ) {
AppIcon(symbol = tab.symbol, size = 24.dp, tint = if (isSelected) Color.White else MutedText)
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (isSelected) Color.White else MutedText,
                    )
                }
            }
        }
    }
}
