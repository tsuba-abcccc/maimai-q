package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.BarReason
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.NoticeBox
import com.abcccc.maimaiqueue.phone.NoticeTone
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.TextLink

// 调整等待顺序 (mockup m_reorder): two ways, chosen at the top. 整个位置: every waiting position of
// the machine as a row with its new and its former name; the three lines on the right drag the
// whole position, so registrations of a position and fixed pairs stay together; 确认调整等待顺序
// sends REPLACE_WAITING_POSITIONS. 单份登记 (1.4.0): every waiting registration as a row, as on the
// terminal's own 调整等待顺序 page, numbered in the waiting order; the two of a fixed pair are one row,
// since the terminal keeps them side by side; 确认调整等待顺序 sends REPLACE_REGISTRATION_ORDER and
// the terminal groups the new order into positions again. 还原 puts either back. The way cannot be
// changed while an adjustment waits, so that switching never drops one unseen.

internal enum class ManagementReorderMode { POSITIONS, REGISTRATIONS }

/** One row of 单份登记: a registration, or the two of a fixed pair; [formerPosition] its position now. */
internal data class ManagementReorderUnit(
    val registrations: List<ManagementRegistration>,
    val formerPosition: Int
)

/** Keep pairs together among other registrations. A lone pair can swap its internal order. */
internal fun managementReorderUnits(positions: List<ManagementWaitingPosition>): List<ManagementReorderUnit> =
    positions.flatMap { position ->
        val units = mutableListOf<ManagementReorderUnit>()
        position.registrations.forEach { registration ->
            val last = units.lastOrNull()
            val pairId = registration.fixedPairId.takeIf { registration.fixedPair }
            if (
                last != null && pairId != null && last.registrations.size == 1 &&
                last.registrations[0].fixedPair && last.registrations[0].fixedPairId == pairId
            ) {
                units[units.lastIndex] = last.copy(registrations = last.registrations + registration)
            } else {
                units += ManagementReorderUnit(listOf(registration), position.index)
            }
        }
        if (positions.size == 1 && units.singleOrNull()?.registrations?.size == 2) {
            position.registrations.map { ManagementReorderUnit(listOf(it), position.index) }
        } else units
    }

/** The numbers in the waiting order the unit at [slot] of [order] takes: “3”, or “3、4” for a pair. */
internal fun managementReorderUnitLabel(units: List<ManagementReorderUnit>, order: List<Int>, slot: Int): String {
    val first = order.take(slot).sumOf { units[it].registrations.size } + 1
    val size = units[order[slot]].registrations.size
    return (first until first + size).joinToString("、")
}

@Composable
internal fun ManagementReorderPage(state: ManagementState, machineId: String) {
    val overview = state.overview
    val machine = overview?.machines?.firstOrNull { it.id == machineId }
    if (overview == null || machine == null) {
        FullPage(title = "调整等待顺序", onBack = state::back) {
            PageNote(if (overview == null) "正在读取" else "这台机台已不在当前配置中。", centred = true, top = 40.dp)
        }
        return
    }
    val positions = machine.waitingPositions.filter { it.registrations.isNotEmpty() }
    val units = managementReorderUnits(positions)
    val solePair = positions.singleOrNull()?.registrations?.let { pair ->
        pair.size == 2 && pair.all { it.fixedPair }
    } == true
    // 单份登记 first: registrations have their own order, positions are made from it (maintainer
    // 2026-12-22: “登记有固有顺序，位置是登记顺序基础上按实际状态和游玩偏好的一个组合”).
    var mode by remember { mutableStateOf(ManagementReorderMode.REGISTRATIONS) }
    val itemCount = if (mode == ManagementReorderMode.POSITIONS) positions.size else units.size
    // Starts again when the terminal's order changes underneath, or the way changes.
    val signature = positions.map { position -> position.registrations.map { Triple(it.registrationId, it.fixedPair, it.fixedPairId) } }
    var order by remember(signature, mode) { mutableStateOf((0 until itemCount).toList()) }
    var dragging by remember(signature, mode) { mutableStateOf<Int?>(null) }
    var offset by remember(signature, mode) { mutableFloatStateOf(0f) }
    val heights = remember(signature, mode) { mutableStateMapOf<Int, Int>() }
    val changed = order != (0 until itemCount).toList()
    val busy = state.isPending(machine.id)
    val reason = when {
        !overview.capabilities.queueReorder -> MANAGEMENT_QUEUE_NO_EDIT_REASON
        mode == ManagementReorderMode.POSITIONS && positions.size < 2 -> "等待位置少于 2 个，不需要调整顺序。"
        mode == ManagementReorderMode.REGISTRATIONS && units.size < 2 ->
            "等待中的登记少于 2 份，不需要调整顺序。"
        else -> ""
    }
    FullPage(
        title = "调整等待顺序",
        subtitle = if (reason.isNotEmpty()) machine.name else if (mode == ManagementReorderMode.REGISTRATIONS && solePair) {
            "${machine.name}。拖动右侧的横线可交换两份登记的先后，固定组合不会解除。"
        } else if (mode == ManagementReorderMode.POSITIONS) {
            "${machine.name}。按住右侧的横线拖动整个位置；位置中的登记和固定组合不会拆开。"
        } else {
            "${machine.name}。按住右侧的横线拖动单份登记；固定组合的两份登记一起移动。确认后，现场终端将按新的顺序重新分为等待位置。"
        },
        onBack = state::back,
        bottom = {
            BarReason(reason)
            BarButton("确认调整等待顺序", enabled = changed && reason.isEmpty() && !busy, onClick = {
                state.queueAction(
                    if (mode == ManagementReorderMode.POSITIONS) {
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.REPLACE_WAITING_POSITIONS,
                            machine = machine,
                            desiredWaitingPositions = order.map { index -> positions[index].registrations.map { it.registrationId } },
                            reason = "管理端调整等待位置顺序"
                        )
                    } else {
                        // The playing registrations stay in front, as the terminal and the server require.
                        ManagementTerminalActionRequest(
                            action = ManagementQueueAction.REPLACE_REGISTRATION_ORDER,
                            machine = machine,
                            desiredRegistrationOrder = machine.playing.map { it.registrationId } +
                                order.flatMap { index -> units[index].registrations.map { it.registrationId } },
                            reason = "管理端调整登记顺序"
                        )
                    },
                    "调整等待顺序",
                    machine.name
                )
                state.back()
            })
            if (changed) {
                TextLink("还原") {
                    order = (0 until itemCount).toList()
                    dragging = null
                    offset = 0f
                }
            }
        }
    ) {
        ReorderModeSwitch(mode, locked = changed) { mode = it }
        if (changed) {
            PageNote("切换调整方式前，请先确认调整或点按“还原”。", top = 8.dp)
        }
        if (positions.flatMap { it.registrations }.any { it.alsoQueuesAtPairedMachine }) {
            Spacer(Modifier.padding(top = 4.dp))
            NoticeBox(null, PAIRED_MACHINE_PLACE_GIVEN_UP_GENERAL_NOTICE, NoticeTone.INFO)
        }
        Spacer(Modifier.padding(top = 4.dp))
        order.forEachIndexed { slot, original ->
            key(mode, original) {
                val lifted = dragging == original
                val moved = slot != original
                Box(
                    Modifier.onSizeChanged { heights[original] = it.height }
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) offset else 0f }
                        .padding(top = 8.dp)
                ) {
                    val handle = if (reason.isNotEmpty() || busy) Modifier else Modifier.pointerInput(original, signature, mode) {
                        detectDragGestures(
                            onDragStart = {
                                dragging = original
                                offset = 0f
                            },
                            onDragEnd = {
                                dragging = null
                                offset = 0f
                            },
                            onDragCancel = {
                                dragging = null
                                offset = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                offset += amount.y
                                val current = order.indexOf(original)
                                if (offset > 0 && current < order.lastIndex) {
                                    val below = heights[order[current + 1]] ?: Int.MAX_VALUE
                                    if (offset > below / 2f) {
                                        order = order.toMutableList().apply { add(current + 1, removeAt(current)) }
                                        offset -= below
                                    }
                                } else if (offset < 0 && current > 0) {
                                    val above = heights[order[current - 1]] ?: Int.MAX_VALUE
                                    if (-offset > above / 2f) {
                                        order = order.toMutableList().apply { add(current - 1, removeAt(current)) }
                                        offset += above
                                    }
                                }
                            }
                        )
                    }
                    if (mode == ManagementReorderMode.POSITIONS) {
                        val position = positions[original]
                        ReorderRow(
                            label = managementPositionName(machine, positions[slot].index),
                            former = "原为${managementPositionName(machine, position.index)}",
                            moved = moved,
                            lifted = lifted,
                            registrations = position.registrations,
                            handle = handle
                        )
                    } else {
                        val unit = units[original]
                        ReorderRow(
                            label = "顺序 ${managementReorderUnitLabel(units, order, slot)}",
                            former = "原为顺序 ${managementReorderUnitLabel(units, units.indices.toList(), original)}",
                            moved = moved,
                            lifted = lifted,
                            registrations = unit.registrations,
                            handle = handle
                        )
                    }
                }
            }
        }
    }
}

/** 整个位置 | 单份登记, drawn as the group switcher of 排队状态; [locked] while an adjustment waits. */
@Composable
private fun ReorderModeSwitch(
    mode: ManagementReorderMode,
    locked: Boolean,
    onSelect: (ManagementReorderMode) -> Unit
) {
    Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(DisabledBackground).padding(3.dp)) {
        listOf(
            ManagementReorderMode.REGISTRATIONS to "单份登记",
            ManagementReorderMode.POSITIONS to "整个位置"
        ).forEach { (value, label) ->
            val on = value == mode
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                    .background(if (on) CardBackground else Color.Transparent)
                    .clickable(enabled = !on && !locked) { onSelect(value) }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (!on && locked) TertiaryText else PrimaryText,
                    fontSize = QueueTextSize.Control,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * One row, as the terminal's 调整等待顺序 row (ReorderRegistrationRow): the order or the position
 * on the left, with what it was under it once moved; the nicknames and their play preference; the
 * handle. No name chips (maintainer 2026-12-21: no pills).
 */
@Composable
private fun ReorderRow(
    label: String,
    former: String,
    moved: Boolean,
    lifted: Boolean,
    registrations: List<ManagementRegistration>,
    handle: Modifier
) {
    val shape = RoundedCornerShape(CardRadius)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp)
            .then(if (lifted) Modifier.shadow(12.dp, shape) else Modifier)
            .clip(shape).background(if (lifted) SoftBlue else CardBackground)
            .border(1.dp, if (lifted) SystemBlue.copy(alpha = .35f) else Separator, shape)
            .padding(start = 17.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(68.dp)) {
            Text(
                label,
                color = if (moved) SystemBlue else TertiaryText,
                fontSize = QueueTextSize.Caption,
                fontWeight = if (moved) FontWeight.Medium else FontWeight.Normal,
                lineHeight = 17.sp
            )
            if (moved) Text(former, color = TertiaryText, fontSize = QueueTextSize.Label, lineHeight = 15.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                registrations.joinToString("、") { it.displayId },
                color = PrimaryText,
                fontSize = QueueTextSize.Control,
                fontWeight = FontWeight.Medium,
                lineHeight = 21.sp
            )
            Text(
                managementReorderLine(registrations),
                color = SecondaryText,
                fontSize = QueueTextSize.Caption,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Box(handle.size(44.dp), contentAlignment = Alignment.Center) {
            Icon(ManagementQueueDragIcon, contentDescription = null, tint = TertiaryText, modifier = Modifier.size(22.dp))
        }
    }
}

/** The small line of a row, as a tile on the home says it: 固定组合, or the play preference. */
internal fun managementReorderLine(registrations: List<ManagementRegistration>): String =
    if (registrations.isNotEmpty() && registrations.all { it.fixedPair }) {
        "固定组合"
    } else {
        registrations.map { if (it.fixedPair) "固定组合" else managementPreferenceLabel(it.preference) }.distinct().joinToString("、")
    }
