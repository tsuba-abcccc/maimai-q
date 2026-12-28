package com.abcccc.maimaiqueue

import androidx.compose.foundation.Image
import com.abcccc.maimaiqueue.phone.SheetTopLine
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.AppSheet
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.DetailRow
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.NoticeBox
import com.abcccc.maimaiqueue.phone.NoticeTone
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel
import com.abcccc.maimaiqueue.phone.SheetTextButton
import com.abcccc.maimaiqueue.phone.SheetTitle
import org.json.JSONObject
import java.time.Instant

// 玩家操作现场队列 in 设置 (1.4.0; docs/plans/remote-player-operations-2026-12.md 五.4, 七; contract
// docs/plans/remote-player-operations-contract-2026-12.md 一, 二; mockups M1–M3). The settings and
// 不允许操作的玩家 are kept by the server itself, not the terminal: they are read from their own
// address, and every change is done at once (ManagementState.direct), nothing to wait for. The
// sentences are those of the web management console (public-site/src/manage/settings/
// playerQueueActions.js), word for word.

internal const val PLAYER_QUEUE_ACTIONS_TITLE = "使用移动设备操作队列"
internal const val PLAYER_QUEUE_ACTIONS_BLOCKED_TITLE = "不允许操作的玩家"
internal const val PLAYER_QUEUE_ACTIONS_BLOCKED_INTRO = "这些玩家不能使用移动设备操作队列；本人的登记仍可以正常操作。"
internal const val PLAYER_QUEUE_ACTIONS_SWITCH = "允许使用移动设备操作队列"
internal const val PLAYER_QUEUE_ACTIONS_VALIDITY_LABEL = "有效时间"
internal const val PLAYER_QUEUE_ACTIONS_VALIDITY_HELP =
    "在现场扫码、在现场终端上用玩家资料登记，或正常游玩一轮，均视为已在现场确认；超过有效时间后，需要再次确认。"
/** The switch on a profile's page, in 玩家账户: the same list as 不允许操作的玩家. */
internal const val PLAYER_QUEUE_ACTIONS_PROFILE_SWITCH = "允许使用移动设备操作队列"
internal const val PLAYER_QUEUE_ACTIONS_PROFILE_SWITCH_TEXT = "关闭后，这名玩家不能使用移动设备操作队列；本人的登记仍可以正常操作。"
private const val ADD_TITLE = "从玩家资料库添加"

internal const val PLAYER_QUEUE_ACTION_VALIDITY_DEFAULT = "HOURS_2"

/** 有效时间, in the page's order: the value, its title and the line under it. */
internal val PLAYER_QUEUE_ACTION_VALIDITIES: List<Triple<String, String, String?>> = listOf(
    Triple("HOURS_1", "1 小时", null),
    Triple("HOURS_2", "2 小时", null),
    Triple("HOURS_3", "3 小时", null),
    Triple("HOURS_5", "5 小时", null),
    // As the server counts it and the manual words it (1.4.2; it said 到当天营业结束为止).
    Triple("TODAY", "当天", "营业时间内到本次营业结束；营业时间外到下一次营业开始。"),
    // 不限 needs no confirmation on site (mockup M2's note).
    Triple("UNLIMITED", "不限", "不需要在现场确认。")
)

/** The overview's part (contract 二.4): what the row of 设置 says. */
internal data class ManagementPlayerQueueActionsState(
    val enabled: Boolean,
    val validity: String,
    val terminalSupported: Boolean
)

/** A profile of 不允许操作的玩家, with the library's fields the server sends with it. */
internal data class ManagementBlockedPlayer(
    val id: String,
    val publicPlayerId: String?,
    val nickname: String,
    val qqNumber: String?,
    val avatarUrl: String?,
    val addedAtMillis: Long?
)

/** GET and PUT /api/queue-management/player-queue-actions (contract 二.1, 二.2). */
internal data class ManagementPlayerQueueActions(
    val enabled: Boolean,
    val validity: String,
    val revision: Long,
    val terminalSupported: Boolean,
    val blocked: List<ManagementBlockedPlayer>
)

/**
 * The page's switch and 有效时间 as changed and not saved yet, with the settings they were changed
 * from ([base], whose revision 保存 sends). Kept in ManagementState, not in the page: the shell
 * shows only the top page, and 不允许操作的玩家 opened over it and closed again finds it.
 */
internal data class ManagementPlayerQueueActionsDraft(
    val enabled: Boolean,
    val validity: String,
    val base: ManagementPlayerQueueActions
) {
    fun says(settings: ManagementPlayerQueueActions): Boolean = enabled == settings.enabled && validity == settings.validity
}

/**
 * The draft once the switch or 有效时间 was set to [enabled] and [validity] over [settings], the
 * settings read last: based on what the draft was based on, or on [settings] for a first change;
 * null where it says what [settings] say, nothing to save then.
 */
internal fun managementPlayerQueueActionsEdited(
    draft: ManagementPlayerQueueActionsDraft?,
    settings: ManagementPlayerQueueActions,
    enabled: Boolean,
    validity: String
): ManagementPlayerQueueActionsDraft? =
    ManagementPlayerQueueActionsDraft(enabled, validity, draft?.base ?: settings).takeUnless { it.says(settings) }

/** The draft once [latest] was read: gone where it now says what the server holds. */
internal fun managementPlayerQueueActionsDraftAfterRead(
    draft: ManagementPlayerQueueActionsDraft?,
    latest: ManagementPlayerQueueActions
): ManagementPlayerQueueActionsDraft? = draft?.takeUnless { it.says(latest) }

/**
 * The draft over [fresh], read again after 保存 was refused (409 SETTINGS_CHANGED: another admin
 * saved meanwhile). Only the fields this admin changed from the old base keep the draft's value;
 * the others take what was saved meanwhile, so that 保存 again does not undo the other admin's
 * change. Null where the result says what [fresh] says.
 */
internal fun managementPlayerQueueActionsRebased(
    draft: ManagementPlayerQueueActionsDraft,
    fresh: ManagementPlayerQueueActions
): ManagementPlayerQueueActionsDraft? = ManagementPlayerQueueActionsDraft(
    enabled = if (draft.enabled != draft.base.enabled) draft.enabled else fresh.enabled,
    validity = if (draft.validity != draft.base.validity) draft.validity else fresh.validity,
    base = fresh
).takeUnless { it.says(fresh) }

internal fun managementPlayerQueueActionValidity(value: Any?): String {
    val text = (value as? String)?.trim()?.uppercase().orEmpty()
    return text.takeIf { candidate -> PLAYER_QUEUE_ACTION_VALIDITIES.any { it.first == candidate } } ?: PLAYER_QUEUE_ACTION_VALIDITY_DEFAULT
}

internal fun parseManagementPlayerQueueActionsState(source: JSONObject) = ManagementPlayerQueueActionsState(
    enabled = source.optBoolean("enabled", false),
    validity = managementPlayerQueueActionValidity(source.opt("validity")),
    terminalSupported = source.optBoolean("terminal_supported", false)
)

internal fun parseManagementPlayerQueueActions(source: JSONObject): ManagementPlayerQueueActions {
    fun JSONObject.text(name: String): String? =
        if (isNull(name)) null else optString(name).trim().takeIf { it.isNotEmpty() }
    val blocked = source.optJSONArray("blocked")?.let { array ->
        (0 until array.length()).mapNotNull { index ->
            val profile = array.optJSONObject(index) ?: return@mapNotNull null
            val id = profile.text("profile_id") ?: return@mapNotNull null
            ManagementBlockedPlayer(
                id = id,
                publicPlayerId = profile.text("public_player_id"),
                nickname = profile.text("nickname") ?: "未命名玩家",
                qqNumber = profile.text("qq_number"),
                avatarUrl = profile.text("avatar_url") ?: profile.text("avatar"),
                addedAtMillis = if (profile.has("added_at") && !profile.isNull("added_at")) profile.optLong("added_at") else null
            )
        }
    }.orEmpty()
    return ManagementPlayerQueueActions(
        enabled = source.optBoolean("enabled", false),
        validity = managementPlayerQueueActionValidity(source.opt("validity")),
        revision = source.optLong("revision", 0L),
        terminalSupported = source.optBoolean("terminal_supported", false),
        blocked = blocked
    )
}

/** The sentence under the page's title; with 不限 chosen it drops “在现场确认过”. */
internal fun managementPlayerQueueActionsIntro(validity: String): String =
    (if (validity == "UNLIMITED") "已登录玩家账户、正在排队的玩家" else "已登录玩家账户、正在排队并且在现场确认过的玩家") +
        "，可以使用移动设备结束本轮、进入游玩位置、记录未到场、移除登记、推进至指定等待位置、撤回至等待顺序和补入至游玩位置。操作日志会写明操作者。"

/** The value of the row in 设置 (M1): 已开启·2 小时, or 未开启. */
internal fun managementPlayerQueueActionsSummary(enabled: Boolean, validity: String): String {
    if (!enabled) return "未开启"
    val option = PLAYER_QUEUE_ACTION_VALIDITIES.firstOrNull { it.first == validity }
    return if (option != null) "已开启·${option.second}" else "已开启"
}

/** 玩家编号 300218·12 月 10 日添加 (M3), each part where there is one. */
internal fun managementBlockedPlayerDetail(player: ManagementBlockedPlayer): String {
    val added = player.addedAtMillis?.takeIf { it > 0L }?.let {
        val date = Instant.ofEpochMilli(it).atZone(MANAGEMENT_VENUE_ZONE)
        "${date.monthValue} 月 ${date.dayOfMonth} 日添加"
    }
    return joinDetail(player.publicPlayerId?.let { "玩家编号 $it" }.orEmpty(), added.orEmpty())
}

/**
 * A profile of the list as its row shows it: the list's own fields, with the library's where
 * the server left them out.
 */
internal fun managementBlockedPlayerView(player: ManagementBlockedPlayer, library: ManagementProfile?): ManagementBlockedPlayer =
    player.copy(
        nickname = player.nickname.takeIf { it != "未命名玩家" } ?: library?.nickname ?: player.nickname,
        publicPlayerId = player.publicPlayerId ?: library?.publicPlayerId,
        avatarUrl = player.avatarUrl ?: library?.avatarUrl
    )

/**
 * The parts of a log entry's sentence around the player who did it (M4: “由“北川”操作。”, the
 * nickname opens that player's profile): before, the nickname, after; null where the entry names
 * no such player, or its sentence does not hold the name.
 */
internal fun managementLogActorParts(entry: ManagementLogEntry): Triple<String, String, String>? {
    val name = entry.actorName ?: return null
    if (entry.actorProfileId == null) return null
    // 由“X”操作。 and 由“X”本人操作。 (the terminal names its own operator from 1.4.1).
    val at = entry.detail.lastIndexOf("由“$name”")
    if (at < 0) return null
    val start = at + "由“".length
    return Triple(entry.detail.substring(0, start), name, entry.detail.substring(start + name.length))
}

// ---- the requests ---------------------------------------------------------------------------

private const val PLAYER_QUEUE_ACTIONS_PATH = "/api/queue-management/player-queue-actions"

internal suspend fun ManagementApi.fetchPlayerQueueActions(): ManagementPlayerQueueActions =
    parseManagementPlayerQueueActions(JSONObject(call("GET", PLAYER_QUEUE_ACTIONS_PATH)))

/** 保存: refused (409 SETTINGS_CHANGED) where the settings changed since [expectedRevision] was read. */
internal suspend fun ManagementApi.updatePlayerQueueActions(
    expectedRevision: Long,
    enabled: Boolean,
    validity: String
): ManagementPlayerQueueActions = parseManagementPlayerQueueActions(
    JSONObject(
        call(
            "PUT",
            PLAYER_QUEUE_ACTIONS_PATH,
            JSONObject().put("expected_revision", expectedRevision).put("enabled", enabled).put("validity", validity)
        )
    )
)

/** 不允许操作的玩家: adds ([blocked]) or removes the profile; both may be sent again. */
internal suspend fun ManagementApi.setPlayerQueueActionsBlocked(profileId: String, blocked: Boolean): ManagementPlayerQueueActions =
    parseManagementPlayerQueueActions(
        JSONObject(call(if (blocked) "PUT" else "DELETE", "$PLAYER_QUEUE_ACTIONS_PATH/blocked/${java.net.URLEncoder.encode(profileId, "UTF-8")}"))
    )

/**
 * Adds the profile to 不允许操作的玩家 ([blocked]) or takes it off; the banner says what was done.
 * Also the switch on the profile's page. [onFinished] runs either way.
 */
internal fun ManagementState.setPlayerQueueActionsBlocked(
    profileId: String,
    nickname: String,
    blocked: Boolean,
    onFinished: (() -> Unit)? = null
) {
    val generation = lookedAt
    direct(
        ManagementOperationLabel(
            if (blocked) "不允许使用移动设备操作队列" else "允许使用移动设备操作队列",
            nickname,
            if (blocked) "已停用这名玩家使用移动设备操作队列的功能。" else "已恢复这名玩家使用移动设备操作队列的功能。"
        ),
        onFinished = onFinished
    ) { api ->
        val answer = api.setPlayerQueueActionsBlocked(profileId, blocked)
        // An answer landing after 查看测试数据 or 返回正式数据 belongs to the data left.
        if (isLookingAt(generation)) keepPlayerQueueActions(answer)
        nickname
    }
}

// ---- the pages ------------------------------------------------------------------------------

/** M2: the switch, 有效时间, how a player confirms being on site, and the row of the list. */
@Composable
internal fun ManagementPlayerQueueActionsPage(state: ManagementState) {
    val settings = state.playerQueueActions
    // The draft is the state's (ManagementPlayerQueueActionsDraft); without one the page shows the
    // settings read, so a change read meanwhile shows at once where nothing was changed.
    val draft = state.playerQueueActionsDraft
    val saving = state.playerQueueActionsSaving
    val close = rememberPageCloser(state)
    LaunchedEffect(Unit) { state.loadPlayerQueueActions() }
    // Kept while 不允许操作的玩家 covers the page; the page closed (返回, 保存), it is forgotten.
    DisposableEffect(Unit) {
        onDispose {
            val open = state.pages.any { it is ManagementPage.Settings && it.section == PLAYER_QUEUE_ACTIONS_SECTION }
            if (!open) state.forgetPlayerQueueActionsDraft()
        }
    }
    val editable = !saving && !state.serverUnreachable
    val shown = draft?.let { it.enabled to it.validity } ?: settings?.let { it.enabled to it.validity }
    FullPage(
        title = PLAYER_QUEUE_ACTIONS_TITLE,
        subtitle = managementPlayerQueueActionsIntro(shown?.second ?: settings?.validity ?: PLAYER_QUEUE_ACTION_VALIDITY_DEFAULT),
        onBack = { state.back() },
        bottom = if (settings != null && shown != null) {
            {
                BarButton(
                    "保存",
                    enabled = editable && draft != null,
                    onClick = { state.savePlayerQueueActions(onDone = close) }
                )
            }
        } else {
            null
        }
    ) {
        when {
            settings == null && state.playerQueueActionsLoading -> PlayerQueueActionsWaiting()
            settings == null -> PlayerQueueActionsLoadFailed(state)
            shown != null -> {
                if (!settings.terminalSupported) NoticeBox(null, MANAGEMENT_TERMINAL_NOT_UPDATED, NoticeTone.WARNING)
                RowGroup(top = 14.dp) {
                    SettingsPlainSwitchRow(PLAYER_QUEUE_ACTIONS_SWITCH, shown.first, enabled = editable) {
                        state.editPlayerQueueActions(it, shown.second)
                    }
                }
                SectionLabel(PLAYER_QUEUE_ACTIONS_VALIDITY_LABEL)
                RowGroup {
                    PLAYER_QUEUE_ACTION_VALIDITIES.forEachIndexed { index, (value, title, description) ->
                        if (index > 0) RowDivider(0.dp)
                        ValidityRow(title, description, selected = shown.second == value, enabled = editable) {
                            state.editPlayerQueueActions(shown.first, value)
                        }
                    }
                }
                FieldHelp(PLAYER_QUEUE_ACTIONS_VALIDITY_HELP)
                RowGroup(top = 14.dp) {
                    DetailRow(PLAYER_QUEUE_ACTIONS_BLOCKED_TITLE, "${settings.blocked.size} 名") {
                        state.open(ManagementPage.Settings(PLAYER_QUEUE_ACTIONS_BLOCKED_SECTION))
                    }
                }
            }
        }
    }
}

internal const val PLAYER_QUEUE_ACTIONS_SECTION = "playerQueueActions"
internal const val PLAYER_QUEUE_ACTIONS_BLOCKED_SECTION = "playerQueueActionsBlocked"

/** M3: the players who may not operate the queue, each with a red 移除; 从玩家资料库添加 at the bottom. */
@Composable
internal fun ManagementPlayerQueueActionsBlockedPage(state: ManagementState) {
    val settings = state.playerQueueActions
    // The profiles being added or taken off, greyed until the server answers.
    var busy by remember { mutableStateOf(emptySet<String>()) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (state.playerQueueActions == null) state.loadPlayerQueueActions() }
    val library = state.overview?.profiles.orEmpty()
    val libraryById = library.associateBy { it.id }
    val rows = settings?.blocked.orEmpty().map { managementBlockedPlayerView(it, libraryById[it.id]) }
    val operable = !state.serverUnreachable
    fun change(id: String, nickname: String, blocked: Boolean) {
        if (!operable || id in busy) return
        busy = busy + id
        state.setPlayerQueueActionsBlocked(id, nickname, blocked) { busy = busy - id }
    }
    FullPage(
        title = PLAYER_QUEUE_ACTIONS_BLOCKED_TITLE,
        subtitle = PLAYER_QUEUE_ACTIONS_BLOCKED_INTRO,
        onBack = { state.back() },
        bottom = if (settings != null) {
            { BarButton(ADD_TITLE, onClick = { adding = true }, enabled = operable, secondary = true, icon = ManagementQueuePlusIcon) }
        } else {
            null
        }
    ) {
        when {
            settings == null && state.playerQueueActionsLoading -> PlayerQueueActionsWaiting()
            settings == null -> PlayerQueueActionsLoadFailed(state)
            rows.isEmpty() -> PageNote("还没有不允许操作的玩家", centred = true, top = 18.dp)
            else -> RowGroup(top = 14.dp) {
                rows.forEachIndexed { index, row ->
                    if (index > 0) RowDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BlockedPlayerAvatar(row.id, row.nickname, row.avatarUrl, state.endpoint, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(row.nickname, color = PrimaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
                            val detail = managementBlockedPlayerDetail(row)
                            if (detail.isNotEmpty()) {
                                Text(detail, color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 21.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                        val removable = operable && row.id !in busy
                        Box(
                            Modifier.heightIn(min = 44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .clickable(enabled = removable) { change(row.id, row.nickname, false) }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("移除", color = if (removable) Destructive else TertiaryText, fontSize = QueueTextSize.Body, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
    if (adding) {
        AddBlockedPlayerSheet(
            state,
            blockedIds = rows.mapTo(HashSet()) { it.id },
            onDismiss = { adding = false }
        ) { profile ->
            adding = false
            change(profile.id, profile.nickname, true)
        }
    }
}

/** The profiles not on the list, searchable as 创建登记's chooser; [onPick] gets the one tapped. */
@Composable
private fun AddBlockedPlayerSheet(
    state: ManagementState,
    blockedIds: Set<String>,
    onDismiss: () -> Unit,
    onPick: (ManagementProfile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val profiles = state.overview?.profiles.orEmpty()
    val available = profiles.filter { it.id !in blockedIds }.sortedByDescending { it.updatedAtMillis }
    val normalized = query.trim().lowercase()
    val shown = available.filter { profile ->
        normalized.isEmpty() || listOfNotNull(profile.nickname, profile.publicPlayerId, profile.qqNumber).any { it.lowercase().contains(normalized) }
    }
    AppSheet(onDismiss = onDismiss) {
        SheetTitle(ADD_TITLE)
        SheetTopLine()
        Spacer(Modifier.padding(top = 6.dp))
        InputField(value = query, onValueChange = { query = it }, placeholder = "搜索昵称、QQ 号或玩家编号")
        when {
            profiles.isEmpty() -> PageNote("还没有玩家资料", centred = true, top = 18.dp)
            available.isEmpty() -> PageNote("玩家资料库中的玩家都已在名单中。", centred = true, top = 18.dp)
            shown.isEmpty() -> {
                PageNote("没有符合搜索条件的玩家", centred = true, top = 18.dp)
                PageNote("请尝试其他昵称、QQ 号或玩家编号。", centred = true, top = 4.dp)
            }
            else -> RowGroup(top = 12.dp) {
                shown.forEachIndexed { index, profile ->
                    if (index > 0) RowDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onPick(profile) }
                            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BlockedPlayerAvatar(profile.id, profile.nickname, profile.avatarUrl, state.endpoint, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(profile.nickname, color = PrimaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
                            profile.publicPlayerId?.let {
                                Text("玩家编号 $it", color = SecondaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp)
                            }
                        }
                    }
                }
            }
        }
        SheetTextButton("取消", onClick = onDismiss)
    }
}

/** A profile's picture where it has one, otherwise its first character on one of the six colours. */
@Composable
private fun BlockedPlayerAvatar(id: String, nickname: String, avatarUrl: String?, endpoint: String, size: Dp) {
    val colors = listOf(
        Color(0xFF2F6B9A), Color(0xFF3B7D5C), Color(0xFF8B5E83),
        Color(0xFFA05A4A), Color(0xFF58677C), Color(0xFF8A6A24)
    )
    val color = colors[(id.hashCode() and Int.MAX_VALUE) % colors.size]
    val initial = nickname.codePoints().findFirst().let { if (it.isPresent) String(Character.toChars(it.asInt)) else "" }
    val address = remember(avatarUrl, endpoint) { managementAvatarAddress(avatarUrl, endpoint) }
    var picture by remember(address) { mutableStateOf(PlayerAvatarImageLoader.cached(address)) }
    LaunchedEffect(address) { if (picture == null && address != null) picture = PlayerAvatarImageLoader.load(address) }
    Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        val shown = picture
        if (shown == null) {
            Text(initial, color = Color.White, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.SemiBold)
        } else {
            Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** An option of 有效时间 (.opts .lr of M2): 52 high, the title, the line under it where it has one. */
@Composable
private fun ValidityRow(title: String, description: String?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(if (selected) SelectedRowBackground else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick).heightIn(min = MinTouchTarget)
            .padding(horizontal = QueueSpacing.L, vertical = QueueSpacing.M),
        horizontalArrangement = Arrangement.spacedBy(QueueSpacing.L),
        verticalAlignment = if (description == null) Alignment.CenterVertically else Alignment.Top
    ) {
        // The same row as DialogChoiceList: the mark at the title, not at the middle of two lines.
        DialogRadio(selected, enabled, Modifier.padding(top = if (description == null) 0.dp else 1.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) PrimaryText else TertiaryText, fontSize = QueueTextSize.Control, fontWeight = FontWeight.Medium, lineHeight = 21.sp)
            if (description != null) {
                Text(description, color = if (enabled) SecondaryText else TertiaryText, fontSize = QueueTextSize.Caption, lineHeight = 17.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun PlayerQueueActionsWaiting() {
    Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = SystemBlue)
    }
}

@Composable
private fun PlayerQueueActionsLoadFailed(state: ManagementState) {
    PageNote(state.playerQueueActionsLoadError ?: "暂时无法连接服务端。", centred = true, top = 24.dp)
    SettingsActionRow("重新获取", centred = true) { state.loadPlayerQueueActions() }
}
