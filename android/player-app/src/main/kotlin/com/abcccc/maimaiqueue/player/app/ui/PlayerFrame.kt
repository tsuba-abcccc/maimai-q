package com.abcccc.maimaiqueue.player.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.PageBackground
import com.kyant.backdrop.Backdrop

internal val LocalBarSpace = compositionLocalOf { 0.dp }
internal val LocalGlassPage = compositionLocalOf<Backdrop?> { null }

/**
 * The pages of the bottom bar with the bar floating over them. The bar is not shown on the scan
 * page, which is full-screen and left with 返回. [checkIn]: see [AppTabBar]. [notice] stands over
 * the pages right above the bar, before the fade that hides what scrolls behind the bar.
 */
@Composable
internal fun PlayerFrame(tab: AppTab, select: (AppTab) -> Unit, checkIn: Boolean = false, notice: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    var bottom by remember { mutableStateOf(104.dp) }
    val bar = tab != AppTab.SCAN
    Box(Modifier.fillMaxSize().background(PageBackground)) {
        // A page ends 20 above this (PlayerScaffold): its last item stays clear of the bar.
        CompositionLocalProvider(LocalBarSpace provides if (bar) bottom - BarFade else 0.dp) {
            Box(Modifier.fillMaxSize().background(PageBackground)) { content() }
        }
        if (bar) {
            Box(
                Modifier.align(Alignment.BottomCenter).onSizeChanged {
                    bottom = with(density) { it.height.toDp() }
                }
            ) {
                AppTabBar(tab, checkIn, select)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = if (bar) bottom - BarFade else 0.dp)) { notice() }
    }
}
