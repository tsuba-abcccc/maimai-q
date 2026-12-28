package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.abcccc.maimaiqueue.QueueTextSize
import top.yukonga.miuix.kmp.theme.defaultTextStyles

// docs/ui-guide.md, 字号. The same roles apply in the activity and in separate sheet windows.
private fun playerStyle(size: TextUnit, weight: FontWeight = FontWeight.Normal, heading: Boolean = false) =
    TextStyle(fontSize = size, fontWeight = weight, lineHeight = if (heading) 1.25.em else 1.45.em)

internal val playerTextStyles = with(QueueTextSize) {
    defaultTextStyles(
        main = playerStyle(Body),
        paragraph = playerStyle(Body),
        body1 = playerStyle(Body),
        body2 = playerStyle(Caption),
        button = playerStyle(Control, FontWeight.SemiBold),
        footnote1 = playerStyle(Caption),
        footnote2 = playerStyle(Label, FontWeight.Medium),
        headline1 = playerStyle(Control, FontWeight.Medium),
        headline2 = playerStyle(Control, FontWeight.Medium),
        subtitle = playerStyle(Caption, FontWeight.SemiBold),
        title1 = playerStyle(PageTitle, FontWeight.SemiBold, heading = true),
        title2 = playerStyle(SectionTitle, FontWeight.SemiBold, heading = true),
        title3 = playerStyle(DialogTitle, FontWeight.SemiBold, heading = true),
        title4 = playerStyle(CardTitle, FontWeight.SemiBold, heading = true),
    )
}
