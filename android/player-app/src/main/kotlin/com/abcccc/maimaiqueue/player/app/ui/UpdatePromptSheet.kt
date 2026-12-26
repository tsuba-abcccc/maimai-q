package com.abcccc.maimaiqueue.player.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.player.MobileUpdate
import com.abcccc.maimaiqueue.player.MobileUpdatePrompt
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * P9 发现新版本 (design 4.8): a newer app offered by the current venue. [registrationText] is the
 * line for a player with a registration (MobileUpdatePrompt.registrationText).
 */
@Composable
fun UpdatePromptSheet(
    update: MobileUpdate,
    registrationText: String?,
    onDownload: () -> Unit,
    onLater: () -> Unit
) {
    AppSheet(onDismiss = onLater) {
        SheetTitle(MobileUpdatePrompt.title(update))
        listOfNotNull(MobileUpdatePrompt.TEXT, registrationText).forEach { message ->
            Text(
                text = message,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        val context = LocalContext.current
        val dismissThen = LocalSheetDismissThen.current
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                text = "分享",
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, update.apkUrl)
                    }
                    context.startActivity(Intent.createChooser(share, null))
                },
            )
            BarButton(
                text = MobileUpdatePrompt.DOWNLOAD,
                modifier = Modifier.weight(1f),
                onClick = { if (dismissThen != null) dismissThen(onDownload) else onDownload() },
            )
        }
    }
}
