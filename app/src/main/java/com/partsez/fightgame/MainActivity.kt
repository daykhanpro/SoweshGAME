package com.partsez.fightgame

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.min

class MainActivity : ComponentActivity() {
    private lateinit var game: Game

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        game = Game(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                LaunchedEffect(Unit) {
                    var last = 0L
                    while (true) {
                        withFrameNanos { n ->
                            val dt = if (last == 0L) 0f else min((n - last) / 1_000_000_000f, 0.05f)
                            last = n
                            game.update(dt)
                        }
                    }
                }
                App(game)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (game.screen == 1) game.paused = true
    }
}
