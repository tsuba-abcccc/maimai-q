package com.abcccc.maimaiqueue.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.Destructive
import com.abcccc.maimaiqueue.NoShowStatusColor
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SecondaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text

// Rows of a settings-like group (.dr, .sw), shared with the management app since 2026-12-13.

/** A row of a group (.dr): its name, the value in grey (in blue when it asks for attention, [notice]) and “›”. */
@Composable
fun DetailRow(label: String, value: String, notice: Boolean = false, expanded: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = PrimaryText, fontSize = 15.sp)
        // The value takes the room left and wraps there, so a long one never pushes “›” off the row.
        Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterEnd) {
            if (value.isNotEmpty()) {
                Text(value, color = if (notice) SystemBlue else SecondaryText, fontSize = 15.sp, textAlign = TextAlign.End)
            }
        }
        Box(Modifier.rotate(if (expanded) 90f else 0f)) { RowChevron(18.dp) }
    }
}

/** The mockup's switch (.sw): a 46 × 28 track, blue when on, with a white 24 knob; the row takes the tap. */
@Composable
fun AppSwitch(checked: Boolean, enabled: Boolean = true) {
    val knobOffset by androidx.compose.animation.core.animateDpAsState(if (checked) 20.dp else 2.dp, label = "switch")
    // The same modifier chain whether enabled or not: adding the alpha layer only while disabled
    // left the track undrawn on a switch that became enabled on screen (management end-to-end
    // run, 2026-12-13), and it faded only the knob, as it came after the background.
    Box(
        Modifier.size(width = 46.dp, height = 28.dp).alpha(if (enabled) 1f else .45f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (checked) SystemBlue else Color(0xFFE9E9EB))
    ) {
        Box(
            Modifier.padding(start = knobOffset, top = 2.dp).size(24.dp)
                .shadow(1.dp, CircleShape).clip(CircleShape).background(Color.White)
        )
    }
}

/** A switch row (.dr.sub): name, switch, and the explanation under them (red when it says what went wrong). */
@Composable
fun SwitchRow(
    title: String,
    /** Null where the title says it all. */
    description: String?,
    checked: Boolean,
    errorText: Boolean = false,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Column(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = if (enabled) PrimaryText else com.abcccc.maimaiqueue.TertiaryText, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            AppSwitch(checked, enabled)
        }
        if (description != null) {
            Text(
                description,
                color = if (errorText) NoShowStatusColor else SecondaryText,
                fontSize = 11.sp,
                lineHeight = 16.5.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
    }
}
