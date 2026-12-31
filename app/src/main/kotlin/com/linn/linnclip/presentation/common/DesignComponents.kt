package com.linn.linnclip.presentation.common


import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.input.KeyboardType
import com.linn.linnclip.R
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.BrandBlue
import com.linn.linnclip.presentation.theme.BrandCyan
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.BrandPurple
import com.linn.linnclip.presentation.theme.BrandViolet
import com.linn.linnclip.presentation.theme.FaintText
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.GlassBrush
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyDeep
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.AppText
import com.linn.linnclip.presentation.theme.InsetSurface
import com.linn.linnclip.presentation.theme.AppThemeState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import android.content.ClipboardManager
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/** Gradient when [active], otherwise a flat outline colour. */
private fun statusBrush(active: Boolean): Brush =
    if (active) AppGradient else SolidColor(NavyOutline)

/**
 * Ambient premium backdrop: near-black base with two soft violet/blue
 * glows bleeding in from the corners. Every screen sits on this.
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NavyDeep),
    ) {
        Box(
            modifier = Modifier
                .size(340.dp)
                .offset(x = (-120).dp, y = (-140).dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            BrandPurple.copy(
                                alpha = if (AppThemeState.isDark) 0.34f else 0.16f,
                            ),
                            Color.Transparent,
                        ),
                    ),
                    CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .size(300.dp)
                .align(Alignment.TopEnd)
                .offset(x = 130.dp, y = (-90).dp)
                .background(
                    Brush.radialGradient(
                        listOf(
                            BrandBlue.copy(
                                alpha = if (AppThemeState.isDark) 0.26f else 0.14f,
                            ),
                            Color.Transparent,
                        ),
                    ),
                    CircleShape,
                ),
        )
        content()
    }
}

/** Full-width primary button: gradient fill, soft violet glow, bold label. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .shadow(
                elevation = if (enabled) 14.dp else 0.dp,
                shape = RoundedCornerShape(18.dp),
                ambientColor = BrandPurple,
                spotColor = BrandPurple,
            )
            .clip(RoundedCornerShape(18.dp))
            .background(statusBrush(enabled))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) Color.White else MutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/** Full-width secondary button with a lavender outline and no fill. */
@Composable
fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(AppText.copy(alpha = 0.04f))
            .border(1.dp, BrandLavender.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = AppText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/** Glassy rounded card: top-lit violet sheen + hairline gradient border. */
@Composable
fun DarkCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(GlassBrush)
            .border(1.dp, GlassBorderBrush, RoundedCornerShape(22.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(18.dp)) { content() }
    }
}

/**
 * Rounded-square icon tile: the per-tool gradient forms a bright frame
 * around a deep-navy inner tile, so colourful emoji and white glyphs
 * stay clearly readable instead of blending into a saturated fill.
 */
@Composable
fun IconChip(symbol: String, brush: Brush, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .shadow(8.dp, RoundedCornerShape(size / 3), ambientColor = BrandPurple, spotColor = BrandPurple)
            .clip(RoundedCornerShape(size / 3))
            .background(brush),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(2.5.dp)
                .clip(RoundedCornerShape(size / 3))
                .background(Color(0xFF0B0820)),
        ) {
AppIcon(symbol = symbol, size = (size.value * 0.58f).dp, tint = Color.White)
        }
    }
}

/**
 * One tool in the Home grid: icon chip + status chip on top, Myanmar title,
 * English subtitle. Coming-soon tools render dimmed and are not clickable.
 */
@Composable
fun ToolCard(
    symbol: String,
    title: String,
    subtitle: String,
    iconBrush: Brush,
    modifier: Modifier = Modifier,
    statusText: String? = null,
    comingSoon: Boolean = false,
    dimmed: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val contentAlpha = if (comingSoon || dimmed) 0.55f else 1f
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(GlassBrush)
            .border(1.dp, GlassBorderBrush, RoundedCornerShape(22.dp))
            .then(
                if (onClick != null && !comingSoon) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconChip(
                symbol = symbol,
                brush = iconBrush,
                modifier = Modifier.graphicsLayer { alpha = if (comingSoon || dimmed) 0.65f else 1f },
            )
            if (statusText != null) {
                StatusChip(text = statusText, dimmed = comingSoon)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = AppText.copy(alpha = contentAlpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedText.copy(alpha = contentAlpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (comingSoon || dimmed) SolidColor(NavyCard) else AppGradient)
                    .border(
                        1.dp,
                        if (comingSoon || dimmed) NavyOutline else BrandLavender.copy(alpha = 0.5f),
                        CircleShape,
                    ),
            ) {
AppIcon(
                    symbol = if (comingSoon || dimmed) "🔒" else "→",
                    size = 18.dp,
                    tint = if (comingSoon || dimmed) MutedText else Color.White,
                )
            }
        }
    }
}

/** Round icon tile filled with the gradient, used for the logo and feature icons. */
@Composable
fun GradientBadge(symbol: String, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(AppGradient)
            .border(1.5.dp, Color.White.copy(alpha = 0.65f), CircleShape),
    ) {
        AppIcon(symbol = symbol, size = (size.value * 0.5f).dp, tint = Color.White)
    }
}

/** Dashed-outline box used for the "Tap to select video file" picker. */
@Composable
fun DashedPickerBox(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    chips: List<String> = emptyList(),
) {
    val dashColor = BrandLavender
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(GlassBrush)
            .drawBehind {
                drawRoundRect(
                    color = dashColor,
                    size = size,
                    cornerRadius = CornerRadius(22.dp.toPx()),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                    ),
                )
            }
            .clickable(onClick = onClick)
            .padding(vertical = 32.dp, horizontal = 16.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .shadow(16.dp, CircleShape, ambientColor = BrandPurple, spotColor = BrandPurple)
                .clip(CircleShape)
                .background(InsetSurface)
                .border(2.dp, AppGradientDiagonal, CircleShape),
        ) {
            AppIcon(symbol = "☁⬆", size = 24.dp, tint = AppText)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = AppText,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
            textAlign = TextAlign.Center,
        )
        if (chips.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chips.forEach { chip -> StatusChip(text = chip) }
            }
        }
    }
}

/** Small pill label: lavender-tinted for live tools, faint for coming-soon. */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (dimmed) {
                    AppText.copy(alpha = 0.06f)
                } else {
                    BrandViolet.copy(alpha = 0.20f)
                },
            )
            .border(
                1.dp,
                if (dimmed) NavyOutline else BrandViolet.copy(alpha = 0.45f),
                RoundedCornerShape(50),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (dimmed) FaintText else BrandLavender,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Row with a check badge, used for the processing checklist. */
@Composable
fun ChecklistRow(
    label: String,
    done: Boolean,
    active: Boolean,
    modifier: Modifier = Modifier,
    sublabel: String? = null,
    stepNumber: Int? = null,
) {
    // The check scales/fades in when a step completes; the label colour
    // eases between muted and white as the step becomes active/done.
    val checkScale by animateFloatAsState(
        targetValue = if (done) 1f else 0.5f,
        animationSpec = tween(durationMillis = 300),
        label = "checkScale",
    )
    val checkAlpha by animateFloatAsState(
        targetValue = if (done) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "checkAlpha",
    )
    val labelColor by animateColorAsState(
        targetValue = if (done || active) AppText else MutedText,
        animationSpec = tween(durationMillis = 300),
        label = "checklistLabelColor",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (active) {
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(BrandPurple.copy(alpha = 0.22f))
                        .border(1.dp, BrandLavender.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                } else {
                    Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                },
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(statusBrush(done || active))
                .border(
                    1.dp,
                    if (done || active) BrandLavender.copy(alpha = 0.6f) else NavyOutline,
                    CircleShape,
                ),
        ) {
            when {
                done -> AppIcon(symbol = "✓", size = 24.dp, tint = Color.White )
                active -> ActiveSpinner()
                stepNumber != null -> Text(
                    text = stepNumber.toString(),
                    color = FaintText,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (done || active) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = labelColor,
            )
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
        }
        if (active) {
            StatusChip(text = "•••")
        }
    }
}

/** Small rotating arc shown in the badge of the step currently running. */
@Composable
private fun ActiveSpinner() {
    val transition = rememberInfiniteTransition(label = "checklistSpinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "checklistSpinnerRotation",
    )
    Canvas(
        modifier = Modifier
            .size(18.dp)
            .graphicsLayer { rotationZ = rotation },
    ) {
        val stroke = 2.5.dp.toPx()
        val inset = stroke / 2f
        drawArc(
            color = Color.White,
            startAngle = -90f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(this.size.width - stroke, this.size.height - stroke),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/** LinnClip logo: a white play triangle inside a rounded purple→blue tile. */
@Composable
fun AppLogo(modifier: Modifier = Modifier, size: Dp = 88.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 22.dp,
                shape = RoundedCornerShape(size / 4),
                ambientColor = BrandPurple,
                spotColor = BrandBlue,
            )
            .clip(RoundedCornerShape(size / 4))
            .background(AppGradientDiagonal)
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(size / 4)),
    ) {
        Image(
            painter = painterResource(id = R.drawable.linnclip_logo),
            contentDescription = "LinnClip",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size),
        )
    }
}

/** Small gradient play tile used as a thumbnail placeholder for saved clips. */
@Composable
fun VideoThumb(modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(AppGradientDiagonal)
            .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
    ) {
        AppIcon(symbol = "▶", size = 24.dp, tint = Color.White)
    }
}

/** Dark rounded text field matching the design (URL input, login code). */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = MutedText) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = AppText,
            unfocusedTextColor = AppText,
            focusedBorderColor = BrandLavender,
            unfocusedBorderColor = NavyOutline,
            focusedLabelColor = BrandLavender,
            unfocusedLabelColor = MutedText,
            cursorColor = BrandLavender,
            focusedContainerColor = NavyCard,
            unfocusedContainerColor = NavyCard,
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Multi-line variant of [AppTextField], for typing/pasting a script. */
@Composable
fun AppMultilineTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    minLines: Int = 5,
    maxLines: Int = 10,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = MutedText) },
        singleLine = false,
        minLines = minLines,
        maxLines = maxLines,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = AppText,
            unfocusedTextColor = AppText,
            focusedBorderColor = BrandLavender,
            unfocusedBorderColor = NavyOutline,
            focusedLabelColor = BrandLavender,
            unfocusedLabelColor = MutedText,
            cursorColor = BrandLavender,
            focusedContainerColor = NavyCard,
            unfocusedContainerColor = NavyCard,
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Circular purple→blue gradient ring with a soft track, as in the
 * processing design. Indeterminate: the API reports stages, not percent,
 * so the arc sweeps a fixed span and never implies a made-up number.
 * The arc rotates continuously and the centre badge gently pulses;
 * both run through graphicsLayer so nothing redraws per frame.
 */
@Composable
fun GradientRing(modifier: Modifier = Modifier, size: Dp = 180.dp) {
    val transition = rememberInfiniteTransition(label = "gradientRing")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "gradientRingRotation",
    )
    val badgeScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "gradientRingBadgeScale",
    )
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(size)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer { rotationZ = rotation },
        ) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = NavyOutline,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(BrandViolet, BrandBlue, BrandCyan, BrandViolet),
                ),
                startAngle = -90f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        GradientBadge(
            symbol = "▶",
            size = size / 3,
            modifier = Modifier.graphicsLayer {
                scaleX = badgeScale
                scaleY = badgeScale
            },
        )
    }
}

/** Icon-over-label action tile (Download / Share / Save row on the preview). */
@Composable
fun ActionTile(
    symbol: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(GlassBrush)
            .border(1.dp, GlassBorderBrush, RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(InsetSurface)
                .border(
                    1.5.dp,
                    if (enabled) BrandLavender.copy(alpha = 0.8f) else NavyOutline,
                    CircleShape,
                ),
        ) {
            AppIcon(symbol = symbol, size = 24.dp, tint = if (enabled) AppText else MutedText)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) AppText else MutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Section heading with a small gradient accent bar, used across screens. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 18.dp)
                .clip(RoundedCornerShape(50))
                .background(AppGradient),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
            ),
            color = AppText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}


/** "— or —" divider between the upload card and the link input. */
@Composable
fun OrDivider(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(NavyOutline),
        )
        Text(
            text = AppStrings.t("ဒါမှမဟုတ်", "or"),
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(NavyOutline),
        )
    }
}

/**
 * YouTube / TikTok link card with a real Paste button (reads the system
 * clipboard) and platform chips. [errorText] shows under the field.
 */
@Composable
fun LinkInputCard(
    value: String,
    onValueChange: (String) -> Unit,
    errorText: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    DarkCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = AppStrings.t("Link ထည့်ပါ", "Paste a link"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = AppText,
                    modifier = Modifier.weight(1f),
                )
                AppIcon(symbol = "🔗", size = 24.dp)
            }
            AppTextField(
                value = value,
                onValueChange = onValueChange,
                label = AppStrings.t(
                    "YouTube / TikTok လင့်ခ်",
                    "YouTube / TikTok link",
                ),
                placeholder = AppStrings.t(
                    "YouTube သို့မဟုတ် TikTok link ကို paste လုပ်ပါ…",
                    "Paste YouTube or TikTok link…",
                ),
                keyboardType = KeyboardType.Uri,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                StatusChip(text = "YouTube")
                StatusChip(text = "TikTok")
                Spacer(Modifier.weight(1f))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AppGradient)
                        .clickable {
                            val clipboard = context.getSystemService(
                                ClipboardManager::class.java,
                            )
                            val pasted = clipboard?.primaryClip
                                ?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!pasted.isNullOrBlank()) onValueChange(pasted.trim())
                        }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = AppStrings.t("Paste လုပ်မယ်", "Paste"),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                    )
                }
            }
            Text(
                text = AppStrings.t(
                    "Public YouTube (youtube.com / youtu.be) နဲ့ TikTok " +
                        "(tiktok.com / vt.tiktok.com) link တွေ သုံးလို့ ရပါတယ်။",
                    "Public YouTube (youtube.com / youtu.be) and TikTok " +
                        "(tiktok.com / vt.tiktok.com) links work.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )
            if (errorText != null) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** Selected-video card: gradient thumb, real name/meta, Replace action. */
@Composable
fun SelectedVideoCard(
    name: String,
    meta: String,
    onReplace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DarkCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            VideoThumb(size = 58.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = AppStrings.t("ဗီဒီယို ရွေးပြီးပါပြီ", "Video selected"),
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandLavender,
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = AppText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, BrandLavender.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .clickable(onClick = onReplace)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = AppStrings.t("⇄ ပြောင်းမယ်", "⇄ Replace"),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandLavender,
                )
            }
        }
    }
}

/** Decorative-but-honest waveform bars; [progress] (0..1) colours played bars. */
@Composable
fun WaveformBars(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    barCount: Int = 36,
    height: Dp = 44.dp,
    onGradient: Boolean = false,
) {
    val heights = listOf(
        0.35f, 0.55f, 0.8f, 0.45f, 0.95f, 0.6f, 0.4f, 0.75f, 1f, 0.5f,
        0.65f, 0.9f, 0.42f, 0.7f, 0.55f, 0.85f, 0.38f, 0.62f, 0.92f, 0.48f,
        0.78f, 0.58f, 0.4f, 0.88f, 0.66f, 0.44f, 0.96f, 0.52f, 0.72f, 0.36f,
        0.82f, 0.6f, 0.46f, 0.74f, 0.54f, 0.68f,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier.height(height),
    ) {
        for (index in 0 until barCount) {
            val fraction = heights[index % heights.size]
            val played = progress == null || index.toFloat() / barCount <= progress
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(height * fraction)
                    .clip(RoundedCornerShape(50))
                    .background(
                        when {
                            onGradient && played -> SolidColor(Color.White)
                            onGradient -> SolidColor(Color.White.copy(alpha = 0.3f))
                            played -> AppGradient
                            else -> SolidColor(NavyOutline)
                        },
                    ),
            )
        }
    }
}

/** Selectable option card (language / voice): gradient fill + check when on. */
@Composable
fun SelectCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    showWaveform: Boolean = false,
    waveformProgress: Float? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) AppGradientDiagonal else GlassBrush)
            .then(
                if (selected) {
                    Modifier.border(
                        1.dp,
                        BrandLavender.copy(alpha = 0.7f),
                        RoundedCornerShape(20.dp),
                    )
                } else {
                    Modifier.border(1.dp, GlassBorderBrush, RoundedCornerShape(20.dp))
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        if (badge != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            Color.White.copy(alpha = 0.22f)
                        } else {
                            BrandPurple.copy(alpha = 0.25f)
                        },
                    ),
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) Color.White else AppText,
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (selected) Color.White else AppText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) Color.White.copy(alpha = 0.85f) else MutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showWaveform) {
                WaveformBars(
                    progress = waveformProgress ?: if (selected) 1f else 0f,
                    barCount = 22,
                    height = 26.dp,
                    onGradient = selected,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
        }
        if (selected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            ) {
                AppIcon(symbol = "✓", size = 24.dp, tint = BrandPurple)
            }
        }
    }
}

/** Glass toggle row with an icon tile (burn-in, keep-original-audio, …). */
@Composable
fun ToggleCard(
    icon: String,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    DarkCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconChip(symbol = icon, brush = AppGradientDiagonal, size = 46.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = AppText,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = BrandViolet,
                    uncheckedThumbColor = MutedText,
                    uncheckedTrackColor = NavyOutline,
                ),
            )
        }
    }
}

/** Processing checklist inside one glass card, honest server stages only. */
@Composable
fun ProcessingChecklist(
    steps: List<Pair<String, String>>,
    currentIndex: Int,
    modifier: Modifier = Modifier,
) {
    DarkCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            steps.forEachIndexed { index, (label, sublabel) ->
                ChecklistRow(
                    label = label,
                    sublabel = sublabel,
                    stepNumber = index + 1,
                    done = index < currentIndex,
                    active = index == currentIndex,
                )
            }
        }
    }
}
