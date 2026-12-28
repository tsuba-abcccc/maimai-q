package com.abcccc.maimaiqueue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.BarReason
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.PageNote
import com.abcccc.maimaiqueue.phone.SectionLabel

// 批量创建临时登记 (docs/plans/management-additions-2026-12.md, 三 甲组; mockup frame C6), from
// 创建登记's 其他方式: the terminal's 批量创建登记 — a machine, a count from 1 to what the machine can
// still take, created at once and numbered by the terminal (never only some of them).

/** 当前没有登记，可以直接开始。 or 当前 N 份登记，还可以创建 M 份; why it cannot take any where it cannot. */
internal fun managementBatchMachineLine(machine: ManagementMachine): String =
    managementCreateMachineReason(machine) ?: if (machine.registrationCount == 0) {
        "当前没有登记，可以直接开始。"
    } else {
        "当前 ${machine.registrationCount} 份登记，还可以创建 ${managementBatchRemaining(machine)} 份"
    }

@Composable
internal fun ManagementBatchCreatePage(state: ManagementState) {
    val overview = state.overview
    val machines = overview?.machines.orEmpty()
    var machineId by remember {
        mutableStateOf(machines.firstOrNull { managementCreateMachineReason(it) == null }?.id)
    }
    val machine = machines.firstOrNull { it.id == machineId && managementCreateMachineReason(it) == null }
    var chosen by remember { mutableIntStateOf(machine?.let(::managementBatchDefaultCount) ?: 2) }
    // What the machine can take now (it may have filled up since); never below 1 on the page.
    val count = machine?.let { chosen.coerceIn(1, managementBatchRemaining(it).coerceAtLeast(1)) } ?: chosen
    val blocked = overview?.let {
        managementAdditionReason(it.capabilities.batchTemporaryRegistrations) ?: managementCreateRegistrationReason(it)
    }.orEmpty()
    val pending = machine != null && state.isPending(machine.id)
    // Sent once: a second tap while the page closes sends nothing.
    var sent by remember { mutableStateOf(false) }
    FullPage(
        title = "批量创建临时登记",
        subtitle = "这些登记将使用“${if (machine?.capacity == 1) "单人游玩" else "允许他人加入"}”，并按创建先后排列在队尾。" +
            "创建后，玩家可以在各自的登记详情中点按“认领”。",
        onBack = { state.back() },
        bottom = {
            BarReason(blocked)
            BarButton(
                "创建 $count 份临时登记",
                enabled = overview != null && blocked.isEmpty() && machine != null && !pending && !sent &&
                    managementBatchCountAllowed(machine, count),
                onClick = {
                    if (sent) return@BarButton
                    val target = machine ?: return@BarButton
                    val current = state.overview ?: return@BarButton
                    sent = true
                    state.track(
                        ManagementOperationLabel("批量创建临时登记", target.name, "已在 ${target.name} 创建 $count 份临时登记。"),
                        setOf(target.id)
                    ) { api -> api.batchCreateTemporaryRegistrations(current, target, count) }
                    // As 创建登记: back to the queue once it is sent; the banner follows it.
                    state.back()
                    if (state.pages.lastOrNull() == ManagementPage.CreateRegistration) state.back()
                }
            )
        }
    ) {
        if (overview == null) {
            PageNote("正在读取", centred = true, top = 40.dp)
            return@FullPage
        }
        SectionLabel("机台")
        Spacer(Modifier.height(10.dp))
        FlowListGroup {
            machines.forEachIndexed { index, item ->
                val reason = managementCreateMachineReason(item)
                val selected = item.id == machine?.id
                FlowListRow(
                    title = item.name,
                    description = managementBatchMachineLine(item),
                    onClick = {
                        if (!selected) {
                            machineId = item.id
                            chosen = managementBatchDefaultCount(item)
                        }
                    },
                    leading = { DialogRadio(selected, enabled = reason == null) },
                    dividerInset = if (index > 0) 0.dp else null,
                    selected = selected,
                    enabled = reason == null,
                    disabledReason = reason
                )
            }
        }
        SectionLabel("数量")
        val most = machine?.let(::managementBatchRemaining) ?: 0
        Row(
            Modifier.padding(top = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BatchStepperButton("−", enabled = machine != null && count > 1) { chosen = count - 1 }
            Text(
                "$count",
                color = if (machine != null) PrimaryText else TertiaryText,
                fontSize = 34.9.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 40.dp)
            )
            BatchStepperButton("+", enabled = machine != null && count < most) { chosen = count + 1 }
        }
    }
}

/** A round − or + of the stepper (.stepper span): 44, the light blue outline, the sign in blue. */
@Composable
private fun BatchStepperButton(sign: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(CardBackground)
            .border(1.dp, if (enabled) ManagementOutlineBlue else Separator, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(sign, color = if (enabled) SystemBlue else TertiaryText, fontSize = 25.6.sp, lineHeight = 28.sp)
    }
}
