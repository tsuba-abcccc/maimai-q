package com.abcccc.maimaiqueue.player.app.ui

import androidx.annotation.RequiresApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.*
import com.abcccc.maimaiqueue.PageBackground
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.blur.*

// Keep all references to the API 33-only renderer behind the platform check in PlayerScaffold.
@RequiresApi(33)
@Composable
internal fun rememberBarMaterial(): BarMaterial {
    val background = PageBackground
    val source = rememberLayerBackdrop(backgroundColor = background)
    return remember(source, background) {
        object : BarMaterial {
            override val capture = Modifier.layerBackdrop(source)

            @Composable
            override fun Draw(underlap: Boolean, bar: @Composable () -> Unit) {
                if (!LocalAppearance.current.progressive) {
                    Box(
                        Modifier.drawBackdrop(
                            backdrop = source,
                            shape = { RectangleShape },
                            effects = { blur(24.dp.toPx()) },
                            onDrawSurface = { drawRect(background.copy(alpha = .52f)) },
                        )
                    ) {
                        bar()
                    }
                    return
                }
                val opacity =
                    animateFloatAsState(
                        if (underlap) 1f else 0f,
                        tween(100, easing = LinearEasing),
                        label = "Scrolling toolbar",
                    )
                val active by remember { derivedStateOf { opacity.value > .001f } }
                val tint =
                    BlurDefaults.blurColors(
                        blendColors =
                            remember(background) {
                                listOf(BlendColorEntry(background.copy(alpha = .3f)))
                            }
                    )
                val status = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
                // The gradient extends into the list. Only the measured bar reserves layout space.
                Layout(
                    modifier = Modifier.fillMaxWidth(),
                    content = {
                        Box(
                            Modifier.fillMaxSize()
                                .graphicsLayer { alpha = opacity.value }
                                .progressiveTextureBlur(
                                    backdrop = source,
                                    shape = RectangleShape,
                                    blurRadius = 80f,
                                    gradient = ProgressiveBlur.Top.copy(curve = .25f),
                                    colors = tint,
                                    enabled = active,
                                )
                        )
                        Box { bar() }
                    },
                ) { children, constraints ->
                    val title = children[1].measure(constraints)
                    val covered =
                        minOf(
                            title.height.toFloat(),
                            (status + TopAppBarDefaults.CollapsedHeight).toPx(),
                        )
                    val extent = ((covered + 20.dp.toPx()) * 1.2f).roundToInt()
                    val band = children[0].measure(Constraints.fixed(title.width, extent))
                    layout(title.width, title.height) {
                        band.place(0, 0)
                        title.place(0, 0)
                    }
                }
            }
        }
    }
}
