package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.player.FormProblems
import com.abcccc.maimaiqueue.player.NotificationSettings
import com.abcccc.maimaiqueue.player.PlayerProfile
import com.abcccc.maimaiqueue.player.app.BuildConfig
import com.abcccc.maimaiqueue.player.app.update.AppUpdater
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator

// 玩家资料 → the pages of its rows (design 4.6, mockup P2–P8). P2, P3 and 默认游玩偏好 are the
// terminal's profile steps of the same names with 保存玩家资料; the rules of saving are the
// website's (PlayerAccountDialog.vue, saveProfile: only changed fields, the current password
// with a new QQ number). P4's switches save when tapped. P6 is the website's 修改密码, P8 the
// terminal's online update for this app.

enum class ProfilePage { NICKNAME_GENDER, QQ, PREFERENCE, NOTIFICATIONS, REMINDERS, PASSWORD, APP_DETAILS }

/** One page of 玩家资料, with what the player has typed so far. */
class ProfileEditState(val page: ProfilePage, profile: PlayerProfile?) {
    val originalNickname = profile?.nickname.orEmpty()
    val originalGender = profile?.gender ?: "UNDISCLOSED"
    val originalQq = profile?.qqNumber.orEmpty()
    val originalVisibility = profile?.qqVisibility ?: "TERMINAL_ONLY"
    val originalPreference = profile?.defaultPreference ?: "ASK_EVERY_TIME"
    var nickname by mutableStateOf(originalNickname)
    var gender by mutableStateOf(originalGender)
    var qq by mutableStateOf(originalQq)
    var qqVisibility by mutableStateOf(originalVisibility)
    var preference by mutableStateOf(originalPreference)
    var currentPassword by mutableStateOf("")
    var newPassword by mutableStateOf("")
    var confirmation by mutableStateOf("")
    var saving by mutableStateOf(false)
    var error by mutableStateOf("")
    /** The field [error] is about, under which it is written; null for one of the whole form, over the button. */
    var errorField by mutableStateOf<ProfileField?>(null)

    /** Something typed or chosen that leaving the page would lose; the switches save when pressed. */
    val changed: Boolean
        get() = nickname.trim() != originalNickname || gender != originalGender || qq.trim() != originalQq ||
            qqVisibility != originalVisibility || preference != originalPreference ||
            currentPassword.isNotEmpty() || newPassword.isNotEmpty() || confirmation.isNotEmpty()
}

enum class ProfileField { NICKNAME, QQ, PASSWORD }

/** What the pages ask of AppState. */
class ProfilePageCallbacks(
    val onBack: () -> Unit,
    val onSave: () -> Unit,
    val onNotification: (fields: Map<String, Boolean>) -> Unit,
    val onReminders: (Boolean) -> Unit,
    val onSystemSettings: () -> Unit,
    val onBackgroundExplanation: () -> Unit,
    val onUpdate: () -> Unit
) {
    /** The same, with [back] in the place of leaving at once. */
    fun leavingBy(back: () -> Unit) =
        ProfilePageCallbacks(back, onSave, onNotification, onReminders, onSystemSettings, onBackgroundExplanation, onUpdate)
}


@Composable
fun ProfilePageScreen(
    state: ProfileEditState,
    profile: PlayerProfile?,
    venueName: String,
    notificationsError: String,
    remindersEnabled: Boolean,
    remindersError: String,
    notificationsAllowed: Boolean,
    backgroundAllowed: Boolean,
    callbacks: ProfilePageCallbacks,
    /**
     * The profile is kept on this phone without an account (1.4.0): its notification settings are
     * shown, not changed, and the page carries this phone's own switch, which A4 has no row for.
     */
    profileKept: Boolean = false
) {
    // Maintainer 2026-12-27: “改过就询问”; the terminal asks the same on its profile page.
    var asking by remember(state) { mutableStateOf(false) }
    val leave: () -> Unit = {
        when {
            asking -> asking = false
            state.changed && !state.saving -> asking = true
            else -> callbacks.onBack()
        }
    }
    // The system's back as well as the arrow.
    PlayerBack(leave)
    Box(Modifier.fillMaxSize()) {
        ProfilePageContent(
            state, profile, venueName, notificationsError, remindersEnabled, remindersError, notificationsAllowed, backgroundAllowed,
            callbacks.leavingBy(leave),
            profileKept,
        )
        if (asking) {
            DiscardDialog(
                DiscardQuestion.page(if (state.page == ProfilePage.PASSWORD) "密码" else "玩家资料"),
                MiuixTheme.colorScheme.windowDimming,
                onDiscard = callbacks.onBack,
                onKeep = { asking = false },
            )
        }
    }
}

@Composable
private fun ProfilePageContent(
    state: ProfileEditState,
    profile: PlayerProfile?,
    venueName: String,
    notificationsError: String,
    remindersEnabled: Boolean,
    remindersError: String,
    notificationsAllowed: Boolean,
    backgroundAllowed: Boolean,
    callbacks: ProfilePageCallbacks,
    profileKept: Boolean,
) {
    when (state.page) {
        // P2
        ProfilePage.NICKNAME_GENDER -> FullPage(
            title = "昵称和性别",
            subtitle = NICKNAME_GENDER_TIP,
            onBack = callbacks.onBack,
            bottom = { SaveProfileButton(state, callbacks) },
        ) {
            NicknameGenderForm(
                nickname = state.nickname,
                onNicknameChange = {
                    state.nickname = it.take(36)
                    state.error = ""
                },
                gender = state.gender,
                onGenderChange = { state.gender = it },
                error = state.error.takeIf { state.errorField == ProfileField.NICKNAME }.orEmpty(),
                onDone = callbacks.onSave,
            )
        }
        // P3
        ProfilePage.QQ -> FullPage(
            title = "QQ 号",
            subtitle = QQ_PROFILE_TIP,
            onBack = callbacks.onBack,
            bottom = { SaveProfileButton(state, callbacks) },
        ) {
            val changing = state.qq.trim() != state.originalQq
            QqField(
                value = state.qq,
                onValueChange = {
                    state.qq = it.filter(Char::isDigit).take(12)
                    state.error = ""
                },
                error = state.error.isNotEmpty() && state.errorField == ProfileField.QQ,
                hasNext = changing,
            )
            if (state.error.isNotEmpty() && state.errorField == ProfileField.QQ) FormHelp(state.error, error = true)
            // The website's rule: a new QQ number needs the current password.
            if (changing) {
                FormTitle("当前账户密码")
                FormTextField(
                    value = state.currentPassword,
                    onValueChange = {
                        state.currentPassword = it.take(128)
                        state.error = ""
                    },
                    label = "修改 QQ 号时必须填写",
                    error = state.error.isNotEmpty() && state.errorField == ProfileField.PASSWORD,
                    password = true,
                    onDone = callbacks.onSave,
                )
                if (state.error.isNotEmpty() && state.errorField == ProfileField.PASSWORD) FormHelp(state.error, error = true)
            }
            QqVisibilityChoices(state.qqVisibility) { state.qqVisibility = it }
        }
        ProfilePage.PREFERENCE -> FullPage(
            title = "默认游玩偏好",
            subtitle = PREFERENCE_PROFILE_TIP,
            onBack = callbacks.onBack,
            bottom = { SaveProfileButton(state, callbacks) },
        ) {
            PlayPreferenceChoices(state.preference) { state.preference = it }
        }
        // P4: each switch saves when tapped and springs back with the reason when it cannot.
        ProfilePage.NOTIFICATIONS -> FullPage(
            title = "排队通知",
            subtitle = NOTIFICATIONS_SUBTITLE,
            onBack = callbacks.onBack
        ) {
            val settings = profile?.notifications ?: NotificationSettings(enabled = false)
            NotificationSwitches(
                settings = settings,
                enabled = !profileKept,
                onEnabledChange = { callbacks.onNotification(mapOf("notification_enabled" to it)) },
                onKindChange = { kind, on -> callbacks.onNotification(settings.fieldsOf(kind).associateWith { on }) },
            )
            if (profileKept) FormHelp(KEPT_NOTIFICATIONS_NOTE)
            if (notificationsError.isNotEmpty()) FormHelp(notificationsError, error = true)
        }
        // P5
        ProfilePage.REMINDERS -> FullPage(
            title = "排队期间在这台手机上提醒",
            subtitle = "有正在排队的登记时，通知栏常驻显示位置和预计时间，并按“排队通知”中的选择提醒。",
            onBack = callbacks.onBack,
            bottom = if (notificationsAllowed) null else ({ BarButton("前往系统设置", onClick = callbacks.onSystemSettings) }),
        ) {
            Spacer(Modifier.height(14.dp))
            FormCard {
                FormSwitchRow(
                    title = "排队期间在这台手机上提醒",
                    description = remindersError.takeIf(String::isNotEmpty),
                    checked = remindersEnabled,
                    errorText = remindersError.isNotEmpty(),
                ) {
                    callbacks.onReminders(it)
                }
                FormValueRow("通知权限", if (notificationsAllowed) "已允许" else "未允许", onClick = callbacks.onSystemSettings)
                FormValueRow("后台运行", if (backgroundAllowed) "已允许" else "未设置", onClick = callbacks.onBackgroundExplanation)
            }
            FormHelp("在现场终端创建的登记，打开一次移动端后开始提醒。")
        }
        // P6
        ProfilePage.PASSWORD -> {
            val reason = if (state.currentPassword.isEmpty()) "请输入当前密码。" else FormProblems.newPassword(state.newPassword, state.confirmation, "新密码")
            val ready = !state.saving && state.currentPassword.isNotEmpty() && state.newPassword.length >= 8 && state.confirmation.isNotEmpty()
            FullPage(
                title = "修改密码",
                subtitle = "修改密码后，此设备保持登录，其他设备上的登录将立即退出。",
                onBack = callbacks.onBack,
                bottom = {
                    if (state.error.isNotEmpty()) BarReason(state.error, error = true) else BarReason(reason)
                    BarButton(if (state.saving) "正在修改" else "修改密码", onClick = callbacks.onSave, enabled = ready)
                },
            ) {
                FormTitle("当前密码")
                FormTextField(
                    value = state.currentPassword,
                    onValueChange = {
                        state.currentPassword = it.take(128)
                        state.error = ""
                    },
                    label = "输入当前密码",
                    password = true,
                    autoFocus = true,
                    hasNext = true,
                )
                FormTitle("新密码")
                FormTextField(
                    value = state.newPassword,
                    onValueChange = {
                        state.newPassword = it.take(128)
                        state.error = ""
                    },
                    label = "至少 8 个字符",
                    password = true,
                    hasNext = true,
                )
                FormTitle("再次输入新密码")
                FormTextField(
                    value = state.confirmation,
                    onValueChange = {
                        state.confirmation = it.take(128)
                        state.error = ""
                    },
                    label = "再次输入新密码",
                    password = true,
                    onDone = { if (ready) callbacks.onSave() },
                )
            }
        }
        // P8
        ProfilePage.APP_DETAILS -> FullPage(
            title = "应用详情",
            bottom = {
                val host = remember { SnackbarHostState() }
                val message = AppUpdater.feedback
                ResultSnackbarHost(host, edge = 0.dp)
                LaunchedEffect(message) {
                    if (message.isNotEmpty()) {
                        host.showSnackbar(message, duration = SnackbarDuration.Short)
                        AppUpdater.dismissFeedback(message)
                    }
                }
                // The page's one operation stands at its foot, as on every other page, with what it failed on over it.
                if (!AppUpdater.busy) BarReason(AppUpdater.status, error = true)
                BarButton(AppUpdater.action, onClick = callbacks.onUpdate, enabled = !AppUpdater.busy)
            },
            onBack = callbacks.onBack,
        ) {
            FormCard(Modifier.padding(top = 12.dp)) {
                FormInfoRow("当前版本", "${BuildConfig.VERSION_NAME}（构建 ${BuildConfig.VERSION_CODE}）")
                AppUpdater.update?.let { FormInfoRow("新版本", "${it.versionName}（构建 ${it.versionCode}）") }
                FormInfoRow("安装包来源", venueName.ifEmpty { "当前机厅" })
            }
            AppUpdater.progress?.let { percent ->
                FormHelp("正在下载安装包，已完成 $percent%。")
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            if (AppUpdater.apk != null) {
                FormHelp("安装包已校验。确认安装后，应用将关闭。")
            }
            if (AppUpdater.busy && AppUpdater.status.isNotEmpty()) FormHelp(AppUpdater.status)
        }
    }
}

/** 保存玩家资料 at the page's foot, with what the whole form failed on over it. */
@Composable
private fun SaveProfileButton(state: ProfileEditState, callbacks: ProfilePageCallbacks) {
    if (state.errorField == null) BarReason(state.error, error = true)
    BarButton(if (state.saving) "正在保存" else "保存玩家资料", onClick = callbacks.onSave, enabled = !state.saving)
}
