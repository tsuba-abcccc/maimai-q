package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.KeyboardType
import com.abcccc.maimaiqueue.player.NotificationKind
import com.abcccc.maimaiqueue.player.NotificationSettings

// The shared forms of QQ 号, 默认游玩偏好 and 排队通知 (profile pages P3, P4 and the creation
// flow's same steps), drawn with Miuix's own controls.

/** The sentence under the title of 填写 QQ 号 when editing one's profile. */
internal const val QQ_PROFILE_TIP = "QQ 号用于登录玩家账户，也会显示在登记详情中，供现场联系。"

/** The sentence under the title of 填写 QQ 号 when creating a player profile. */
internal const val QQ_CREATION_TIP = "QQ 号会显示在登记详情中，供现场联系。"

/** The sentence under the title of 选择默认游玩偏好 when editing one's profile. */
internal const val PREFERENCE_PROFILE_TIP = "已有登记的本次游玩偏好不会改变。"

/**
 * QQ 号: the Miuix text field for a numeric QQ number. [autoFocus] is for the creation flow's
 * first typing step; the caller places its own [FormHelp] underneath.
 */
@Composable
internal fun QqField(
    value: String,
    onValueChange: (String) -> Unit,
    error: Boolean = false,
    autoFocus: Boolean = false,
    onDone: (() -> Unit)? = null,
    hasNext: Boolean = false,
    /** Left out where the field is all its page has, under the page's own title. */
    heading: Boolean = true,
) {
    if (heading) FormTitle("QQ 号") else Spacer(Modifier.height(14.dp))
    FormTextField(
        value = value,
        onValueChange = onValueChange,
        label = "输入 QQ 号",
        error = error,
        keyboardType = KeyboardType.Number,
        autoFocus = autoFocus,
        onDone = onDone,
        hasNext = hasNext,
    )
}

@Composable
internal fun QqVisibilityChoices(selected: String, onSelect: (String) -> Unit) {
    FormTitle("QQ 显示范围")
    RadioGroupCard {
        RadioRow(selected == "TERMINAL_ONLY", "仅现场终端显示") { onSelect("TERMINAL_ONLY") }
        RadioRow(selected == "PUBLIC_WEBSITE", "在所有设备上显示") { onSelect("PUBLIC_WEBSITE") }
    }
}

private val playPreferenceOptions = listOf(
    Triple("SOLO", "单人游玩", "创建的登记将独自占用一个等待位置。"),
    Triple("OPEN_TO_JOIN", "允许他人加入", "创建的登记接受系统分配的共同游玩，以缩短等待时间。"),
    Triple("ASK_EVERY_TIME", "每次询问", "每次创建登记时，再选择本次游玩偏好。"),
)

/** 默认游玩偏好: Miuix radio buttons for the three play preferences. */
@Composable
internal fun PlayPreferenceChoices(selected: String, onSelect: (String) -> Unit) {
    // The page is named 默认游玩偏好 and has this one group: a heading would only say its title again.
    Spacer(Modifier.height(14.dp))
    RadioGroupCard {
        playPreferenceOptions.forEach { (value, title, summary) ->
            RadioRow(
                title = title,
                description = summary,
                selected = selected == value,
                onClick = { onSelect(value) },
            )
        }
    }
}

/**
 * 排队通知: the Miuix switches of the main switch and the four notification kinds in one card.
 * [enabled] is false for a profile kept on this device, whose notifications are only shown;
 * while the main switch is off the kinds are shown off and disabled.
 */
@Composable
internal fun NotificationSwitches(
    settings: NotificationSettings,
    enabled: Boolean = true,
    onEnabledChange: (Boolean) -> Unit,
    onKindChange: (NotificationKind, Boolean) -> Unit,
) {
    FormTitle("通知开关")
    FormCard {
        FormSwitchRow(
            title = "接收排队通知",
            description = null,
            checked = settings.enabled,
            enabled = enabled,
            onChange = onEnabledChange,
        )
    }
    FormTitle("通知项目")
    FormCard {
        NotificationKind.entries.forEach { kind ->
            FormSwitchRow(
                title = kind.title,
                description = kind.line,
                checked = kind in settings.kinds,
                enabled = enabled && settings.enabled,
                onChange = { onKindChange(kind, it) },
            )
        }
    }
}
