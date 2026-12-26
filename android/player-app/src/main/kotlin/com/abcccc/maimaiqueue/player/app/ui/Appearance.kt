package com.abcccc.maimaiqueue.player.app.ui

import androidx.core.content.edit
import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import com.abcccc.maimaiqueue.*
import top.yukonga.miuix.kmp.theme.*
import kotlin.math.roundToInt

internal val seeds =
    listOf(
        0L,
        0xFFE53935,
        0xFFD81B60,
        0xFF8E24AA,
        0xFF5E35B1,
        0xFF3949AB,
        0xFF1E88E5,
        0xFF00ACC1,
        0xFF00897B,
        0xFF43A047,
        0xFFFDD835,
        0xFFFFB300,
        0xFFFB8C00,
        0xFF6D4C41,
        0xFF546E7A,
        0xFFFF80AB,
    )
internal val seedNames = "壁纸 红色 粉色 紫色 深紫色 靛蓝色 蓝色 青色 蓝绿色 绿色 黄色 琥珀色 橙色 棕色 蓝灰色 樱花粉".split(" ")
internal val modes = listOf("跟随系统", "浅色", "深色")

internal class Appearance(context: Context) {
    private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    private fun <T> setting(key: String, default: T): MutableState<T> {
        @Suppress("UNCHECKED_CAST") val state = mutableStateOf((prefs.all[key] as? T) ?: default)
        return object : MutableState<T> by state {
            override var value: T
                get() = state.value
                set(v) {
                    state.value = v
                    prefs.edit {
                        when (v) {
                            is Boolean -> putBoolean(key, v)
                            is Int -> putInt(key, v)
                        }
                    }
                }
        }
    }

    var mode by setting("mode", 0)
    var monet by setting("monet", false)
    var seed by setting("seed", 0)
    var style by setting("palette", 0)
    var modern by setting("spec2025", true)
    var blur by setting("blur", true)
    var progressive by setting("progressive", true)
    var floating by setting("floating", true)
    var glass by setting("glass", true)
    var predictive by setting("predictive", true)
    var percent by setting("percent", 100)
    val palette
        get() = ThemePaletteStyle.entries[style]

    val canChooseSpec
        get() = palette.specOptions().size > 1

    val spec
        get() = if (modern && canChooseSpec) ThemeColorSpec.Spec2025 else ThemeColorSpec.Spec2021
}

// Miuix automatically applies the 2026 specification for CMF.
internal fun ThemePaletteStyle.specOptions(): List<String> =
    when (this) {
        ThemePaletteStyle.Cmf -> listOf("SPEC_2026")
        ThemePaletteStyle.TonalSpot,
        ThemePaletteStyle.Neutral,
        ThemePaletteStyle.Vibrant,
        ThemePaletteStyle.Expressive -> listOf("SPEC_2021", "SPEC_2025")
        else -> listOf("SPEC_2021")
    }

internal fun pagePercent(input: String, current: Int) =
    input.toIntOrNull()?.coerceIn(80, 110) ?: current

/** The page scale slider's value (0.8–1.1) as the saved percent. */
internal fun pageScalePercent(scale: Float) = (scale * 100).roundToInt().coerceIn(80, 110)

internal val LocalAppearance =
    staticCompositionLocalOf<Appearance> { error("Missing player theme") }

@Composable
internal fun PlayerTheme(activity: Activity, content: @Composable () -> Unit) {
    val a = remember { Appearance(activity.applicationContext) }
    val dark =
        when (a.mode) {
            1 -> false
            2 -> true
            else -> isSystemInDarkTheme()
        }
    val wallpaper =
        remember(a.monet, a.seed, LocalConfiguration.current) {
            val fallback = Color(0xFF3482FF)
            when {
                !a.monet || a.seed != 0 -> fallback
                Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(activity).primary
                else ->
                    WallpaperManager.getInstance(activity)
                        .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                        ?.primaryColor
                        ?.toArgb()
                        ?.let { Color(it) } ?: fallback
            }
        }
    val seed = if (a.seed == 0) wallpaper else Color(seeds[a.seed])
    val controller =
        remember(a.monet, dark, seed, a.palette, a.spec) {
            ThemeController(
                if (a.monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System,
                keyColor = seed,
                paletteStyle = a.palette,
                colorSpec = a.spec,
                isDark = dark,
            )
        }
    val colors = controller.currentColors()
    val density = LocalDensity.current
    val view = LocalView.current
    SideEffect {
        playerColors = colors
        night = dark
        WindowCompat.getInsetsController(activity.window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    val material = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(
        LocalAppearance provides a,
        LocalDensity provides Density(density.density * a.percent / 100f, density.fontScale),
    ) {
        MiuixTheme(colors = colors) {
            MaterialTheme(
                colorScheme =
                    material.copy(
                        primary = colors.primary,
                        onPrimary = colors.onPrimary,
                        surface = colors.surfaceContainer,
                        onSurface = colors.onSurface,
                        background = colors.surface,
                        onBackground = colors.onSurface,
                    )
            ) {
                content()
            }
        }
    }
}
