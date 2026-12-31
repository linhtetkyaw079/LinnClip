package com.linn.linnclip.presentation.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.GlassBrush
import com.linn.linnclip.presentation.theme.AppText

/**
 * Shared screen frame on the ambient glow backdrop: glassy round Back
 * button, bold title (centred on inner screens, left on top-level tabs),
 * optional [bottomBar]. Each screen applies its own content padding.
 */
@Composable
fun AppScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    AppBackground(modifier = modifier) {
        Column {
            if (title.isBlank() && onBack == null) {
                // Top-level tab with its own header (e.g. Home logo row):
                // only the status-bar inset, no empty 42dp title row
                // pushing that header down into a blank band.
                Spacer(Modifier.fillMaxWidth().statusBarsPadding())
            } else Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    BackButton(onClick = onBack)
                } else {
                    Spacer(Modifier.size(42.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (onBack != null) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Spacer(Modifier.size(42.dp))
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content(PaddingValues(0.dp))
            }
            bottomBar()
        }
    }
}

/**
 * Round glass back button with the chevron DRAWN centred in the circle.
 * (The "‹" text glyph sat off-centre because of its font side bearings
 * and line height — Linn spotted it on the Plans screen.)
 */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(GlassBrush)
            .border(1.dp, GlassBorderBrush, CircleShape)
            .clickable(onClick = onClick),
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val stroke = 2.6.dp.toPx()
            // Chevron points: right-top -> centre-left -> right-bottom,
            // symmetric around the canvas centre so it sits dead centre.
            val tipX = size.width * 0.34f
            val endX = size.width * 0.68f
            val topY = size.height * 0.18f
            val midY = size.height * 0.5f
            val bottomY = size.height * 0.82f
            drawLine(
                color = AppText,
                start = Offset(endX, topY),
                end = Offset(tipX, midY),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = AppText,
                start = Offset(tipX, midY),
                end = Offset(endX, bottomY),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}
