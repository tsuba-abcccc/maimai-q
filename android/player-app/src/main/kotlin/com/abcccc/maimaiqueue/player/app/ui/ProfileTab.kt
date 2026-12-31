package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.QueueTextSize
import com.abcccc.maimaiqueue.phone.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import com.abcccc.maimaiqueue.playerColors
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.ActionColor
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.NotificationKind
import com.abcccc.maimaiqueue.player.NotificationSettings
import com.abcccc.maimaiqueue.player.PlayerAccount
import com.abcccc.maimaiqueue.player.PlayerProfile
import com.abcccc.maimaiqueue.player.VenueVisitVisibility
import com.abcccc.maimaiqueue.player.app.BuildConfig
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

// 玩家资料 (design 4.6, mockup P1, P1-b): the profile card, then five groups whose headings stand side
// by side (maintainer 2026-12-27: “希望层级清晰，最好彼此并列”): 资料与偏好, 通知与提醒, 隐私与权限,
// 账户与登录, 机厅与系统. Each word of a heading names rows that are under it, none repeats the page's
// title, and the same names serve the page signed in, with a kept profile and signed out. A switch saves when tapped and springs back with the reason when the
// save fails (design 4.6). The list is drawn with Miuix's own SmallTitle, Card and preference rows,
// as maimaid's settings page (maintainer 2026-12-23).

/** What the tab's switches and rows do. */
class ProfileCallbacks(
    val onSignIn: () -> Unit,
    val onEditRow: (ProfileRow) -> Unit,
    val onRemindersChange: (Boolean) -> Unit,
    val onPrivacyChange: (field: String, value: Boolean) -> Unit,
    val onVenueVisitVisibilityChange: (VenueVisitVisibility) -> Unit,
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
    avatarError: String,
    updateAvailable: Boolean,
    callbacks: ProfileCallbacks,
    /** The profile this phone keeps without an account (1.4.0): A4 instead of 登录玩家账户. */
    keptProfile: com.abcccc.maimaiqueue.player.KeptProfile? = null
) {
    TestNoticeBox()
    if (account == null && keptProfile != null) {
        KeptProfileContent(keptProfile, venueName, remindersEnabled, remindersError, updateAvailable, callbacks)
        return
    }
    if (account == null) {
        ProfileSection(ACCOUNT_SECTION) {
            ListRow("登录玩家账户", arrow = true, onClick = callbacks.onSignIn)
        }
        SystemSection(venueName, updateAvailable, callbacks)
        return
    }
    val profile = account.profile
    ProfileHeaderCard(
        profile = profile,
        venue = account.venue.name?.takeIf(String::isNotEmpty) ?: venueName,
        onEditAvatar = callbacks.onAvatar,
        avatarError = avatarError,
    )
    ProfileSection("资料与偏好") {
        FormValueRow("昵称和性别", "${profile.nickname}·${genderWord(profile.gender)}") { callbacks.onEditRow(ProfileRow.NICKNAME_GENDER) }
        FormValueRow("QQ 号", listOfNotNull(profile.qqNumber, qqVisibilityWord(profile.qqVisibility)).joinToString("·")) {
            callbacks.onEditRow(ProfileRow.QQ)
        }
        FormValueRow("默认游玩偏好", preferenceWord(profile.defaultPreference)) { callbacks.onEditRow(ProfileRow.DEFAULT_PREFERENCE) }
    }
    NotificationSection(profile, remindersEnabled, remindersError, callbacks)
    ProfileSection("隐私与权限") {
        var expanded by remember(profile.profileId) { mutableStateOf(false) }
        val current = profile.venueVisitVisibility
        ListRow(
            title = "公开机厅到访情况",
            value = when (current) {
                VenueVisitVisibility.PRIVATE -> "不公开"
                VenueVisitVisibility.FREQUENT -> "最近 30 天到访的机厅"
                VenueVisitVisibility.FULL -> "完整机厅使用情况"
            },
            endActions = { Chevron(Modifier.rotate(if (expanded) 90f else 0f)) },
            onClick = { expanded = !expanded }
        )
        if (expanded) {
            Column(Modifier.padding(start = 16.dp).selectableGroup()) {
                fun select(value: VenueVisitVisibility) {
                    expanded = false
                    if (value != current) callbacks.onVenueVisitVisibilityChange(value)
                }
                ChoiceRow(
                    selected = current == VenueVisitVisibility.PRIVATE,
                    title = "不公开", summary = "现场终端不显示机厅使用记录，管理员仍可查看。",
                    onClick = { select(VenueVisitVisibility.PRIVATE) }
                )
                ChoiceRow(
                    selected = current == VenueVisitVisibility.FREQUENT,
                    title = "仅公开最近 30 天到访的机厅", summary = "按到访次数排序，不显示次数和时间。",
                    onClick = { select(VenueVisitVisibility.FREQUENT) }
                )
                ChoiceRow(
                    selected = current == VenueVisitVisibility.FULL,
                    title = "公开完整机厅使用情况", summary = "显示有使用记录的机厅、累计使用次数和最近到访时间。",
                    onClick = { select(VenueVisitVisibility.FULL) }
                )
            }
        }
        FormSwitchRow("允许现场终端编辑资料", "关闭后，在现场终端编辑资料前，须由本人扫码认证。如需修改 QQ 号，请在移动设备上登录玩家账户。", profile.terminalEditingAllowed) {
            callbacks.onPrivacyChange("terminal_editing_allowed", it)
        }
        // 终端操作前扫码认证 (1.4.0): shown where the server knows the switch.
        profile.terminalOperationAllowed?.let { allowed ->
            FormSwitchRow(
                "允许现场终端操作登记",
                "关闭后，在现场终端更改游玩偏好、转至其他机台、延后游玩或退出排队前，须由本人扫码认证，固定组合中的任一名玩家均可认证。现场终端无法连接服务端时，仍可直接操作登记。",
                allowed
            ) {
                callbacks.onPrivacyChange("terminal_operation_allowed", it)
            }
        }
    }
    if (privacyError.isNotEmpty()) FormHelp(privacyError, error = true)
    ProfileSection(ACCOUNT_SECTION) {
        FormValueRow("修改密码", "", onClick = callbacks.onChangePassword)
        ListRow(title = "退出登录", titleColor = Destructive, onClick = callbacks.onSignOut)
    }
    FormHelp("网页端与移动端使用同一个玩家账户。")
    SystemSection(account.venue.name?.takeIf(String::isNotEmpty) ?: venueName, updateAvailable, callbacks)
}

private const val ACCOUNT_SECTION = "账户与登录"

/** 通知与提醒: which notifications there are, and whether this phone reminds; the same two rows with and without an account. */
@Composable
private fun NotificationSection(profile: PlayerProfile, remindersEnabled: Boolean, remindersError: String, callbacks: ProfileCallbacks) {
    ProfileSection("通知与提醒") {
        FormValueRow("排队通知", notificationSummary(profile.notifications)) { callbacks.onEditRow(ProfileRow.NOTIFICATIONS) }
        FormSwitchRow(
            "排队期间在这台手机上提醒",
            remindersError.ifEmpty { "在现场终端创建的登记，打开一次移动端后开始提醒。" },
            remindersEnabled,
            errorText = remindersError.isNotEmpty(),
            onChange = callbacks.onRemindersChange
        )
    }
}

/** 机厅与系统, named as the website's page and the terminal's. */
@Composable
private fun SystemSection(venue: String, updateAvailable: Boolean, callbacks: ProfileCallbacks) {
    ProfileSection("机厅与系统") {
        FormValueRow("当前机厅", venue, onClick = callbacks.onVenue)
        AppearanceRow(callbacks)
        FormValueRow(
            "应用详情",
            if (updateAvailable) "发现新版本" else BuildConfig.VERSION_NAME,
            notice = updateAvailable,
            onClick = callbacks.onAppDetails,
        )
    }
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
    /** Why the picture was not changed, under the card it is on. */
    avatarError: String = "",
) {
    Card(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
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
                            .clip(CircleShape).background(ActionColor)
                            .clickable(onClickLabel = "修改头像", onClick = onEditAvatar),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = playerColors.onPrimary,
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
                        color = PrimaryText,
                        fontSize = QueueTextSize.SectionTitle,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                    )
                    profile.publicPlayerId?.takeIf(String::isNotBlank)?.let { id ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "#$id",
                            color = SecondaryText,
                            fontSize = QueueTextSize.Body,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }
                if (venue.isNotEmpty()) {
                    Text(
                        venue,
                        color = SecondaryText,
                        fontSize = QueueTextSize.Caption,
                        lineHeight = playerTextStyles.body1.lineHeight,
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
                        fontSize = QueueTextSize.Caption,
                        lineHeight = playerTextStyles.body1.lineHeight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (status != null) {
                    Text(
                        status,
                        color = SecondaryText,
                        fontSize = QueueTextSize.Caption,
                        lineHeight = playerTextStyles.body1.lineHeight,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
    if (avatarError.isNotEmpty()) FormHelp(avatarError, error = true)
}

@Composable
private fun ProfileSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    FormTitle(title)
    FormCard(content = content)
}

/** Display experiments are local to this device. */
@Composable
private fun AppearanceRow(callbacks: ProfileCallbacks) {
    FormValueRow("实验性功能", if (LocalAppearance.current.enabled) "已开启" else "已关闭", onClick = callbacks.onAppearance)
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
    remindersEnabled: Boolean,
    remindersError: String,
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
        fontSize = QueueTextSize.Caption,
        lineHeight = playerTextStyles.body1.lineHeight,
        modifier = Modifier.padding(top = 12.dp).padding(horizontal = TitleInset)
    )
    NotificationSection(profile, remindersEnabled, remindersError, callbacks)
    ProfileSection(ACCOUNT_SECTION) {
        FormValueRow(BIND_ACCOUNT, "", onClick = callbacks.onKeptBinding)
        ListRow(title = FORGET_KEPT, titleColor = Destructive, onClick = callbacks.onForgetKept)
    }
    SystemSection(venue, updateAvailable, callbacks)
}

/** A4's sentences (plan 第八章). */
const val KEPT_ACCOUNT_LINE = "玩家账户·未绑定"
const val KEPT_PROFILE_NOTE = "此设备已记住这份玩家资料。修改资料或更改登记前，需要先绑定玩家账户。"
const val FORGET_KEPT = "取消记住"

/** Under the notification settings of a kept profile, which are shown and not changed. */
const val KEPT_NOTIFICATIONS_NOTE = "绑定玩家账户后，可以在这里修改排队通知设置。"

/** Under 设置排队通知, as on the terminal and the website. */
const val NOTIFICATIONS_SUBTITLE = "排队通知会显示在移动端。开启网页推送后，也可以在网页端接收这些通知。"

/** 排队通知 on the row (design 4.6): “已开启：全部 4 项”, “已开启：N 项”, or “已关闭”. */
fun notificationSummary(settings: NotificationSettings): String {
    if (!settings.enabled) return "已关闭"
    val on = settings.kinds.size
    return if (on == NotificationKind.entries.size) "已开启：全部 $on 项" else "已开启：$on 项"
}
