package com.linn.linnclip.presentation.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linn.linnclip.presentation.common.AppBackground
import com.linn.linnclip.presentation.common.AppLogo
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.BrandPurple
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.AppText
import kotlinx.coroutines.delay

private const val AUTO_ADVANCE_MS = 3_000L

/**
 * Minimal launch screen: LC logo with a soft glow, the LinnClip wordmark,
 * a small English tagline, and a thin gradient loading bar. It moves on by
 * itself after a short delay; tapping skips the wait.
 */
@Composable
fun SplashScreen(
    onContinue: () -> Unit,
) {
    LaunchedEffect(Unit) {
        delay(AUTO_ADVANCE_MS)
        onContinue()
    }

    AppBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable { onContinue() }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        BrandPurple.copy(alpha = 0.5f),
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                    AppLogo(size = 120.dp)
                }
                Spacer(Modifier.height(22.dp))
                Row {
                    Text(
                        text = "Linn",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = AppText,
                    )
                    Text(
                        text = "Clip",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = BrandLavender,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Watch Less, Remember More",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
                Spacer(Modifier.height(40.dp))
                LoadingBar()
            }
        }
    }
}

/** Thin gradient loading bar shown while the splash auto-advances. */
@Composable
private fun LoadingBar() {
    var fraction by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val steps = 60
        for (step in 1..steps) {
            delay(AUTO_ADVANCE_MS / steps)
            fraction = step.toFloat() / steps
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth(0.45f)
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(NavyOutline),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(AppGradient),
        )
    }
}
