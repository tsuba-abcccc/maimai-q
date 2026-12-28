package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.QueueTextSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.PlayingPositionBorderColor
import com.abcccc.maimaiqueue.PositionBackground
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.Separator
import com.abcccc.maimaiqueue.SoftBlue
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.WarningText
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.Dp
import com.abcccc.maimaiqueue.phone.OvertimeBorder
import com.abcccc.maimaiqueue.phone.positionSubKeptTogether

/**
 * Text of [size] stands on the same line and takes the same height in Latin letters and in Chinese
 * characters. By itself a text is as high as its font: of two names in one position “Mika” stood
 * higher than “路过的汽水”, in a lower box. The two distances are those of the Chinese font.
 */
internal fun Modifier.evenLines(size: androidx.compose.ui.unit.TextUnit): Modifier =
    paddingFromBaseline(top = size * 1.16f, bottom = size * .29f)

/** A position as one compact row (design 4.2): name and time on the left, its registrations on the right. */
@Composable
internal fun PlayerPositionRow(
    label: String,
    sub: String?,
    playing: Boolean,
    overtime: Boolean,
    onClick: (() -> Unit)? = null,
    top: Dp = 8.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    /** Connected rows share a divider, except overtime rows which always keep their full outline. */
    bottomBorder: Boolean = true,
    modifier: Modifier = Modifier,
    tiles: @Composable (Modifier) -> Unit
) {
    val background = if (playing) SoftBlue else PositionBackground
    val stroke = if (overtime) 2.dp else 1.dp
    Row(
        modifier.padding(top = top).fillMaxWidth().clip(shape)
            .background(background)
            // Before the border in the chain so it draws after it: the border draws its own
            // content first, then the border stroke; this strip hides only the bottom stroke.
            .then(
                if (bottomBorder || overtime) Modifier else Modifier.drawWithContent {
                    drawContent()
                    val px = stroke.toPx()
                    drawRect(background, topLeft = Offset(0f, size.height - px), size = Size(size.width, px))
                }
            )
            .border(stroke, if (overtime) OvertimeBorder else if (playing) PlayingPositionBorderColor else Separator, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.4f)
        // Leave room for the registration name on a 320 dp phone with larger text.
        val labelWidth = (82.dp * scale).coerceAtMost(104.dp)
        Column(Modifier.width(labelWidth).padding(start = 8.dp)) {
            Text(label, color = if (playing) SystemBlue else SecondaryText, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.SemiBold, lineHeight = playerTextStyles.body1.lineHeight)
            if (sub != null) {
                Text(positionSubKeptTogether(sub), color = if (overtime) WarningText else SecondaryText, fontSize = QueueTextSize.Caption, fontWeight = FontWeight.Medium, lineHeight = playerTextStyles.body1.lineHeight, modifier = Modifier.padding(top = 2.dp))
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            if (maxWidth < 218.dp * scale) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { tiles(Modifier.fillMaxWidth()) }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { tiles(Modifier.weight(1f)) }
            }
        }
    }
}
