package com.abcccc.maimaiqueue

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.BarReason
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetPrimary
import com.abcccc.maimaiqueue.phone.SheetText
import com.abcccc.maimaiqueue.phone.SheetTitle

// 创建登记 (mockups m_create1 and m_create2; the terminal's two-page 加入排队): 第 1 步 选择玩家资料
// (or 创建临时登记), 第 2 步 确认 with the machine, the play preference and the tick box for the
// two machines. Sent as ADD_PROFILE_REGISTRATION or ADD_TEMPORARY_REGISTRATION; the page closes
// at once and the banner follows the terminal. 保存为默认游玩偏好 changes the profile after the
// terminal has created the registration.

@Composable
internal fun ManagementCreateRegistrationPage(state: ManagementState) {
    val overview = state.overview
    var step by remember { mutableStateOf(1) }
    var profileId by remember { mutableStateOf<String?>(null) }
    var temporary by remember { mutableStateOf(false) }
    BackHandler(enabled = step == 2) { step = 1 }
    if (overview == null) {
        FullPage(title = "加入排队", icon = OperationIcon.JOIN_QUEUE, onBack = state::back) {
            PageNote("正在读取", centred = true, top = 40.dp)
        }
        return
    }
    if (step == 1) {
        CreateStepProfile(state, overview, onProfile = {
            profileId = it.id
            temporary = false
            step = 2
        }, onTemporary = {
            profileId = null
            temporary = true
            step = 2
        })
    } else {
        val profile = profileId?.let { id -> overview.profiles.firstOrNull { it.id == id } }
        if (!temporary && profile == null) {
            // The chosen profile was deleted meanwhile: said so, never turned into a temporary
            // registration under another name.
            FullPage(title = "加入排队", icon = OperationIcon.JOIN_QUEUE, onBack = { step = 1 }) {
                PageNote("玩家资料已不存在。", centred = true, top = 60.dp)
            }
        } else {
            CreateStepConfirm(state, overview, profile.takeIf { !temporary }, onChange = { step = 1 })
        }
    }
}

/** 第 1 步: the profiles without a registration first, then those already queued (grey). */
@Composable
private fun CreateStepProfile(
    state: ManagementState,
    overview: ManagementOverview,
    onProfile: (ManagementProfile) -> Unit,
    onTemporary: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var queuedProfile by remember { mutableStateOf<ManagementProfile?>(null) }
    val places = managementProfilePlaces(overview)
    val normalized = query.trim()
    // The terminal's 推荐排序 (filterAndSortPlayerProfiles), made when the page opens or the search
    // changes, so that nothing moves under a finger while the overview refreshes; queued profiles last.
    val openedOrder = remember(normalized) {
        filterAndSortPlayerProfiles(
            profiles = overview.profiles.map(::managementRecommendationProfile),
            query = normalized,
            sortMode = ProfileSortMode.RECOMMENDED,
            recentRegistrations = managementRecentRegistrations(overview),
            unavailable = { it.id in places }
        ).map { it.id }
    }
    val byId = overview.profiles.associateBy { it.id }
    val shown = playerProfilesInOpenedOrder(
        matchingPlayerProfiles(overview.profiles.map(::managementRecommendationProfile), normalized),
        openedOrder
    ).mapNotNull { byId[it.id] }
    val readsContact = overview.capabilities.profileReadPrivate
    // As the terminal's two pages: both named 加入排队, no steps (maintainer 2026-12-22).
    FullPage(title = "加入排队", icon = OperationIcon.JOIN_QUEUE, onBack = state::back) {
        Spacer(Modifier.padding(top = 2.dp))
        // The 玩家资料库 tab's field (.searchf): the magnifier, 44 high, the light border.
        ProfileSearchField(query) { query = it }
        if (overview.profiles.isNotEmpty()) {
            Text(
                if (normalized.isEmpty()) "按推荐排序·共 ${overview.profiles.size} 份" else "按推荐排序·找到 ${shown.size} 份",
                color = TertiaryText,
                fontSize = QueueTextSize.Caption,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        when {
            overview.profiles.isEmpty() -> PageNote("还没有玩家资料", centred = true, top = 24.dp)
            shown.isEmpty() -> {
                PageNote("没有符合搜索条件的玩家", centred = true, top = 24.dp)
                PageNote("请尝试其他昵称、QQ 号或玩家编号。", centred = true, top = 4.dp)
            }
            else -> RowGroup {
                shown.forEachIndexed { index, profile ->
                    if (index > 0) RowDivider()
                    val place = places[profile.id]
                    val incomplete = managementProfileNeedsCompletion(profile, readsContact)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp)
                            .clickable { if (place != null) queuedProfile = profile else onProfile(profile) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ManagementProfileAvatar(profile, state.endpoint, 40.dp, grey = place != null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            CreateProfileName(profile, 15.sp, grey = place != null)
                            Text(
                                when {
                                    place != null -> "排队中·$place"
                                    incomplete -> "需要补全玩家资料"
                                    else -> managementPreferenceLabel(profile.defaultPreference)
                                },
                                color = when {
                                    place != null -> TertiaryText
                                    incomplete -> AbsenceStatusColor
                                    else -> SecondaryText
                                },
                                fontSize = QueueTextSize.Caption,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
        SectionLabel("其他方式")
        RowGroup {
            ManagementQueueChoiceRow("创建临时登记", "不保存玩家资料，只输入本次排队使用的昵称。", onClick = onTemporary)
            // C6 of management-additions.
            RowDivider()
            // A terminal that does not carry it out yet: grey, the reason in place of the line under it.
            val batchReason = managementAdditionReason(overview.capabilities.batchTemporaryRegistrations)
            ManagementQueueChoiceRow(
                "批量创建临时登记",
                batchReason ?: "现场已有多名玩家等待时，可以先按人数创建临时登记，再由玩家按到场先后分别认领。",
                enabled = batchReason == null
            ) {
                state.open(ManagementPage.BatchCreate)
            }
        }
    }
    queuedProfile?.let { profile ->
        AppSheet(onDismiss = { queuedProfile = null }) {
            SheetTitle(profile.nickname)
            SheetText("这名玩家已经有一份有效登记，不能重复加入。")
            SheetPrimary("我知道了", onClick = { queuedProfile = null })
        }
    }
}

/** 第 2 步 确认. [profile] null: a temporary registration, whose name is typed here. */
@Composable
private fun CreateStepConfirm(
    state: ManagementState,
    overview: ManagementOverview,
    profile: ManagementProfile?,
    onChange: () -> Unit
) {
    val available = { machine: ManagementMachine -> machine.operational && machine.registrationCount < 20 }
    var machineId by remember { mutableStateOf(overview.machines.filter(available).singleOrNull()?.id) }
    var choice by remember(profile?.id) { mutableStateOf<String?>(null) }
    var saveDefault by remember(profile?.id) { mutableStateOf(false) }
    var paired by remember(profile?.id) { mutableStateOf(false) }
    var pairedDetails by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    // Set by the first tap: a second tap before the page closes sends nothing.
    var sending by remember { mutableStateOf(false) }
    val machine = overview.machines.firstOrNull { it.id == machineId }
    val singlePlayer = machine?.capacity == 1
    val asks = profile == null || profile.defaultPreference == "ASK_EVERY_TIME"
    val pairedName = machine?.pairedMachineId?.let { id -> overview.machines.firstOrNull { it.id == id }?.name ?: "机台 $id" }
    val offersPaired = profile != null && pairedName != null
    val taken = profile == null && managementCreateNameTaken(overview, name)
    val preference = when {
        singlePlayer -> "SOLO"
        asks -> choice
        else -> profile!!.defaultPreference
    }
    val blockedReason = managementCreateBlockedReason(overview, profile, name, machineId, preference)
    FullPage(
        title = "加入排队",
        icon = OperationIcon.JOIN_QUEUE,
        onBack = onChange,
        bottom = {
            // As the terminal's footer: why the button is grey, in amber, before it.
            BarReason(blockedReason)
            BarButton("加入排队", icon = OperationIcon.JOIN_QUEUE.imageVector, enabled = blockedReason.isEmpty() && !sending, onClick = {
                if (sending) return@BarButton
                // Checked again against the newest queue: the machine may have stopped or filled
                // up, or the player joined, since the page last drew.
                val latest = state.overview ?: return@BarButton
                if (managementCreateBlockedReason(latest, profile, name, machineId, preference).isNotEmpty()) return@BarButton
                val target = latest.machines.firstOrNull { it.id == machineId } ?: return@BarButton
                sending = true
                val displayName = profile?.nickname ?: name.trim()
                val savesDefault = profile != null && asks && !singlePlayer && saveDefault && preference != null
                val request = ManagementTerminalActionRequest(
                    action = if (profile == null) ManagementQueueAction.ADD_TEMPORARY_REGISTRATION else ManagementQueueAction.ADD_PROFILE_REGISTRATION,
                    machine = target,
                    profileId = profile?.id,
                    displayId = if (profile == null) displayName else null,
                    preference = preference,
                    alsoQueuesAtPairedMachine = if (offersPaired) paired else null,
                    reason = "管理端创建登记"
                )
                // Titled 已在 左侧·机台 A 创建…, the machine named as in the banner's detail.
                val subject = joinDetail(displayName, target.name)
                if (savesDefault) {
                    // 保存为默认游玩偏好 after the terminal has created the registration and the
                    // server holds the profile as the terminal used it (its use is counted). The
                    // green banner names what the operator chose, 加入排队, as a whole.
                    state.sendManagementChain(
                        "加入排队",
                        subject,
                        setOf(target.id, profile!!.id),
                        listOf(
                            managementTerminalStep(
                                request,
                                change = "加入排队",
                                shows = { before, now -> managementProfileRegistered(before, now, profile.id) }
                            ),
                            managementSaveDefaultStep(profile.id, preference!!)
                        ),
                        success = managementQueueActionSuccess(request)
                    )
                } else {
                    state.sendManagementChain(
                        "加入排队",
                        subject,
                        setOf(target.id),
                        listOf(managementTerminalStep(request, change = "加入排队", shows = null))
                    )
                }
                state.back()
            })
        }
    ) {
        if (profile != null) {
            Row(
                Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBackground)
                    .border(1.dp, Separator, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ManagementProfileAvatar(profile, state.endpoint, 44.dp, grey = false)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    CreateProfileName(profile, 17.sp, grey = false)
                    Text(
                        joinDetail(
                            profile.publicPlayerId?.let { "玩家编号 $it" }.orEmpty(),
                            "默认游玩偏好：${managementPreferenceLabel(profile.defaultPreference)}"
                        ),
                        color = SecondaryText,
                        fontSize = QueueTextSize.Caption,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Text(
                    "更换",
                    color = SystemBlue,
                    fontSize = QueueTextSize.Body,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onChange).padding(8.dp)
                )
            }
        } else {
            SectionLabel("本次排队使用的昵称")
            InputField(
                value = name,
                onValueChange = { name = managementLimitCodePoints(it.filterNot(Char::isISOControl), MANAGEMENT_REGISTRATION_NAME_LIMIT) },
                placeholder = "例如：Rin",
                error = taken,
                autoFocus = true
            )
            FieldHelp(if (taken) "这个昵称已有一份有效登记。" else "最多 18 个字符，不能与其他登记的昵称重复。", error = taken)
        }
        // The terminal's confirm page (JoinConfirmScreen): one radio everywhere, the sections
        // headed as there, the tick boxes as there.
        FlowSectionLabel("机台")
        Spacer(Modifier.height(10.dp))
        FlowListGroup {
            overview.machines.forEachIndexed { index, candidate ->
                val reason = managementCreateMachineReason(candidate)
                val selected = candidate.id == machineId
                FlowListRow(
                    title = candidate.name,
                    description = reason ?: managementCreateMachineDescription(candidate),
                    onClick = {
                        machineId = candidate.id
                        paired = false
                    },
                    leading = { DialogRadio(selected, enabled = reason == null) },
                    dividerInset = if (index > 0) 0.dp else null,
                    selected = selected,
                    enabled = reason == null,
                    disabledReason = reason
                )
            }
        }
        if (offersPaired) {
            Spacer(Modifier.height(12.dp))
            FlowPairedMachineChoice(
                PairedMachineQueueJoinOption(
                    machineLabel = machine?.name.orEmpty(),
                    pairedMachineLabel = pairedName!!,
                    checked = paired,
                    onToggle = { paired = !paired },
                    onShowDetails = { pairedDetails = true }
                )
            )
        }
        FlowSectionLabel("本次游玩偏好", "这份资料设为每次询问".takeIf { profile != null && asks && !singlePlayer })
        Spacer(Modifier.height(10.dp))
        when {
            singlePlayer -> CreateNote(
                "本次将使用“单人游玩”。",
                "${machine?.name ?: "所选机台"} 仅能容纳一人游玩。" + if (profile != null) "玩家资料中的默认游玩偏好不会改变。" else ""
            )
            asks -> {
                PlayPreferenceChoiceGroup(
                    selected = choice?.let { if (it == "SOLO") PlayPreference.SOLO else PlayPreference.OPEN_TO_JOIN },
                    onSelect = { choice = if (it == PlayPreference.SOLO) "SOLO" else "OPEN_TO_JOIN" }
                )
                if (profile != null && overview.capabilities.profileEditAll) {
                    Spacer(Modifier.height(12.dp))
                    FlowCheckRow(saveDefault, "将本次选择保存为默认游玩偏好，以后不再询问。") { saveDefault = !saveDefault }
                }
            }
            else -> CreateNote(
                "本次将使用“${managementPreferenceLabel(profile!!.defaultPreference)}”。",
                "这是玩家资料中的默认游玩偏好；加入排队以后，可以在登记详情中更改游玩偏好。"
            )
        }
    }
    if (pairedDetails && pairedName != null) {
        AppSheet(onDismiss = { pairedDetails = false }) {
            SheetTitle(PAIRED_MACHINE_ARRANGEMENT_DETAILS_TITLE)
            SheetText(
                pairedMachineArrangementDetails(pairedName).joinToString("\n\n") { p ->
                    (listOf(p.text) + p.items.map { "· $it" }).joinToString("\n")
                }
            )
            SheetPrimary("我知道了", onClick = { pairedDetails = false })
        }
    }
}

/** A machine's line on the confirm page, as the terminal's: its wait for a new registration. */
private fun managementCreateMachineDescription(machine: ManagementMachine): String =
    if (machine.registrationCount == 0) "当前没有登记，可以直接开始。" else when (val wait = managementNewRegistrationWait(machine)) {
        "很快可以游玩" -> "新登记很快可以游玩。"
        "暂时无法估算" -> "新登记预计等待时间暂时无法估算。"
        else -> "新登记预计等待$wait。"
    }

/** The terminal's note card (JoinNote): a sentence and maybe a smaller one under it. */
@Composable
private fun CreateNote(text: String, small: String? = null) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(CardRadius)).background(CardBackground)
            .border(1.dp, Separator, RoundedCornerShape(CardRadius))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(text, color = PrimaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
        if (small != null) {
            Spacer(Modifier.height(2.dp))
            Text(small, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp)
        }
    }
}

/** Why [machine] cannot take a new registration (as its row says), or null. */
internal fun managementCreateMachineReason(machine: ManagementMachine): String? = when {
    !machine.operational -> "机台已停止使用：${managementStopReasonLabel(machine.stopReason, machine.stopReasonDetail)}。"
    machine.registrationCount >= 20 -> "机台已有 20 份登记，暂不能创建新的登记。"
    else -> null
}

/** Whether [name] is used by a registration of the venue already. */
private fun managementCreateNameTaken(overview: ManagementOverview, name: String): Boolean =
    name.isNotBlank() && overview.machines.flatMap { it.playing + it.waiting }.any {
        it.displayId.trim().equals(name.trim(), ignoreCase = true)
    }

/**
 * Why 创建登记 cannot be sent, or empty: [profile] null for a temporary registration named
 * [name]; the chosen machine is checked as its row is. Asked as the page draws and again at
 * the tap, with the newest queue.
 */
internal fun managementCreateBlockedReason(
    overview: ManagementOverview,
    profile: ManagementProfile?,
    name: String,
    machineId: String?,
    preference: String?
): String = managementCreateRegistrationReason(overview).ifEmpty {
    val machine = overview.machines.firstOrNull { it.id == machineId }
    when {
        profile != null && profile.id in managementProfilePlaces(overview) -> "这名玩家已经有一份有效登记，不能重复加入。"
        profile == null && name.isBlank() -> "请先填写本次排队使用的昵称。"
        profile == null && managementCreateNameTaken(overview, name) -> "这个昵称已有一份有效登记。"
        machine == null -> "请先选择机台。"
        else -> managementCreateMachineReason(machine) ?: if (preference == null) "请先选择本次游玩偏好。" else ""
    }
}

/** Where each profile that has a registration stands: 位置 A2 or 游玩位置 A. */
private fun managementProfilePlaces(overview: ManagementOverview): Map<String, String> = buildMap {
    overview.machines.forEach { machine ->
        machine.playing.forEach { registration ->
            registration.profileId?.let { put(it, managementPositionName(machine, null)) }
        }
        machine.waitingPositions.forEach { position ->
            position.registrations.forEach { registration ->
                registration.profileId?.let { put(it, managementPositionName(overview, machine, position.index)) }
            }
        }
    }
}

/**
 * The profile [profileId] has a registration in [now] and its use has been counted since [before]:
 * the terminal saves the registration and the profile's use together before it answers.
 */
private fun managementProfileRegistered(before: ManagementOverview, now: ManagementOverview, profileId: String): Boolean {
    val registered = now.machines.any { machine -> (machine.playing + machine.waiting).any { it.profileId == profileId } }
    val old = before.profiles.firstOrNull { it.id == profileId }
    val new = now.profiles.firstOrNull { it.id == profileId } ?: return false
    val counted = old == null || new.usageCount != old.usageCount || new.lastUsedAtMillis != old.lastUsedAtMillis ||
        new.profileRevision != old.profileRevision
    return registered && counted
}

/**
 * Saves the play preference chosen as the profile's default, sending only that field; the server
 * confirms it against the profile as it holds it after the registration was created.
 */
private fun managementSaveDefaultStep(profileId: String, preference: String): ManagementChainStep = ManagementChainStep(
    change = "保存为默认游玩偏好",
    success = "玩家资料已修改。",
    shows = null
) { api, queue ->
    val profile = queue.profiles.firstOrNull { it.id == profileId }
        ?: throw ManagementApiException(404, "玩家资料已不存在。")
    api.updateProfile(profileId = profile.id, defaultPreference = preference)
}

/**
 * A profile's avatar as the profile library draws it: its picture where it has one (read by the
 * terminal's PlayerAvatarImageLoader), otherwise, and until the picture has been read, the first
 * character on one of the terminal's six colours. A queued profile is grey.
 */
@Composable
internal fun ManagementProfileAvatar(profile: ManagementProfile, endpoint: String, size: Dp, grey: Boolean) {
    val colors = listOf(
        Color(0xFF2F6B9A), Color(0xFF3B7D5C), Color(0xFF8B5E83),
        Color(0xFFA05A4A), Color(0xFF58677C), Color(0xFF8A6A24)
    )
    val color = if (grey) Color(0xFFC7C7CC) else colors[(profile.id.hashCode() and Int.MAX_VALUE) % colors.size]
    val initial = profile.nickname.codePoints().findFirst().let { if (it.isPresent) String(Character.toChars(it.asInt)) else "" }
    val address = remember(profile.avatarUrl, endpoint) { managementAvatarAddress(profile.avatarUrl, endpoint) }
    var picture by remember(address) { mutableStateOf(PlayerAvatarImageLoader.cached(address)) }
    LaunchedEffect(address) { if (picture == null && address != null) picture = PlayerAvatarImageLoader.load(address) }
    Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        val shown = picture
        if (shown == null) {
            Text(initial, color = Color.White, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.SemiBold)
        } else {
            Image(
                shown,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (grey) .45f else 1f,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * The picture's address at the server the management app talks to (as the profile library's
 * profileAvatarAddress): avatar_url may name another origin or be a bare path, and the picture is
 * always served by this server.
 */
internal fun managementAvatarAddress(avatarUrl: String?, endpoint: String): String? {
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

/** As the profile library: no valid QQ number where it can be read, or an older setup version. */
private fun managementProfileNeedsCompletion(profile: ManagementProfile, readsContact: Boolean): Boolean =
    (readsContact && !isValidQqNumber(normalizeOptionalContact(profile.qqNumber))) ||
        profile.setupVersion < CURRENT_PLAYER_PROFILE_SETUP_VERSION

/**
 * A management profile as the terminal's PlayerProfile, for 推荐排序 and the search. The overview
 * has neither the recent usage times nor the creation time: the order works from the last use
 * alone, and the last change stands in for the creation time.
 */
private fun managementRecommendationProfile(profile: ManagementProfile): PlayerProfile = PlayerProfile(
    id = profile.id,
    publicPlayerId = profile.publicPlayerId,
    nickname = profile.nickname,
    gender = runCatching { PlayerGender.valueOf(profile.gender) }.getOrDefault(PlayerGender.UNDISCLOSED),
    defaultPreference = runCatching { ProfilePlayPreference.valueOf(profile.defaultPreference) }
        .getOrDefault(ProfilePlayPreference.ASK_EVERY_TIME),
    qqNumber = profile.qqNumber,
    usageCount = profile.usageCount,
    lastUsedAtMillis = profile.lastUsedAtMillis,
    setupVersion = profile.setupVersion,
    createdAtMillis = profile.updatedAtMillis,
    updatedAtMillis = profile.updatedAtMillis
)

/** Who registered on site a short while ago (the terminal's recentRegistrations): no online ones. */
private fun managementRecentRegistrations(overview: ManagementOverview): List<RecentRegistration> {
    val profiles = overview.profiles.associateBy { it.id }
    return overview.machines.flatMap { it.playing + it.waiting }.mapNotNull { registration ->
        if (registration.pendingCheckIn) return@mapNotNull null
        val profile = registration.profileId?.let(profiles::get) ?: return@mapNotNull null
        val createdAt = registration.createdAtMillis ?: return@mapNotNull null
        RecentRegistration(managementRecommendationProfile(profile), createdAt)
    }
}

@Composable
private fun CreateProfileName(profile: ManagementProfile, size: androidx.compose.ui.unit.TextUnit, grey: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            profile.nickname,
            color = if (grey) TertiaryText else PrimaryText,
            fontSize = size,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).alignByBaseline()
        )
        // As grey as the name on a grey row.
        GenderMark(profile.gender, size, if (grey) TertiaryText else GenderMarkColor)
    }
}
