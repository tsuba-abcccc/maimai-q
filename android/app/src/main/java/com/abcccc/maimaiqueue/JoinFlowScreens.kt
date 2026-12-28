package com.abcccc.maimaiqueue

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * 加入排队 (docs/mockups/join-flow-redesign-2026-12.html, “乙 · 定稿”, approved 2026-12-03): the
 * player profiles beside the on-site code first, then one page that confirms the machine and the
 * play preference; a temporary registration has a page of its own. Every rule of the earlier four
 * steps stays (the table on the same page); the step line says the steps in plain words, without
 * circled numbers (maintainer: “去掉圈1的标志，没有用过，不好看。直接用文字”).
 */

/** The left column of the join pages: the on-site code, the player, or the nickname. */
private val JoinPanelWidth = 320.dp
private val JoinColumnGap = 24.dp
private val JoinCardShape = RoundedCornerShape(16.dp)
private val JoinPanelShape = RoundedCornerShape(20.dp)
private val JoinBodyText = Color(0xFF3A3A3C)
private val JoinGreyCard = Color(0xFFF0F0F3)
private val JoinTileBorder = Color(0xFFE5E5EA)
private val JoinFactDivider = Color(0xFFEEEEF0)

/** How many recommended profiles the first page shows before the library is needed. */
internal const val JOIN_RECOMMENDED_PROFILE_COUNT = 30


/** A machine as a tile of the confirm page, with what the tile says about it. */
internal data class JoinMachineChoice(
    val machineId: MachineId,
    val name: String,
    /** 约 45 分钟, 很快可以游玩, 正在估算. */
    val waitLabel: String,
    /** 已停止使用：维修中 or 已有 20 份登记; the tile is grey and cannot be chosen. */
    val unavailableBadge: String? = null,
    /** The sentence shown when such a tile is tapped. */
    val unavailableReason: String? = null,
    /** 可能晚于 22:00 闭店: may be chosen, the closing warning comes first. */
    val lateNote: String? = null
) {
    val available: Boolean get() = unavailableBadge == null
}

/** The machines of a group, for 全部机台. */
internal data class JoinMachineGroup(val name: String, val machines: List<JoinMachineChoice>)

/** The tiles of the confirm page: one group in its order, and 全部机台 when there is more. */
internal data class JoinMachineTiles(
    val shown: List<JoinMachineChoice>,
    val allGroups: List<JoinMachineGroup>,
    val showsAll: Boolean,
    val totalCount: Int
)

/** A join page: the top line, then the left column and the rest side by side, both from the top. */
@Composable
private fun JoinPage(
    onBack: () -> Unit,
    /** The page's name, 加入排队 unless another flow borrows the page (认领临时登记). */
    title: String = "加入排队",
    /** The plus of 加入排队, on its title as on its buttons; null for a page of another name. */
    icon: OperationIcon? = OperationIcon.JOIN_QUEUE,
    /** One line under the top line, where the page has to say what it is for. */
    subtitle: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().imePadding().padding(TerminalPagePadding)) {
        // No steps beside the title: both flows have two pages, the second has 返回, and the
        // title and the line under it say what the page is for (maintainer, 2026-12-22: “我也不
        // 喜欢在标题右侧写这个进度，这个位置摆放得很奇怪”; chose to remove it).
        TerminalPageHeader(title = title, onBack = onBack, subtitle = subtitle, icon = icon)
        TerminalPageHeaderGap()
        Row(Modifier.fillMaxWidth().weight(1f), content = content)
    }
}

// ---- The first page: the on-site code and the player profiles ------------------------------

@Composable
internal fun JoinProfilesScreen(
    profiles: List<PlayerProfile>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    gridState: LazyGridState,
    /** Null where the terminal has no code to show: the profiles then take the whole width. */
    onSiteCodes: OnSiteCodes?,
    /** The machine whose “+” opened the page: its own code. */
    codeMachineId: MachineId?,
    codeMachineName: String?,
    onEnlargeCode: () -> Unit,
    queuedLine: (PlayerProfile) -> String?,
    recentRegistrations: () -> List<RecentRegistration>,
    onProfileClick: (PlayerProfile) -> Unit,
    onOpenLibrary: () -> Unit,
    onNewProfile: () -> Unit,
    /** With [onBatch]: the 其他方式 rows of 加入排队; null where another flow borrows the page. */
    onTemporaryRegistration: (() -> Unit)?,
    onBatch: (() -> Unit)?,
    onBack: () -> Unit,
    /** 认领临时登记 borrows the page (plan step 7): its own name and line under the top. */
    title: String = "加入排队",
    icon: OperationIcon? = OperationIcon.JOIN_QUEUE,
    subtitle: String? = null,
    /** Why a profile that is queueing cannot be chosen. */
    queuedReason: String = "这名玩家已经有一份有效登记，不能重复加入。",
    /** Under 还没有玩家资料, where the venue has none yet. */
    emptyHint: String = "创建后，可以更快地加入排队。"
) {
    val context = LocalContext.current
    val query = searchQuery.trim()
    // The order of the moment the page was opened or the search typed: nothing moves under a
    // finger because somebody registers meanwhile (as in the library, 2026-11-30).
    val openedOrder = remember(query) {
        filterAndSortPlayerProfiles(
            profiles = profiles,
            query = searchQuery,
            sortMode = ProfileSortMode.RECOMMENDED,
            recentRegistrations = recentRegistrations(),
            unavailable = { queuedLine(it) != null }
        ).map { it.id }
    }
    val ordered = remember(profiles, query, openedOrder) {
        playerProfilesInOpenedOrder(matchingPlayerProfiles(profiles, searchQuery), openedOrder)
    }
    val queuedLines = ordered.associate { it.id to queuedLine(it) }
    val shown = if (query.isEmpty()) {
        val (queued, free) = ordered.partition { queuedLines[it.id] != null }
        free.take(JOIN_RECOMMENDED_PROFILE_COUNT) + queued
    } else {
        ordered
    }
    val freeShown = shown.count { queuedLines[it.id] == null }
    JoinPage(onBack = onBack, title = title, icon = icon, subtitle = subtitle) {
        if (onSiteCodes != null) {
            JoinScanPanel(onSiteCodes, codeMachineId, codeMachineName, onEnlargeCode)
            Spacer(Modifier.width(JoinColumnGap))
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = "搜索昵称、QQ 号或玩家编号",
                    height = 48.dp,
                    leading = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = TertiaryText, modifier = Modifier.size(20.dp))
                    },
                    modifier = Modifier.weight(1f)
                )
                // 玩家资料库 is the last card of the profiles, not a second button here (review item 10).
                Row(
                    Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(SoftBlue)
                        .clickable(onClick = onNewProfile)
                        .padding(start = 14.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = SystemBlue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("创建玩家资料", color = SystemBlue, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(14.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (onSiteCodes != null) 4 else 5),
                state = gridState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FlowSectionLabel("玩家资料", caption = if (query.isEmpty()) "按推荐排序" else "符合搜索条件", top = 0.dp)
                }
                if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (profiles.isEmpty()) "还没有玩家资料" else "没有符合搜索条件的玩家",
                                color = PrimaryText,
                                fontSize = QueueTextSize.CardTitle,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (profiles.isEmpty()) emptyHint else "请尝试其他昵称、QQ 号或玩家编号。",
                                color = SecondaryText,
                                fontSize = QueueTextSize.Caption
                            )
                        }
                    }
                }
                items(shown, key = { it.id }) { profile ->
                    val line = queuedLines[profile.id]
                    JoinProfileCard(
                        profile = profile,
                        queuedLine = line,
                        onClick = {
                            if (line == null) onProfileClick(profile)
                            else showDisabledActionReason(context, profile.nickname, queuedReason)
                        }
                    )
                }
                item(key = "library") { JoinLibraryCell(profiles.size, onOpenLibrary) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        when {
                            query.isNotEmpty() -> "以上是符合搜索条件的玩家资料。全部 ${profiles.size} 份在玩家资料库中，可以按首字母排序。"
                            freeShown < profiles.size - (shown.size - freeShown) ->
                                "以上是按推荐排序的前 $JOIN_RECOMMENDED_PROFILE_COUNT 份玩家资料和正在排队的玩家资料。" +
                                    "全部 ${profiles.size} 份在玩家资料库中，可以按首字母排序。"
                            else -> "以上是全部 ${profiles.size} 份玩家资料。玩家资料库中可以按首字母排序。"
                        },
                        color = SecondaryText,
                        fontSize = QueueTextSize.Caption,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                }
                if (onTemporaryRegistration != null && onBatch != null) item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth()) {
                        FlowSectionLabel("其他方式", top = 0.dp)
                        Spacer(Modifier.height(10.dp))
                        // The rows of every other list (one look, 2026-12-22), not cards of their own.
                        FlowListGroup {
                            FlowListRow(
                                title = "创建临时登记",
                                description = "不保存玩家资料，只输入本次排队使用的昵称。",
                                onClick = onTemporaryRegistration,
                                trailing = { FlowChevron() }
                            )
                            FlowListRow(
                                title = "批量创建临时登记",
                                description = "现场已有多名玩家等待时，可以先按人数创建临时登记，再由玩家按到场先后分别认领。",
                                onClick = onBatch,
                                dividerInset = 0.dp,
                                trailing = { FlowChevron() }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

/** 使用移动设备扫码 on the left of the first page, to lead players to their phones. */
@Composable
private fun JoinScanPanel(
    codes: OnSiteCodes,
    machineId: MachineId?,
    machineName: String?,
    onEnlarge: () -> Unit
) {
    val lines = if (machineId != null && machineName != null) {
        listOf(
            "扫码后，在移动设备上选择或创建玩家资料，即可加入 $machineName。",
            "加入以后，可以在移动设备上查看队列；登录玩家账户后，还可以更改游玩偏好、延后游玩或退出排队。"
        )
    } else {
        listOf(
            "扫码后，在移动设备上选择机台和玩家资料，无需在现场终端上输入。",
            "加入以后，可以在移动设备上查看队列；登录玩家账户后，还可以更改游玩偏好、延后游玩或退出排队。",
            // Only a signed-in player checks in at once; anybody else signs in first (handoff 8.70).
            "已有线上登记的玩家，扫码并登录玩家账户后即可完成签到。"
        )
    }
    Column(
        Modifier.width(JoinPanelWidth).clip(JoinPanelShape).background(CardBackground)
            .clickable(onClick = onEnlarge)
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 20.dp)
    ) {
        Text("使用移动设备扫码", color = PrimaryText, fontSize = QueueTextSize.SectionTitle, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
        Spacer(Modifier.height(20.dp))
        Box(Modifier.align(Alignment.CenterHorizontally)) {
            OnSiteQrImage(codes, machineId, size = 224.dp, padding = 8.dp)
        }
        Spacer(Modifier.height(20.dp))
        lines.forEachIndexed { index, line ->
            if (index > 0) Spacer(Modifier.height(10.dp))
            Text(line, color = JoinBodyText, fontSize = QueueTextSize.Body, lineHeight = 22.sp)
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("放大二维码", color = SystemBlue, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold)
            FlowChevron(tint = SystemBlue, size = 18.dp)
        }
    }
}

/**
 * A profile of the first page. The nickname comes first: six Chinese characters always show in
 * full; the gender mark keeps its size and gap and is left out before the nickname is cut
 * (maintainer, 2026-12-03: “以显示文字为主”). A queued profile is grey and comes last.
 */
@Composable
private fun JoinProfileCard(profile: PlayerProfile, queuedLine: String?, onClick: () -> Unit) {
    // The library's card (one look, 2026-12-22).
    PlayerProfileCard(
        profile = profile,
        needsCompletion = profile.needsCompletionBeforeUse(),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        queuedLine = queuedLine
    )
}

/** The last cell of the profiles: the whole library (icon 甲, chosen 2026-12-03). */
@Composable
private fun JoinLibraryCell(total: Int, onClick: () -> Unit) {
    // The same card as the profiles beside it.
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(shape).background(CardBackground)
            .border(1.dp, Separator, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayerLibraryStackIcon()
        Spacer(Modifier.width(QueueSpacing.M))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("玩家资料库", color = SystemBlue, fontSize = QueueTextSize.CardTitle, fontWeight = FontWeight.SemiBold, maxLines = 1)
                FlowChevron(tint = SystemBlue, size = 18.dp)
            }
            Spacer(Modifier.height(3.dp))
            Text("全部 $total 份", color = SecondaryText, fontSize = QueueTextSize.Caption, maxLines = 1)
        }
    }
}

private val LibraryStackBlues = listOf(Color(0xFF99C6FF), Color(0xFF4D9DFF), SystemBlue)

/**
 * Three avatars in a row, overlapping, lighter towards the back: there are more profiles in
 * the library (maintainer: “设计一个多个头像重叠起来的logo，表示里面还有更多玩家资料”, 甲).
 * Each avatar is a disc with a head and shoulders cut by it, ringed in the card's white.
 */
@Composable
internal fun PlayerLibraryStackIcon(modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 60.dp, height = 46.dp)) {
        val unit = size.width / 60f
        val radius = 14f * unit
        val ring = 2.5f * unit
        val centreY = 23f * unit
        // Back to front: the rightmost first.
        listOf(44f, 30f, 16f).forEachIndexed { index, x ->
            drawStackAvatar(Offset(x * unit, centreY), radius, ring, LibraryStackBlues[index])
        }
    }
}

private fun DrawScope.drawStackAvatar(centre: Offset, radius: Float, ring: Float, fill: Color) {
    drawCircle(Color.White, radius + ring, centre)
    drawCircle(fill, radius, centre)
    val disc = Path().apply { addOval(Rect(centre, radius)) }
    clipPath(disc) {
        drawCircle(Color.White, radius * .36f, Offset(centre.x, centre.y - radius * .2f))
        drawOval(
            Color.White,
            topLeft = Offset(centre.x - radius * .66f, centre.y + radius * .8f - radius * .52f),
            size = Size(radius * 1.32f, radius * 1.04f)
        )
    }
}

// ---- The confirm page ------------------------------------------------------------------------

@Composable
internal fun JoinConfirmScreen(
    profile: PlayerProfile,
    lastJoined: String,
    tiles: JoinMachineTiles,
    selectedMachineId: MachineId?,
    /** Why this machine is selected, such as 已选择上次加入的机台. */
    machineCaption: String?,
    onMachineClick: (MachineId) -> Unit,
    pairedQueueOption: PairedMachineQueueJoinOption?,
    soloPassingOption: SoloPassingOption?,
    singlePlayerMachine: Boolean,
    selectedPreference: PlayPreference?,
    rememberPreference: Boolean,
    onPreferenceChange: (PlayPreference) -> Unit,
    onRememberPreferenceChange: (Boolean) -> Unit,
    webAccountBindingEnabled: Boolean,
    webAccountBindingLoading: Boolean,
    webAccountBindingDisabledReason: String,
    onEditProfile: () -> Unit,
    onBindWebAccount: () -> Unit,
    /** Why the registration cannot be made now; null when it can. */
    blockedReason: String?,
    onComplete: () -> Unit,
    onBack: () -> Unit
) {
    val asksEveryTime = !singlePlayerMachine && profile.defaultPreference == ProfilePlayPreference.ASK_EVERY_TIME
    val selected = tiles.allGroups.flatMap { it.machines }.firstOrNull { it.machineId == selectedMachineId }
    var allMachinesOpen by remember { mutableStateOf(false) }
    val disabledReason = blockedReason ?: when {
        selected == null -> "请先选择机台。"
        asksEveryTime && selectedPreference == null -> "请先选择本次游玩偏好。"
        else -> null
    }
    JoinPage(onBack = onBack) {
        Column(Modifier.width(JoinPanelWidth).fillMaxHeight().verticalScroll(rememberScrollState())) {
            JoinPlayerCard(
                profile = profile,
                webAccountBindingEnabled = webAccountBindingEnabled,
                webAccountBindingLoading = webAccountBindingLoading,
                webAccountBindingDisabledReason = webAccountBindingDisabledReason,
                onEditProfile = onEditProfile,
                onBindWebAccount = onBindWebAccount
            )
            Spacer(Modifier.height(14.dp))
            JoinFacts(
                listOf(
                    "默认游玩偏好" to profilePreferenceLabel(profile.defaultPreference),
                    "QQ 号" to (profile.normalizedQqNumber() ?: "未填写"),
                    "上次加入排队" to lastJoined
                )
            )
            if (profile.requiresEditingConfirmation) {
                Text(
                    "这份资料已绑定玩家账户。在现场终端编辑前，须由玩家本人扫码认证。",
                    color = SecondaryText,
                    fontSize = QueueTextSize.Caption,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp)
                )
            }
        }
        Spacer(Modifier.width(JoinColumnGap))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                FlowSectionLabel("机台", machineCaption, top = 0.dp)
                Spacer(Modifier.height(10.dp))
                JoinMachineChoiceList(tiles, selectedMachineId, onMachineClick, onAll = { allMachinesOpen = true })
                if (pairedQueueOption != null) {
                    Spacer(Modifier.height(12.dp))
                    FlowPairedMachineChoice(pairedQueueOption)
                }
                FlowSectionLabel("本次游玩偏好", "这份资料设为每次询问".takeIf { asksEveryTime }, top = 22.dp)
                Spacer(Modifier.height(10.dp))
                when {
                    singlePlayerMachine -> JoinNote(
                        "本次将使用“单人游玩”。",
                        "${selected?.name ?: "所选机台"} 仅能容纳一人游玩。玩家资料中的默认游玩偏好不会改变。"
                    )
                    asksEveryTime -> {
                        PlayPreferenceChoiceGroup(
                            selected = selectedPreference,
                            onSelect = onPreferenceChange,
                            passing = soloPassingOption
                        )
                        // Not offered where the player has not allowed the terminal to edit the profile:
                        // the server would put the default back (1.4.2, no silent ignoring).
                        if (!profile.requiresEditingConfirmation) {
                            Spacer(Modifier.height(12.dp))
                            FlowCheckRow(
                                checked = rememberPreference,
                                text = "将本次选择保存为默认游玩偏好，以后不再询问。",
                                onToggle = { onRememberPreferenceChange(!rememberPreference) }
                            )
                        }
                    }
                    else -> {
                        JoinNote(
                            "本次将使用“${profilePreferenceLabel(profile.defaultPreference)}”。",
                            "这是玩家资料中的默认游玩偏好；加入排队以后，可以在登记详情中更改游玩偏好。"
                        )
                        // A profile that always plays alone gets the same choice, on its own.
                        if (profile.defaultPreference == ProfilePlayPreference.SOLO && soloPassingOption != null) {
                            Spacer(Modifier.height(10.dp))
                            FlowListGroup { SoloPassingChoice(soloPassingOption, nested = false) }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            JoinFooter(
                summary = selected?.let { joinSummary(profile.nickname, it) },
                blockedReason = disabledReason,
                button = "完成并加入排队",
                icon = OperationIcon.JOIN_QUEUE,
                onComplete = onComplete
            )
        }
    }
    if (allMachinesOpen) {
        JoinAllMachinesDialog(
            groups = tiles.allGroups,
            selectedMachineId = selectedMachineId,
            onSelect = { machineId ->
                allMachinesOpen = false
                onMachineClick(machineId)
            },
            onDismiss = { allMachinesOpen = false }
        )
    }
}

@Composable
private fun JoinPlayerCard(
    profile: PlayerProfile,
    webAccountBindingEnabled: Boolean,
    webAccountBindingLoading: Boolean,
    webAccountBindingDisabledReason: String,
    onEditProfile: () -> Unit,
    /** Null where the page offers no binding (认领临时登记). */
    onBindWebAccount: (() -> Unit)?
) {
    Column(
        Modifier.fillMaxWidth().clip(JoinPanelShape).background(CardBackground)
            .padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PlayerAvatar(profile, 88.dp)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                profile.nickname,
                color = PrimaryText,
                fontSize = QueueTextSize.DialogTitle,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).alignByBaseline()
            )
            GenderMark(profile.gender.name, QueueTextSize.DialogTitle)
        }
        Spacer(Modifier.height(6.dp))
        // The nickname and the player number only; the rest is in the list under the card
        // (review item 13).
        profile.publicPlayerId?.let { number ->
            Text(
                "玩家编号 $number",
                color = SecondaryText,
                fontSize = QueueTextSize.Body,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FlowProfileEditButton(profile, onEditProfile)
            if (!profile.webAccountBound && onBindWebAccount != null) {
                WebAccountBindingButton(
                    enabled = webAccountBindingEnabled,
                    loading = webAccountBindingLoading,
                    disabledReason = webAccountBindingDisabledReason,
                    onBind = onBindWebAccount
                )
            }
        }
    }
}

@Composable
private fun JoinFacts(rows: List<Pair<String, String>>) {
    // The same rows as the profile page: name, then the value to its left, regular weight
    // (review item 11).
    FlowListGroup {
        rows.forEachIndexed { index, (label, value) ->
            FlowDetailRow(label, value, first = index == 0)
        }
    }
}

/** A white note of the confirm page: what this registration will use, and why. */
@Composable
private fun JoinNote(text: String, small: String? = null) {
    Column(
        Modifier.fillMaxWidth().clip(JoinCardShape).background(CardBackground)
            .border(1.dp, JoinTileBorder, JoinCardShape)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(text, color = PrimaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
        if (small != null) {
            Spacer(Modifier.height(2.dp))
            Text(small, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp)
        }
    }
}

/**
 * The machines of the confirm page: the same single-choice list as 本次游玩偏好 (review item 11;
 * maintainer, 2026-12-22: one radio everywhere, the one of 延后游玩), then 全部机台 where there are
 * more.
 */
@Composable
private fun JoinMachineChoiceList(
    tiles: JoinMachineTiles,
    selectedMachineId: MachineId?,
    onMachineClick: (MachineId) -> Unit,
    onAll: () -> Unit
) {
    FlowListGroup {
        tiles.shown.forEachIndexed { index, choice ->
            val selected = choice.machineId == selectedMachineId
            FlowListRow(
                title = choice.name,
                description = joinMachineDescription(choice),
                onClick = { onMachineClick(choice.machineId) },
                leading = { DialogRadio(selected, enabled = choice.available) },
                dividerInset = if (index > 0) 0.dp else null,
                selected = selected,
                enabled = choice.available,
                disabledReason = choice.unavailableReason,
                descriptionColor = WarningText.takeIf { choice.available && choice.lateNote != null }
            )
        }
        if (tiles.showsAll) {
            FlowListRow(
                title = "全部机台",
                description = if (tiles.allGroups.size > 1) {
                    "共 ${tiles.totalCount} 台，含其他分组。"
                } else {
                    "共 ${tiles.totalCount} 台。"
                },
                onClick = onAll,
                dividerInset = 0.dp,
                trailing = { FlowChevron() }
            )
        }
    }
}

/** The small text of a machine on the confirm page: its wait, or why it cannot be chosen. */
private fun joinMachineDescription(choice: JoinMachineChoice): String = when {
    !choice.available -> choice.unavailableBadge.orEmpty() + "。"
    else -> buildString {
        append(
            when (choice.waitLabel) {
                "很快可以游玩" -> "新登记很快可以游玩。"
                "正在估算" -> "新登记预计等待时间正在估算。"
                "暂时无法估算" -> "新登记预计等待时间暂时无法估算。"
                else -> "新登记预计等待${choice.waitLabel}。"
            }
        )
        choice.lateNote?.let { append(it.trimEnd('。')).append('。') }
    }
}

/** 全部机台: every machine, by group, in the style of choosing a machine to move to. */
@Composable
private fun JoinAllMachinesDialog(
    groups: List<JoinMachineGroup>,
    selectedMachineId: MachineId?,
    onSelect: (MachineId) -> Unit,
    onDismiss: () -> Unit
) {
    ModalSurface(onDismiss, width = 560.dp) {
        Text("选择机台", color = PrimaryText, fontSize = QueueTextSize.DialogTitle, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(QueueSpacing.L))
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            groups.forEachIndexed { groupIndex, group ->
                if (groups.size > 1) {
                    if (groupIndex > 0) Spacer(Modifier.height(QueueSpacing.M))
                    Text(group.name, color = SecondaryText, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                }
                FlowListGroup {
                    group.machines.forEachIndexed { index, choice ->
                        FlowListRow(
                            title = choice.name,
                            description = when {
                                !choice.available -> choice.unavailableReason.orEmpty()
                                choice.lateNote != null -> choice.lateNote
                                else -> "新登记预计等待 ${choice.waitLabel}"
                            },
                            onClick = { onSelect(choice.machineId) },
                            dividerInset = FlowTextDividerInset.takeIf { index > 0 },
                            enabled = choice.available,
                            disabledReason = choice.unavailableReason,
                            selected = choice.machineId == selectedMachineId,
                            trailing = { if (choice.available) FlowChevron() }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(13.dp))
        CancelAction(onDismiss)
    }
}

/** “Rin”将加入 右侧国框·机台 B，新登记预计等待 很快可以游玩。 */
private fun joinSummary(nickname: String, machine: JoinMachineChoice): AnnotatedString = buildAnnotatedString {
    append("“$nickname”将加入 ")
    withStyle(SpanStyle(color = PrimaryText, fontWeight = FontWeight.SemiBold)) { append(machine.name) }
    append("，新登记预计等待 ")
    withStyle(SpanStyle(color = PrimaryText, fontWeight = FontWeight.SemiBold)) { append(machine.waitLabel) }
    append("。")
}

@Composable
private fun JoinFooter(
    summary: AnnotatedString?,
    blockedReason: String?,
    button: String,
    icon: OperationIcon? = null,
    onComplete: () -> Unit
) {
    // The same main button as every step page (maintainer, 2026-12-22: one look).
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (blockedReason != null) {
                Text(blockedReason, color = WarningText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
            } else if (summary != null) {
                Text(summary, color = SecondaryText, fontSize = QueueTextSize.Body, lineHeight = 20.sp)
            }
        }
        Spacer(Modifier.width(QueueSpacing.L))
        FlowPrimaryButton(button, onComplete, enabled = blockedReason == null, disabledReason = blockedReason, icon = icon)
    }
}

// ---- The confirm page of 认领临时登记 -------------------------------------------------------------

/** The steps of 认领临时登记, as its first page names them. */

/**
 * The second page of 认领临时登记, laid out as the join confirm page (review item 11): the profile
 * on the left, the registration and what changes on the right, the button at the bottom right.
 * That the position stays is said once, under the title.
 */
@Composable
internal fun ClaimConfirmScreen(
    profile: PlayerProfile,
    registrationName: String,
    /** The registration's play preference now, such as 允许他人加入. */
    preferenceLabel: String,
    lastJoined: String,
    note: String?,
    noteWarns: Boolean,
    blockedReason: String?,
    onEditProfile: () -> Unit,
    onComplete: () -> Unit,
    onBack: () -> Unit
) {
    JoinPage(
        onBack = onBack,
        title = "认领临时登记",
        icon = null,
        subtitle = "认领后，当前位置和等待顺序不会改变。"
    ) {
        Column(Modifier.width(JoinPanelWidth).fillMaxHeight().verticalScroll(rememberScrollState())) {
            JoinPlayerCard(
                profile = profile,
                webAccountBindingEnabled = false,
                webAccountBindingLoading = false,
                webAccountBindingDisabledReason = "",
                onEditProfile = onEditProfile,
                onBindWebAccount = null
            )
            Spacer(Modifier.height(14.dp))
            JoinFacts(
                listOf(
                    "默认游玩偏好" to profilePreferenceLabel(profile.defaultPreference),
                    "QQ 号" to (profile.normalizedQqNumber() ?: "未填写"),
                    "上次加入排队" to lastJoined
                )
            )
        }
        Spacer(Modifier.width(JoinColumnGap))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                FlowListGroup {
                    FlowDetailRow("认领的登记", registrationName, first = true)
                    FlowDetailRow("认领后昵称", profile.nickname)
                    FlowDetailRow("本次游玩偏好", preferenceLabel)
                }
                if (note != null) FlowNote(note, if (noteWarns) WarningText else SecondaryText)
            }
            JoinFooter(summary = null, blockedReason = blockedReason, button = "使用这份资料认领登记", onComplete = onComplete)
        }
    }
}

// ---- A temporary registration -----------------------------------------------------------------

@Composable
internal fun JoinTemporaryScreen(
    draftId: String,
    idAlreadyRegistered: Boolean,
    onIdChange: (String) -> Unit,
    onGenerateId: () -> Unit,
    onSuggestNicknames: (Int) -> List<String>,
    tiles: JoinMachineTiles,
    selectedMachineId: MachineId?,
    machineCaption: String?,
    onMachineClick: (MachineId) -> Unit,
    singlePlayerMachine: Boolean,
    selectedPreference: PlayPreference?,
    onPreferenceChange: (PlayPreference) -> Unit,
    soloPassingOption: SoloPassingOption?,
    onFriendPair: () -> Unit,
    blockedReason: String?,
    onComplete: () -> Unit,
    onBack: () -> Unit
) {
    val suggestions = remember { onSuggestNicknames(5) }
    val focusManager = LocalFocusManager.current
    var allMachinesOpen by remember { mutableStateOf(false) }
    val selected = tiles.allGroups.flatMap { it.machines }.firstOrNull { it.machineId == selectedMachineId }
    val message = when {
        idAlreadyRegistered -> "这个昵称已有一份有效登记。"
        else -> null
    }
    // As with a player profile: the button is grey and says why beside it (review item 14).
    val disabledReason = blockedReason ?: when {
        draftId.isBlank() -> "请先输入或选择本次排队使用的昵称。"
        idAlreadyRegistered -> "这个昵称已有一份有效登记。"
        selected == null -> "请先选择机台。"
        else -> null
    }
    fun completeIfValid() {
        if (draftId.isBlank() || idAlreadyRegistered) return
        focusManager.clearFocus()
        onComplete()
    }
    JoinPage(onBack = onBack, title = "创建临时登记", icon = null) {
        Column(
            Modifier.width(JoinPanelWidth).clip(JoinPanelShape).background(CardBackground)
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Text("本次排队使用的昵称", color = SecondaryText, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            FlowTextField(
                value = draftId,
                onValueChange = onIdChange,
                placeholder = "例如：Rin",
                isError = message != null,
                height = 56.dp,
                fontSize = QueueTextSize.CardTitle,
                onDone = ::completeIfValid,
                trailing = {
                    Box(
                        Modifier.height(38.dp).clip(RoundedCornerShape(10.dp)).background(SoftBlue)
                            .clickable(onClick = onGenerateId)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("换一个随机昵称", color = SystemBlue, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
            Text(
                // The label above already says 昵称, and the sentence then fits one line of the column.
                message ?: "最多 18 个字符，不能与其他登记的昵称重复。",
                color = if (message != null) Destructive else SecondaryText,
                fontSize = QueueTextSize.Caption,
                lineHeight = 17.sp,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp)
            )
            if (suggestions.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("也可以直接选择一个随机昵称", color = TertiaryText, fontSize = QueueTextSize.Caption)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(QueueSpacing.S),
                    verticalArrangement = Arrangement.spacedBy(QueueSpacing.S)
                ) {
                    suggestions.forEach { suggestion ->
                        Box(
                            Modifier.height(36.dp).clip(RoundedCornerShape(100.dp))
                                .background(if (suggestion == draftId) SoftBlue else CardBackground)
                                .border(1.dp, if (suggestion == draftId) SystemBlue else Separator, RoundedCornerShape(100.dp))
                                .clickable { onIdChange(suggestion) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                suggestion,
                                color = if (suggestion == draftId) SystemBlue else PrimaryText,
                                fontSize = QueueTextSize.Body
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(JoinColumnGap))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                FlowSectionLabel("机台", machineCaption, top = 0.dp)
                Spacer(Modifier.height(10.dp))
                JoinMachineChoiceList(tiles, selectedMachineId, onMachineClick, onAll = { allMachinesOpen = true })
                FlowSectionLabel("本次游玩偏好", top = 22.dp)
                Spacer(Modifier.height(10.dp))
                if (singlePlayerMachine) {
                    JoinNote("本次将使用“单人游玩”。", "${selected?.name ?: "所选机台"} 仅能容纳一人游玩。")
                } else {
                    PlayPreferenceChoiceGroup(
                        selected = selectedPreference,
                        onSelect = onPreferenceChange,
                        passing = soloPassingOption
                    )
                    FlowSectionLabel("其他方式", top = 18.dp)
                    Spacer(Modifier.height(10.dp))
                    FlowListGroup {
                        FlowListRow(
                            title = "与朋友共同游玩",
                            description = "与朋友组成固定组合，其他玩家不会因此延后。",
                            onClick = onFriendPair,
                            // Tapped without a nickname or machine, it says why (no silent ignoring).
                            enabled = disabledReason == null,
                            disabledReason = disabledReason,
                            leading = {
                                FlowRowIcon(OperationIcon.FORM_PAIR, enabled = disabledReason == null) // the fixed pair's link (2026-12-22)
                            },
                            trailing = { FlowChevron() }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            JoinFooter(
                summary = selected?.takeIf { draftId.isNotBlank() }?.let { joinSummary(draftId.trim(), it) },
                blockedReason = disabledReason,
                button = "完成并加入排队",
                icon = OperationIcon.JOIN_QUEUE,
                onComplete = ::completeIfValid
            )
        }
    }
    if (allMachinesOpen) {
        JoinAllMachinesDialog(
            groups = tiles.allGroups,
            selectedMachineId = selectedMachineId,
            onSelect = { machineId ->
                allMachinesOpen = false
                onMachineClick(machineId)
            },
            onDismiss = { allMachinesOpen = false }
        )
    }
}

/** 今天, 昨天, 3 天前, or the date: when the profile joined last, on the confirm page. */
internal fun joinedAgoLabel(atMillis: Long, nowMillis: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val then = java.time.Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(then, today)
    return when {
        days <= 0L -> "今天"
        days == 1L -> "昨天"
        days < 30L -> "$days 天前"
        then.year == today.year -> "${then.monthValue} 月 ${then.dayOfMonth} 日"
        else -> "${then.year} 年 ${then.monthValue} 月 ${then.dayOfMonth} 日"
    }
}
