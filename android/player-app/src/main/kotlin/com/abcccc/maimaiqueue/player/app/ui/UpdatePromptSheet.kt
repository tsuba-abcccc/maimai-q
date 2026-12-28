package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.phone.TextLink
import com.abcccc.maimaiqueue.player.MobileUpdate
import com.abcccc.maimaiqueue.player.MobileUpdatePrompt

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
        SheetText(MobileUpdatePrompt.TEXT)
        if (registrationText != null) SheetText(registrationText, follows = true)
        val context = LocalContext.current
        val dismissThen = LocalSheetDismissThen.current
        SheetFooter {
            Row(Modifier.fillMaxWidth().padding(top = SheetFooterGap).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton("分享", SheetButtonKind.SECONDARY, Modifier.weight(1f).fillMaxHeight()) {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, update.apkUrl)
                    }
                    context.startActivity(Intent.createChooser(share, null))
                }
                SheetButton(MobileUpdatePrompt.DOWNLOAD, SheetButtonKind.PRIMARY, Modifier.weight(1f).fillMaxHeight()) {
                    if (dismissThen != null) dismissThen(onDownload) else onDownload()
                }
            }
            TextLink(MobileUpdatePrompt.LATER) { if (dismissThen != null) dismissThen(onLater) else onLater() }
        }
    }
}
