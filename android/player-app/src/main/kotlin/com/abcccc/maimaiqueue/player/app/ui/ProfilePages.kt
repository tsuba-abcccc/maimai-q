package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.SuccessText
import com.abcccc.maimaiqueue.player.FormProblems
import com.abcccc.maimaiqueue.player.NotificationSettings
import com.abcccc.maimaiqueue.player.PlayerProfile
import com.abcccc.maimaiqueue.player.app.BuildConfig
import com.abcccc.maimaiqueue.player.app.update.AppUpdater
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.preference.RadioButtonPreference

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
    var notice by mutableStateOf("")
}

/** What the pages ask of AppState. */
class ProfilePageCallbacks(
    val onBack: () -> Unit,
    val onSave: () -> Unit,
    val onNotification: (fields: Map<String, Boolean>) -> Unit,
    val onReminders: (Boolean) -> Unit,
    val onSystemSettings: () -> Unit,
    val onBackgroundExplanation: () -> Unit,
    val onUpdate: () -> Unit
)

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
    when (state.page) {
        // P2
        ProfilePage.NICKNAME_GENDER -> FullPage(
            title = "昵称和性别",
            onBack = callbacks.onBack,
        ) {
            TipCard(NICKNAME_GENDER_TIP, Modifier.padding(horizontal = 4.dp).padding(top = 12.dp))
            NicknameGenderForm(
                nickname = state.nickname,
                onNicknameChange = {
                    state.nickname = it.take(36)
                    state.error = ""
                },
                gender = state.gender,
                onGenderChange = { state.gender = it },
                error = state.error,
            )
            SaveProfileButton(state, callbacks)
        }
        // P3
        ProfilePage.QQ -> FullPage(
            title = "QQ 号",
            onBack = callbacks.onBack,
        ) {
            TipCard(QQ_PROFILE_TIP, Modifier.padding(horizontal = 4.dp).padding(top = 12.dp))
            QqField(
                value = state.qq,
                onValueChange = {
                    state.qq = it.filter(Char::isDigit).take(12)
                    state.error = ""
                },
            )
            FormHelp("5 至 12 位数字。")
            // The website's rule: a new QQ number needs the current password.
            if (state.qq.trim() != state.originalQq) {
                FormTitle("当前账户密码")
                FormTextField(
                    value = state.currentPassword,
                    onValueChange = {
                        state.currentPassword = it.take(128)
                        state.error = ""
                    },
                    label = "修改 QQ 号时必须填写",
                    password = true
                )
            }
            FormTitle("QQ 显示范围")
            FormCard {
                RadioButtonPreference(
                    title = "仅现场终端显示",
                    selected = state.qqVisibility == "TERMINAL_ONLY",
                    onClick = { state.qqVisibility = "TERMINAL_ONLY" },
                )
                RadioButtonPreference(
                    title = "在所有设备上显示",
                    selected = state.qqVisibility == "PUBLIC_WEBSITE",
                    onClick = { state.qqVisibility = "PUBLIC_WEBSITE" },
                )
            }
            if (state.error.isNotEmpty()) FormHelp(state.error, error = true)
            SaveProfileButton(state, callbacks)
        }
        ProfilePage.PREFERENCE -> FullPage(
            title = "默认游玩偏好",
            onBack = callbacks.onBack,
        ) {
            TipCard(PREFERENCE_PROFILE_TIP, Modifier.padding(horizontal = 4.dp).padding(top = 12.dp))
            PlayPreferenceChoices(state.preference) { state.preference = it }
            if (state.error.isNotEmpty()) FormHelp(state.error, error = true)
            SaveProfileButton(state, callbacks)
        }
        // P4: each switch saves when tapped and springs back with the reason when it cannot.
        ProfilePage.NOTIFICATIONS -> FullPage(
            title = "排队通知",
            onBack = callbacks.onBack
        ) {
            val settings = profile?.notifications ?: NotificationSettings(enabled = false)
            TipCard(NOTIFICATIONS_SUBTITLE, Modifier.padding(horizontal = 4.dp).padding(top = 12.dp))
            if (profileKept) {
                FormTitle("移动端")
                FormCard {
                    FormSwitchRow(
                        title = "排队期间在这台手机上提醒",
                        description = remindersError.ifEmpty { "在现场终端创建的登记，打开一次移动端后开始提醒。" },
                        checked = remindersEnabled,
                        errorText = remindersError.isNotEmpty(),
                    ) {
                        callbacks.onReminders(it)
                    }
                }
            }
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
            onBack = callbacks.onBack,
        ) {
            TipCard(
                "有本人的有效登记时，通知栏常驻显示位置和预计时间，并按“排队通知”中的选择提醒。",
                Modifier.padding(horizontal = 4.dp).padding(top = 12.dp),
            )
            FormTitle("移动端")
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
            if (!notificationsAllowed) {
                BarButton("前往系统设置", onClick = callbacks.onSystemSettings, modifier = Modifier.padding(top = 20.dp))
            }
        }
        // P6
        ProfilePage.PASSWORD -> FullPage(
            title = "修改密码",
            onBack = callbacks.onBack,
        ) {
            TipCard(
                "修改密码后，此设备保持登录，其他设备上的登录将立即退出。",
                Modifier.padding(horizontal = 4.dp).padding(top = 12.dp),
            )
            FormTitle("当前密码")
            FormTextField(
                value = state.currentPassword,
                onValueChange = {
                    state.currentPassword = it.take(128)
                    state.error = ""
                    state.notice = ""
                },
                label = "输入当前密码",
                password = true,
                autoFocus = true,
            )
            FormTitle("新密码")
            FormTextField(
                value = state.newPassword,
                onValueChange = {
                    state.newPassword = it.take(128)
                    state.error = ""
                    state.notice = ""
                },
                label = "至少 8 个字符",
                password = true,
            )
            FormTitle("再次输入新密码")
            FormTextField(
                value = state.confirmation,
                onValueChange = {
                    state.confirmation = it.take(128)
                    state.error = ""
                    state.notice = ""
                },
                label = "再次输入新密码",
                password = true,
            )
            if (state.error.isNotEmpty()) FormHelp(state.error, error = true)
            if (state.notice.isNotEmpty()) FormHelp(state.notice, color = SuccessText)
            val reason = if (state.currentPassword.isEmpty()) "请输入当前密码。" else FormProblems.newPassword(state.newPassword, state.confirmation, "新密码")
            if (!reason.isNullOrEmpty()) {
                Box(Modifier.padding(top = 16.dp)) { BarReason(reason) }
            }
            BarButton(
                if (state.saving) "正在修改" else "修改密码",
                onClick = callbacks.onSave,
                enabled = !state.saving && state.currentPassword.isNotEmpty() && state.newPassword.length >= 8 && state.confirmation.isNotEmpty(),
                modifier = Modifier.padding(top = if (reason.isNullOrEmpty()) 20.dp else 0.dp),
            )
        }
        // P8
        ProfilePage.APP_DETAILS -> FullPage(
            title = "应用详情",
            bottom = {
                val host = remember { SnackbarHostState() }
                val message = AppUpdater.status
                SnackbarHost(state = host)
                LaunchedEffect(message) {
                    if (message.isNotEmpty()) {
                        host.showSnackbar(message, duration = SnackbarDuration.Long)
                        AppUpdater.dismissStatus(message)
                    }
                }
            },
            onBack = callbacks.onBack,
        ) {
            FormCard(Modifier.padding(top = 12.dp)) {
                FormInfoRow("当前版本", "${BuildConfig.VERSION_NAME}（构建 ${BuildConfig.VERSION_CODE}）")
                FormInfoRow("安装包来源", venueName.ifEmpty { "当前机厅" })
            }
            AppUpdater.progress?.let { percent ->
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 8.dp),
                )
            }
            BarButton(
                AppUpdater.action,
                onClick = callbacks.onUpdate,
                enabled = !AppUpdater.busy,
                modifier = Modifier.padding(top = 20.dp),
            )
        }
    }
}

/** 保存玩家资料, below the page's form as the other pages' save buttons are. */
@Composable
private fun SaveProfileButton(state: ProfileEditState, callbacks: ProfilePageCallbacks) {
    BarButton(
        if (state.saving) "正在保存" else "保存玩家资料",
        onClick = callbacks.onSave,
        enabled = !state.saving,
        modifier = Modifier.padding(top = 20.dp),
    )
}
