package com.abcccc.maimaiqueue

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

internal const val VENUES_API = "/api/queue-management/venues"

internal data class ManagedVenue(
    val id: String, val code: String, val name: String, val city: String, val description: String, val active: Boolean
) {
    val label get() = name.ifBlank { "未命名机厅" }
    val summary get() = listOf(city, code).filter { it.isNotBlank() }.joinToString("　")
}

internal data class ManagementDirectory(
    val id: String, val code: String, val name: String, val url: String, val venues: List<ManagedVenue>
) {
    val active get() = venues.filter { it.active }

    fun caption(venue: ManagedVenue): String =
        if (venue.name.isBlank() || venues.any { it.id != venue.id && it.label == venue.label }) {
            "${venue.label}（${venue.code}）"
        } else venue.label
}

private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
private fun JSONObject.rows(key: String): List<JSONObject> {
    val array = optJSONArray(key) ?: return emptyList()
    return List(array.length()) { array.getJSONObject(it) }
}

private fun JSONObject.venueInfo() = ManagedVenue(
    getString("id"), getString("code"), text("name"), text("city"), text("description"), getString("status") == "ACTIVE"
)

internal fun parseManagementDirectory(raw: String): ManagementDirectory {
    val data = JSONObject(raw)
    val instance = data.getJSONObject("instance")
    val venues = data.getJSONArray("venues")
    return ManagementDirectory(
        instance.getString("instance_id"), instance.getString("code"), instance.text("name"),
        instance.text("public_url"), List(venues.length()) { venues.getJSONObject(it).venueInfo() }
    )
}

internal suspend fun ManagementApi.readDirectory() = parseManagementDirectory(call("GET", VENUES_API))

// An explicit selection which has gone away must never silently move to another queue.
internal fun selectedManagementVenue(active: List<ManagedVenue>, saved: String?): String? =
    if (saved != null) active.find { it.id == saved }?.id else active.singleOrNull()?.id

private fun stamp(value: Long): String =
    if (value > 0) SimpleDateFormat("M 月 d 日 HH:mm", Locale.CHINA).format(Date(value)) else "暂无记录"

@Composable
internal fun VenuePickerLink(state: ManagementState) {
    val directory = state.directory ?: return
    val venue = state.currentVenue ?: return
    if (!state.canChoose) {
        if (state.unsynced) PageNote(directory.caption(venue))
        return
    }
    Row(
        Modifier.clickable { state.open(ManagementPage.Choose) }.heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(directory.caption(venue), color = SystemBlue, fontSize = QueueTextSize.Control,
            modifier = Modifier.weight(1f, fill = false))
        RowChevron(16.dp)
    }
}

@Composable
internal fun ManagementUnsynced(state: ManagementState) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = PageGutter)) {
        when (state.selectedTab) {
            1 -> TabPageHeader("玩家资料库", OperationIcon.PROFILE_LIBRARY)
            2 -> TabPageHeader("操作日志", OperationIcon.LOG)
            else -> TabPageHeader("排队登记")
        }
        VenuePickerLink(state)
        PageNote("现场终端尚未同步。")
        TextLink("查看机厅信息", centred = false) {
            state.venueId?.let { state.open(ManagementPage.Venue(it)) }
        }
    }
}

@Composable
internal fun ManagementVenueList(state: ManagementState, choosing: Boolean, root: Boolean = false) {
    LaunchedEffect(Unit) { if (!root) state.reloadDirectory() }
    val directory = state.directory
    FullPage(if (choosing) "选择机厅" else "机厅管理", onBack = if (root) null else state::back) {
        if (state.listing) PageNote("正在读取机厅列表。")
        state.directoryError?.let { PageNote(it, color = Destructive) }
        if (directory != null) {
            if (directory.active.isEmpty()) PageNote("暂无启用的机厅。请启用已有机厅，或新建机厅。")
            for (enabled in listOf(true, false)) {
                val items = directory.venues.filter { it.active == enabled }
                if (items.isEmpty() || (choosing && !enabled)) continue
                if (!choosing) SectionLabel(if (enabled) "已启用" else "已停用")
                RowGroup {
                    items.forEachIndexed { i, venue ->
                        if (i > 0) RowDivider()
                        val selected = venue.id == state.venueId
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = !state.listing && !state.serverUnreachable) {
                                if (choosing) state.chooseVenue(venue.id) else state.open(ManagementPage.Venue(venue.id))
                            }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(venue.label, color = if (selected && choosing) SystemBlue else PrimaryText,
                                    fontWeight = FontWeight.Medium, fontSize = QueueTextSize.Control)
                                Text(venue.summary + if (!choosing && selected) "　当前机厅" else "",
                                    color = SecondaryText, fontSize = QueueTextSize.Caption)
                            }
                            if (!choosing) RowChevron(16.dp)
                            else if (selected) Icon(TickIcon, "当前机厅", tint = SystemBlue, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            if (!choosing) RowGroup {
                SettingsActionRow("新建机厅") { state.open(ManagementPage.EditVenue()) }
                RowDivider()
                DetailRow("服务端信息", directory.name.ifBlank { directory.code }) { state.open(ManagementPage.Instance) }
            }
        }
        TextLink("重新读取") { state.reloadDirectory() }
        if (root) TextLink("连接服务端") { state.open(ManagementPage.Connect) }
    }
}

@Composable
internal fun ManagementVenueEditor(state: ManagementState, venue: ManagedVenue? = null, instance: Boolean = false) {
    val directory = state.directory ?: return
    val scope = rememberCoroutineScope()
    val create = !instance && venue == null
    var name by remember { mutableStateOf(if (instance) directory.name else venue?.name.orEmpty()) }
    var city by remember { mutableStateOf(venue?.city.orEmpty()) }
    var description by remember { mutableStateOf(venue?.description.orEmpty()) }
    var copy by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val requestId = remember(name.trim(), city.trim(), description.trim(), copy) { UUID.randomUUID().toString() }
    fun String.fits(max: Int) = codePointCount(0, length) <= max
    val valid = name.isNotBlank() && name.trim().fits(40) && city.trim().fits(20) && description.trim().fits(200)
    fun submit() {
        if (!valid || saving) return
        saving = true
        val service = state.instanceApi()
        scope.launch {
            try {
                val body = JSONObject()
                val path = when {
                    instance -> "/api/queue-management/instance"
                    create -> VENUES_API
                    else -> "$VENUES_API/${venue!!.id}"
                }
                if (instance) body.put("instance_name", name.trim())
                else {
                    body.put("name", name.trim()).put("city", city.trim()).put("description", description.trim())
                    if (create) {
                        body.put("request_id", requestId)
                        copy?.let { body.put("initial_settings", "copy_from").put("copy_from", it) }
                    }
                }
                val result = JSONObject(service.call(if (create) "POST" else "PATCH", path, body))
                val created = if (create) result.getJSONObject("venue").getString("id") else null
                state.back()
                if (created != null) state.open(ManagementPage.Venue(created))
                state.reloadDirectory()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state.fail(managementFailureText(e, "未能保存，请重试。"))
            } finally { saving = false }
        }
    }
    FullPage(
        if (instance) "服务端信息" else if (create) "新建机厅" else "编辑机厅信息",
        onBack = state::back,
        bottom = { BarButton(if (create) "创建机厅" else "保存", ::submit, enabled = valid && !saving) }
    ) {
        if (instance) RowGroup {
            SettingsKeyValueRow("服务端编号", directory.code)
            RowDivider()
            SettingsKeyValueRow("访问地址", directory.url.ifBlank { "未设置" })
        }
        SectionLabel(if (instance) "服务端名称" else "机厅名称")
        InputField(name, { name = it }, "1 至 40 个字符", error = !name.fits(40), enabled = !saving)
        if (!instance) {
            SectionLabel("城市")
            InputField(city, { city = it }, "选填，最多 20 个字符", error = !city.fits(20), enabled = !saving)
            SectionLabel("机厅简介")
            InputField(description, { description = it }, "选填，最多 200 个字符", error = !description.fits(200), enabled = !saving)
        }
        if (create) {
            SectionLabel("初始设置")
            RowGroup {
                RadioRow(copy == null, "使用默认设置", null) { copy = null }
                directory.venues.forEach {
                    RowDivider()
                    RadioRow(copy == it.id, "复制“${it.label}”的设置", it.summary) { copy = it.id }
                }
            }
            if (copy != null) PageNote("复制营业时间、机台和玩家排队操作设置。限制名单、终端、登记和历史记录不会复制。")
            PageNote("新机厅创建后处于停用状态。启用后才能注册终端。")
            if (directory.venues.size == 1) PageNote("创建后，旧版管理端可能无法继续管理机厅。请先更新管理端。", color = Destructive)
        }
    }
}

private data class VenueAction(
    val label: String, val method: String, val path: String, val message: String,
    val device: String? = null, val blocked: String = ""
)

@Composable
internal fun ManagementVenueDetails(state: ManagementState, id: String) {
    val scope = rememberCoroutineScope()
    val path = "$VENUES_API/$id"
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var prompt by remember { mutableStateOf<VenueAction?>(null) }
    var issued by remember { mutableStateOf<Pair<String, JSONObject>?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun submit(action: VenueAction? = null) {
        if (busy) return
        val api = state.instanceApi()
        busy = true
        prompt = null
        scope.launch {
            try {
                if (action != null) {
                    val answer = JSONObject(api.call(action.method, action.path))
                    action.device?.let { issued = it to answer }
                    state.reloadDirectory()
                }
                data = JSONObject(api.call("GET", path)).getJSONObject("venue")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state.fail(managementFailureText(e, "请刷新机厅信息后重试。"))
            } finally { busy = false }
        }
    }
    LaunchedEffect(id) { submit() }
    val v = data?.venueInfo()
    FullPage(v?.label ?: "机厅信息", onBack = state::back) {
        val detail = data
        if (detail != null && v != null) {
            val blockers = detail.rows("disable_blockers").joinToString("") { it.text("message") }
            SectionLabel("机厅信息")
            RowGroup {
                SettingsKeyValueRow("机厅编号", v.code)
                RowDivider()
                SettingsKeyValueRow("城市", v.city.ifBlank { "未填写" })
                RowDivider()
                SettingsKeyValueRow("机厅简介", v.description.ifBlank { "未填写" })
                RowDivider()
                SettingsKeyValueRow("状态", if (v.active) "已启用" else "已停用")
                RowDivider()
                DetailRow("编辑机厅信息", "") { state.open(ManagementPage.EditVenue(v)) }
            }
            val last = detail.optLong("last_snapshot_at")
            SectionLabel("排队状态")
            RowGroup {
                SettingsKeyValueRow("上次同步", if (last > 0) stamp(last) else "尚未同步")
                RowDivider()
                SettingsKeyValueRow("上次同步时的登记", if (last > 0) "${detail.optInt("registration_count")} 份" else "暂无记录")
                RowDivider()
                SettingsKeyValueRow("等待处理的操作", "${detail.optInt("pending_commands")} 项")
            }
            SectionLabel("现场终端")
            val devices = detail.rows("terminals")
            if (devices.isEmpty()) PageNote("暂无绑定的终端。请在启用机厅后到现场终端完成注册。")
            devices.forEach { device ->
                val deviceId = device.getString("id")
                val owner = device.optBoolean("owns_queue")
                RowGroup {
                    SettingsKeyValueRow(device.text("name").ifBlank { "未命名终端" }, deviceId)
                    if (owner) {
                        RowDivider()
                        SettingsKeyValueRow("队列同步终端", if (detail.optBoolean("terminal_online")) "在线" else "离线")
                    }
                    RowDivider()
                    SettingsKeyValueRow("上次联系", stamp(device.optLong("last_seen_at")))
                    RowDivider()
                    SettingsActionRow("解除绑定", enabled = !busy, danger = true) {
                        prompt = VenueAction("解除绑定", "DELETE", "$path/terminals/${Uri.encode(deviceId)}",
                            "这台终端需要重新注册。原机厅的队列、授权和操作不会随终端转移。",
                            listOf(device.text("name"), deviceId).filter { it.isNotBlank() }.joinToString("　"),
                            if (owner) blockers else "")
                    }
                }
            }
            val released = detail.rows("released_terminals")
            if (released.isNotEmpty()) {
                SectionLabel("待重新注册")
                RowGroup {
                    released.forEachIndexed { index, entry ->
                        val deviceId = entry.getString("id")
                        if (index > 0) RowDivider()
                        DetailRow(deviceId, "补发凭证") {
                            prompt = VenueAction("补发凭证", "POST", "$path/terminals/${Uri.encode(deviceId)}/reissue",
                                "原凭证将立即失效。", deviceId)
                        }
                    }
                }
            }
            RowGroup {
                SettingsActionRow(if (v.active) "停用机厅" else "启用机厅", enabled = !busy, danger = v.active) {
                    val count = state.directory?.active?.size ?: 0
                    prompt = if (v.active) VenueAction("停用机厅", "POST", "$path/disable",
                        (if (count == 1) "这是最后一家启用的机厅。" else "") +
                        "停用后玩家无法进入这个机厅。机厅资料和历史记录会保留。", blocked = blockers)
                    else VenueAction("启用机厅", "POST", "$path/enable",
                        "启用后玩家可以选择这个机厅。" + if (count > 0) "请先确认各端已更新，旧版客户端可能无法选择机厅。" else "")
                }
            }
        }
        if (busy) PageNote("正在读取机厅信息。") else TextLink("刷新机厅信息") { submit() }
    }
    prompt?.let { action ->
        AppSheet(onDismiss = { prompt = null }) {
            SheetTitle(if (action.blocked.isEmpty()) "${action.label}？" else "暂不能${action.label}")
            SheetText("“${v?.label}”（${v?.code}）" + (action.device?.let { "　$it" } ?: ""))
            SheetText(action.blocked.ifBlank { action.message })
            if (action.blocked.isEmpty()) SheetActions(action.label, { submit(action) }, { prompt = null },
                danger = action.label == "停用机厅" || action.method == "DELETE", enabled = !busy)
            else SheetTextButton("刷新机厅信息") { prompt = null; submit() }
        }
    }
    issued?.let { (device, receipt) ->
        AppSheet(onDismiss = { issued = null }) {
            SheetTitle("重新注册凭证")
            SheetText(device)
            Text(receipt.text("registration_token").chunked(4).joinToString(" "), fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp))
            SheetText("${stamp(receipt.optLong("expires_at"))} 前有效，只能使用一次。关闭后可在“待重新注册”中补发。")
            SheetTextButton("完成") { issued = null }
        }
    }
}

@Composable
internal fun ManagementVenueUsage(state: ManagementState, id: String, name: String) {
    var usage by remember { mutableStateOf<JSONObject?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) {
        failure = null
        try {
            usage = JSONObject(state.api().call("GET", "/api/queue-management/profiles/${Uri.encode(id)}/venue-usage"))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            failure = managementFailureText(error, "暂时无法读取机厅使用情况。")
        }
    }
    FullPage("机厅使用情况", subtitle = name, onBack = state::back) {
        val summary = usage
        if (summary == null) {
            PageNote(failure ?: "正在读取机厅使用情况。")
            if (failure != null) TextLink("重新读取") { attempt++ }
        } else {
            RowGroup { SettingsKeyValueRow("累计使用次数最多的机厅", summary.optJSONObject("frequent_venue")?.venueInfo()?.label ?: "暂无记录") }
            SectionLabel("使用次数")
            val counts = summary.rows("usage")
            if (counts.isEmpty()) PageNote("暂无记录") else RowGroup {
                counts.forEachIndexed { i, item ->
                    val venue = item.getJSONObject("venue").venueInfo()
                    if (i > 0) RowDivider()
                    SettingsKeyValueRow("${venue.label}（${venue.code}）", "${item.optInt("usage_count")} 次")
                }
            }
            SectionLabel("最近到访")
            val visits = summary.rows("recent_visits")
            if (visits.isEmpty()) PageNote("暂无记录") else RowGroup {
                visits.forEachIndexed { i, item ->
                    val venue = state.directory?.venues?.find { it.id == item.text("venue_id") }
                    if (i > 0) RowDivider()
                    SettingsKeyValueRow(venue?.label ?: "未命名机厅", stamp(item.optLong("used_at")))
                }
            }
        }
    }
}
