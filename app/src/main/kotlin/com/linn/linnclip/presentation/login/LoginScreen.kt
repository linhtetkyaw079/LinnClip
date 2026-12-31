package com.linn.linnclip.presentation.login

import com.linn.linnclip.presentation.common.AppIcon

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.presentation.common.AppBackground
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.AppLogo
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.IconChip
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.BrandPurple
import com.linn.linnclip.presentation.theme.ErrorRed
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.GlassBrush
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.AppText

private const val TELEGRAM_LOGIN_URL = "https://t.me/Linncliploginbot?start=login"

/**
 * Telegram code login: the button opens @Linncliploginbot, which replies with a
 * 6-digit code; entering it here exchanges it for a session token. No API
 * URL, API key, or Telegram ID to type. Pasting the full code verifies
 * automatically.
 */
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    notice: String?,
    onLoggedIn: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.loggedIn) {
        if (state.loggedIn) onLoggedIn()
    }

    // Code 6 လုံး ပြည့်တာနဲ့ အလိုအလျောက် စစ်ပေးတယ် (paste လုပ်ရင် တန်းဝင်)။
    LaunchedEffect(state.code) {
        if (state.code.length == 6 && !state.isVerifying && !state.loggedIn) {
            viewModel.verify()
        }
    }

    fun openBot() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_LOGIN_URL))
        runCatching { context.startActivity(intent) }
    }

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(170.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(BrandPurple.copy(alpha = 0.45f), Color.Transparent),
                            ),
                        ),
                )
                AppLogo(size = 104.dp)
            }
            Spacer(Modifier.height(14.dp))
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
            Spacer(Modifier.height(6.dp))
            Text(
                text = AppStrings.t(
                    "နည်းနည်းကြည့်။ များများမှတ်မိ။",
                    "Watch Less. Remember More.",
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MutedText,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(AppGradient),
            )

            if (notice != null) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = AppStrings.errorText(notice),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ErrorRed,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(22.dp))

            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = AppStrings.t("ဝင်နည်း", "HOW TO LOGIN"),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = BrandLavender,
                    )
                    LoginStep(
                        number = 1,
                        icon = "✈",
                        title = AppStrings.t("Telegram bot ဖွင့်ပါ", "Open Telegram bot"),
                        subtitle = AppStrings.t(
                            "@Linncliploginbot ကို Telegram မှာ ဖွင့်ပါ",
                            "Open @Linncliploginbot in Telegram",
                        ),
                        onClick = { openBot() },
                    )
                    LoginStep(
                        number = 2,
                        icon = "🔑",
                        title = AppStrings.t("Code ယူပါ", "Get login code"),
                        subtitle = AppStrings.t(
                            "Bot က code 6 လုံး ပို့ပေးပါမယ် (5 မိနစ် အတွင်း သုံးပါ)",
                            "The bot sends a 6-digit code " +
                                "(use it within 5 minutes)",
                        ),
                    )
                    LoginStep(
                        number = 3,
                        icon = "⌨",
                        title = AppStrings.t("Code ထည့်ပါ", "Enter code"),
                        subtitle = AppStrings.t(
                            "အောက်မှာ paste လုပ်ပါ — အလိုအလျောက် ဝင်ပေးမယ်",
                            "Paste it below and you will be " +
                                "logged in automatically",
                        ),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = AppStrings.t("Code 6 လုံး ထည့်ပါ", "Enter your 6-digit code"),
                style = MaterialTheme.typography.bodyMedium,
                color = MutedText,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))

            CodeBoxes(
                code = state.code,
                onCodeChange = viewModel::onCodeChanged,
                enabled = !state.isVerifying,
            )

            state.errorMessage?.let { message ->
                Spacer(Modifier.height(14.dp))
                Text(
                    text = AppStrings.errorText(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ErrorRed,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(20.dp))
            GradientButton(
                text = if (state.isVerifying) {
                    AppStrings.t("စစ်နေပါတယ်…", "Verifying...")
                } else {
                    AppStrings.t("ဝင်မယ် →", "Login →")
                },
                onClick = viewModel::verify,
                enabled = state.code.length == 6 && !state.isVerifying,
            )

            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(GlassBrush)
                    .border(1.dp, GlassBorderBrush, RoundedCornerShape(50))
                    .clickable { openBot() }
                    .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(AppGradientDiagonal),
                ) {
                    AppIcon(symbol = "✈", size = 24.dp, tint = Color.White)
                }
                Text(
                    text = AppStrings.t("ဖွင့်မယ် ", "Open "),
                    style = MaterialTheme.typography.titleMedium,
                    color = AppText,
                )
                Text(
                    text = "@Linncliploginbot",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = BrandLavender,
                )
                AppIcon(symbol = "↗", size = 24.dp, tint = MutedText)
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = AppStrings.t(
                    "တစ်ခါသုံး code နဲ့ လုံခြုံစွာ ဝင်ပါ",
                    "Secured one-time login",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** One numbered step row in the how-to-login card. */
@Composable
private fun LoginStep(
    number: Int,
    icon: String,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(AppGradientDiagonal),
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
        }
        IconChip(symbol = icon, brush = AppGradientDiagonal, size = 46.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = AppText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClick != null) {
            AppIcon(symbol = "›", size = 24.dp, tint = BrandLavender)
        }
    }
}

/**
 * Six digit boxes backed by one invisible text field, so typing, deleting
 * and pasting the whole code all work like a normal field.
 */
@Composable
private fun CodeBoxes(
    code: String,
    onCodeChange: (String) -> Unit,
    enabled: Boolean,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            for (index in 0 until 6) {
                val digit = code.getOrNull(index)
                val isActive = index == code.length && enabled
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(62.dp)
                        .then(
                            if (isActive) {
                                Modifier.shadow(
                                    12.dp,
                                    RoundedCornerShape(16.dp),
                                    ambientColor = BrandPurple,
                                    spotColor = BrandPurple,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isActive) BrandPurple.copy(alpha = 0.25f) else NavyCard)
                        .border(
                            width = if (isActive) 2.dp else 1.dp,
                            color = when {
                                isActive -> BrandLavender
                                digit != null -> BrandPurple.copy(alpha = 0.7f)
                                else -> NavyOutline
                            },
                            shape = RoundedCornerShape(16.dp),
                        ),
                ) {
                    Text(
                        text = digit?.toString() ?: "·",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (digit != null) AppText else MutedText,
                    )
                }
            }
        }
        BasicTextField(
            value = code,
            onValueChange = onCodeChange,
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            cursorBrush = SolidColor(Color.Transparent),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.Transparent),
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .alpha(0.01f),
        )
    }
}
