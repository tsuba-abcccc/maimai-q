package com.abcccc.maimaiqueue.player.app.ui

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BlurLinear
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CallToAction
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.DesignServices
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.*
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.app.data.VenueScreenData
import org.json.JSONObject
import com.abcccc.maimaiqueue.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle
import kotlin.math.roundToInt

@Composable
internal fun ThemePage(back: () -> Unit) {
    val a = LocalAppearance.current
    var scaleDialog by remember { mutableStateOf(false) }
    PlayerBack(back)
    PlayerScaffold("外观", back) {
        Column(
            Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ThemePreview()
            TabRow(modes, a.mode, { a.mode = it }, Modifier.fillMaxWidth())
            Card(Modifier.fillMaxWidth()) {
                SwitchPreference(
                    a.monet,
                    { a.monet = it },
                    "Monet 动态颜色",
                    summary = "使用系统动态色板",
                    startAction = { ThemeIcon(Icons.Rounded.Wallpaper) },
                )
                if (a.monet) {
                    WindowDropdownPreference(
                        seedNames,
                        a.seed,
                        "种子颜色",
                        startAction = { ThemeIcon(Icons.Rounded.Colorize) },
                        onSelectedIndexChange = { a.seed = it },
                    )
                    WindowDropdownPreference(
                        ThemePaletteStyle.entries.map {
                            if (it == ThemePaletteStyle.Cmf) "CMF" else it.name
                        },
                        a.style,
                        "色板样式",
                        startAction = { ThemeIcon(Icons.Rounded.Style) },
                        onSelectedIndexChange = { a.style = it },
                    )
                    val specs = a.palette.specOptions()
                    WindowDropdownPreference(
                        specs,
                        if (a.canChooseSpec && a.modern) 1 else 0,
                        "色彩规范",
                        enabled = a.canChooseSpec,
                        startAction = { ThemeIcon(Icons.Rounded.DesignServices) },
                        onSelectedIndexChange = { a.modern = it == 1 },
                    )
                }
            }
            Card(Modifier.fillMaxWidth()) {
                if (Build.VERSION.SDK_INT >= 33) {
                    SwitchPreference(
                        a.blur,
                        { a.blur = it },
                        "模糊",
                        summary = "在支持的设备上模糊顶部栏和页面",
                        startAction = { ThemeIcon(Icons.Rounded.BlurOn) },
                    )
                    if (a.blur)
                        SwitchPreference(
                            a.progressive,
                            { a.progressive = it },
                            "顶栏渐进式模糊",
                            summary = "顶栏的模糊强度由上而下逐渐减弱",
                            startAction = { ThemeIcon(Icons.Rounded.BlurLinear) },
                        )
                }
                SwitchPreference(
                    a.floating,
                    { a.floating = it },
                    "浮动底栏",
                    summary = "使用浮动导航底栏",
                    startAction = { ThemeIcon(Icons.Rounded.CallToAction) },
                )
                if (a.floating && Build.VERSION.SDK_INT >= 33)
                    SwitchPreference(
                        a.glass,
                        { a.glass = it },
                        "底栏玻璃",
                        summary = "应用液态玻璃背景效果",
                        startAction = { ThemeIcon(Icons.Rounded.WaterDrop) },
                    )
                if (Build.VERSION.SDK_INT >= 34)
                    SwitchPreference(
                        a.predictive,
                        { a.predictive = it },
                        "预测返回",
                        summary = "使用系统返回手势动画",
                        startAction = { ThemeIcon(Icons.AutoMirrored.Rounded.MenuOpen) },
                    )
            }
            Card(Modifier.fillMaxWidth()) {
                var scale by remember(a.percent) { mutableFloatStateOf(a.percent / 100f) }
                ArrowPreference(
                    "页面缩放",
                    summary = "调整页面内容大小",
                    startAction = { ThemeIcon(Icons.Rounded.AspectRatio) },
                    endActions = { Text("${(scale * 100).roundToInt()}%", color = SecondaryText) },
                    onClick = { scaleDialog = !scaleDialog },
                    holdDownState = scaleDialog,
                    bottomAction = {
                        Slider(
                            value = scale,
                            onValueChange = { value -> scale = value },
                            onValueChangeFinished = { a.percent = pageScalePercent(scale) },
                            valueRange = 0.8f..1.1f,
                            showKeyPoints = true,
                            keyPoints = listOf(0.8f, 0.9f, 1f, 1.1f),
                            magnetThreshold = 0.01f,
                            hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                        )
                    },
                )
            }
        }
        // OverlayDialog is hosted by PlayerScaffold's Miuix Scaffold, so it belongs in its content.
        PageScaleDialog(
            show = scaleDialog,
            currentPercent = { a.percent },
            onPercentChange = { a.percent = it },
            onDismissRequest = { scaleDialog = false },
        )
    }
}

/** The rounded icon in front of a setting, as on maimaid's appearance page. */
@Composable
private fun ThemeIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.padding(end = 6.dp),
        tint = MiuixTheme.colorScheme.onBackground,
    )
}

@Composable
private fun ThemePreview() {
    val view = remember { previewQueueView() }
    val window = LocalWindowInfo.current.containerSize
    if (window.width <= 0 || window.height <= 0) return
    val screenWidth = window.width.toFloat()
    val screenHeight = window.height.toFloat()
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier.fillMaxWidth(.4f)
                .aspectRatio(screenWidth / screenHeight)
                .clip(shape)
                .border(1.dp, MiuixTheme.colorScheme.outline, shape)
                .clearAndSetSemantics { contentDescription = "排队状态页面预览" },
        ) {
            // Lay out at device size so page zoom and navigation keep their own densities.
            val scale = constraints.maxWidth / screenWidth
            val size = with(LocalDensity.current) { DpSize(screenWidth.toDp(), screenHeight.toDp()) }
            Box(Modifier.requiredSize(size).graphicsLayer { scaleX = scale; scaleY = scale }) {
                PlayerFrame(AppTab.QUEUE, {}) {
                    PlayerTabContent(AppTab.QUEUE, view, {}) {
                        QueueStatusTab(
                            view = view,
                            onSignIn = {}, onVenue = {}, onOwnAction = {},
                            onExplain = { _, _, _ -> }, onOpenOwn = {},
                            onRegistration = { _, _ -> }, onMachine = {},
                            selectedGroupId = null, onSelectGroup = {},
                        )
                    }
                }
            }
            // Hit-test this layer instead of the miniature controls. The settings page still scrolls.
            Box(
                Modifier.matchParentSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent()
                    }
                }
            )
        }
    }
}

internal fun previewQueueView(): QueueView {
    val now = 1_795_862_510_000L
    val sample = JSONObject(
        """
        {
          "received_at": $now, "captured_at": $now, "registration_open": true,
          "terminal": {"online": true},
          "machines": {"A": {
            "id": "A", "name": "舞萌 DX · 机台 A", "operational": true,
            "configuration": {"game_type": "MAIMAI_DX", "server": "CHINA", "capacity": 2},
            "playing_started_at": ${now - 300_000},
            "playing": [
              {"display_id": "星野", "preference": "OPEN_TO_JOIN"},
              {"display_id": "小雨", "preference": "OPEN_TO_JOIN"}
            ],
            "waiting_positions": [
              {"index": 1, "estimated_wait_minutes": 10, "registrations": [
                {"display_id": "柚子", "preference": "SOLO"}
              ]},
              {"index": 2, "estimated_wait_minutes": 22, "registrations": [
                {"display_id": "小夏", "preference": "OPEN_TO_JOIN"}
              ]}
            ],
            "registration_count": 4
          }}
        }
        """
    )
    return QueueView(
        data = VenueScreenData(snapshot = QueueSnapshot.read(sample, now), loading = false),
        nowMillis = now,
        signedIn = false,
        venueName = "星光游戏中心",
        newRegistrationWaits = mapOf("A" to 37),
    )
}

@Suppress("DEPRECATION")
@Composable
private fun PageScaleDialog(
    show: Boolean,
    currentPercent: () -> Int,
    onPercentChange: (Int) -> Unit,
    onDismissRequest: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = "页面缩放",
        summary = "调整页面内容大小",
        onDismissRequest = onDismissRequest,
        content = {
            var text by remember(show) { mutableStateOf(currentPercent().toString()) }
            TextField(
                modifier = Modifier.padding(bottom = 16.dp),
                value = text,
                maxLines = 1,
                trailingIcon = {
                    Text(
                        text = "%",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                },
                onValueChange = { newValue ->
                    if (newValue.isEmpty() || newValue.all(Char::isDigit)) {
                        text = newValue
                    }
                },
            )
            Row(horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    text = "取消",
                    onClick = onDismissRequest,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(20.dp))
                TextButton(
                    text = "确定",
                    onClick = {
                        onPercentChange(pagePercent(text, currentPercent()))
                        onDismissRequest()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        },
    )
}
