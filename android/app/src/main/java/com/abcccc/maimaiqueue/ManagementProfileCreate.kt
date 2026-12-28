package com.abcccc.maimaiqueue

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.phone.BarButton
import com.abcccc.maimaiqueue.phone.FieldHelp
import com.abcccc.maimaiqueue.phone.FullPage
import com.abcccc.maimaiqueue.phone.InputField
import com.abcccc.maimaiqueue.phone.RadioRow
import com.abcccc.maimaiqueue.phone.RowDivider
import com.abcccc.maimaiqueue.phone.RowGroup
import com.abcccc.maimaiqueue.phone.SectionLabel

// 创建玩家资料 (docs/plans/management-additions-2026-12.md, 三 甲组; opened from the button of mockup
// C4): the terminal's 创建玩家资料 on one page, with its fields, defaults, rules and sentences. The
// terminal creates the profile (CREATE_PLAYER_PROFILE) and refuses a QQ number another holds.

private const val CREATE_PROFILE_KEY = "create-profile"

/** A nickname a profile or a registration of the current queue already uses (the terminal's rule). */
internal fun managementNicknameTaken(nickname: String, overview: ManagementOverview): Boolean {
    val name = nickname.trim()
    if (name.isEmpty()) return false
    val registrations = overview.machines.flatMap { it.playing + it.waiting }.map(ManagementRegistration::displayId)
    return (overview.profiles.map(ManagementProfile::nickname) + registrations).any { it.trim().equals(name, ignoreCase = true) }
}

@Composable
internal fun ManagementCreateProfilePage(state: ManagementState) {
    val overview = state.overview
    var nickname by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("UNDISCLOSED") }
    var qq by remember { mutableStateOf("") }
    // The terminal's defaults for a new profile.
    var visibility by remember { mutableStateOf("PUBLIC_WEBSITE") }
    var preference by remember { mutableStateOf("ASK_EVERY_TIME") }
    var checked by remember { mutableStateOf(false) }
    val pending = state.isPending(CREATE_PROFILE_KEY)
    val close = rememberPageCloser(state)
    val nicknameProblem = when {
        overview != null && managementNicknameTaken(nickname, overview) -> "玩家资料库或排队登记中已有相同的昵称。"
        checked && nickname.isBlank() -> "请填写昵称。"
        else -> null
    }
    val qqProblem = managementQqProblem(qq, overview?.profiles.orEmpty(), required = true)
    val shownQqProblem = qqProblem?.takeIf { checked || it == MANAGEMENT_QQ_TAKEN }
    FullPage(
        title = "创建玩家资料",
        onBack = { state.back() },
        bottom = {
            BarButton(
                if (pending) "正在创建" else "创建玩家资料",
                enabled = !pending && overview != null && overview.capabilities.profileEditAll && overview.capabilities.profileCreate,
                onClick = {
                    checked = true
                    val name = nickname.trim()
                    if (name.isEmpty() || (overview != null && managementNicknameTaken(name, overview)) || qqProblem != null) {
                        return@BarButton
                    }
                    state.track(
                        ManagementOperationLabel("创建玩家资料", name, "玩家资料已创建。"),
                        setOf(CREATE_PROFILE_KEY),
                        onDone = close
                    ) { api -> api.createPlayerProfile(name, gender, preference, qq.trim(), visibility) }
                }
            )
        }
    ) {
        SectionLabel("昵称")
        InputField(
            value = nickname,
            onValueChange = { nickname = it.profileCutCodePoints(18) },
            placeholder = "输入现场容易辨认的昵称",
            error = nicknameProblem != null
        )
        FieldHelp(nicknameProblem ?: "最多 18 个字符。", error = nicknameProblem != null)
        SectionLabel("性别")
        ProfileGenderCells(gender) { gender = it }

        SectionLabel("QQ 号")
        InputField(
            value = qq,
            onValueChange = { qq = managementQqDigits(it) },
            placeholder = "输入 QQ 号",
            error = shownQqProblem != null,
            keyboardType = KeyboardType.Number
        )
        shownQqProblem?.let { FieldHelp(it, error = true) }
        SectionLabel("QQ 显示范围")
        RowGroup {
            RadioRow(visibility == "TERMINAL_ONLY", "仅现场终端显示", null) { visibility = "TERMINAL_ONLY" }
            RowDivider(48.dp)
            RadioRow(visibility == "PUBLIC_WEBSITE", "在所有设备上显示", null) {
                visibility = "PUBLIC_WEBSITE"
            }
        }

        SectionLabel("默认游玩偏好")
        RowGroup {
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
