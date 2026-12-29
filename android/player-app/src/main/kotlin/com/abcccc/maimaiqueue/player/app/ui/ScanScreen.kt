package com.abcccc.maimaiqueue.player.app.ui

import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.phone.*

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import androidx.core.net.toUri
import android.provider.Settings
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.abcccc.maimaiqueue.PageBackground
import com.abcccc.maimaiqueue.PrimaryText
import com.abcccc.maimaiqueue.SystemBlue
import com.abcccc.maimaiqueue.Text
import com.abcccc.maimaiqueue.player.app.scan.CameraQrScanner
import kotlinx.coroutines.delay

// 扫码 (design 2.5 and 3.7, mockup C1, C1-a, C1-b): the camera full screen, the viewfinder, two lines
// under it and 打开手电筒. What a code leads to is decided by [onText].

private const val SCAN_TITLE = "扫描现场终端上的二维码"
private const val SCAN_HINT = "加入排队、签到、绑定玩家账户和创建玩家账户时，现场终端会显示二维码。"
private const val SCAN_READING_TITLE = "已识别二维码"
private const val SCAN_READING_TEXT = "正在读取，请稍候。"
private const val SCAN_UNREADABLE = "请扫描现场终端上显示的二维码。"

/**
 * [onText] gets every text read and says whether it was one of the terminal's codes; a code that
 * is not shows 无法识别 for 3 seconds without a dialog (C1-b), and scanning goes on.
 */
@Composable
fun ScanScreen(
    onBack: (() -> Unit)?,
    onText: (String) -> Boolean,
    rescanKey: Int = 0,
    /** A code has been read and what it leads to is on its way: a loading page, not the camera. */
    reading: Boolean = false,
    sheet: @Composable () -> Unit = {}
) {
    // A full page with 返回 at its top left, wherever it was opened from: the bottom bar is not
    // shown on it (docs/mobile-ui-guide.md, 七).
    Box(Modifier.fillMaxSize()) {
        if (reading) {
            WaitingLayout(SCAN_READING_TITLE, SCAN_READING_TEXT, onBack = onBack, onBackground = null)
        } else {
            ScanCamera(onBack, onText, rescanKey)
        }
    }
    sheet()
}

@Composable
private fun ScanCamera(onBack: (() -> Unit)?, onText: (String) -> Boolean, rescanKey: Int) {
    val context = LocalContext.current
    fun cameraGranted() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(cameraGranted()) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Android's settings page does not return the permission as an activity result.
        granted = cameraGranted()
    }
    var asked by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result ->
        granted = result
        asked = true
    }
    LaunchedEffect(Unit) { if (!granted) request.launch(Manifest.permission.CAMERA) }
    val bottomInset = Modifier.navigationBarsPadding()
    // The camera could not be opened, or was taken away. 重试 opens it afresh, and so does coming
    // back to the app, during which the system may have closed it.
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val retry: () -> Unit = { failed = false; attempt++ }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { if (failed) retry() } }
    if (granted && failed) {
        ResultPage(
            mark = ResultMark.WARNING, title = "无法打开相机",
            text = "请确认这台设备带有相机，且相机没有被其他应用占用，然后重试。",
            primary = "重试" to retry, onBack = onBack,
        )
        return
    }
    if (!granted && asked) {
        ResultPage(
            mark = null, title = "需要使用相机扫码", text = "请在系统设置中允许 maimai Q 使用相机。",
            primary = "前往系统设置" to {
                settings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
            },
            onBack = onBack,
        )
        return
    }
    Box(Modifier.fillMaxSize().background(if (granted) Color.Black else PageBackground)) {
        if (granted) key(attempt) { CameraPage(onText, rescanKey, bottomInset) { failed = true } }
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                // The arrow's own drawing starts 20 from the edge, where a page's title does.
                modifier = Modifier.statusBarsPadding().padding(start = 4.dp, top = 4.dp).size(48.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = if (granted) Color.White else PrimaryText)
            }
        }
    }
}

/** What the sheets over the camera do. */
class ScanSheetCallbacks(
    val onSwitchVenue: (ScanSheet.OtherVenue) -> Unit,
    val onSignIn: (ScanSheet.SignInFirst) -> Unit,
    val onOpenInBrowser: (ScanSheet.SignInFirst) -> Unit,
    val onClose: (rescan: Boolean) -> Unit,
    /** 确认在现场终端操作 (1.4.0): 确认, 登录玩家账户, 重试 and 返回排队状态. */
    val onConfirmOperation: (ScanSheet.OperationConfirmation) -> Unit = {},
    val onOperationSignIn: (ScanSheet.OperationConfirmation) -> Unit = {},
    val onRetryOperation: (ScanSheet.OperationConfirmation) -> Unit = {},
    val onLeaveOperation: () -> Unit = {},
    /** 查看我的排队 of 已在排队: 排队状态. */
    val onViewOwn: () -> Unit = {}
)

/** C2, C2-a and C2-c (mockup 五), and the sheet for a venue that does not answer. */
@Composable
fun ScanSheetView(sheet: ScanSheet, callbacks: ScanSheetCallbacks) {
    val step = (sheet as? ScanSheet.OperationConfirmation)?.step
    AppSheet(
        onDismiss = { if (step != null) callbacks.onLeaveOperation() else callbacks.onClose(false) },
        dismissible = step !is OperationConfirmationStep.Ready || !step.submitting,
        pageKey = step?.let { it::class } ?: sheet::class,
    ) {
        when (sheet) {
            is ScanSheet.OtherVenue -> {
                SheetTitle("切换到这个机厅？")
                SheetTopLine()
                FormCard {
                    FormInfoRow("机厅名称", sheet.venue.name.ifEmpty { "未命名机厅" })
                    FormInfoRow("机厅 ID", sheet.venue.code.ifEmpty { "尚未分配" })
                }
                SheetActions(
                    confirmText = "确认并切换机厅",
                    onConfirm = { callbacks.onSwitchVenue(sheet) },
                    onCancel = { callbacks.onClose(false) }
                )
            }
            is ScanSheet.Ended -> {
                SheetTitle("无法继续使用这张二维码")
                // The server's reason (an expired code, a session no longer valid, …), then the
                // way on, as the website's page says both; nothing is said twice: without a reason,
                // or one that is only 这张二维码已经失效。, the whole sentence, and no second
                // 请重新扫描 after a reason that has it.
                val reason = sheet.detail.takeUnless { it.isEmpty() || MOBILE_REGISTRATION_ENDED.startsWith(it) }
                if (reason == null) {
                    SheetText(MOBILE_REGISTRATION_ENDED)
                } else {
                    SheetText(reason)
                    scanAgainNote(reason)?.let { SheetText(it, follows = true) }
                }
                SheetPrimary("重新扫码", onClick = { callbacks.onClose(true) }, icon = OperationIcon.SCAN)
            }
            is ScanSheet.SignInFirst -> {
                SheetTitle("使用移动设备扫码")
                SheetText("登录后，移动端会直接使用你的玩家资料。也可以在浏览器中打开，从玩家资料库中选择。")
                // Two ways on, side by side at the sheet's bottom: the other way left, the main one right.
                SheetFooter {
                    Row(Modifier.fillMaxWidth().padding(top = SheetFooterGap).height(IntrinsicSize.Min)) {
                        SheetButton("在浏览器中打开", SheetButtonKind.SECONDARY, Modifier.weight(1f).fillMaxHeight()) { callbacks.onOpenInBrowser(sheet) }
                        Spacer(Modifier.width(10.dp))
                        SheetButton("登录后继续", SheetButtonKind.PRIMARY, Modifier.weight(1f).fillMaxHeight()) { callbacks.onSignIn(sheet) }
                    }
                }
            }
            ScanSheet.Unreachable -> {
                SheetTitle("暂时无法连接这个机厅")
                SheetText("请稍后重新扫码。")
                SheetPrimary("重新扫码", onClick = { callbacks.onClose(true) }, icon = OperationIcon.SCAN)
            }
            // C2-a for the codes of 绑定玩家账户 and 创建玩家账户 (mockup note: their own sentences).
            is ScanSheet.Failed -> {
                SheetTitle(sheet.title)
                SheetText(sheet.text)
                // The website's white card (.q-card) under the reason; without one the sheet is only a
                // title, a sentence and buttons, and has no divider (docs/ui-guide.md).
                if (sheet.note.isNotEmpty()) {
                    SheetTopLine()
                    TextCard(sheet.noteTitle) { CardText(sheet.note) }
                }
                SheetPrimary("重新扫码", onClick = { callbacks.onClose(true) }, icon = OperationIcon.SCAN)
            }
            // The website's 已在排队 (ALREADY_QUEUED): the sentence, then the registration's status in blue.
            is ScanSheet.AlreadyQueued -> {
                AlreadyQueuedContent(sheet.status)
                SheetPrimary("查看我的排队", onClick = callbacks.onViewOwn)
            }
            is ScanSheet.OperationConfirmation -> OperationConfirmationContent(sheet, callbacks)
        }
    }
}

/**
 * 确认在现场终端操作 (mockup scan-check-in part 三 item 4; the website's OperationConfirmationPage):
 * the registration, its position and the operation, which 确认 lets the terminal go on with.
 */
@Composable
private fun OperationConfirmationContent(sheet: ScanSheet.OperationConfirmation, callbacks: ScanSheetCallbacks) {
    val copy = com.abcccc.maimaiqueue.player.OperationConfirmationRequest
    when (val step = sheet.step) {
        OperationConfirmationStep.Loading -> {
            SheetTitle(copy.TITLE)
            SheetText("正在读取，请稍候。")
        }
        OperationConfirmationStep.SignIn -> {
            SheetTitle(copy.TITLE)
            SheetText(copy.SIGN_IN_TEXT)
            SheetActions(
                confirmText = "登录玩家账户",
                onConfirm = { callbacks.onOperationSignIn(sheet) },
                onCancel = callbacks.onLeaveOperation
            )
        }
        is OperationConfirmationStep.Ready -> {
            val request = step.request
            SheetTitle(copy.TITLE)
            SheetTopLine()
            FormCard {
                OperationConfirmationRow(request.subjectRowName, request.displayName, danger = false)
                OperationConfirmationRow(request.placeRowName, request.positionLabel, danger = false)
                OperationConfirmationRow("操作", request.operationLabel, danger = request.operation == copy.LEAVE_QUEUE)
            }
            if (request.canConfirm) {
                PageNote(copy.NOTE)
            } else {
                SheetNotice(request.refusal ?: copy.REFUSAL_TEXT, danger = true)
            }
            if (step.error.isNotEmpty()) SheetNotice(step.error, danger = true)
            if (request.canConfirm) {
                if (step.submitting) {
                    SheetPrimary("正在提交", onClick = {}, enabled = false)
                } else {
                    SheetActions(
                        confirmText = "确认",
                        onConfirm = { callbacks.onConfirmOperation(sheet) },
                        onCancel = callbacks.onLeaveOperation,
                        danger = request.operation == copy.LEAVE_QUEUE,
                    )
                }
            }
        }
        OperationConfirmationStep.Done -> {
            Box(Modifier.padding(top = 18.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Icon(ResultMark.DONE.icon, null, tint = com.abcccc.maimaiqueue.PrimaryText, modifier = Modifier.size(44.dp))
            }
            Text(
                copy.CONFIRMED_TITLE,
                color = com.abcccc.maimaiqueue.PrimaryText,
                style = playerTextStyles.title3,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth()
            )
            PageNote(copy.CONFIRMED_TEXT, centred = true, top = ResultTextTop)
            SheetPrimary("返回排队状态", onClick = callbacks.onLeaveOperation)
        }
        is OperationConfirmationStep.Failed -> {
            SheetTitle(copy.TITLE)
            SheetText(step.text)
            if (step.retry) SheetPrimary("重试", onClick = { callbacks.onRetryOperation(sheet) })
        }
    }
}

/** A row of 确认在现场终端操作: its name and, at the end, the value; 退出排队 in red. */
@Composable
private fun OperationConfirmationRow(label: String, value: String, danger: Boolean) {
    ListRow(title = label, value = value, valueColor = if (danger) com.abcccc.maimaiqueue.Destructive else com.abcccc.maimaiqueue.SecondaryText)
}

@Composable
private fun CameraPage(onText: (String) -> Boolean, rescanKey: Int, modifier: Modifier, onFailed: () -> Unit) {
    val context = LocalContext.current
    var unreadable by remember { mutableStateOf(false) }
    var lastText by remember { mutableStateOf<String?>(null) }
    // 重新扫码: the code last read may be read again.
    LaunchedEffect(rescanKey) { lastText = null }
    var torch by remember { mutableStateOf(false) }
    val scanner = remember {
        CameraQrScanner(
            context,
            onText = { text -> if (text != lastText) lastText = text },
            onError = { onFailed() }
        )
    }
    LaunchedEffect(lastText) {
        val text = lastText ?: return@LaunchedEffect
        if (!onText(text)) {
            unreadable = true
            delay(3_000)
            unreadable = false
            lastText = null
        }
    }
    DisposableEffect(Unit) { onDispose { scanner.stop() } }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { viewContext ->
                TextureView(viewContext).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                            // The camera service itself may refuse before the scanner hears of it.
                            try { scanner.start(surface) } catch (_: Exception) { onFailed() }
                            fillKeepingProportions(scanner.previewSize)
                        }
                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) =
                            fillKeepingProportions(scanner.previewSize)
                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            scanner.stop()
                            return true
                        }
                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .65f), Color.Transparent)))
                .statusBarsPadding().height(64.dp)
        )
        // Keep the controls transparent while preserving contrast on bright camera feeds.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .78f))))
                .then(modifier).height(280.dp)
        )
        Column(
            Modifier.fillMaxSize().statusBarsPadding().then(modifier).padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth * .72f, maxHeight * .88f, 280.dp)
                if (side > 0.dp) Viewfinder(Modifier.size(side), scanning = lastText == null || unreadable)
            }
            val shadow = with(LocalDensity.current) {
                Shadow(Color.Black, Offset(0f, 1.dp.toPx()), 4.dp.toPx())
            }
            Column(
                Modifier.widthIn(max = 480.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (unreadable) "无法识别这张二维码" else SCAN_TITLE,
                    color = if (unreadable) Color(0xFFFFB4AB) else Color.White,
                    style = playerTextStyles.title4.copy(shadow = shadow),
                    textAlign = TextAlign.Center,
                )
                Text(
                    if (unreadable) SCAN_UNREADABLE else SCAN_HINT,
                    color = Color.White,
                    style = playerTextStyles.footnote1.copy(shadow = shadow),
                    textAlign = TextAlign.Center,
                )
            }
            Row(
                Modifier.clip(CircleShape).clickable {
                    torch = !torch
                    scanner.setTorch(torch)
                }.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Words alone: there is no settled icon for the torch.
                Text(
                    if (torch) "关闭手电筒" else "打开手电筒",
                    color = Color.White,
                    style = playerTextStyles.button.copy(shadow = shadow),
                )
            }
        }
    }
}

/**
 * The camera's picture filling the view without being stretched (the view is taller than the
 * picture on most phones). Held upright, the picture is [size] turned: its height across.
 */
private fun TextureView.fillKeepingProportions(size: android.util.Size?) {
    if (size == null || width == 0 || height <= width) return
    val picture = size.height.toFloat() / size.width
    val view = width.toFloat() / height
    val matrix = android.graphics.Matrix()
    if (view < picture) {
        matrix.setScale(picture / view, 1f, width / 2f, height / 2f)
    } else {
        matrix.setScale(1f, view / picture, width / 2f, height / 2f)
    }
    setTransform(matrix)
}

@Composable
private fun Viewfinder(modifier: Modifier, scanning: Boolean) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val progress = if (scanning && lifecycle == Lifecycle.State.RESUMED &&
        Effect.SCAN_LINE in LocalAppearance.current && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        rememberInfiniteTransition(label = "QR scanner").animateFloat(
            initialValue = .08f,
            targetValue = .92f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "Scan line position",
        )
    } else null
    val accent = SystemBlue
    Canvas(modifier) {
        val stroke = 4.dp.toPx()
        val arm = minOf(36.dp.toPx(), size.minDimension * .3f)
        val radius = minOf(14.dp.toPx(), arm / 2f)
        val half = stroke / 2
        val corners = listOf(Offset(half, half) to 0f, Offset(size.width - half, half) to 90f, Offset(size.width - half, size.height - half) to 180f, Offset(half, size.height - half) to 270f)
        corners.forEach { (corner, angle) ->
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, arm)
                lineTo(0f, radius)
                quadraticTo(0f, 0f, radius, 0f)
                lineTo(arm, 0f)
            }
            rotate(angle, pivot = corner) {
                translate(corner.x, corner.y) {
                    // A faint dark edge, so that the corners show over a white image (U37).
                    drawPath(path, Color.Black.copy(alpha = .28f), style = Stroke(stroke + 3.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(path, Color.White, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
        }
        if (progress == null || size.width <= 36.dp.toPx()) return@Canvas
        val lineY = size.height * progress.value
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(accent.copy(alpha = 0f), accent, accent.copy(alpha = 0f))),
            topLeft = Offset(18.dp.toPx(), lineY),
            size = Size(size.width - 36.dp.toPx(), 2.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx())
        )
    }
}
