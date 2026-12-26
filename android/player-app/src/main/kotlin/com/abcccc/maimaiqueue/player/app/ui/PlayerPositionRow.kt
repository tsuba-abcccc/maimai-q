package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.sp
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
    tiles: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val background = if (playing) SoftBlue else PositionBackground
    val stroke = if (overtime) 2.dp else 1.dp
    Row(
        Modifier.padding(top = top).fillMaxWidth().heightIn(min = 64.dp).clip(shape)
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
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(78.dp).padding(start = 8.dp)) {
            Text(label, color = if (playing) SystemBlue else SecondaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
            if (sub != null) {
                Text(positionSubKeptTogether(sub), color = if (overtime) WarningText else SecondaryText, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 15.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.width(6.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), content = tiles)
    }
}
