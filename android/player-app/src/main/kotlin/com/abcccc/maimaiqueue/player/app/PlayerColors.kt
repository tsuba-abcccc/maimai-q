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
/**
 * The shared parts know a third grey; on the phone there is one grey for words ([SecondaryText]).
 * It used to be darker than the second, so what matters less stood out more.
 */
val TertiaryText
    get() = SecondaryText
/**
 * The name of a row or a choice that cannot be used now: clearly lighter than a name that can
 * (the reason under it keeps [SecondaryText], so it stays easy to read).
 */
val DisabledText
    get() = lerp(CardBackground, PrimaryText, .42f)
// Keep the original day/night blue for registrations, playing positions and other status marks.
private val dayBlue = lightColorScheme().primary
private val nightBlue = darkColorScheme().primary
val SystemBlue
    get() = if (night) nightBlue else dayBlue
internal val ActionColor
    get() = playerColors.primary
internal val SoftAction
    get() = tone(ActionColor)

private fun tone(c: Color, strength: Float = .13f) = lerp(CardBackground, c, strength)

val Separator
    get() = tone(PrimaryText, .14f)
val SoftBlue
    get() = tone(SystemBlue)
val PlayingRegistrationBackground
    get() = tone(SystemBlue, .08f)
val Destructive
    get() = if (night) Color(0xFFFF9996) else Color(0xFFC12D34)
/** The ground of a filled button that removes or leaves: one red in both themes, white words on it. */
val DestructiveFill
    get() = Color(0xFFC12D34)
/** The soft ground of a button inside a card, by the colour of its words. */
val SoftRed
    get() = tone(Destructive)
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
/**
 * The ground of the 情形控件: grey as in the other clients, a step below the sheet it lies on (a
 * sheet's own ground is grey already), darker than it in both themes.
 */
val SituationBackground
    get() = if (night) lerp(PageBackground, CardBackground, .48f) else lerp(PageBackground, PrimaryText, .035f)
/** Its line above and below when open, and between its items. */
val SituationLine
    get() = lerp(SituationBackground, PrimaryText, .1f)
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
    get() = tone(ActionColor, .1f)
val SelectedRowDivider
    get() = tone(ActionColor, .24f)
val PlaceholderText
    get() = DisabledText
val FaintMarkColor
    get() = tone(PrimaryText, .45f)
