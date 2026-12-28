package com.abcccc.maimaiqueue.phone

import androidx.compose.ui.graphics.vector.ImageVector
import com.abcccc.maimaiqueue.OperationIconPath
import com.abcccc.maimaiqueue.circlePath
import com.abcccc.maimaiqueue.strokeIcon

/**
 * Tab icons of the phone apps. 排队状态 is the player app's (moved here unchanged); 玩家资料库
 * (丙, stacked profile cards) and 设置 (甲, gear) were chosen for the management app on 2026-12-13
 * (docs/plans/management-redesign-2026-12.md, decision 2; candidates drawn by
 * tmp/claude-work/ui-review/management-redesign/icons.py).
 */
object PhoneIcons {
    /** 排队状态: the playing position over two waiting rows. */
    val QueueTab: ImageVector get() = com.abcccc.maimaiqueue.OperationIcon.QUEUE_STATUS.imageVector

    /** 设置: a gear of eight teeth. */
    val SettingsTab: ImageVector by lazy {
        strokeIcon(
            "SettingsTab",
            OperationIconPath("M10.08 4.85 L10.47 2.32 L13.53 2.32 L13.92 4.85 A7.4 7.4 0 0 1 15.70 5.59 L17.76 4.07 L19.93 6.24 L18.41 8.30 A7.4 7.4 0 0 1 19.15 10.08 L21.68 10.47 L21.68 13.53 L19.15 13.92 A7.4 7.4 0 0 1 18.41 15.70 L19.93 17.76 L17.76 19.93 L15.70 18.41 A7.4 7.4 0 0 1 13.92 19.15 L13.53 21.68 L10.47 21.68 L10.08 19.15 A7.4 7.4 0 0 1 8.30 18.41 L6.24 19.93 L4.07 17.76 L5.59 15.70 A7.4 7.4 0 0 1 4.85 13.92 L2.32 13.53 L2.32 10.47 L4.85 10.08 A7.4 7.4 0 0 1 5.59 8.30 L4.07 6.24 L6.24 4.07 L8.30 5.59 A7.4 7.4 0 0 1 10.08 4.85 z"),
            OperationIconPath(circlePath(12f, 12f, 3f))
        )
    }
}
