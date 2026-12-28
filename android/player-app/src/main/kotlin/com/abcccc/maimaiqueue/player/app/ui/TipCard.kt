package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.QueueTextSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.CardBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import top.yukonga.miuix.kmp.basic.Icon

/**
 * A card that holds a tip or an explanation, such as what the nickname and gender are shown for
 * on 昵称和性别 (maintainer 2026-12-23). A card in the same background as the other controls,
 * with an info mark, set apart from the form it explains; the caller positions it with [modifier].
 */
@Composable
internal fun TipCard(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBackground)
            // The words 16 from the card's side, top and bottom by what is drawn ([TextCard]).
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Rounded.Info,
            contentDescription = null,
            tint = SystemBlue,
            modifier = Modifier.padding(top = 1.dp).size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            color = PrimaryText,
            fontSize = QueueTextSize.Body,
            lineHeight = playerTextStyles.body1.lineHeight,
        )
    }
}
