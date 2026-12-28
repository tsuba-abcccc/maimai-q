package com.abcccc.maimaiqueue.player.app.ui

import androidx.core.content.edit
import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.core.view.WindowCompat
import com.abcccc.maimaiqueue.*
import top.yukonga.miuix.kmp.theme.*

// Separate keys keep older test builds' enabled-by-default effects from opting users in.
internal enum class Effect(val title: String, val minApi: Int = 29) {
    FLOATING("悬浮导航栏"),
    GLASS("导航栏玻璃效果", 33),
    BLUR("背景模糊", 33),
    PROGRESSIVE("顶栏渐进模糊", 33),
    SLIDE("页面滑动过渡"),
    PREDICTIVE("返回手势预览", 34),
    SCAN_LINE("扫码线动画");

    fun available(api: Int, selected: Set<Effect>): Boolean =
        api >= minApi && when (this) {
            GLASS -> FLOATING in selected
            PROGRESSIVE -> BLUR in selected
            else -> true
        }
}

/** DEFAULT uses Miuix's original palette. A null seed in Monet mode selects platform colours. */
internal enum class ThemeColor(val title: String, val seed: Color? = null) {
    DEFAULT("默认"),
    MONET("Monet 取色"),
    BLUE("蓝色", Color(0xFF137CFC)),
    INDIGO("靛蓝色", Color(0xFF4857BC)),
    PURPLE("紫色", Color(0xFF9344CF)),
    PINK("粉色", Color(0xFFDB579E)),
    TEAL("青色", Color(0xFF008C96)),
    GREEN("绿色", Color(0xFF34834E)),
    SLATE("蓝灰色", Color(0xFF587182));

    companion object {
        fun restore(name: String?) = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

internal class Appearance(context: Context) {
    private val prefs = context.getSharedPreferences("experimental_display", Context.MODE_PRIVATE)
    var enabled by mutableStateOf(prefs.getBoolean("enabled", false))
        private set
    private var selected by mutableStateOf(Effect.entries.filter { prefs.getBoolean(it.name, false) }.toSet())

    var themeColor by mutableStateOf(ThemeColor.restore(prefs.getString("themeColor", null)))
        private set

    fun chooseColor(color: ThemeColor) {
        themeColor = color
        prefs.edit { putString("themeColor", color.name) }
    }

    fun enable(on: Boolean) {
        enabled = on
        prefs.edit { putBoolean("enabled", on) }
    }

    fun select(effect: Effect, on: Boolean) {
        selected = if (on) selected + effect else selected - effect
        prefs.edit { putBoolean(effect.name, on) }
    }

    fun available(effect: Effect) = enabled && effect.available(Build.VERSION.SDK_INT, selected)
    operator fun contains(effect: Effect) = available(effect) && effect in selected
    val floating get() = Effect.FLOATING in this
    val glass get() = Effect.GLASS in this
    val blur get() = Effect.BLUR in this
    val progressive get() = Effect.PROGRESSIVE in this
    val predictive get() = Effect.PREDICTIVE in this
}

internal val LocalAppearance =
    staticCompositionLocalOf<Appearance> { error("Missing player theme") }

/** Android 10 and 11 have wallpaper swatches but no system Monet palette. */
@Composable
private fun wallpaperSeed(): Color? {
    val context = LocalContext.current.applicationContext
    var seed by remember(context) { mutableStateOf<Color?>(null) }
    DisposableEffect(context) {
        val manager = WallpaperManager.getInstance(context)
        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            if ((which and WallpaperManager.FLAG_SYSTEM) != 0)
                seed = colors?.primaryColor?.toArgb()?.let { Color(it) }
        }
        // Some launchers cannot supply colours. Keep the default theme in that case.
        val registered = runCatching {
            seed = manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb()?.let { Color(it) }
            manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        }.isSuccess
        onDispose {
            if (registered) runCatching { manager.removeOnColorsChangedListener(listener) }
        }
    }
    return seed
}

@Composable
internal fun PlayerTheme(activity: Activity, content: @Composable () -> Unit) {
    val a = remember { Appearance(activity.applicationContext) }
    val dark = isSystemInDarkTheme()
    val choice = if (a.enabled) a.themeColor else ThemeColor.DEFAULT
    val legacyWallpaper = choice == ThemeColor.MONET && Build.VERSION.SDK_INT < 31
    val seed = if (legacyWallpaper) wallpaperSeed() else choice.seed
    val mode = if (choice == ThemeColor.DEFAULT || (legacyWallpaper && seed == null))
        ColorSchemeMode.System else ColorSchemeMode.MonetSystem
    val controller = remember(mode, dark, seed) { ThemeController(mode, keyColor = seed, isDark = dark) }
    val colors = controller.currentColors()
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
    ) {
        MiuixTheme(colors = colors, textStyles = playerTextStyles) {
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
