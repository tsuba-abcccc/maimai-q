package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.QueueTextSize
import androidx.compose.runtime.Composable
import com.abcccc.maimaiqueue.GenderMark

/** What 昵称 and 性别 are shown for, the sentence under the title of 昵称和性别. */
internal const val NICKNAME_GENDER_TIP =
    "昵称会显示在排队登记中，性别会显示在登记详情中。"

/** The three genders, in the order they are offered. */
internal val genderOptions = listOf("MALE" to "男", "FEMALE" to "女", "UNDISCLOSED" to "不愿透露")

/**
 * The form of 昵称和性别, shared by the profile row's page (P2) and the creation flow's first
 * step: Miuix section titles, a Miuix text field for the nickname and [RadioRow] rows
 * for the gender.
 *
 * @param error the save or field error, shown in place of the nickname rule when not empty.
 * @param autoFocus whether the page's first job is typing the nickname (creation flow).
 */
@Composable
internal fun NicknameGenderForm(
    nickname: String,
    onNicknameChange: (String) -> Unit,
    gender: String,
    onGenderChange: (String) -> Unit,
    error: String,
    autoFocus: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    FormTitle("昵称")
    FormTextField(
        value = nickname,
        onValueChange = onNicknameChange,
        label = "输入现场容易辨认的昵称",
        error = error.isNotEmpty(),
        autoFocus = autoFocus,
        onDone = onDone,
    )
    // What is wrong with what was typed, then the rule, which always stands there.
    if (error.isNotEmpty()) FormHelp(error, error = true)
    FormHelp("最多 18 个字符。")
    FormTitle("性别")
    RadioGroupCard {
        genderOptions.forEach { (value, label) ->
            RadioRow(
                title = label,
                selected = gender == value,
                onClick = { onGenderChange(value) },
                afterTitle = if (value == "UNDISCLOSED") null else ({ GenderMark(value, QueueTextSize.Control) }),
            )
        }
    }
}
