package com.joinvid.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.joinvid.app.ui.JoinApp
import com.joinvid.app.ui.theme.AppThemeOption
import com.joinvid.app.ui.theme.JoinVIDTheme
import com.joinvid.app.ui.theme.paletteFor

class MainActivity : ComponentActivity() {

    private val viewModel: JoinViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val themeOption = remember(state.themeId) { AppThemeOption.fromId(state.themeId) }
            val palette = remember(themeOption) { paletteFor(themeOption) }

            LaunchedEffect(themeOption) {
                val barColor = palette.background.toArgb()
                val style = if (themeOption.isDark) {
                    SystemBarStyle.dark(barColor)
                } else {
                    SystemBarStyle.light(barColor, barColor)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            LaunchedEffect(state.isExporting) {
                if (state.isExporting) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            JoinVIDTheme(themeOption = themeOption) {
                JoinApp(
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }
}
