package com.abcccc.maimaiqueue.player.app

import com.abcccc.maimaiqueue.phone.*
import com.abcccc.maimaiqueue.player.app.ui.SheetActions

import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import com.abcccc.maimaiqueue.player.app.ui.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.abcccc.maimaiqueue.player.OnlineJoinAudience
import com.abcccc.maimaiqueue.player.OnlineJoinStep
import com.abcccc.maimaiqueue.player.ScanStep
import com.abcccc.maimaiqueue.player.app.ui.BindingScreen
import com.abcccc.maimaiqueue.player.app.ui.DetailSheet
import com.abcccc.maimaiqueue.player.app.ui.DetailSheetView
import com.abcccc.maimaiqueue.player.app.ui.RegistrationLogState
import com.abcccc.maimaiqueue.player.app.ui.VenueSystemScreen
import com.abcccc.maimaiqueue.player.app.ui.ProfilePage
import com.abcccc.maimaiqueue.player.app.ui.ProfilePageCallbacks
import com.abcccc.maimaiqueue.player.app.ui.ProfilePageScreen
import com.abcccc.maimaiqueue.player.app.ui.ProfileRow
import com.abcccc.maimaiqueue.player.app.update.AppUpdater
import com.abcccc.maimaiqueue.player.app.ui.UpdatePromptSheet
import com.abcccc.maimaiqueue.player.MobileUpdatePrompt
import com.abcccc.maimaiqueue.player.app.ui.CreationCallbacks
import com.abcccc.maimaiqueue.player.app.ui.CreationScreen
import com.abcccc.maimaiqueue.player.app.ui.OnlineJoinCallbacks
import com.abcccc.maimaiqueue.player.app.ui.OnlineJoinScreen
import com.abcccc.maimaiqueue.player.app.ui.BackgroundRunningSheet
import com.abcccc.maimaiqueue.player.app.ui.JoinChooserSheet
import com.abcccc.maimaiqueue.phone.LocalTesting
import com.abcccc.maimaiqueue.player.app.ui.ScanJoinCallbacks
import com.abcccc.maimaiqueue.player.app.ui.ScanJoinScreen
import com.abcccc.maimaiqueue.player.app.ui.ScanSheetCallbacks
import com.abcccc.maimaiqueue.player.app.ui.ScanSheetView
import com.abcccc.maimaiqueue.player.app.data.VenueScreenData
import com.abcccc.maimaiqueue.OperationIcon
import com.abcccc.maimaiqueue.player.QueueActionMode
import com.abcccc.maimaiqueue.player.app.ui.ownActionUnavailableReason
import com.abcccc.maimaiqueue.player.app.reminders.NotificationTap
import com.abcccc.maimaiqueue.player.app.reminders.NotificationTaps
import com.abcccc.maimaiqueue.player.app.reminders.ReminderService
import com.abcccc.maimaiqueue.player.app.ui.AppState
import com.abcccc.maimaiqueue.player.app.ui.AppTab
import com.abcccc.maimaiqueue.player.app.ui.AppSheet
import com.abcccc.maimaiqueue.player.app.ui.ProfileCallbacks
import com.abcccc.maimaiqueue.player.app.ui.ProfileTab
import com.abcccc.maimaiqueue.player.app.ui.SheetText
import com.abcccc.maimaiqueue.player.app.ui.SheetTitle
import com.abcccc.maimaiqueue.phone.BannerKind
import com.abcccc.maimaiqueue.phone.ResultBanner
import com.abcccc.maimaiqueue.player.app.ui.OwnActionSheets
import com.abcccc.maimaiqueue.player.app.ui.OwnSheet
import com.abcccc.maimaiqueue.player.app.ui.LoginScreen
import com.abcccc.maimaiqueue.player.app.ui.LogsTab
import com.abcccc.maimaiqueue.player.app.ui.QueueStatusTab
import com.abcccc.maimaiqueue.player.app.ui.QueueView
import com.abcccc.maimaiqueue.player.app.ui.QueueOperationSheets
import com.abcccc.maimaiqueue.player.app.ui.positionOperations
import com.abcccc.maimaiqueue.player.app.ui.registrationOperations
import com.abcccc.maimaiqueue.player.app.ui.machineRound
import com.abcccc.maimaiqueue.player.app.ui.ScanScreen
import com.abcccc.maimaiqueue.player.app.ui.Screen
import com.abcccc.maimaiqueue.player.app.ui.VenueAddressScreen
import com.abcccc.maimaiqueue.player.app.ui.WelcomeScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** How long a notification button's sheet waits for the queue to show the player's registration. */
private const val NOTIFICATION_ACTION_WAIT_MS = 15_000L

/** The app's only activity: the pages of design 二, the four tabs, and the sheets over them. */
class MainActivity : ComponentActivity() {
    /**
     * Debug builds only: a link handed over as if the camera had read it
     * (`am start ... --es debug_scanned_text <link>`), for testing on an emulator without a camera picture.
     */
    private val debugScannedText = mutableStateOf<String?>(null)

    /** A tap in the notification bar (design 4.4), handed to [AppState.openFromNotification]. */
    private val notificationTap = mutableStateOf<NotificationTap?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (BuildConfig.DEBUG) intent.getStringExtra(DEBUG_SCANNED_TEXT)?.let { debugScannedText.value = it }
        NotificationTaps.read(intent)?.let { notificationTap.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.DEBUG) intent?.getStringExtra(DEBUG_SCANNED_TEXT)?.let { debugScannedText.value = it }
        // Not again when the activity is only recreated (a rotation, a return after the system closed it).
        if (savedInstanceState == null) NotificationTaps.read(intent)?.let { notificationTap.value = it }
        enableEdgeToEdge()
        setContent {
            PlayerTheme(this@MainActivity) {
                val context = LocalContext.current
                val state = remember { AppState(context) }
                val scanned = debugScannedText.value
                LaunchedEffect(scanned) {
                    if (scanned != null) {
                        debugScannedText.value = null
                        if (state.screen !is Screen.Scan) state.screen = Screen.Scan(state.screen)
                        state.handleScannedText(scanned)
                    }
                }
                val tap = notificationTap.value
                LaunchedEffect(tap) {
                    if (tap != null) {
                        notificationTap.value = null
                        state.openFromNotification(tap.action, tap.scan)
                    }
                }
                val testing by remember(state.repository) {
                    (state.repository?.state ?: MutableStateFlow(VenueScreenData()))
                        .map { it.snapshot?.fields?.testData == true }
                        .distinctUntilChanged()
                }.collectAsState(false)
                CompositionLocalProvider(LocalTesting provides testing, LocalTestLine provides com.abcccc.maimaiqueue.player.TestNotice.LINE) {
                    PlayerApp(state)
                }
            }
        }
    }

    private companion object {
        const val DEBUG_SCANNED_TEXT = "debug_scanned_text"
    }
}

@Composable
private fun PlayerApp(state: AppState) {
    PlayerNavHost(state) { screen -> PlayerDestination(state, screen) }
}

@Composable
private fun PlayerDestination(state: AppState, screen: Screen) {
    when (screen) {
        Screen.Welcome -> WelcomeScreen(
            onScan = { state.screen = Screen.Scan(Screen.Welcome) },
            onEnterAddress = { state.screen = Screen.VenueAddress() }
        )
        is Screen.VenueAddress -> {
            val leave = {
                state.screen = when {
                    screen.fromVenueSystem -> Screen.VenueSystem
                    state.venue == null -> Screen.Welcome
                    else -> Screen.Main
                }
            }
            PlayerBack(onBack = leave)
            VenueAddressScreen(
                state,
                onBack = leave,
                title = if (screen.fromVenueSystem) "添加机厅" else "输入机厅地址",
            )
        }
        Screen.Login -> {
            val leave = {
                state.forgetLinkAfterSignIn()
                state.screen = if (state.venue == null) Screen.Welcome else Screen.Main
            }
            PlayerBack(onBack = leave)
            LoginScreen(state, onBack = leave, onScan = { state.screen = Screen.Scan(Screen.Login) })
        }
        is Screen.Scan -> {
            val leave = { state.leaveScan(screen.returnTo) }
            PlayerBack(onBack = leave)
            ScanRoute(
                state = state,
                onBack = leave,
                onText = { text -> state.screen == screen && state.handleScannedText(text) },
                // Not before a venue and the app itself are there (S1, S3).
            )
        }
        Screen.ScanJoin -> ScanJoinRoute(state)
        Screen.OnlineJoin, Screen.OtherOnlineJoin -> OnlineJoinRoute(state, screen)
        Screen.AccountBinding -> {
            val binding = remember { state.binding }
            if (binding == null) {
                LaunchedEffect(Unit) { if (state.screen == Screen.AccountBinding) state.screen = Screen.Main }
            } else {
                PlayerBack(onBack = state::leaveAccountFlow)
                BindingScreen(
                    binding,
                    state.signedInNickname(),
                    onBack = state::leaveAccountFlow,
                    onSubmit = state::submitBinding,
                    keptNickname = state.keptNicknameOtherThan(binding.binding.publicPlayerId, binding.binding.qqNumber)
                )
            }
        }
        Screen.Profile -> ProfileRoute(state)
        Screen.VenueSystem -> {
            val repository = state.repository
            val data by (repository?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(VenueScreenData()) }).collectAsState()
            val leave = {
                state.screen = Screen.Main
            }
            PlayerBack(onBack = leave)
            VenueSystemScreen(
                state.venueSystem,
                data,
                state.savedVenues,
                state.venue,
                onBack = leave,
                onSwitch = state::switchToVenue,
                loginKind = state::venueLoginKind,
                onRemove = state::removeVenue,
                onAdd = {
                    state.editAddress("")
                    state.screen = Screen.VenueAddress(fromVenueSystem = true)
                },
                onRetry = state::openVenueSystem
            )
        }
        Screen.ProfileCreation -> {
            val creation = remember { state.creation }
            if (creation == null) {
                LaunchedEffect(Unit) { if (state.screen == Screen.ProfileCreation) state.screen = Screen.Main }
            } else {
                CreationScreen(
                    creation,
                    state.signedInNickname(),
                    CreationCallbacks(onLeave = state::leaveAccountFlow, onSubmit = state::submitCreation, onReopen = state::reopenCreation),
                    keptNickname = state.keptNickname()
                )
            }
        }
        Screen.Theme -> ThemePage { state.screen = Screen.Main }
        // Clear remembered details, group selection and pending log reads on a venue switch.
        Screen.Main -> androidx.compose.runtime.key(state.repository) { MainTabs(state) }
    }
}

/** 扫码: the root tab (inTabs, the frame draws the tabs) or a full page opened from elsewhere. */
@Composable
private fun ScanRoute(
    state: AppState,
    onBack: (() -> Unit)?,
    onText: (String) -> Boolean,
) {
    val context = LocalContext.current
    ScanScreen(
        onBack = onBack,
        onText = onText,
        rescanKey = state.scanRescan,
        reading = state.scanReading,
        sheet = {
            state.scanSheet?.let { sheet ->
                ScanSheetView(
                    sheet,
                    ScanSheetCallbacks(
                        onSwitchVenue = state::switchVenue,
                        onSignIn = state::signInFor,
                        onOpenInBrowser = { signInFirst ->
                            state.closeScanSheet(rescan = false)
                            context.launchExternal(Intent(Intent.ACTION_VIEW, signInFirst.link.link.toUri()))
                        },
                        onClose = state::closeScanSheet,
                        onConfirmOperation = state::confirmOperation,
                        onOperationSignIn = state::signInForOperation,
                        onRetryOperation = state::retryOperationConfirmation,
                        onLeaveOperation = state::leaveOperationConfirmation,
                        onViewOwn = { state.leaveScan(Screen.Main, AppTab.QUEUE) }
                    )
                )
            }
        },
    )
}

/** P2–P6 and P8 over the current account. */
@Composable
private fun ProfileRoute(state: AppState) {
    val page = remember { state.profilePage }
    if (page == null) {
        LaunchedEffect(Unit) { if (state.screen == Screen.Profile) state.screen = Screen.Main }
        return
    }
    val context = LocalContext.current
    val repository = state.repository
    val data by (repository?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(VenueScreenData()) }).collectAsState()
    // The permission and the battery setting are read again whenever the page comes back from the settings.
    var resumed by remember { mutableLongStateOf(0L) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { resumed = System.nanoTime() }
    }
    val notificationsAllowed = remember(resumed) { ReminderService.canNotify(context) }
    val backgroundAllowed = remember(resumed) {
        (context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager)
            .isIgnoringBatteryOptimizations(context.packageName)
    }
    state.venue?.origin?.let(AppUpdater::bind)
    ProfilePageScreen(
        page,
        data.account?.profile ?: data.keptProfile?.profile,
        state.venue?.name.orEmpty(),
        state.notificationsError,
        state.remindersShown(notificationsAllowed),
        state.remindersErrorShown(notificationsAllowed),
        notificationsAllowed,
        backgroundAllowed,
        ProfilePageCallbacks(
            onBack = state::leaveProfilePage,
            onSave = state::saveProfilePage,
            onNotification = state::setNotification,
            onReminders = { enabled -> state.setReminders(enabled, ReminderService.canNotify(context)) },
            onSystemSettings = {
                context.launchExternal(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            },
            onBackgroundExplanation = { state.backgroundExplanationVisible = true },
            onUpdate = { state.api()?.let { AppUpdater.act(context, it) } }
        ),
        profileKept = data.account == null && data.keptProfile != null
    )
    if (state.backgroundExplanationVisible) {
        BackgroundRunningSheet(
            onSettings = {
                state.backgroundExplanationVisible = false
                context.launchExternal(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
            },
            onClose = { state.backgroundExplanationVisible = false }
        )
    }
}

/** J4 and J4-a over the current venue's data. */
@Composable
private fun OnlineJoinRoute(state: AppState, route: Screen) {
    // During a push or pop both entries render. Keep each bound to its own form.
    val active = if (state.screen == route) state.onlineJoin else if (route == Screen.OnlineJoin) state.ownJoinParent else null
    val initial = remember { active }
    val join = active ?: initial
    if (join == null) {
        LaunchedEffect(Unit) { if (state.screen == route) state.screen = Screen.Main }
        return
    }
    val context = LocalContext.current
    val repository = state.repository
    val data by (repository?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(VenueScreenData()) }).collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // The machines' counts and waits stay current while the player decides.
    LaunchedEffect(repository) {
        if (repository == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { repository.poll(this) }
    }
    val view = remember(data, state.signedIn, state.profileKept) {
        QueueView(data, System.currentTimeMillis(), state.signedIn || state.profileKept, state.venue?.name.orEmpty(), data.newRegistrationWaits, state.profileKept)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        state.reminderPermissionAnswered(granted)
    }
    val leave = {
        state.leaveJoin(
            canNotify = ReminderService.canNotify(context),
            askPermission = if (android.os.Build.VERSION.SDK_INT >= 33) {
                { permission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
            } else {
                null
            }
        )
    }
    PlayerBack {
        when (join.state.step) {
            OnlineJoinStep.PENDING -> state.onlineJoinInBackground()
            OnlineJoinStep.LOOKUP, OnlineJoinStep.CONFIRM -> state.backFromOnlineJoin()
            else -> leave()
        }
    }
    OnlineJoinScreen(
        join,
        view,
        OnlineJoinCallbacks(
            onBack = state::backFromOnlineJoin,
            onOther = { state.openOnlineJoin(OnlineJoinAudience.OTHER) },
            onRetry = state::retryOnlineJoin,
            onBackground = state::onlineJoinInBackground,
            onLeave = leave,
            onSignIn = if (state.signedIn || state.profileKept) null else ({
                state.backFromOnlineJoin()
                state.screen = Screen.Login
            })
        )
    )
}

/** J1–J3-a over the current venue's data (for the machine's counts and the new position). */
@Composable
private fun ScanJoinRoute(state: AppState) {
    val initial = remember { state.scanJoin }
    val join = state.scanJoin ?: initial
    if (join == null) {
        LaunchedEffect(Unit) { if (state.screen == Screen.ScanJoin) state.screen = Screen.Main }
        return
    }
    val context = LocalContext.current
    val repository = state.repository
    val data by (repository?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(VenueScreenData()) }).collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val step = join.state.step
    // J3 draws the new position once the terminal's next sync shows it.
    LaunchedEffect(repository, step == ScanStep.SUCCESS) {
        if (repository == null || step != ScanStep.SUCCESS) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { repository.poll(this) }
    }
    val view = remember(data, state.signedIn, state.profileKept) {
        QueueView(data, System.currentTimeMillis(), state.signedIn || state.profileKept, state.venue?.name.orEmpty(), data.newRegistrationWaits, state.profileKept)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        state.reminderPermissionAnswered(granted)
    }
    val leave = {
        state.leaveJoin(
            canNotify = ReminderService.canNotify(context),
            askPermission = if (android.os.Build.VERSION.SDK_INT >= 33) {
                { permission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
            } else {
                null
            }
        )
    }
    PlayerBack {
        when (step) {
            ScanStep.SUBMITTING, ScanStep.PENDING -> state.scanJoinInBackground()
            ScanStep.CONFIRM, ScanStep.COMPLETE -> state.backFromScanJoin()
            else -> leave()
        }
    }
    ScanJoinScreen(
        join,
        view,
        ScanJoinCallbacks(
            onBack = state::backFromScanJoin,
            onSubmit = state::submitScanJoin,
            onContinueCompletion = state::continueScanCompletion,
            onBackground = state::scanJoinInBackground,
            onRetryOpen = state::retryScanJoin,
            onResend = state::resendScanJoin,
            onRetryResult = state::retryScanResult,
            onConfirmClosing = state::confirmScanClosing,
            onLeave = leave,
            onChooseMachine = state::chooseScanMachine,
            onRescan = {
                leave()
                state.openScanTab()
            }
        )
    )
}

@Composable
private fun MainTabs(state: AppState) {
    val repository = state.repository
    val data by (repository?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(VenueScreenData()) }).collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var joinChooserVisible by remember { mutableStateOf(false) }
    var detailSheet by remember { mutableStateOf<DetailSheet?>(null) }
    val detailLog = remember { RegistrationLogState() }
    // Back from the scan of 在现场扫码后可以操作 (1.4.1): the sheet it was opened from.
    LaunchedEffect(state.detailToReopen) {
        state.detailToReopen?.let { sheet ->
            detailSheet = sheet
            state.detailToReopen = null
        }
    }
    // What that scan came to belongs to the sheet it went back to: closing the sheet (after an
    // operation is sent too) or opening another clears it, as the website's closeDetail() does
    // (review 2026-12-16).
    LaunchedEffect(detailSheet) {
        if (state.detailToReopen == null && detailSheet != state.onSiteConfirmSheet) {
            state.onSiteConfirmResult = null
            state.onSiteConfirmSheet = null
        }
    }

    // Read every 10 seconds while the app is in front (design 3.1); the clock of the page moves
    // with each minute only, so the page is not drawn again every second (design 10.3).
    LaunchedEffect(repository, lifecycle) {
        repository ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // A newer app shows as 发现新版本 in blue on 应用详情 and opens 发现新版本 (design 4.8).
            state.venue?.origin?.let(AppUpdater::bind)
            state.api()?.let(AppUpdater::checkQuietly)
            launch {
                while (true) {
                    nowMillis = System.currentTimeMillis()
                    delay(60_000L - nowMillis % 60_000L)
                }
            }
            repository.poll(this)
        }
    }
    // Reminders start once the player has a registration and the app is in front (design 3.5), and
    // at every return to the app: they stop when a registration ends, and a page that was not read
    // meanwhile goes straight from that registration to the next one.
    val registrationIds = data.accountQueue?.registrations.orEmpty().map { it.registrationId }
    LaunchedEffect(registrationIds, lifecycle) {
        if (registrationIds.isEmpty()) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (context.appGraph.preferences.remindersEnabled && ReminderService.canNotify(context)) {
                ReminderService.start(context)
            }
        }
    }
    // Read again whenever the app comes back from the system's question or settings.
    var resumed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { resumed = System.nanoTime() }
    }
    val notificationsAllowed = remember(resumed) { ReminderService.canNotify(context) }
    // 发现新版本 (P9, design 4.8): over the main tabs only, once another sheet or the system's
    // question has closed; a build closed with 暂不更新 is not offered again.
    val foundUpdate = AppUpdater.update
    val updatePromptOpen = state.tab != AppTab.SCAN && MobileUpdatePrompt.shouldOpen(
        update = foundUpdate,
        downloadStarted = AppUpdater.busy || AppUpdater.apk != null,
        declinedVersionCode = state.declinedUpdateVersionCode,
        offeredVersionCode = AppUpdater.offeredVersionCode,
        otherWindowOpen = state.signOutVisible || state.backgroundExplanationVisible || state.askingToNotify ||
            state.keptBindingVisible || state.forgetKeptVisible ||
            joinChooserVisible || detailSheet != null || state.ownActions.sheet != null ||
            state.ownActions.explanation != null
    )
    val updatePromptShown by rememberUpdatedState(updatePromptOpen)
    // A registration made at the terminal: J3 has not asked whether the app may post notifications.
    // Not over 发现新版本: the question comes at the next return to the app.
    val askToNotify = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
        state::askToNotifyAnswered
    )
    LaunchedEffect(registrationIds.isNotEmpty(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!updatePromptShown && android.os.Build.VERSION.SDK_INT >= 33) state.askToNotify(ReminderService.canNotify(context)) {
                askToNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    // One light vibration when the terminal has done what the player asked (design 1.5).
    val hostView = LocalView.current
    LaunchedEffect(state.ownActions.banner?.id) {
        if (state.ownActions.banner?.kind == BannerKind.SUCCESS) {
            hostView.performHapticFeedback(
                if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            )
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        state.setReminders(true, granted)
        // Refused: P5 shows the permission and leads to the system settings.
        if (!granted) state.openProfilePage(ProfilePage.REMINDERS)
    }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val type = context.contentResolver.getType(uri) ?: "image/jpeg"
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        when {
            bytes == null -> state.avatarError = "暂时无法读取这张图片，请重新选择。"
            bytes.size > 8 * 1024 * 1024 -> state.avatarError = "头像文件不能超过 8 MB。"
            else -> state.uploadAvatar(bytes, type)
        }
    }
    if (state.signOutVisible) {
        AppSheet(onDismiss = { state.signOutVisible = false }) {
            SheetTitle("退出登录？")
            SheetText("退出后，此设备不再显示你的登记，也不再接收排队通知。玩家资料和登记不受影响。")
            SheetActions(
                confirmText = "退出登录",
                onConfirm = state::signOut,
                onCancel = { state.signOutVisible = false },
                danger = true
            )
        }
    }
    val keptNickname = data.keptProfile?.profile?.nickname.orEmpty()
    // A5 绑定玩家账户 and A6 取消记住 (1.4.0).
    if (state.keptBindingVisible) {
        com.abcccc.maimaiqueue.player.app.ui.KeptBindingSheet(keptNickname, onScan = state::scanForKeptBinding, onClose = { state.keptBindingVisible = false })
    }
    if (state.forgetKeptVisible) {
        com.abcccc.maimaiqueue.player.app.ui.ForgetKeptSheet(keptNickname, onForget = state::forgetKeptProfile, onBack = { state.forgetKeptVisible = false })
    }
    if (state.backgroundExplanationVisible) {
        BackgroundRunningSheet(
            onSettings = {
                state.backgroundExplanationVisible = false
                context.launchExternal(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                )
            },
            onClose = { state.backgroundExplanationVisible = false }
        )
    }
    if (updatePromptOpen && foundUpdate != null) {
        UpdatePromptSheet(
            foundUpdate,
            MobileUpdatePrompt.registrationText(registrationIds.isNotEmpty(), state.remindersShown(notificationsAllowed)),
            onDownload = { state.downloadUpdate(context) },
            onLater = { state.declineUpdate(foundUpdate) }
        )
    }
    val view = remember(data, nowMillis, state.signedIn, state.profileKept) {
        QueueView(data, nowMillis, state.signedIn || state.profileKept, state.venue?.name.orEmpty(), data.newRegistrationWaits, state.profileKept)
    }
    // 扫码 is a full page over the three pages of the bar: 返回 leads to the page it was opened from.
    val leaveScanPage = { state.leaveScan(Screen.Main, state.scanOpenedFrom) }
    // The camera replaces a tab inside Main. There is no navigation entry to pop, so
    // intercept system back here, only while this is the visible destination.
    BackHandler(enabled = state.screen == Screen.Main && state.tab == AppTab.SCAN, onBack = leaveScanPage)
    val host = remember { SnackbarHostState() }
    PlayerFrame(state.tab, { tab ->
        if (tab != state.tab) {
            // Leaving the scan page drops what the code read last.
            if (state.tab == AppTab.SCAN) state.leaveScan(Screen.Main, tab) else state.tab = tab
        }
    }, checkIn = scanIsForCheckIn(view), notice = { com.abcccc.maimaiqueue.player.app.ui.ResultSnackbarHost(host) }) {
        Box(Modifier.fillMaxSize()) {
            PlayerTabContent(
                state.tab,
                view,
                onJoin = { joinChooserVisible = true },
                onQueueRefresh = { repository?.refresh() },
                onLogsRefresh = { state.api()?.let { state.logs.load(it, data.snapshot?.fields?.queueId, reset = true) } },
                onLogsAtTop = { state.logs.atTop = it },
            ) { visibleTab ->
                when (visibleTab) {
                    AppTab.QUEUE -> {
                        val own = state.ownActions
                        val operations = state.queueOperations
                        // Without an account the own registration opens its details, as another's do (A2).
                        val openOwn: () -> Unit = {
                            val ownRegistrationId = view.resolution.location?.registration?.registrationId
                            if (view.profileKept) {
                                if (ownRegistrationId != null) detailSheet = DetailSheet.Registration(ownRegistrationId)
                            } else {
                                own.sheet = OwnSheet.Menu
                            }
                        }
                        // The notification's second button (design 4.4): 延后游玩 opens its
                        // choices as the round button does; for the cancels, which the round
                        // button sends at once, the registration's menu opens instead, so that
                        // nothing is sent before the player taps it in the app.
                        val ownId = view.resolution.location?.registration?.registrationId
                        LaunchedEffect(state.notificationAction, ownId) {
                            val action = state.notificationAction ?: return@LaunchedEffect
                            if (ownId == null) {
                                // Not shown yet (the first reading after opening), or ended meanwhile.
                                delay(NOTIFICATION_ACTION_WAIT_MS)
                                state.notificationAction = null
                                return@LaunchedEffect
                            }
                            state.notificationAction = null
                            if (own.running) return@LaunchedEffect
                            detailSheet = null
                            if (action == QueueActionMode.POSTPONE) {
                                val why = ownActionUnavailableReason(view, action)
                                if (why.isEmpty()) own.open(action, view) else own.explain("延后游玩", why, OperationIcon.POSTPONE)
                            } else {
                                own.sheet = OwnSheet.Menu
                            }
                        }
                        QueueStatusTab(
                            view = view,
                            onSignIn = { state.screen = Screen.Login },
                            onVenue = state::openVenueSystem,
                            onOwnAction = { mode -> own.open(mode, view) },
                            onExplain = { title, reason, icon -> own.explain(title, reason, icon) },
                            onOpenOwn = openOwn,
                            onJoin = { joinChooserVisible = true },
                            onRegistration = { _, registration ->
                                if (registration.registrationId == view.resolution.location?.registration?.registrationId) {
                                    openOwn()
                                } else {
                                    // Q4: another player's registration, details only.
                                    registration.registrationId?.let { detailSheet = DetailSheet.Registration(it) }
                                }
                            },
                            onMachine = { machine -> detailSheet = DetailSheet.Machine(machine.id) },
                            onPosition = { machine, index -> detailSheet = DetailSheet.Position(machine.id, index) },
                            selectedGroupId = selectedGroupId,
                            onSelectGroup = { selectedGroupId = it },
                            onScanCheckIn = { state.openScanTab() },
                            onKeptBinding = { state.keptBindingVisible = true },
                            onKeptEnded = state::signInAfterKeptProfileEnded,
                            machineRound = { machine ->
                                machineRound(view, operations, machine) { title, reason, icon -> own.explain(title, reason, icon) }
                            },
                            ownRunNotice = own.runNotice
                        )
                        // The confirmation of an operation chosen in the player's own menu stands in its place too.
                        if (operations.sheet == null) OwnActionSheets(
                            own,
                            view,
                            onLog = { own.openLog(view) },
                            onProfile = {
                                own.sheet = null
                                state.tab = AppTab.PROFILE
                            },
                            onScanCheckIn = { state.openScanTab() },
                            onParent = own.parentPosition?.let { position ->
                                {
                                    own.sheet = null
                                    detailSheet = position
                                }
                            },
                            operations = operations
                        )
                        // A confirmation of 玩家操作现场队列 stands in place of the position's sheet,
                        // which comes back on 取消 (P5–P9).
                        if (operations.sheet != null) {
                            QueueOperationSheets(
                                operations,
                                view,
                                overSheet = detailSheet != null || own.sheet == OwnSheet.Menu,
                                closeDetail = {
                                    detailSheet = null
                                    if (own.sheet == OwnSheet.Menu) own.sheet = null
                                },
                                // 扫码 of 在现场扫码后可以操作 (1.4.1): back to the sheet under the dialog afterwards.
                                onScan = {
                                    operations.close()
                                    state.scanToConfirmOnSite(detailSheet)
                                    detailSheet = null
                                    if (own.sheet == OwnSheet.Menu) own.sheet = null
                                }
                            )
                        } else detailSheet?.let { sheet ->
                            DetailSheetView(
                                sheet,
                                view,
                                detailLog,
                                onLoadLog = { id, reset ->
                                    scope.launch { state.api()?.let { detailLog.load(it, data.snapshot?.fields?.queueId, id, reset) } }
                                },
                                onOpen = {
                                    detailSheet = it
                                    state.onSiteConfirmResult = null
                                },
                                onOwn = {
                                    if (view.profileKept) {
                                        view.resolution.location?.registration?.registrationId?.let { detailSheet = DetailSheet.Registration(it, detailSheet as? DetailSheet.Position) }
                                    } else {
                                        own.parentPosition = detailSheet as? DetailSheet.Position
                                        detailSheet = null
                                        own.sheet = OwnSheet.Menu
                                    }
                                },
                                positionOperations = { machine, index ->
                                    positionOperations(view, operations, machine, index) {
                                        // The scan for the on-site confirmation alone, back to this sheet (1.4.1).
                                        state.scanToConfirmOnSite(detailSheet)
                                        detailSheet = null
                                    }
                                },
                                registrationOperations = { location ->
                                    registrationOperations(
                                        view,
                                        operations,
                                        location.machine,
                                        location.registration,
                                        isPlaying = location.kind == com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING
                                    ) {
                                        state.scanToConfirmOnSite(detailSheet)
                                        detailSheet = null
                                    }
                                },
                                onSiteConfirmResult = state.onSiteConfirmResult
                                    ?.takeIf { sheet == state.onSiteConfirmSheet },
                                onJoinMachine = { machineId ->
                                    detailSheet = null
                                    // Already in the queue: 已在排队, as the button of the venue's card answers.
                                    if (view.ownRegistration != null) joinChooserVisible = true else state.openOnlineJoin(machineId = machineId)
                                }
                            )
                        }
                        if (joinChooserVisible) {
                            JoinChooserSheet(
                                view,
                                onScan = {
                                    joinChooserVisible = false
                                    state.openScanTab()
                                },
                                onOnline = {
                                    joinChooserVisible = false
                                    state.openOnlineJoin()
                                },
                                onOther = {
                                    joinChooserVisible = false
                                    state.openOnlineJoin(OnlineJoinAudience.OTHER)
                                },
                                onClose = { joinChooserVisible = false }
                            )
                        }
                    }
                    AppTab.LOGS -> {
                        val queueId = data.snapshot?.fields?.queueId
                        val api = state.api()
                        LaunchedEffect(queueId) { if (api != null) state.logs.load(api, queueId, reset = true) }
                        // With each new reading of the queue, while the list stands at its top and no entry is open.
                        val follows = state.logs.atTop && state.logs.opened == null
                        LaunchedEffect(data.snapshot, follows) {
                            if (follows && api != null && state.logs.queueId == queueId) state.logs.load(api, queueId, reset = true, background = true)
                        }
                        LogsTab(
                            state = state.logs,
                            machines = data.snapshot?.machines.orEmpty(),
                            ownRegistrationIds = data.accountQueue?.registrations.orEmpty().map { it.registrationId }.toSet(),
                            onRetry = { scope.launch { api?.let { state.logs.load(it, queueId, reset = true) } } },
                            onMore = { scope.launch { api?.let { state.logs.load(it, queueId, reset = false) } } }
                        )
                    }
                    AppTab.PROFILE -> {
                        ProfileTab(
                            account = data.account,
                            venueName = state.venue?.name.orEmpty(),
                            remindersEnabled = state.remindersShown(notificationsAllowed),
                            remindersError = state.remindersErrorShown(notificationsAllowed),
                            privacyError = state.privacyError,
                            avatarError = state.avatarError,
                            updateAvailable = AppUpdater.update != null && AppUpdater.apk == null,
                            callbacks = ProfileCallbacks(
                                onSignIn = { state.screen = Screen.Login },
                                onEditRow = { row ->
                                    state.openProfilePage(
                                        when (row) {
                                            ProfileRow.NICKNAME_GENDER -> ProfilePage.NICKNAME_GENDER
                                            ProfileRow.QQ -> ProfilePage.QQ
                                            ProfileRow.DEFAULT_PREFERENCE -> ProfilePage.PREFERENCE
                                            ProfileRow.NOTIFICATIONS -> ProfilePage.NOTIFICATIONS
                                        }
                                    )
                                },
                                onRemindersChange = { enabled ->
                                    if (enabled && !ReminderService.canNotify(context)) {
                                        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        state.setReminders(enabled, ReminderService.canNotify(context))
                                        if (enabled && !ReminderService.canNotify(context)) state.openProfilePage(ProfilePage.REMINDERS)
                                    }
                                },
                                onPrivacyChange = state::setPrivacy,
                                onVenueVisitVisibilityChange = state::setVenueVisitVisibility,
                                onChangePassword = { state.openProfilePage(ProfilePage.PASSWORD) },
                                onSignOut = { state.signOutVisible = true },
                                onVenue = state::openVenueSystem,
                                onAppearance = { state.screen = Screen.Theme },
                                onAppDetails = { state.openProfilePage(ProfilePage.APP_DETAILS) },
                                onAvatar = {
                                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onKeptBinding = { state.keptBindingVisible = true },
                                onForgetKept = { state.forgetKeptVisible = true }
                            ),
                            keptProfile = data.keptProfile
                        )
                    }
                    AppTab.SCAN -> ScanRoute(
                        state = state,
                        onBack = leaveScanPage,
                        onText = { text ->
                            state.screen == Screen.Main && state.tab == AppTab.SCAN && state.handleScannedText(text)
                        },
                    )
                }
            }
            when (state.tab) {
                AppTab.QUEUE -> {
                    val running = playerQueueRunBanner(state.queueOperations.running, state.queueOperations.confirming)
                    ResultNotice(running ?: state.ownActions.banner, running != null, host) { shown ->
                        if (state.ownActions.banner?.id == shown.id) state.ownActions.banner = null
                    }
                }
                AppTab.PROFILE -> ResultNotice(state.profileBanner, false, host) { shown ->
                    if (state.profileBanner?.id == shown.id) state.profileBanner = null
                }
                else -> Unit
            }
        }

    }
}

/**
 * What an operation came to, one rule for the whole app (maintainer 2026-12-27): done is said at the
 * bottom and goes by itself; not done, not known or still running stands at the top until it is closed.
 */
@Composable
private fun BoxScope.ResultNotice(result: ResultBanner?, running: Boolean, host: SnackbarHostState, onDone: (ResultBanner) -> Unit) {
    if (result == null) return
    if (result.kind == BannerKind.SUCCESS) {
        LaunchedEffect(result.id) {
            val message = when {
                result.detail.isBlank() -> result.title
                result.detail.startsWith(result.title) -> result.detail
                else -> "${result.title}\n${result.detail}"
            }
            // Long enough to read: 4 s and what the words need, at most 10.
            host.showSnackbar(message, duration = SnackbarDuration.Custom((4_000L + message.length * 80L).coerceAtMost(10_000L)))
            onDone(result)
        }
    } else {
        Box(Modifier.align(Alignment.TopCenter).statusBarsPadding()) {
            PersistentResult(result, running) { onDone(result) }
        }
    }
}

private fun android.content.Context.launchExternal(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        android.util.Log.w("Player", "No activity available to handle this intent")
    } catch (_: SecurityException) {
        android.util.Log.w("Player", "System denied activity launch")
    }
}
