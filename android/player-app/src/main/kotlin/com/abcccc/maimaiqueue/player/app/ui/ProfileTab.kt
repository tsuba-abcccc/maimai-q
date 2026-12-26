package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.NotificationKind
import com.abcccc.maimaiqueue.player.NotificationSettings
import com.abcccc.maimaiqueue.player.PlayerAccount
import com.abcccc.maimaiqueue.player.PlayerProfile
import com.abcccc.maimaiqueue.player.app.BuildConfig
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

// 玩家资料 (design 4.6, mockup P1, P1-b): the profile card, then 资料, 移动端, 隐私与终端权限,
// 账户安全 and 机厅与系统. A switch saves when tapped and springs back with the reason when the
// save fails (design 4.6). The list is drawn with Miuix's own SmallTitle, Card and preference rows,
// as maimaid's settings page (maintainer 2026-12-23).

/** What the tab's switches and rows do. */
class ProfileCallbacks(
    val onSignIn: () -> Unit,
    val onEditRow: (ProfileRow) -> Unit,
    val onRemindersChange: (Boolean) -> Unit,
    val onPrivacyChange: (field: String, value: Boolean) -> Unit,
    val onChangePassword: () -> Unit,
    val onSignOut: () -> Unit,
    val onVenue: () -> Unit,
    val onAppearance: () -> Unit,
    val onAppDetails: () -> Unit,
    val onAvatar: () -> Unit,
    /** A4 (1.4.0): 绑定玩家账户 opens A5, 取消记住 opens A6. */
    val onKeptBinding: () -> Unit = {},
    val onForgetKept: () -> Unit = {}
)

enum class ProfileRow { NICKNAME_GENDER, QQ, DEFAULT_PREFERENCE, NOTIFICATIONS }

@Composable
fun ProfileTab(
    account: PlayerAccount?,
    venueName: String,
    remindersEnabled: Boolean,
    remindersError: String,
    privacyError: String,
    updateAvailable: Boolean,
    callbacks: ProfileCallbacks,
    /** The profile this phone keeps without an account (1.4.0): A4 instead of 登录玩家账户. */
    keptProfile: com.abcccc.maimaiqueue.player.KeptProfile? = null
) {
    TestNoticeBox()
    if (account == null && keptProfile != null) {
        KeptProfileContent(keptProfile, venueName, updateAvailable, callbacks)
        return
    }
    if (account == null) {
        Card(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 12.dp, bottom = 4.dp),
            cornerRadius = 14.dp,
            insideMargin = PaddingValues(0.dp),
        ) {
            ArrowPreference("登录玩家账户", onClick = callbacks.onSignIn)
        }
        ProfileSection("机厅与系统") {
            ProfileValueRow("当前机厅", venueName, onClick = callbacks.onVenue)
            AppearanceRow(callbacks)
            ProfileValueRow(
                "应用详情",
                if (updateAvailable) "发现新版本" else BuildConfig.VERSION_NAME,
                notice = updateAvailable,
                onClick = callbacks.onAppDetails,
            )
        }
        return
    }
    val profile = account.profile
    ProfileHeaderCard(
        profile = profile,
        venue = account.venue.name?.takeIf(String::isNotEmpty) ?: venueName,
        onEditAvatar = callbacks.onAvatar,
    )
    ProfileSection("资料") {
        ProfileValueRow("昵称和性别", "${profile.nickname}·${genderWord(profile.gender)}") { callbacks.onEditRow(ProfileRow.NICKNAME_GENDER) }
        ProfileValueRow("QQ 号", listOfNotNull(profile.qqNumber, qqVisibilityWord(profile.qqVisibility)).joinToString("·")) {
            callbacks.onEditRow(ProfileRow.QQ)
        }
        ProfileValueRow("默认游玩偏好", preferenceWord(profile.defaultPreference)) { callbacks.onEditRow(ProfileRow.DEFAULT_PREFERENCE) }
        ProfileValueRow("排队通知", notificationSummary(profile.notifications)) { callbacks.onEditRow(ProfileRow.NOTIFICATIONS) }
    }
    ProfileSection("移动端") {
        ProfileSwitchRow(
            "排队期间在这台手机上提醒",
            remindersError.ifEmpty { "在现场终端创建的登记，打开一次移动端后开始提醒。" },
            remindersEnabled,
            errorText = remindersError.isNotEmpty(),
            onChange = callbacks.onRemindersChange
        )
    }
    ProfileSection("隐私与终端权限") {
        ProfileSwitchRow("公开到访过的机厅", "允许网页端展示本人的机厅记录。", profile.visitedVenuesPublic) {
            callbacks.onPrivacyChange("visited_venues_public", it)
        }
        ProfileSwitchRow("允许现场终端编辑资料", "关闭后，在现场终端编辑资料前，须由本人扫码认证。如需修改 QQ 号，请在移动设备上登录玩家账户。", profile.terminalEditingAllowed) {
            callbacks.onPrivacyChange("terminal_editing_allowed", it)
        }
        // 终端操作前扫码认证 (1.4.0): shown where the server knows the switch.
        profile.terminalOperationAllowed?.let { allowed ->
            ProfileSwitchRow(
                "允许现场终端操作登记",
                "关闭后，在现场终端更改游玩偏好、转至其他机台、延后游玩或退出排队前，须由本人扫码认证，固定组合中的任一名玩家均可认证。现场终端无法连接服务端时，仍可直接操作登记。",
                allowed
            ) {
                callbacks.onPrivacyChange("terminal_operation_allowed", it)
            }
        }
    }
    if (privacyError.isNotEmpty()) FieldHelp(privacyError, error = true)
    ProfileSection("账户安全") {
        ProfileValueRow("修改密码", "", onClick = callbacks.onChangePassword)
        BasicComponent(
            title = "退出登录",
            titleColor = BasicComponentDefaults.titleColor(color = Destructive),
            onClick = callbacks.onSignOut,
        )
    }
    ProfileSection("机厅与系统") {
        ProfileValueRow("当前机厅", account.venue.name?.takeIf(String::isNotEmpty) ?: venueName, onClick = callbacks.onVenue)
        AppearanceRow(callbacks)
        ProfileValueRow(
            "应用详情",
            if (updateAvailable) "发现新版本" else BuildConfig.VERSION_NAME,
            notice = updateAvailable,
            onClick = callbacks.onAppDetails,
        )
    }
    Text(
        "网页端与移动端使用同一个玩家账户。",
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
    )
}

/**
 * The top card of 玩家资料 (maintainer 2026-12-23): the avatar on the left with a pencil button
 * over its corner when it can be changed, then the nickname followed by #玩家编号 in grey, the
 * 店铺 and the QQ number on lines of their own. It is a plain Miuix Card in the same background
 * as the other controls. The card itself is not clickable, only the avatar and the pencil button
 * are; a profile kept on this device has no pencil button.
 */
@Composable
private fun ProfileHeaderCard(
    profile: PlayerProfile,
    venue: String,
    onEditAvatar: (() -> Unit)?,
    status: String? = null,
) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 12.dp, bottom = 4.dp),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(0.dp),
        pressFeedbackType = PressFeedbackType.None,
        showIndication = true,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(72.dp)) {
                Box(
                    Modifier.fillMaxSize().clip(CircleShape).then(
                        if (onEditAvatar != null) Modifier.clickable(onClickLabel = "修改头像", onClick = onEditAvatar)
                        else Modifier
                    )
                ) {
                    // The picture once one is set (it was never shown before 2026-11-30); the
                    // letter circle until then.
                    val avatarUrl = profile.avatarUrl
                    if (avatarUrl != null) PlayerAvatarPicture(avatarUrl, 72) else PlayerAvatarCircle(profile.profileId, profile.nickname, 72)
                }
                if (onEditAvatar != null) {
                    val gapColor = CardBackground
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(26.dp)
                            .drawBehind { drawCircle(gapColor, radius = size.minDimension / 2 + 3.dp.toPx()) }
                            .clip(CircleShape).background(SystemBlue)
                            .clickable(onClickLabel = "修改头像", onClick = onEditAvatar),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        profile.nickname,
                        color = SystemBlue,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                    )
                    profile.publicPlayerId?.takeIf(String::isNotBlank)?.let { id ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "#$id",
                            color = SecondaryText,
                            fontSize = 14.sp,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }
                if (venue.isNotEmpty()) {
                    Text(
                        venue,
                        color = SecondaryText,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                val qq = profile.qqNumber?.takeIf(String::isNotBlank)
                if (qq != null) {
                    Text(
                        "QQ 号 $qq",
                        color = SecondaryText,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (status != null) {
                    Text(
                        status,
                        color = SecondaryText,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * One settings section as maimaid's settings page draws it: a Miuix [SmallTitle] above a
 * [Card] whose [ArrowPreference] and [SwitchPreference] rows sit edge to edge, without rules.
 * The page already pads its content by 12 dp, so the 4 dp here gives the card the 16 dp margin
 * and the title the 28 dp margin both apps use.
 */
@Composable
private fun ProfileSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        SmallTitle(
            text = title,
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            cornerRadius = 14.dp,
            insideMargin = PaddingValues(0.dp),
            content = content,
        )
    }
}

/** A row that opens another page or dialog: its value is at the end, before the arrow. */
@Composable
private fun ProfileValueRow(
    title: String,
    value: String,
    notice: Boolean = false,
    onClick: () -> Unit,
) {
    ArrowPreference(
        title = title,
        endActions = {
            if (value.isNotEmpty())
                Text(
                    text = value,
                    style = MiuixTheme.textStyles.body2,
                    color = if (notice) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
        },
        onClick = onClick,
    )
}

/** A switch row with its explanation underneath, as the native [SwitchPreference]. */
@Composable
private fun ProfileSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    errorText: Boolean = false,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    SwitchPreference(
        checked = checked,
        onCheckedChange = onChange,
        title = title,
        summary = description,
        summaryColor = if (errorText) BasicComponentDefaults.summaryColor(Destructive) else BasicComponentDefaults.summaryColor(),
        enabled = enabled,
    )
}

/** 外观, between 当前机厅 and 应用详情: the current mode at the end, without an icon. */
@Composable
private fun AppearanceRow(callbacks: ProfileCallbacks) {
    ProfileValueRow("外观", "", onClick = callbacks.onAppearance)
}

/** The website's playerGenderLabel. */
fun genderWord(gender: String?): String = when (gender) {
    "MALE" -> "男"
    "FEMALE" -> "女"
    else -> "不愿透露"
}

/** The website's profilePreferenceText. */
fun preferenceWord(preference: String?): String = when (preference) {
    "SOLO" -> "单人游玩"
    "OPEN_TO_JOIN" -> "允许他人加入"
    else -> "每次询问"
}

/** The website's two choices of QQ visibility. */
fun qqVisibilityWord(visibility: String?): String? = when (visibility) {
    "PUBLIC_WEBSITE" -> "在所有设备上显示"
    "TERMINAL_ONLY" -> "仅现场终端显示"
    else -> null
}

/**
 * A4 (plan 第七章 7.1): the kept profile's card, that it has no account, and the three rows the
 * phone offers without one; nothing of the profile can be edited.
 */
@Composable
private fun KeptProfileContent(
    kept: com.abcccc.maimaiqueue.player.KeptProfile,
    venueName: String,
    updateAvailable: Boolean,
    callbacks: ProfileCallbacks
) {
    val profile = kept.profile
    val venue = kept.venue.name?.takeIf(String::isNotEmpty) ?: venueName
    ProfileHeaderCard(
        profile = profile,
        venue = venue,
        onEditAvatar = null,
        status = KEPT_ACCOUNT_LINE,
    )
    Text(
        KEPT_PROFILE_NOTE,
        color = SecondaryText,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(top = 12.dp).padding(horizontal = 4.dp)
    )
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 12.dp, bottom = 4.dp),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(0.dp),
    ) {
        ProfileValueRow("排队通知", notificationSummary(profile.notifications)) { callbacks.onEditRow(ProfileRow.NOTIFICATIONS) }
        ProfileValueRow(BIND_ACCOUNT, "", onClick = callbacks.onKeptBinding)
        BasicComponent(
            title = FORGET_KEPT,
            titleColor = BasicComponentDefaults.titleColor(color = Destructive),
            onClick = callbacks.onForgetKept,
        )
    }
    ProfileSection("机厅与系统") {
        ProfileValueRow("当前机厅", venue, onClick = callbacks.onVenue)
        AppearanceRow(callbacks)
        ProfileValueRow(
            "应用详情",
            if (updateAvailable) "发现新版本" else BuildConfig.VERSION_NAME,
            notice = updateAvailable,
            onClick = callbacks.onAppDetails,
        )
    }
}

/** A4's sentences (plan 第八章). */
const val KEPT_ACCOUNT_LINE = "玩家账户·未绑定"
const val KEPT_PROFILE_NOTE = "此设备已记住这份玩家资料。修改资料或更改登记前，需要先绑定玩家账户。"
const val FORGET_KEPT = "取消记住"

/** Under the notification settings of a kept profile, which are shown and not changed. */
const val KEPT_NOTIFICATIONS_NOTE = "绑定玩家账户后，可以在这里修改排队通知设置。"

/** Under 设置排队通知, as on the terminal and the website. */
const val NOTIFICATIONS_SUBTITLE = "排队通知会显示在移动端。开启网页推送后，也可以在网页端接收部分通知。"
const val NOTIFICATIONS_OFF_LINE = "关闭后，不会向这名玩家发送下列通知。"

/** 排队通知 on the row (design 4.6): “已开启：全部 4 项”, “已开启：N 项”, or “已关闭”. */
fun notificationSummary(settings: NotificationSettings): String {
    if (!settings.enabled) return "已关闭"
    val on = settings.kinds.size
    return if (on == NotificationKind.entries.size) "已开启：全部 $on 项" else "已开启：$on 项"
}

/** The four kinds, each with its line and its switch; under a main switch that is off they are grey. */
@Composable
fun NotificationKindRows(settings: NotificationSettings, enabled: Boolean = true, onChange: (NotificationKind, Boolean) -> Unit) {
    NotificationKind.entries.forEachIndexed { index, kind ->
        if (index > 0) RowDivider()
        SwitchRow(kind.title, kind.line, kind in settings.kinds, enabled = enabled && settings.enabled) { onChange(kind, it) }
    }
}
