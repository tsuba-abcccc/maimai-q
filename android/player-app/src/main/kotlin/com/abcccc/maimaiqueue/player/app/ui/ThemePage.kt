package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.playerColors
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun ThemePage(back: () -> Unit) {
    val settings = LocalAppearance.current
    PlayerBack(back)
    FullPage(title = "实验性功能", onBack = back) {
        FormTitle("功能开关")
        FormCard {
            FormSwitchRow(
                "启用实验性功能",
                "开启后，可以试用新的显示效果。关闭后恢复默认外观。",
                settings.enabled,
                onChange = settings::enable,
            )
        }
        if (settings.enabled) {
            ThemeColorSetting(settings)
            EffectGroup("页面效果", Effect.BLUR, Effect.PROGRESSIVE)
            EffectGroup("动画效果", Effect.SLIDE, Effect.PREDICTIVE, Effect.SCAN_LINE)
        }
    }
}

@Composable
private fun ThemeColorSetting(settings: Appearance) {
    var showColors by remember { mutableStateOf(false) }
    FormTitle("颜色")
    FormCard {
        FormValueRow("主题色", settings.themeColor.title) { showColors = true }
    }
    if (showColors) AppSheet(onDismiss = { showColors = false }) {
        SheetTitle("主题色")
        SheetText("更改按钮、导航栏和选项的颜色。排队状态的颜色保持不变。")
        SheetTopLine()
        FormCard(Modifier.selectableGroup()) {
            ThemeColor.entries.forEach { color ->
                val selected = color == settings.themeColor
                ChoiceRow(
                    selected = selected,
                    title = color.title,
                    summary = if (color == ThemeColor.MONET) "跟随系统或壁纸配色。" else null,
                    startAction = {
                        val sample = when {
                            selected -> playerColors.primary
                            color == ThemeColor.MONET -> null
                            else -> color.seed ?: SystemBlue
                        }
                        val dot = Modifier.size(18.dp).clip(CircleShape)
                        if (sample != null) Box(dot.background(sample))
                        else Box(dot.background(androidx.compose.ui.graphics.Brush.sweepGradient(
                            listOf(ThemeColor.BLUE, ThemeColor.PURPLE, ThemeColor.PINK, ThemeColor.GREEN, ThemeColor.BLUE)
                                .map { requireNotNull(it.seed) }
                        )))
                    },
                ) {
                    settings.chooseColor(color)
                    showColors = false
                }
            }
        }
    }
}

@Composable
private fun EffectGroup(title: String, vararg options: Effect) {
    val settings = LocalAppearance.current
    val visible = options.filter(settings::available)
    if (visible.isEmpty()) return
    FormTitle(title)
    FormCard {
        visible.forEach { effect ->
            FormSwitchRow(effect.title, null, effect in settings) { settings.select(effect, it) }
        }
    }
}
