package com.adong.adstory

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adong.adstory.ui.*

class MainActivity : ComponentActivity() {
    private val studio: Studio by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings = studio.settings
            val night =
                when (settings.appearance) {
                    "深色" -> true
                    "浅色" -> false
                    else -> isSystemInDarkTheme()
                }
            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !night
                controller.isAppearanceLightNavigationBars = !night
            }
            StoryTheme(night, settings.reduce) {
                val library by studio.library.collectAsStateWithLifecycle()
                Box(
                    Modifier.fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Top
                            )
                        )
                        .navigationBarsPadding()
                        .imePadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    val loaded = library
                    if (loaded != null) Workspace(studio, loaded)
                    else if (studio.problem.isBlank())
                        CircularProgressIndicator(Modifier.size(26.dp))
                    else Text(studio.problem, modifier = Modifier.padding(24.dp))
                }
            }
        }
    }

    override fun onStop() {
        studio.onStop()
        super.onStop()
    }
}
