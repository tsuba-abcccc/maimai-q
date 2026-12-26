package com.abcccc.maimaiqueue

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import top.yukonga.miuix.kmp.theme.*

/** Legacy controls read these from non-composable drawing helpers too. */
internal var playerColors by mutableStateOf(lightColorScheme())
internal var night by mutableStateOf(false)
val PageBackground
    get() = playerColors.surface
val CardBackground
    get() = playerColors.surfaceContainer
val PrimaryText
    get() = playerColors.onSurface
val SecondaryText
    get() = playerColors.onSurfaceVariantSummary
val TertiaryText
    get() = lerp(CardBackground, PrimaryText, .62f)
val SystemBlue
    get() = playerColors.primary

private fun tone(c: Color, strength: Float = .13f) = lerp(CardBackground, c, strength)

val Separator
    get() = tone(PrimaryText, .14f)
val SoftBlue
    get() = tone(SystemBlue)
val PlayingRegistrationBackground
    get() = tone(SystemBlue, .08f)
val Destructive
    get() = if (night) Color(0xFFFF9996) else Color(0xFFC12D34)
val AbsenceStatusColor
    get() = WarningText
val WarningText
    get() = if (night) Color(0xFFFFBF72) else Color(0xFF945100)
val WarningBackground
    get() = tone(WarningText)
val MachineStoppedColor
    get() = WarningText
val SuccessText
    get() = if (night) Color(0xFF70DDA0) else Color(0xFF15723C)
val SuccessBackground
    get() = tone(SuccessText)
val PreviewBackground
    get() = tone(PrimaryText, .06f)
val NeutralBadgeBackground
    get() = PreviewBackground
val InputBorder
    get() = tone(PrimaryText, .38f)
val AttentionDot
    get() = Color(0xFFFF9500)
val AbsenceStatusBackground
    get() = WarningBackground
val NoShowStatusColor
    get() = Destructive
val NoShowStatusBackground
    get() = tone(Destructive)
val OnlineRegistrationStatusColor
    get() = if (night) Color(0xFF6ADBCD) else Color(0xFF08766C)
val PairedArrangementNoticeColor
    get() = SystemBlue
val OnlineRegistrationStatusBackground
    get() = tone(OnlineRegistrationStatusColor)
val DisabledBackground
    get() = tone(PrimaryText, .09f)
val PositionBackground
    get() = tone(PrimaryText, .04f)
val PlayingPositionBorderColor
    get() = tone(SystemBlue, .36f)
val OvertimeBorderColor
    get() = tone(WarningText, .56f)
val JoinCardBackground
    get() = tone(SystemBlue, .07f)
val JoinCardOutlineColor
    get() = tone(SystemBlue, .48f)
val SelectedRowBackground
    get() = tone(SystemBlue, .1f)
val SelectedRowDivider
    get() = tone(SystemBlue, .24f)
val PlaceholderText
    get() = TertiaryText
val FaintMarkColor
    get() = tone(PrimaryText, .45f)
