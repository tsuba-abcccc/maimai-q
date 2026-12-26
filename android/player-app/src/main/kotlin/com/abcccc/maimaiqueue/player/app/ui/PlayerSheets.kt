package com.abcccc.maimaiqueue.player.app.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import androidx.compose.material.icons.rounded.Close
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.core.view.WindowCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abcccc.maimaiqueue.*
import com.abcccc.maimaiqueue.phone.SheetSideMargin
import com.abcccc.maimaiqueue.phone.emphasize
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreferenceDefaults
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.window.WindowBottomSheet

// The player app's sheets, in Miuix's native bottom sheet and controls. The shared phone/PhoneSheets
// helpers stay for the management app; these declarations are in the player's own package, so the
// player's sheet call sites use them without changing their words or behaviour.

/** The close/cancel action of the sheet being composed: null falls back to [AppSheet]'s own dismiss. */
private val LocalSheetDismissAction = compositionLocalOf<androidx.compose.runtime.MutableState<(() -> Unit)?>?> { null }

/** Runs an action after this sheet has played its hide animation (no-op outside a sheet). */
internal val LocalSheetDismissThen = compositionLocalOf<((() -> Unit) -> Unit)?> { null }

/** The fixed header a sheet's [SheetTitle] registers for [AppSheet]'s blurred top bar. */
private class SheetHeaderState {
    var title by mutableStateOf<String?>(null)
    var icon by mutableStateOf<OperationIcon?>(null)
}

private val LocalSheetHeaderState = compositionLocalOf<SheetHeaderState?> { null }

private val SheetFixedHeaderHeight = 52.dp
private val SheetDragHandleHeight = 24.dp

/** A sheet state with a custom DialogTopArea heading clears the fixed SheetTitle header. */
@Composable
fun ClearSheetHeader() {
    val state = LocalSheetHeaderState.current ?: return
    if (state.title != null) state.title = null
    if (state.icon != null) state.icon = null
}

/** Lets a sheet's cancel-shaped action (e.g. [SheetActions]' onCancel) be the top-right X's action too. */
@Composable
fun SheetDismissAction(onDismiss: () -> Unit) {
    val holder = LocalSheetDismissAction.current ?: return
    val latest by rememberUpdatedState(onDismiss)
    SideEffect { holder.value = latest }
    DisposableEffect(holder) {
        onDispose { holder.value = null }
    }
}

/**
 * A sheet with a tone (未到场, 待签到 …) gets its own Monet scheme from a matching seed, so all
 * Miuix surfaces and cards are tinted by the theme rather than by a hand-painted background.
 */
@Composable
private fun rememberToneSheetColors(tone: Color?): Colors? {
    if (tone == null) return null
    val appearance = LocalAppearance.current
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val keyColor = when (tone) {
        DialogToneRed -> Color(0xFFE53935) // 红色
        DialogToneTeal -> Color(0xFF00897B) // 蓝绿色
        DialogToneAmber -> Color(0xFFFFB300) // 琥珀色
        else -> Color(0xFFE53935)
    }
    val controller = remember(tone, dark, appearance.palette, appearance.spec) {
        ThemeController(
            colorSchemeMode = ColorSchemeMode.MonetSystem,
            keyColor = keyColor,
            paletteStyle = appearance.palette,
            colorSpec = appearance.spec,
            isDark = dark,
        )
    }
    return controller.currentColors()
}

/**
 * A Miuix [WindowBottomSheet] for the sheets that are opened over a whole page or tab. Like
 * maimaid's ExpandableBottomSheet, its title and close X are one fixed header at the top; the
 * content scrolls under it through the blurred backdrop. [SheetTitle] supplies the title, or a
 * custom DialogTopArea heading clears it.
 */
@Composable
fun AppSheet(onDismiss: () -> Unit, dismissible: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val dismissOverride = remember { mutableStateOf<(() -> Unit)?>(null) }
    // The sheet stays composed while its Miuix hide animation runs; only then is the page's
    // state cleared (the overlay version-info sheet already worked this way).
    var visible by remember { mutableStateOf(true) }
    val pendingDismiss = remember { mutableStateOf<(() -> Unit)?>(null) }
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestDismissible by rememberUpdatedState(dismissible)
    val scope = rememberCoroutineScope()
    val headerState = remember { SheetHeaderState() }
    val sheetTop = remember { DialogSheetTop() }
    val requestDismiss: () -> Unit = {
        if (visible && latestDismissible) {
            pendingDismiss.value = dismissOverride.value ?: latestOnDismiss
            visible = false
        }
    }
    // For an action that may close the sheet as well as move it on: play the hide animation first,
    // then do the action; if the sheet is still in the composition next frame (e.g. back to the
    // menu), it comes back with the new content.
    val dismissThen: (() -> Unit) -> Unit = { action ->
        if (visible && latestDismissible) {
            pendingDismiss.value = action
            visible = false
        } else {
            action()
        }
    }
    val toneColors = rememberToneSheetColors(sheetTop.tone)
    MiuixTheme(colors = toneColors ?: MiuixTheme.colorScheme) {
    val sheetBackground = BottomSheetDefaults.backgroundColor()
    val sheetBackdrop = if (Build.VERSION.SDK_INT >= 33 && LocalAppearance.current.blur) {
        rememberLayerBackdrop(backgroundColor = sheetBackground)
    } else null
    WindowBottomSheet(
        show = visible,
        onDismissRequest = { requestDismiss() },
        onDismissFinished = {
            pendingDismiss.value?.invoke()
            pendingDismiss.value = null
            // If the action moved to another sheet underneath (e.g. back to the menu), the same
            // AppSheet is still composed: bring it back so the new sheet can enter. A real close
            // removes AppSheet in this same frame, which cancels this launch.
            scope.launch {
                withFrameNanos { }
                if (!visible) visible = true
            }
        },
        allowDismiss = dismissible,
        insideMargin = DpSize(0.dp, 0.dp),
        enableNestedScroll = true,
        backgroundColor = sheetBackground,
        // The blurred header carries the drag handle itself (as maimaid's sheet does); the
        // library handle stays for sheets that have no fixed SheetTitle header.
        dragHandleColor = if (headerState.title != null) Color.Transparent else BottomSheetDefaults.dragHandleColor(),
    ) {
        // The dialog window must reach behind the navigation bar too: otherwise the sheet's tint
        // stops above the gesture area (a white strip at the bottom). Make the window edge-to-edge
        // and its navigation bar transparent, keeping the icons in the theme's light/dark state.
        val view = LocalView.current
        val lightNavigation = MiuixTheme.colorScheme.background.luminance() > 0.5f
        DisposableEffect(view, lightNavigation) {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                window.isNavigationBarContrastEnforced = false
                @Suppress("DEPRECATION")
                window.isStatusBarContrastEnforced = false
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                val bars = WindowCompat.getInsetsController(window, view)
                bars.isAppearanceLightNavigationBars = lightNavigation
                bars.isAppearanceLightStatusBars = lightNavigation
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
            }
            onDispose { }
        }
        // DialogTopArea titles sit under the drag handle with the same top space as SheetTitle.
        val scrollState = rememberScrollState()
        // A sheet may change from one page to another in the same composition (e.g. 登记详情 →
        // its log): start the new page at its top instead of keeping the old scroll offset.
        LaunchedEffect(headerState.title) { scrollState.scrollTo(0) }
        CompositionLocalProvider(
            LocalDialogSheetTop provides sheetTop,
            LocalSheetDismissAction provides dismissOverride,
            LocalSheetDismissThen provides dismissThen,
            LocalSheetHeaderState provides headerState,
        ) {
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().then(if (sheetBackdrop != null) Modifier.layerBackdrop(sheetBackdrop) else Modifier)) {
                    Column(
                        Modifier.fillMaxWidth()
                            // The top inset must be inside the scroll: content has to pass under
                            // the fixed header for its blurred backdrop to have anything to blur.
                            .verticalScroll(scrollState)
                            .padding(top = if (headerState.title != null) SheetFixedHeaderHeight else 4.dp)
                            .padding(horizontal = SheetSideMargin)
                            .navigationBarsPadding()
                            .padding(bottom = 20.dp),
                        content = content,
                    )
                }
                val headerTitle = headerState.title
                val closeTint = if (dismissible && visible) MiuixTheme.colorScheme.onSurfaceVariantSummary else TertiaryText
                if (headerTitle != null) {
                    // Pinned like maimaid's ExpandableBottomSheet header: the drag handle, title
                    // and X are one blurred block at the very top. The body starts below the
                    // library's 24 dp handle, so the block offsets up over it to cover it too.
                    Column(
                        Modifier.fillMaxWidth()
                            .offset(y = -SheetDragHandleHeight)
                            .then(
                                if (sheetBackdrop != null) {
                                    Modifier.drawBackdrop(
                                        backdrop = sheetBackdrop,
                                        shape = { RectangleShape },
                                        effects = { blur(24.dp.toPx()) },
                                        onDrawSurface = { drawRect(sheetBackground.copy(alpha = 0.52f)) },
                                    )
                                } else {
                                    Modifier.background(sheetBackground)
                                }
                            ),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(SheetDragHandleHeight),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp))
                                    .background(BottomSheetDefaults.dragHandleColor()),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp).height(SheetFixedHeaderHeight),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            headerState.icon?.let { icon ->
                                OperationIconImage(icon, PrimaryText, 22.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            MiuixText(
                                headerTitle,
                                style = MiuixTheme.textStyles.title3,
                                color = PrimaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = requestDismiss, enabled = dismissible && visible) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = closeTint)
                            }
                        }
                    }
                } else {
                    IconButton(
                        onClick = requestDismiss,
                        enabled = dismissible && visible,
                        modifier = Modifier.align(Alignment.TopEnd).padding(end = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = closeTint)
                    }
                }
            }
        }
    }
    }
}

/** The 20 title of a sheet: inside [AppSheet] it becomes the pinned blurred header. */
@Composable
fun SheetTitle(title: String, icon: OperationIcon? = null, centred: Boolean = false) {
    val header = LocalSheetHeaderState.current
    if (header != null) {
        if (header.title != title) header.title = title
        if (header.icon != icon) header.icon = icon
        return
    }
    if (icon != null) {
        Row(Modifier.fillMaxWidth().padding(end = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            OperationIconImage(icon, PrimaryText, 22.dp)
            Spacer(Modifier.width(8.dp))
            Text(title, style = MiuixTheme.textStyles.title3, color = PrimaryText, modifier = Modifier.weight(1f))
        }
    } else {
        Text(
            title,
            style = MiuixTheme.textStyles.title3,
            color = PrimaryText,
            textAlign = if (centred) TextAlign.Center else null,
            modifier = Modifier.fillMaxWidth().padding(end = 44.dp),
        )
    }
}

/** The sentence under a sheet's title, in Miuix's secondary body text. */
@Composable
fun SheetText(text: String, centred: Boolean = false, emphasized: String = "") {
    Text(
        emphasize(text, emphasized),
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        textAlign = if (centred) TextAlign.Center else null,
        modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
    )
}

/** Miuix lists have no rule under their heading; only its closing space remains. */
@Composable
fun SheetTopLine() {
    Spacer(Modifier.height(14.dp))
}

/** A notice in a sheet: a native Miuix card, still amber or red for what it warns about. */
@Composable
fun SheetNotice(text: String, danger: Boolean = false, title: String? = null) {
    val fore = if (danger) NoShowStatusColor else WarningText
    Card(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = if (danger) NoShowStatusBackground else WarningBackground),
    ) {
        BasicComponent(
            title = title,
            summary = text,
            titleColor = BasicComponentDefaults.titleColor(color = fore),
            summaryColor = BasicComponentDefaults.summaryColor(color = fore),
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

/** 取消, 关闭 or 返回: a native Miuix text button. */
@Composable
fun SheetTextButton(text: String, onClick: () -> Unit) {
    TextButton(
        text = text,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        colors = ButtonDefaults.textButtonColorsPrimary(),
    )
}

@Composable
private fun NativeSheetButton(
    text: String,
    icon: OperationIcon?,
    color: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(color = color, contentColor = contentColor),
    ) {
        if (icon != null) {
            OperationIconImage(icon, contentColor, 18.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = contentColor, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

/** 取消 and the confirming button side by side, as two native Miuix buttons. */
@Composable
fun SheetActions(
    confirmText: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    danger: Boolean = false,
    icon: OperationIcon? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    val context = LocalContext.current
    val dismissThen = LocalSheetDismissThen.current
    // 取消 is the X in the top-right corner; the confirming button stands alone.
    SheetDismissAction(onCancel)
    Spacer(Modifier.height(20.dp))
    val background = when {
        !enabled -> DisabledBackground
        danger -> playerColors.error
        else -> SystemBlue
    }
    val ink = when {
        !enabled -> TertiaryText
        danger -> playerColors.onError
        else -> playerColors.onPrimary
    }
    NativeSheetButton(
        text = confirmText,
        icon = icon,
        color = background,
        contentColor = ink,
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            if (enabled) {
                if (dismissThen != null) dismissThen(onConfirm) else onConfirm()
            } else {
                showDisabledActionReason(context, confirmText, disabledReason)
            }
        },
    )
}

/** A choice among several: Miuix's native [RadioButtonPreference]. */
@Composable
fun RadioRow(
    selected: Boolean,
    title: String,
    description: String?,
    enabled: Boolean = true,
    badge: String? = null,
    disabledReason: String? = null,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    RadioButtonPreference(
        title = title,
        selected = selected,
        onClick = {
            if (enabled) onClick() else showDisabledActionReason(context, title, disabledReason)
        },
        summary = description,
        enabled = enabled || disabledReason != null,
        endActions = if (badge != null) {
            {
                Text(badge, color = SystemBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        } else null,
        colors = if (enabled) RadioButtonPreferenceDefaults.radioButtonPreferenceColors() else
            RadioButtonPreferenceDefaults.radioButtonPreferenceColors(
                titleColor = BasicComponentDefaults.titleColor(color = TertiaryText),
                selectedTitleColor = BasicComponentDefaults.titleColor(color = TertiaryText),
                summaryColor = BasicComponentDefaults.summaryColor(color = TertiaryText),
                selectedSummaryColor = BasicComponentDefaults.summaryColor(color = TertiaryText),
            ),
    )
}

@Composable
internal fun PreferenceSwitch(
    checked: Boolean,
    title: String,
    summary: String,
    enabled: Boolean = true,
    onHelp: () -> Unit,
    onChange: (Boolean) -> Unit,
) {
    SwitchPreference(
        checked = checked,
        enabled = enabled,
        onCheckedChange = onChange,
        title = title,
        summary = summary,
        startAction = {
            IconButton(onClick = onHelp) {
                Text("?", color = SystemBlue, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

/** A tick box row of a sheet, a native Miuix [CheckboxPreference], with its optional “?” button. */
@Composable
fun TickRow(
    checked: Boolean,
    title: String,
    description: String?,
    enabled: Boolean = true,
    onHelp: (() -> Unit)? = null,
    nested: Boolean = false,
    onToggle: () -> Unit,
) {
    CheckboxPreference(
        title = title,
        summary = description,
        checked = checked,
        onCheckedChange = { onToggle() },
        enabled = enabled,
        modifier = if (nested) Modifier.background(SelectedRowBackground) else Modifier,
        endActions = if (onHelp != null) {
            {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).border(1.5.dp, SystemBlue, CircleShape).clickable(onClick = onHelp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("?", color = SystemBlue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        } else null,
    )
}

/** The top area: title and one sentence; [tone] tints it. A line follows it. */
@Composable
internal fun PlayerSheetHeading(
    tone: Color? = null,
    /** A dialog that is only a title and a few sentences has no line under its top. */
    line: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val side = LocalDialogSidePadding.current
    // A phone sheet's handle stands above, with its own space, and takes the tint too.
    val sheet = LocalDialogSheetTop.current
    if (sheet != null) {
        DisposableEffect(tone) {
            sheet.tone = tone
            onDispose { sheet.tone = null }
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .padding(start = side, end = side, top = if (sheet != null) 0.dp else 22.dp, bottom = 20.dp),
        content = content
    )
    // Under a tinted top the line is the colour's edge and runs edge to edge; under a white top it
    // stops at the margins (maintainer 2026-12-22: “第一个分割线还是改成不通首尾吧”).
    if (line) {
        HorizontalDivider(
            Modifier.then(if (tone == null) Modifier.padding(horizontal = side) else Modifier),
            color = DialogZoneLine,
            thickness = 1.dp
        )
    }
}
