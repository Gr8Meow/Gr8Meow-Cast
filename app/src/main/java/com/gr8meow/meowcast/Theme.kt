package com.gr8meow.meowcast

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

data class MeowColors(
    val name: String,
    val bg: Color,
    val side: Color,
    val card: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val accent2: Color
)

private fun c(rgb: Long) = Color((0xFF000000L or rgb).toInt())

// Same six themes as Meow Player
val MeowThemes = listOf(
    MeowColors("Mint", c(0x0B2A22), c(0x08201A), c(0x12382E), c(0xEAFBE3), c(0x86AE9B), c(0xB4FF94), c(0x07120F), c(0x5CC8FF)),
    MeowColors("Pink", c(0x0E1330), c(0x0A0E24), c(0x182048), c(0xF1F3FF), c(0x8D96C4), c(0xFF5FA2), c(0x1A0612), c(0x7C8CFF)),
    MeowColors("Purple", c(0x160F2B), c(0x100A21), c(0x21173F), c(0xF3EEFF), c(0x9A8CC4), c(0xB58CFF), c(0x140A26), c(0x5CC8FF)),
    MeowColors("Ocean", c(0x08202B), c(0x061822), c(0x0F3042), c(0xE8F7FF), c(0x80A9BD), c(0x5CC8FF), c(0x04141C), c(0xB58CFF)),
    MeowColors("Sunset", c(0x241210), c(0x1B0D0B), c(0x3A1E19), c(0xFFF1E8), c(0xC59A8A), c(0xFF9F5A), c(0x24100A), c(0xFF5FA2)),
    MeowColors("Mono", c(0x141414), c(0x0E0E0E), c(0x222222), c(0xF2F2F2), c(0x8C8C8C), c(0xF2F2F2), c(0x111111), c(0x8C8C8C))
)

val LocalMeow = staticCompositionLocalOf { MeowThemes[0] }

@Composable
fun MeowTheme(t: MeowColors, content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as Activity).window
            w.statusBarColor = t.bg.toArgb()
            w.navigationBarColor = t.side.toArgb()
            val ctl = WindowCompat.getInsetsController(w, view)
            ctl.isAppearanceLightStatusBars = false
            ctl.isAppearanceLightNavigationBars = false
        }
    }
    CompositionLocalProvider(LocalMeow provides t) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = t.accent,
                onPrimary = t.onAccent,
                background = t.bg,
                surface = t.card,
                onSurface = t.text,
                secondary = t.accent2
            ),
            content = content
        )
    }
}
