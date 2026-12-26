package com.abcccc.maimaiqueue.player.app.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.abcccc.maimaiqueue.PageBackground
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

internal val LocalBarSpace = compositionLocalOf { 0.dp }
internal val LocalGlassPage = compositionLocalOf<Backdrop?> { null }

@Composable
internal fun PlayerFrame(tab: AppTab, select: (AppTab) -> Unit, content: @Composable () -> Unit) {
    val a = LocalAppearance.current
    val page = PageBackground
    val capture = rememberLayerBackdrop {
        drawRect(page)
        drawContent()
    }
    val glass = a.floating && a.glass && Build.VERSION.SDK_INT >= 33
    val density = LocalDensity.current
    var bottom by remember { mutableStateOf(84.dp) }
    Box(Modifier.fillMaxSize().background(PageBackground)) {
        CompositionLocalProvider(LocalBarSpace provides if (a.floating) bottom + 12.dp else 12.dp) {
            Box(
                Modifier.fillMaxSize()
                    .padding(bottom = if (a.floating) 0.dp else bottom)
                    .then(if (glass) Modifier.layerBackdrop(capture) else Modifier)
                    .background(PageBackground)
            ) {
                content()
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).onSizeChanged {
                bottom = with(density) { it.height.toDp() }
            }
        ) {
            CompositionLocalProvider(LocalGlassPage provides if (glass) capture else null) {
                AppTabBar(tab, select)
            }
        }
    }
}
