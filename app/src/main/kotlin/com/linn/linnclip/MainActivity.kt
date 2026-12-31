package com.linn.linnclip

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.linn.linnclip.di.AppContainer
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.navigation.AppNavHost
import com.linn.linnclip.presentation.settings.SettingsPrefs
import com.linn.linnclip.presentation.theme.AppThemeState
import com.linn.linnclip.presentation.theme.LinnClipTheme

class MainActivity : ComponentActivity() {

    private val appContainer: AppContainer by lazy { AppContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppStrings.init(applicationContext)
        // Theme choice before the first frame, so Light never flashes
        // dark (or the reverse) on launch.
        AppThemeState.systemDark =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        AppThemeState.updateMode(SettingsPrefs.themeMode(applicationContext))
        // Android 15 and later draw the app under the status and navigation bars. This picks bar
        // icons that stay readable. Each screen's Scaffold applies the system insets.
        // LinnClipTheme re-applies this whenever the theme changes.
        if (AppThemeState.isDark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            )
        }
        setContent {
            LinnClipTheme {
                AppNavHost(container = appContainer)
            }
        }
    }
}
