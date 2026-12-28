package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.QueueTextSize
import com.abcccc.maimaiqueue.Text
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState

/**
 * What an operation came to, said at the bottom for a moment. Miuix keeps its time and its swipe; it is
 * drawn here, because the library's stands wider than the cards, has rounder corners than any of
 * them and says title and detail in one weight. The message's first line is the title.
 */
@Composable
internal fun ResultSnackbarHost(host: SnackbarHostState, modifier: Modifier = Modifier, edge: androidx.compose.ui.unit.Dp = ControlEdge) {
    SnackbarHost(state = host, modifier = modifier) { data ->
        val message = data.visuals.message
        val detail = message.substringAfter('\n', "")
        Column(
            Modifier.fillMaxWidth().padding(horizontal = edge).padding(bottom = 10.dp)
                .background(if (isSystemInDarkTheme()) Color(0xFF3A3A3C) else Color(0xFF303030), RoundedCornerShape(14.dp))
                .padding(16.dp),
        ) {
            Text(message.substringBefore('\n'), color = Color.White, fontSize = QueueTextSize.Body, fontWeight = FontWeight.Medium)
            if (detail.isNotEmpty())
                Text(detail, color = Color.White.copy(alpha = .75f), fontSize = QueueTextSize.Caption, lineHeight = playerTextStyles.body1.lineHeight, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
