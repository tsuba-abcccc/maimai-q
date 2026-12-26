package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.player.FormProblems
import com.abcccc.maimaiqueue.player.AccountBinding
import com.abcccc.maimaiqueue.player.NotificationSettings
import com.abcccc.maimaiqueue.player.ProfileCreationDraft

// 扫码绑定玩家账户 (S4) and 扫码创建玩家账户 (S5), design 二 and 3.7. S4 is the website's
// binding (PlayerAccountDialog.vue) on a page; S5 the website's creation (MobileProfileCreationFlow.vue)
// in the terminal's steps (QueueTerminalUi.kt, ProfileSetupStep) plus 账户密码 and the summary.
// Both sign the app in when done.

/** S4: one 绑定玩家账户 code. */
class BindingState(val token: String, val binding: AccountBinding) {
    var password by mutableStateOf("")
    var confirmation by mutableStateOf("")
    var error by mutableStateOf("")
    var submitting by mutableStateOf(false)
}

/**
 * The account the app is signed in to when a code of another one is scanned (design 3.7), or the
 * profile it keeps without an account (plan 第八章, 1.4.0).
 */
private fun switchingNotice(signedInNickname: String?, keptNickname: String? = null): String? =
    signedInNickname?.let { "当前已登录“$it”。完成后，移动端将改为登录这份资料的玩家账户。" }
        ?: keptNickname?.let { "此设备当前记住的是“$it”。完成后，将改为登录这份资料的玩家账户。" }

@Composable
fun BindingScreen(
    state: BindingState,
    signedInNickname: String?,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    keptNickname: String? = null
) {
    val binding = state.binding
    FullPage(
        title = "绑定玩家账户",
        subtitle = "请核对这是本人的现场玩家资料。设置密码后，这份资料将绑定玩家账户；之后使用 QQ 号和密码登录。" +
            if (binding.checkIn) "绑定后自动完成现场签到。" else "",
        onBack = onBack,
        bottom = {
            BarReason(FormProblems.newPassword(state.password, state.confirmation))
            BarButton(
                if (state.submitting) "正在绑定" else "确认绑定",
                onClick = onSubmit,
                enabled = !state.submitting && state.password.length >= 8 && state.confirmation.isNotEmpty()
            )
        }
    ) {
        // The website writes 等待分配 while the profile has no number yet.
        ProfileSummaryCard(binding.qqNumber ?: binding.nickname, binding.nickname, null, binding.publicPlayerId ?: "等待分配")
        switchingNotice(signedInNickname, keptNickname)?.let { NoticeBox(null, it, NoticeTone.INFO) }
        SectionLabel("设置密码")
        InputField(
            value = state.password,
            onValueChange = {
                state.password = it.take(128)
                state.error = ""
            },
            placeholder = "至少 8 个字符",
            password = true,
            autoFocus = true
        )
        SectionLabel("再次输入密码")
        InputField(
            value = state.confirmation,
            onValueChange = {
                state.confirmation = it.take(128)
                state.error = ""
            },
            placeholder = "再次输入密码",
            error = state.error.isNotEmpty(),
            password = true
        )
        if (state.error.isNotEmpty()) FieldHelp(state.error, error = true)
    }
}

enum class CreationStep { IDENTITY, CONTACT, PREFERENCE, NOTIFICATIONS, PASSWORD, SUMMARY }

enum class CreationOutcome { FORM, SUBMIT_ERROR, REJECTED }

/** S5: one 创建玩家账户 code. */
class CreationState(val token: String, val venueName: String?) {
    var draft by mutableStateOf(ProfileCreationDraft())
    var step by mutableStateOf(CreationStep.IDENTITY)
    var error by mutableStateOf("")
    var submitting by mutableStateOf(false)
    var outcome by mutableStateOf(CreationOutcome.FORM)
    var outcomeDetail by mutableStateOf("")
    /** The summary's 修改 goes back to the summary after the step (the terminal's 完成修改). */
    var reviewing by mutableStateOf(false)
    var furthest by mutableIntStateOf(0)
}

/** What the S5 pages ask of AppState. */
class CreationCallbacks(
    val onLeave: () -> Unit,
    val onSubmit: () -> Unit,
    val onReopen: () -> Unit
)

@Composable
fun CreationScreen(state: CreationState, signedInNickname: String?, callbacks: CreationCallbacks, keptNickname: String? = null) {
    when (state.outcome) {
        CreationOutcome.SUBMIT_ERROR -> {
            ResultPage(
                mark = ResultMark.WARNING,
                top = 150.dp,
                title = "暂时无法确认创建结果",
                text = state.outcomeDetail,
                primary = "重新打开" to callbacks.onReopen,
                secondary = "返回排队状态" to callbacks.onLeave
            )
            return
        }
        CreationOutcome.REJECTED -> {
            ResultPage(
                mark = ResultMark.WARNING,
                top = 150.dp,
                title = "无法继续创建玩家账户",
                text = state.outcomeDetail,
                primary = "重新打开" to callbacks.onReopen,
                secondary = "返回排队状态" to callbacks.onLeave
            )
            return
        }
        CreationOutcome.FORM -> Unit
    }
    val draft = state.draft
    val index = state.step.ordinal
    fun goBack() {
        state.error = ""
        if (state.reviewing) {
            state.reviewing = false
            state.step = CreationStep.SUMMARY
        } else if (index == 0) {
            callbacks.onLeave()
        } else {
            state.step = CreationStep.entries[index - 1]
        }
    }
    fun goForward() {
        state.error = ""
        if (state.step == CreationStep.PASSWORD && draft.password != draft.passwordConfirmation) {
            state.error = "两次输入的密码不一致。"
            return
        }
        state.step = if (state.reviewing) CreationStep.SUMMARY else CreationStep.entries[index + 1]
        state.reviewing = false
        state.furthest = maxOf(state.furthest, state.step.ordinal)
    }
    PlayerBack { goBack() }
    val (title, subtitle) = when (state.step) {
        CreationStep.IDENTITY -> "昵称和性别" to null
        CreationStep.CONTACT -> "QQ 号" to null
        CreationStep.PREFERENCE -> "默认游玩偏好" to null
        CreationStep.NOTIFICATIONS -> "排队通知" to null
        CreationStep.PASSWORD -> "账户密码" to "请设置本人能够记住的密码；忘记密码时，需要联系管理员重置。"
        CreationStep.SUMMARY -> "确认玩家资料" to "玩家账户包含玩家资料和账户密码。创建后，玩家资料会保存到当前机厅的玩家资料库；之后可以使用 QQ 号和密码登录账户，自行修改资料。"
    }
    val problem = when (state.step) {
        CreationStep.IDENTITY -> FormProblems.nickname(draft.nickname)
        CreationStep.CONTACT -> FormProblems.qqNumber(draft.qqNumber)
        CreationStep.PASSWORD -> FormProblems.newPassword(draft.password, draft.passwordConfirmation)
        else -> null
    }
    val canGoOn = when (state.step) {
        CreationStep.IDENTITY -> draft.nicknameValid
        CreationStep.CONTACT -> draft.qqValid
        CreationStep.PASSWORD -> draft.passwordValid && draft.passwordConfirmation.isNotEmpty()
        else -> true
    }
    FullPage(
        title = title,
        subtitle = subtitle,
        stepLabel = "第 ${index + 1} 步，共 ${CreationStep.entries.size} 步",
        onBack = ::goBack,
        bottom = {
            if (state.step == CreationStep.SUMMARY) {
                BarButton(
                    if (state.submitting) "正在创建" else "确认创建并绑定",
                    onClick = callbacks.onSubmit,
                    enabled = !state.submitting && draft.valid
                )
            } else {
                BarReason(problem)
                BarButton(if (state.reviewing) "完成修改" else "下一步", onClick = ::goForward, enabled = canGoOn)
            }
        }
    ) {
        when (state.step) {
            CreationStep.IDENTITY -> {
                switchingNotice(signedInNickname, keptNickname)?.let { NoticeBox(null, it, NoticeTone.INFO) }
                TipCard(NICKNAME_GENDER_TIP, Modifier.padding(horizontal = 4.dp).padding(top = 12.dp))
                NicknameGenderForm(
                    nickname = draft.nickname,
                    onNicknameChange = {
                        state.draft = draft.copy(nickname = it.take(36))
                        state.error = ""
                    },
                    gender = draft.gender,
                    onGenderChange = { state.draft = draft.copy(gender = it) },
                    error = state.error,
                    autoFocus = true,
                )
            }
            CreationStep.CONTACT -> {
                TipCard(QQ_CREATION_TIP, Modifier.padding(horizontal = 4.dp).padding(top = 12.dp))
                QqField(
                    value = draft.qqNumber,
                    onValueChange = {
                        state.draft = draft.copy(qqNumber = it.filter(Char::isDigit).take(12))
                        state.error = ""
                    },
                    error = state.error.isNotEmpty(),
                    autoFocus = true
                )
                FormHelp(state.error.ifEmpty { "5 至 12 位数字。" }, error = state.error.isNotEmpty())
            }
            CreationStep.PREFERENCE -> {
                TipCard(PREFERENCE_CREATION_TIP, Modifier.padding(horizontal = 4.dp).padding(top = 12.dp))
                PlayPreferenceChoices(draft.defaultPreference) { state.draft = draft.copy(defaultPreference = it) }
            }
            CreationStep.NOTIFICATIONS -> {
                TipCard(NOTIFICATIONS_SUBTITLE, Modifier.padding(horizontal = 4.dp).padding(top = 12.dp))
                NotificationSwitches(
                    settings = draft.notifications,
                    onEnabledChange = { state.draft = draft.copy(notifications = draft.notifications.copy(enabled = it)) },
                    onKindChange = { kind, on -> state.draft = draft.copy(notifications = draft.notifications.with(kind, on)) },
                )
                // The terminal's 恢复推荐设置; the recommended settings are the website's starting ones.
                val recommended = NotificationSettings(fourKinds = draft.notifications.fourKinds)
                if (draft.notifications != recommended) {
                    TextLink("恢复推荐设置") { state.draft = draft.copy(notifications = recommended) }
                }
            }
            CreationStep.PASSWORD -> {
                SectionLabel("账户密码")
                InputField(
                    value = draft.password,
                    onValueChange = {
                        state.draft = draft.copy(password = it.take(128))
                        state.error = ""
                    },
                    placeholder = "至少 8 个字符",
                    password = true,
                    autoFocus = true
                )
                SectionLabel("再次输入密码")
                InputField(
                    value = draft.passwordConfirmation,
                    onValueChange = {
                        state.draft = draft.copy(passwordConfirmation = it.take(128))
                        state.error = ""
                    },
                    placeholder = "再次输入账户密码",
                    error = state.error.isNotEmpty(),
                    password = true
                )
                if (state.error.isNotEmpty()) FieldHelp(state.error, error = true)
            }
            CreationStep.SUMMARY -> {
                fun edit(step: CreationStep) {
                    state.reviewing = true
                    state.step = step
                }
                RowGroup(top = 16.dp) {
                    DetailRow("昵称", draft.nickname.trim()) { edit(CreationStep.IDENTITY) }
                    RowDivider()
                    DetailRow("性别", genderWord(draft.gender)) { edit(CreationStep.IDENTITY) }
                    RowDivider()
                    DetailRow("QQ 号", draft.qqNumber.trim()) { edit(CreationStep.CONTACT) }
                    RowDivider()
                    DetailRow("默认游玩偏好", preferenceWord(draft.defaultPreference)) { edit(CreationStep.PREFERENCE) }
                    RowDivider()
                    DetailRow("排队通知", notificationSummary(draft.notifications)) { edit(CreationStep.NOTIFICATIONS) }
                }
                PageNote("创建玩家账户后，QQ 显示范围默认为“在所有设备上显示”。在现场终端编辑玩家资料前，默认须由玩家本人扫码认证。登录后可以修改这两项设置。")
                if (state.error.isNotEmpty()) FieldHelp(state.error, error = true)
            }
        }
    }
}
