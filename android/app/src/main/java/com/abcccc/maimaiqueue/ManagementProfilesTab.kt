package com.abcccc.maimaiqueue

import androidx.compose.foundation.Image
import com.abcccc.maimaiqueue.phone.SheetActions
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.BannerKind
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.DetailRow
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.HeaderButton
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.PageGutter
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.RadioRow
import com.abcccc.maimaiqueue.phone.RowChevron
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetNotice
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTitle
import com.abcccc.maimaiqueue.phone.SwitchRow
import com.abcccc.maimaiqueue.phone.TabPageHeader

// 玩家资料库 of the management app (docs/plans/management-redesign-2026-12.md, 三 玩家资料库;
// mockup m_profiles and m_profile_page): one row a profile with a search at the top; a profile
// opens on a full page laid out as the player app's 玩家资料, and every row of it opens its own
// page that saves only that change. The two switches save when tapped. Each change goes to the
// terminal (state.track), except the password, which the server changes itself (state.direct).

/** Field names of [ManagementPage.ProfileField]. */
private const val MANAGEMENT_PROFILE_FIELD_NICKNAME = "nickname"
private const val MANAGEMENT_PROFILE_FIELD_QQ = "qq"
private const val MANAGEMENT_PROFILE_FIELD_PREFERENCE = "preference"
private const val MANAGEMENT_PROFILE_FIELD_PASSWORD = "password"

private const val PROFILE_EDIT_OPERATION = "编辑玩家资料"
private const val PROFILE_EDITED = "玩家资料已修改。"

/** The tab 玩家资料库: 30 title, search, the profiles last changed first, pull to refresh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManagementProfilesTab(state: ManagementState) {
    val overview = state.overview
    val profiles = overview?.profiles.orEmpty()
    var query by rememberSaveable { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }
    val normalizedQuery = query.trim().lowercase()
    // 按最近更新排序 as of the moment the list was first read, the search typed or the list pulled
    // to refresh, as the terminal's 玩家资料库 keeps the order it was opened with
    // (playerProfilesInOpenedOrder): an edit makes a profile the last changed, and its row would
    // otherwise jump to the top under the finger (2026-12-13 end-to-end run). Saved state, so the
    // order also stays while a profile's page covers the tab and after coming back from an edit.
    var orderGeneration by rememberSaveable { mutableStateOf(0) }
    val openedOrder = rememberSaveable(normalizedQuery, orderGeneration, profiles.isEmpty()) {
        ArrayList(profiles.sortedByDescending { it.updatedAtMillis }.map { it.id })
    }
    // 上次加入排队 counts from when the list was read (log categories 五).
    val listedAtMillis = remember(profiles) { System.currentTimeMillis() }
    val shown = remember(profiles, normalizedQuery, openedOrder) {
        managementProfilesInOpenedOrder(profiles, openedOrder).filter { profile ->
            normalizedQuery.isEmpty() ||
                listOfNotNull(profile.nickname, profile.publicPlayerId, profile.qqNumber)
                    .any { it.lowercase().contains(normalizedQuery) }
        }
    }
    val readsContact = overview?.capabilities?.profileReadPrivate ?: true
    Box(Modifier.fillMaxSize().background(PageBackground).statusBarsPadding()) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (state.configured) {
                    refreshing = true
                    state.refresh {
                        refreshing = false
                        // Pulled on purpose: the rows may take the current order.
                        orderGeneration += 1
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = PageGutter)) {
                item(key = "header") {
                    Column(Modifier.fillMaxWidth()) {
                        // C4 of management-additions: 创建玩家资料 on the right, as 创建登记 on 排队登记.
                        TabPageHeader("玩家资料库", OperationIcon.PROFILE_LIBRARY) {
                            val createReason = overview?.let { managementAdditionReason(it.capabilities.profileCreate) }
                            HeaderButton(
                                "创建玩家资料",
                                enabled = overview != null && overview.capabilities.profileEditAll && createReason == null,
                                icon = ManagementQueuePlusIcon,
                                secondary = true
                            ) {
                                when {
                                    overview == null || !overview.capabilities.profileEditAll -> Unit
                                    // A terminal that does not create profiles yet: grey, and a tap says why.
                                    createReason != null -> state.fail(createReason, "暂不能创建玩家资料")
                                    else -> state.open(ManagementPage.CreateProfile)
                                }
                            }
                        }
                        VenuePickerLink(state)
                        if (overview != null && profiles.isNotEmpty()) {
                            ProfileSearchField(query, onChange = { query = it })
                            Text(
                                if (normalizedQuery.isEmpty()) "共 ${profiles.size} 份·按最近更新排序" else "找到 ${shown.size} 份·按最近更新排序",
                                color = TertiaryText,
                                fontSize = QueueTextSize.Caption,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }
                when {
                    overview == null && state.loading -> item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 80.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = SystemBlue, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                        }
                    }
                    profiles.isEmpty() -> item(key = "empty") { ProfilesEmptyLine("暂无玩家资料") }
                    shown.isEmpty() -> item(key = "none") { ProfilesEmptyLine("没有匹配的玩家资料") }
                    else -> {
                        item(key = "gap") { Spacer(Modifier.height(10.dp)) }
                        itemsIndexed(shown, key = { _, profile -> profile.id }) { index, profile ->
                            ProfileListRow(
                                profile = profile,
                                first = index == 0,
                                last = index == shown.lastIndex,
                                endpoint = state.endpoint,
                                readsContact = readsContact,
                                nowMillis = listedAtMillis,
                                onClick = { state.open(ManagementPage.Profile(profile.id)) }
                            )
                        }
                    }
                }
                item(key = "end") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

/** The page of one profile (mockup m_profile_page), laid out as the player app's 玩家资料. */
@Composable
internal fun ManagementProfilePage(state: ManagementState, profileId: String) {
    val overview = state.overview
    val profile = overview?.profiles?.firstOrNull { it.id == profileId }
    if (profile == null) {
        ProfileGonePage(state)
        return
    }
    val capabilities = overview.capabilities
    val pending = state.isPending(profile.id)
    val editable = capabilities.profileEditAll && !pending
    val deleteReason = overview.takeoverReason(capabilities.profileDelete)
    val deletable = deleteReason == null && !pending
    var deleteVisible by remember { mutableStateOf(false) }
    var signOutVisible by remember { mutableStateOf(false) }
    var unbindVisible by remember { mutableStateOf(false) }
    var forgetVisible by remember { mutableStateOf(false) }
    // What a switch was set to while the terminal is waited for and the data read again after
    // it, so that it does not spring back meanwhile; the profile's own value otherwise.
    var venueVisitVisibilityRequested by remember(profile.id, profile.venueVisitVisibility) { mutableStateOf<VenueVisitVisibility?>(null) }
    var editingRequested by remember(profile.id, profile.terminalEditingAllowed) { mutableStateOf<Boolean?>(null) }
    // 允许操作现场队列 (玩家操作现场队列, 1.4.0): the same list as 不允许操作的玩家 in 设置, done by the server.
    var queueActionsRequested by remember(profile.id, profile.playerQueueActionsBlocked) { mutableStateOf<Boolean?>(null) }
    // A refused change shows the profile's own value again; a done one is replaced by the read
    // data when it arrives (the remember keys above).
    LaunchedEffect(state.banner) {
        if (state.banner?.kind == BannerKind.FAILURE) {
            venueVisitVisibilityRequested = null
            editingRequested = null
            queueActionsRequested = null
        }
    }
    val venueVisitVisibilityShown = venueVisitVisibilityRequested ?: profile.venueVisitVisibility
    val editingShown = editingRequested ?: profile.terminalEditingAllowed

    FullPage(title = "", onBack = { state.back() }) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ProfileAvatar(profile, state.endpoint, 72.dp, 28)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    profile.nickname,
                    color = PrimaryText,
                    fontSize = QueueTextSize.CardTitle,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false).alignByBaseline()
                )
                GenderMark(profile.gender, QueueTextSize.CardTitle)
            }
            if (profile.publicPlayerId != null) Text(
                "玩家编号 ${profile.publicPlayerId}",
                color = SecondaryText,
                fontSize = QueueTextSize.Caption,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        fun openField(field: String) = state.open(ManagementPage.ProfileField(profile.id, field))

        if (state.directory != null) {
            if ((state.directory?.venues?.size ?: 0) > 1) {
                com.abcccc.maimaiqueue.phone.PageNote("所有机厅共用这份玩家资料。修改或删除资料会影响所有机厅。")
            }
            RowGroup {
                ProfileDetailRow("机厅使用情况", "", true) {
                    state.open(ManagementPage.Usage(profile.id, profile.nickname))
                }
            }
        }
        SectionLabel("资料与偏好")
        RowGroup {
            ProfileDetailRow("昵称和性别", "${profile.nickname}·${profileGenderWord(profile.gender)}", editable) {
                openField(MANAGEMENT_PROFILE_FIELD_NICKNAME)
            }
            RowDivider()
            ProfileDetailRow(
                "QQ 号",
                listOfNotNull(profile.qqNumber ?: "未填写", profileQqVisibilityWord(profile.qqVisibility)).joinToString("·"),
                editable
            ) { openField(MANAGEMENT_PROFILE_FIELD_QQ) }
            RowDivider()
            ProfileDetailRow("默认游玩偏好", profilePreferenceWord(profile.defaultPreference), editable) {
                openField(MANAGEMENT_PROFILE_FIELD_PREFERENCE)
            }
        }

        // These settings only apply to a profile with a player account (2026-12-13 end-to-end run):
        // an unbound profile can always be edited on the terminal (canEditOnTerminal), and the
        // server keeps its visited venues public, so neither switch could change there. Each
        // switch sends only its own field (submitProfile sends the fields that changed).
        if (profile.webAccountBound) {
            SectionLabel("隐私与权限")
            var expanded by remember(profile.id) { mutableStateOf(false) }
            val current = when (venueVisitVisibilityShown) {
                VenueVisitVisibility.PRIVATE -> "不公开"
                VenueVisitVisibility.FREQUENT -> "最近 30 天到访的机厅"
                VenueVisitVisibility.FULL -> "完整机厅使用情况"
            }
            RowGroup {
                ProfileDetailRow("公开机厅到访情况", current, editable, expanded = expanded) { expanded = !expanded }
            }
            if (expanded) {
                fun select(value: VenueVisitVisibility) {
                    expanded = false
                    if (value == venueVisitVisibilityShown) return
                    venueVisitVisibilityRequested = value
                    submitProfile(state, profile, profile.copy(venueVisitVisibility = value))
                }
                RowGroup {
                    RadioRow(venueVisitVisibilityShown == VenueVisitVisibility.PRIVATE, "不公开", "现场终端不显示机厅使用记录，管理员仍可查看。", enabled = editable) {
                        select(VenueVisitVisibility.PRIVATE)
                    }
                    RowDivider()
                    RadioRow(venueVisitVisibilityShown == VenueVisitVisibility.FREQUENT, "仅公开最近 30 天到访的机厅", "按到访次数排序，不显示次数和时间。", enabled = editable) {
                        select(VenueVisitVisibility.FREQUENT)
                    }
                    RowDivider()
                    RadioRow(venueVisitVisibilityShown == VenueVisitVisibility.FULL, "公开完整机厅使用情况", "显示有使用记录的机厅、累计使用次数和最近到访时间。", enabled = editable) {
                        select(VenueVisitVisibility.FULL)
                    }
                }
            }
            RowGroup {
                SwitchRow(
                    "允许现场终端编辑资料",
                    "关闭后，在现场终端编辑这份资料前，须由玩家本人扫码认证；玩家本人和管理端可以直接修改。",
                    editingShown,
                    enabled = editable
                ) { value ->
                    editingRequested = value
                    submitProfile(state, profile, profile.copy(terminalEditingAllowed = value))
                }
            }

            // C5 of management-additions: 修改密码, then the two new rows.
            SectionLabel("账户与登录")
            RowGroup {
                ProfileDetailRow("修改密码", "", capabilities.profileResetPassword && !pending) {
                    openField(MANAGEMENT_PROFILE_FIELD_PASSWORD)
                }
                RowDivider()
                // Grey where the server or the terminal cannot do it yet, still tappable to say why.
                val signOutReason = managementAdditionReason(capabilities.playerAccountSignOut)
                if (signOutReason != null && capabilities.profileResetPassword && !pending) {
                    ManagementStatusDetailRow("在所有设备上退出登录", "", enabled = false) {
                        state.fail(signOutReason, "暂不能在所有设备上退出登录")
                    }
                } else {
                    // C5: how many devices the account is signed in on, as the green banner counts them.
                    val devices = profile.accountSessionCount?.takeIf { it > 0 }?.let { "$it 台设备" }.orEmpty()
                    ProfileDetailRow("在所有设备上退出登录", devices, capabilities.profileResetPassword && !pending) {
                        signOutVisible = true
                    }
                }
                RowDivider()
                // Hidden where the server does not keep the list.
                profile.playerQueueActionsBlocked?.let { blocked ->
                    SwitchRow(
                        PLAYER_QUEUE_ACTIONS_PROFILE_SWITCH,
                        PLAYER_QUEUE_ACTIONS_PROFILE_SWITCH_TEXT,
                        queueActionsRequested ?: !blocked,
                        enabled = !state.serverUnreachable
                    ) { allowed ->
                        queueActionsRequested = allowed
                        state.setPlayerQueueActionsBlocked(profile.id, profile.nickname, blocked = !allowed)
                    }
                    RowDivider()
                }
                val unbindReason = managementAdditionReason(capabilities.playerAccountUnbind)
                val unbindable = capabilities.profileEditAll && !pending
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .clickable(enabled = unbindable) {
                            if (unbindReason != null) state.fail(unbindReason, "暂不能解除玩家账户绑定") else unbindVisible = true
                        }
                        .padding(start = 14.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "解除玩家账户绑定",
                        color = if (unbindable && unbindReason == null) Destructive else TertiaryText,
                        fontSize = QueueTextSize.Control,
                        modifier = Modifier.weight(1f)
                    )
                    RowChevron(18.dp)
                }
            }
        } else {
            // 在此设备上记住这份资料 (1.4.0): devices keep this profile without an account. Shown
            // only while some do, from a server that counts them.
            val keptOn = profile.memoryDeviceCount ?: 0
            if (keptOn > 0) {
                RowGroup {
                    ProfileDetailRow("在所有设备上取消记住", "$keptOn 台设备", capabilities.profileResetPassword && !pending) {
                        forgetVisible = true
                    }
                }
                PageNote(
                    "当前有 $keptOn 台设备记住了这份玩家资料。取消后，这些设备上的“我的排队”将不再显示这份资料的登记，也不再接收这份资料的排队通知。",
                    top = 6.dp
                )
            }
        }

        RowGroup {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = deletable) { deleteVisible = true },
                contentAlignment = Alignment.Center
            ) {
                Text("删除玩家资料", color = if (deletable) Destructive else TertiaryText, fontSize = QueueTextSize.Control)
            }
        }
        deleteReason?.let { PageNote(it) }
        Spacer(Modifier.height(8.dp))
    }

    if (deleteVisible) {
        AppSheet(onDismiss = { deleteVisible = false }) {
            SheetTitle("删除玩家资料？")
            SheetText("确认后，“${profile.nickname}”的玩家资料会被删除，玩家账户和现有登录会话也会失效。这份资料仍有登记在排队时，现场终端会拒绝删除。")
            SheetNotice("此操作无法撤销。", danger = true)
            SheetActions(
                confirmText = "删除玩家资料",
                enabled = deletable,
                disabledReason = deleteReason,
                onConfirm = {
                deleteVisible = false
                state.track(
                    ManagementOperationLabel("删除玩家资料", profile.nickname, "玩家资料已删除，玩家账户和现有会话已失效。"),
                    setOf(profile.id),
                    onDone = { closeProfilePages(state, profile.id) }
                ) { api ->
                    api.deleteProfile(
                        profileId = profile.id,
                        expectedProfileRevision = profile.profileRevision,
                        expectedUpdatedAtMillis = profile.updatedAtMillis
                    )
                }
            },
                onCancel = { deleteVisible = false },
                danger = true
            )
        }
    }

    if (signOutVisible) {
        AppSheet(onDismiss = { signOutVisible = false }) {
            SheetTitle("在所有设备上退出登录？")
            SheetText("确认后，“${profile.nickname}”在所有设备上的登录状态将立即失效。")
            SheetActions(
                confirmText = "在所有设备上退出登录",
                onConfirm = {
                signOutVisible = false
                // Done by the server alone: green at once.
                state.direct(
                    ManagementOperationLabel("在所有设备上退出登录", profile.nickname, "已在所有设备上退出登录。")
                ) { api ->
                    val count = api.signOutEverywhere(profile.id)
                    joinDetail(profile.nickname, count?.let { "$it 台设备" }.orEmpty())
                }
            },
                onCancel = { signOutVisible = false }
            )
        }
    }

    if (forgetVisible) {
        AppSheet(onDismiss = { forgetVisible = false }) {
            SheetTitle("在所有设备上取消记住这份玩家资料？")
            SheetText("确认后，记住“${profile.nickname}”这份玩家资料的设备会立即取消记住。玩家资料和登记不受影响。")
            SheetActions(
                confirmText = "在所有设备上取消记住",
                onConfirm = {
                forgetVisible = false
                // Done by the server alone: green at once.
                state.direct(
                    ManagementOperationLabel("在所有设备上取消记住", profile.nickname, "已在所有设备上取消记住这份玩家资料。")
                ) { api ->
                    val count = api.forgetProfileEverywhere(profile.id)
                    joinDetail(profile.nickname, count?.let { "$it 台设备" }.orEmpty())
                }
            },
                onCancel = { forgetVisible = false }
            )
        }
    }

    if (unbindVisible) {
        AppSheet(onDismiss = { unbindVisible = false }) {
            SheetTitle("解除玩家账户绑定？")
            SheetText("确认后，“${profile.nickname}”的玩家资料会保留为本地玩家资料，玩家账户和现有登录会话会失效。")
            SheetActions(
                confirmText = "解除玩家账户绑定",
                onConfirm = {
                unbindVisible = false
                state.track(
                    ManagementOperationLabel("解除玩家账户绑定", profile.nickname, "玩家账户绑定已解除。"),
                    setOf(profile.id)
                ) { api -> api.unbindPlayerAccount(profile.id) }
            },
                onCancel = { unbindVisible = false },
                danger = true
            )
        }
    }
}

/**
 * The page of one row of a profile ([field]: nickname, qq, preference or password), with its own
 * button at the bottom that sends only this change.
 */
@Composable
internal fun ManagementProfileFieldPage(state: ManagementState, profileId: String, field: String) {
    val profile = state.overview?.profiles?.firstOrNull { it.id == profileId }
    if (profile == null) {
        ProfileGonePage(state)
        return
    }
    val thisPage = ManagementPage.ProfileField(profileId, field)
    val leave = { if (state.pages.lastOrNull() == thisPage) state.back() }
    val pending = state.isPending(profile.id)
    when (field) {
        MANAGEMENT_PROFILE_FIELD_NICKNAME -> ProfileNicknamePage(state, profile, pending, leave)
        MANAGEMENT_PROFILE_FIELD_QQ -> ProfileQqPage(state, profile, pending, leave)
        MANAGEMENT_PROFILE_FIELD_PREFERENCE -> ProfilePreferencePage(state, profile, pending, leave)
        MANAGEMENT_PROFILE_FIELD_PASSWORD -> ProfilePasswordPage(state, profile, leave)
        else -> FullPage(title = "", onBack = { state.back() }) {}
    }
}

@Composable
private fun ProfileNicknamePage(state: ManagementState, profile: ManagementProfile, pending: Boolean, leave: () -> Unit) {
    var nickname by remember(profile.id) { mutableStateOf(profile.nickname) }
    var gender by remember(profile.id) { mutableStateOf(profile.gender) }
    var error by remember(profile.id) { mutableStateOf("") }
    FullPage(
        title = "填写昵称和性别",
        subtitle = "昵称会显示在排队登记中，性别会显示在登记详情中。",
        onBack = { state.back() },
        bottom = {
            ProfileFieldSaveButton(pending, changed = nickname.trim() != profile.nickname.trim() || gender != profile.gender) {
                val trimmed = nickname.trim()
                when {
                    trimmed.isEmpty() -> error = "请填写昵称。"
                    trimmed == profile.nickname && gender == profile.gender -> leave()
                    else -> submitProfile(state, profile, profile.copy(nickname = trimmed, gender = gender), leave)
                }
            }
        }
    ) {
        SectionLabel("昵称")
        InputField(
            value = nickname,
            onValueChange = {
                nickname = it.profileCutCodePoints(18)
                error = ""
            },
            placeholder = "输入现场容易辨认的昵称",
            error = error.isNotEmpty()
        )
        FieldHelp(error.ifEmpty { "最多 18 个字符。" }, error = error.isNotEmpty())
        SectionLabel("性别")
        ProfileGenderCells(gender) { gender = it }
    }
}

/**
 * C5 of management-additions: the QQ number and its 显示范围 on one page, as the terminal's 填写 QQ 号
 * (the number was read-only before). Only what changed is sent; the terminal applies its rules
 * and refuses a number another profile holds.
 */
@Composable
private fun ProfileQqPage(state: ManagementState, profile: ManagementProfile, pending: Boolean, leave: () -> Unit) {
    val savedQq = profile.qqNumber.orEmpty()
    var qq by remember(profile.id) { mutableStateOf(savedQq) }
    var visibility by remember(profile.id) { mutableStateOf(profile.qqVisibility) }
    var checked by remember(profile.id) { mutableStateOf(false) }
    val others = state.overview?.profiles.orEmpty().filter { it.id != profile.id }
    // The terminal's rule (managementQqChangeRejection): a profile with a player account changes
    // its QQ number in the player account only; its visibility can still be changed here.
    val qqEditable = !profile.webAccountBound && state.overview?.capabilities?.profileQqEdit == true
    val problem = if (qqEditable) managementQqProblem(qq, others, required = savedQq.isNotEmpty()) else null
    val changed = qq.trim() != savedQq || visibility != profile.qqVisibility
    FullPage(
        title = "填写 QQ 号",
        subtitle = if (profile.webAccountBound) {
            "QQ 号用于登录玩家账户，也会显示在登记详情中，供现场联系。"
        } else {
            "QQ 号会显示在登记详情中，供现场联系。"
        },
        onBack = { state.back() },
        bottom = {
            ProfileFieldSaveButton(pending, changed = changed) {
                checked = true
                if (problem != null) return@ProfileFieldSaveButton
                val newQq = qq.trim().takeIf { it != savedQq }
                val newVisibility = visibility.takeIf { it != profile.qqVisibility }
                if (newQq == null && newVisibility == null) {
                    leave()
                    return@ProfileFieldSaveButton
                }
                state.track(ManagementOperationLabel(PROFILE_EDIT_OPERATION, profile.nickname, PROFILE_EDITED), setOf(profile.id), leave) { api ->
                    api.updateProfileQq(profile.id, newQq, newVisibility)
                }
            }
        }
    ) {
        SectionLabel("QQ 号")
        InputField(
            value = qq,
            onValueChange = {
                qq = managementQqDigits(it)
                checked = false
            },
            placeholder = "输入 QQ 号",
            error = checked && problem != null,
            keyboardType = KeyboardType.Number,
            enabled = qqEditable
        )
        val shownProblem = problem?.takeIf { checked || it == MANAGEMENT_QQ_TAKEN }
        when {
            profile.webAccountBound -> "这份资料已绑定玩家账户，QQ 号只能由玩家在移动设备上登录玩家账户后修改。"
            // A terminal that cannot change QQ numbers yet; 显示范围 still can be changed.
            !qqEditable -> MANAGEMENT_TERMINAL_NOT_UPDATED
            else -> shownProblem
        }?.let { FieldHelp(it, error = shownProblem != null) }
        SectionLabel("QQ 显示范围")
        RowGroup {
            RadioRow(visibility == "TERMINAL_ONLY", "仅现场终端显示", null) { visibility = "TERMINAL_ONLY" }
            RowDivider(48.dp)
            RadioRow(visibility == "PUBLIC_WEBSITE", "在所有设备上显示", null) {
                visibility = "PUBLIC_WEBSITE"
            }
        }
    }
}

internal const val MANAGEMENT_QQ_TAKEN = "这个 QQ 已绑定另一份玩家资料。"

/**
 * What is wrong with [qq], in the terminal's words (profile setup's contactProblem); null when it
 * can be saved. [required]: an empty number is refused (a new profile, or one that had a number).
 * [others] are the other profiles, to catch a number another holds before the terminal does.
 */
internal fun managementQqProblem(qq: String, others: List<ManagementProfile>, required: Boolean): String? {
    val number = qq.trim()
    return when {
        number.isEmpty() -> if (required) "请输入 QQ 号。" else null
        number.length !in 5..12 || !number.all { it in '0'..'9' } -> "QQ 号应为 5 至 12 位数字。"
        others.any { it.qqNumber?.trim() == number } -> MANAGEMENT_QQ_TAKEN
        else -> null
    }
}

@Composable
private fun ProfilePreferencePage(state: ManagementState, profile: ManagementProfile, pending: Boolean, leave: () -> Unit) {
    var preference by remember(profile.id) { mutableStateOf(profile.defaultPreference) }
    FullPage(
        title = "选择默认游玩偏好",
        subtitle = "已有登记的本次游玩偏好不会改变。",
        onBack = { state.back() },
        bottom = {
            ProfileFieldSaveButton(pending, changed = preference != profile.defaultPreference) {
                if (preference == profile.defaultPreference) leave()
                else submitProfile(state, profile, profile.copy(defaultPreference = preference), leave)
            }
        }
    ) {
        RowGroup(top = 16.dp) {
            RadioRow(preference == "SOLO", "单人游玩", "创建的登记将独自占用一个等待位置。") { preference = "SOLO" }
            RowDivider(48.dp)
            RadioRow(preference == "OPEN_TO_JOIN", "允许他人加入", "创建的登记接受系统分配的共同游玩，以缩短等待时间。") {
                preference = "OPEN_TO_JOIN"
            }
            RowDivider(48.dp)
            RadioRow(preference == "ASK_EVERY_TIME", "每次询问", "每次创建登记时，再选择本次游玩偏好。") { preference = "ASK_EVERY_TIME" }
        }
    }
}

@Composable
private fun ProfilePasswordPage(state: ManagementState, profile: ManagementProfile, leave: () -> Unit) {
    var password by remember(profile.id) { mutableStateOf("") }
    var confirmation by remember(profile.id) { mutableStateOf("") }
    var error by remember(profile.id) { mutableStateOf("") }
    var submitting by remember(profile.id) { mutableStateOf(false) }
    FullPage(
        title = "修改密码",
        subtitle = "修改密码后，这名玩家在所有设备上的登录状态将立即失效。",
        onBack = { state.back() },
        bottom = {
            BarButton(
                if (submitting) "正在修改" else "修改密码",
                onClick = {
                    if (password != confirmation) {
                        error = "两次输入的密码不一致。"
                    } else {
                        submitting = true
                        state.direct(
                            ManagementOperationLabel("修改密码", profile.nickname, "玩家账户密码已修改。"),
                            onDone = leave,
                            // Not when the banner closes (it closes by itself after 10 seconds).
                            onFinished = { submitting = false }
                        ) { api -> api.updatePassword(profile.id, password, confirmation) }
                    }
                },
                enabled = !submitting && password.length >= 8 && confirmation.isNotEmpty()
            )
        }
    ) {
        SectionLabel("新密码")
        InputField(password, { password = it.take(128); error = "" }, placeholder = "至少 8 个字符", password = true, autoFocus = true)
        SectionLabel("再次输入新密码")
        InputField(confirmation, { confirmation = it.take(128); error = "" }, placeholder = "", error = error.isNotEmpty(), password = true)
        if (error.isNotEmpty()) FieldHelp(error, error = true)
    }
}

/**
 * 保存玩家资料 at the bottom of a page, 正在保存 while the terminal is waited for; grey until the
 * page differs from the saved profile ([changed]), as the 保存 of the settings pages.
 */
@Composable
private fun ProfileFieldSaveButton(pending: Boolean, changed: Boolean, onClick: () -> Unit) {
    BarButton(if (pending) "正在保存" else "保存玩家资料", onClick = onClick, enabled = !pending && changed)
}

/** A profile that is gone (deleted meanwhile): 返回 and the sentence the app already uses. */
@Composable
private fun ProfileGonePage(state: ManagementState) {
    FullPage(title = "", onBack = { state.back() }) {
        PageNote("玩家资料已不存在。", centred = true, top = 60.dp)
    }
}

/**
 * Sends the fields of [changed] that differ from [current], and only those: the server keeps the
 * rest as it holds them, so a value the player changed since the last refresh is never put back.
 * [onDone] runs when the terminal has done it.
 */
private fun submitProfile(
    state: ManagementState,
    current: ManagementProfile,
    changed: ManagementProfile,
    onDone: (() -> Unit)? = null
) {
    // Nothing to send (the server refuses an empty change): the page simply closes.
    if (changed.copy(nickname = changed.nickname.trim()) == current.copy(nickname = current.nickname.trim())) {
        onDone?.invoke()
        return
    }
    state.track(ManagementOperationLabel(PROFILE_EDIT_OPERATION, current.nickname, PROFILE_EDITED), setOf(current.id), onDone) { api ->
        api.updateProfile(
            profileId = current.id,
            nickname = changed.nickname.trim().takeIf { it != current.nickname.trim() },
            gender = changed.gender.takeIf { it != current.gender },
            defaultPreference = changed.defaultPreference.takeIf { it != current.defaultPreference },
            qqVisibility = changed.qqVisibility.takeIf { it != current.qqVisibility },
            terminalEditingAllowed = changed.terminalEditingAllowed.takeIf { it != current.terminalEditingAllowed },
            venueVisitVisibility = changed.venueVisitVisibility.takeIf { it != current.venueVisitVisibility }
        )
    }
}

/** After a deletion: the pages of that profile close; anything opened over them meanwhile stays. */
private fun closeProfilePages(state: ManagementState, profileId: String) {
    while (true) {
        val last = state.pages.lastOrNull() ?: return
        val ofProfile = (last is ManagementPage.Profile && last.profileId == profileId) ||
            (last is ManagementPage.ProfileField && last.profileId == profileId)
        if (!ofProfile) return
        state.back()
    }
}

// ---- the list --------------------------------------------------------------------------------

/**
 * [profiles] in the order the list was read with ([order], ids), as the terminal's
 * playerProfilesInOpenedOrder: nothing moves under a finger. What has been added since comes
 * first, the last changed of it at the top; what is gone is left out.
 */
internal fun managementProfilesInOpenedOrder(profiles: List<ManagementProfile>, order: List<String>): List<ManagementProfile> {
    val places = order.withIndex().associate { (index, id) -> id to index }
    val (known, added) = profiles.partition { it.id in places }
    return added.sortedByDescending { it.updatedAtMillis } + known.sortedBy { places.getValue(it.id) }
}

/** The search field (.searchf): 44 high, the magnifier and the placeholder of the old page. */
@Composable
internal fun ProfileSearchField(value: String, placeholder: String = "搜索昵称、QQ 号或玩家编号", onChange: (String) -> Unit) {
    Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(CardBackground)
            .border(1.dp, Separator, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = TertiaryText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = PlaceholderText, fontSize = QueueTextSize.CardTitle, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = PrimaryText, fontSize = QueueTextSize.CardTitle),
                cursorBrush = SolidColor(SystemBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** One profile of the list (.lr): avatar, name and gender, number and QQ, the status pills, “›”. */
@Composable
private fun ProfileListRow(
    profile: ManagementProfile,
    endpoint: String,
    first: Boolean,
    last: Boolean,
    readsContact: Boolean,
    /** For 上次加入排队 (log categories 五, 1.4.0). */
    nowMillis: Long,
    onClick: () -> Unit
) {
    val shape = when {
        first && last -> RoundedCornerShape(16.dp)
        first -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
        last -> RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
        else -> RectangleShape
    }
    Column(Modifier.fillMaxWidth().profileListSlice(first, last).clip(shape).clickable(onClick = onClick)) {
        if (!first) RowDivider()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileAvatar(profile, endpoint, 40.dp, 17)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        profile.nickname,
                        color = PrimaryText,
                        fontSize = QueueTextSize.Control,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).alignByBaseline()
                    )
                    GenderMark(profile.gender, QueueTextSize.Control)
                }
                Text(
                    joinDetail(
                        profile.publicPlayerId?.let { "玩家编号 $it" }.orEmpty(),
                        profile.qqNumber?.let { "QQ 号 $it" } ?: if (readsContact) "未填写 QQ 号" else ""
                    ),
                    color = SecondaryText,
                    fontSize = QueueTextSize.Caption,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Text(
                    lastJoinedQueueLine(profile.lastUsedAtMillis, nowMillis, MANAGEMENT_VENUE_ZONE),
                    color = SecondaryText,
                    fontSize = QueueTextSize.Caption,
                    lineHeight = 18.sp
                )
                // The states in words, amber where something limits or is asked for, as the
                // terminal's library says 需要补全玩家资料; no tinted tags (maintainer 2026-12-21).
                val states = buildList {
                    if (profile.webAccountBound) add("已绑定玩家账户" to false)
                    if (profile.webAccountBound && !profile.terminalEditingAllowed) add("在现场终端编辑须扫码认证" to true)
                    if (profileNeedsCompletion(profile, readsContact)) add("需要补全玩家资料" to true)
                }
                if (states.isNotEmpty()) {
                    Text(
                        buildAnnotatedString {
                            states.forEachIndexed { index, (text, warning) ->
                                if (index > 0) append(" · ")
                                withStyle(SpanStyle(color = if (warning) WarningText else SecondaryText)) { append(text) }
                            }
                        },
                        color = SecondaryText,
                        fontSize = QueueTextSize.Caption,
                        lineHeight = 17.sp
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            RowChevron(18.dp)
        }
    }
}

@Composable
private fun ProfilesEmptyLine(text: String) {
    Text(
        text,
        color = SecondaryText,
        fontSize = QueueTextSize.Body,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 60.dp)
    )
}

/**
 * One row's part of a white group with a border (.group) in a lazy list: the first rounds the top,
 * the last the bottom, the others draw only the sides.
 */
private fun Modifier.profileListSlice(first: Boolean, last: Boolean, bordered: Boolean = true): Modifier = drawBehind {
    val radius = 16.dp.toPx()
    val stroke = 1.dp.toPx()
    val top = if (first) 0f else -radius * 2
    val bottom = if (last) size.height else size.height + radius * 2
    clipRect(0f, 0f, size.width, size.height) {
        drawRoundRect(CardBackground, topLeft = Offset(0f, top), size = Size(size.width, bottom - top), cornerRadius = CornerRadius(radius))
        if (bordered) {
            drawRoundRect(
                Separator,
                topLeft = Offset(stroke / 2, top + stroke / 2),
                size = Size(size.width - stroke, bottom - top - stroke),
                cornerRadius = CornerRadius(radius - stroke / 2),
                style = Stroke(stroke)
            )
        }
    }
}

// ---- shared bits -----------------------------------------------------------------------------

/** A row of a group as [DetailRow], grey and not tappable while [enabled] is false. */
@Composable
private fun ProfileDetailRow(label: String, value: String, enabled: Boolean, expanded: Boolean = false, onClick: () -> Unit) {
    if (enabled) {
        DetailRow(label, value, expanded = expanded, onClick = onClick)
        return
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TertiaryText, fontSize = QueueTextSize.Control)
        Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterEnd) {
            if (value.isNotEmpty()) Text(value, color = TertiaryText, fontSize = QueueTextSize.Control, textAlign = TextAlign.End)
        }
        RowChevron(18.dp)
    }
}

/**
 * The terminal's needsCompletionBeforeUse: a valid QQ number and the current setup version. The QQ
 * number is only judged when the management app may read it (profileReadPrivate).
 */
private fun profileNeedsCompletion(profile: ManagementProfile, readsContact: Boolean): Boolean =
    (readsContact && !isValidQqNumber(normalizeOptionalContact(profile.qqNumber))) ||
        profile.setupVersion < CURRENT_PLAYER_PROFILE_SETUP_VERSION

/**
 * A profile's avatar: its picture where it has one (read by the terminal's PlayerAvatarImageLoader),
 * otherwise, and until the picture has been read, the first character on one of the terminal's
 * six colours.
 */
@Composable
private fun ProfileAvatar(profile: ManagementProfile, endpoint: String, size: Dp, fontSize: Int) {
    val colors = listOf(
        Color(0xFF2F6B9A), Color(0xFF3B7D5C), Color(0xFF8B5E83),
        Color(0xFFA05A4A), Color(0xFF58677C), Color(0xFF8A6A24)
    )
    val color = colors[(profile.id.hashCode() and Int.MAX_VALUE) % colors.size]
    val initial = profile.nickname.codePoints().findFirst().let { if (it.isPresent) String(Character.toChars(it.asInt)) else "" }
    val address = remember(profile.avatarUrl, endpoint) { profileAvatarAddress(profile.avatarUrl, endpoint) }
    var picture by remember(address) { mutableStateOf(PlayerAvatarImageLoader.cached(address)) }
    LaunchedEffect(address) { if (picture == null && address != null) picture = PlayerAvatarImageLoader.load(address) }
    Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        val shown = picture
        if (shown == null) {
            Text(initial, color = Color.White, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold)
        } else {
            Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * The picture's address at the server the management app talks to. avatar_url names the website's
 * origin (the server's CORS_ORIGIN), which is the same server at a venue but may differ in a test
 * setup, and may be a bare path; the picture is always served by this server (as the player app's
 * avatarAddress). The server root is taken from the endpoint as ManagementApi.managementPath does.
 */
private fun profileAvatarAddress(avatarUrl: String?, endpoint: String): String? {
    val url = avatarUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val base = endpoint.trim().trimEnd('/')
    val root = when {
        base.contains("/api/queue-status") -> base.substringBefore("/api/queue-status")
        base.contains("/api/queue-management") -> base.substringBefore("/api/queue-management")
        base.endsWith("/api") -> base.removeSuffix("/api")
        else -> base
    }.trimEnd('/')
    val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
    val path = uri.rawPath?.takeIf { it.startsWith("/") } ?: return url
    if (root.isEmpty()) return url
    return root + path + (uri.rawQuery?.let { "?$it" } ?: "")
}

/** The gender of the player app's 填写昵称和性别: three cells side by side, the round mark and the symbol. */
@Composable
internal fun ProfileGenderCells(selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("MALE" to "男", "FEMALE" to "女", "UNDISCLOSED" to "不愿透露").forEach { (value, label) ->
            val on = value == selected
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.weight(1f).height(52.dp).clip(shape).background(if (on) SelectedRowBackground else CardBackground)
                    .border(if (on) 2.dp else 1.dp, if (on) SystemBlue else Separator, shape)
                    .clickable { onSelect(value) }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                DialogRadio(on)
                Spacer(Modifier.width(8.dp))
                Row {
                    Text(label, color = PrimaryText, fontSize = QueueTextSize.Control, maxLines = 1, modifier = Modifier.alignByBaseline())
                    GenderMark(value, QueueTextSize.Control)
                }
            }
        }
    }
}

private fun profileGenderWord(gender: String): String = when (gender) {
    "MALE" -> "男"
    "FEMALE" -> "女"
    else -> "不愿透露"
}

private fun profilePreferenceWord(preference: String): String = when (preference) {
    "SOLO" -> "单人游玩"
    "OPEN_TO_JOIN" -> "允许他人加入"
    else -> "每次询问"
}

private fun profileQqVisibilityWord(visibility: String): String? = when (visibility) {
    "PUBLIC_WEBSITE" -> "在所有设备上显示"
    "TERMINAL_ONLY" -> "仅现场终端显示"
    else -> null
}

/** At most [count] characters, counting an emoji as one. */
internal fun String.profileCutCodePoints(count: Int): String =
    if (codePointCount(0, length) <= count) this else substring(0, offsetByCodePoints(0, count))
