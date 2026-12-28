package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun ThemePage(back: () -> Unit) {
    val settings = LocalAppearance.current
    PlayerBack(back)
    FullPage(title = "实验性功能", onBack = back) {
        // The switch has its heading from the start: with it on, two more groups stand beside it.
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
            EffectGroup("页面效果", Effect.BLUR, Effect.PROGRESSIVE)
            EffectGroup("动画效果", Effect.SLIDE, Effect.PREDICTIVE, Effect.SCAN_LINE)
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
