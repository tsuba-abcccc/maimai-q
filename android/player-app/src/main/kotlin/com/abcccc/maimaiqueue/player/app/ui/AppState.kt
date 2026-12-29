package com.abcccc.maimaiqueue.player.app.ui

import com.abcccc.maimaiqueue.phone.*

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abcccc.maimaiqueue.player.OnlineCheckInCopy
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import com.abcccc.maimaiqueue.player.ConnectionLostException
import com.abcccc.maimaiqueue.player.MobileUpdate
import com.abcccc.maimaiqueue.player.MobileUpdatePrompt
import com.abcccc.maimaiqueue.player.OnlineJoinAudience
import com.abcccc.maimaiqueue.player.OnlineJoinContext
import com.abcccc.maimaiqueue.player.OnlineJoinStep
import com.abcccc.maimaiqueue.player.PlayerApi
import com.abcccc.maimaiqueue.player.PlayerApiException
import com.abcccc.maimaiqueue.player.QrLink
import com.abcccc.maimaiqueue.player.QrLinkKind
import com.abcccc.maimaiqueue.player.QrLinks
import com.abcccc.maimaiqueue.player.QueueSnapshot
import com.abcccc.maimaiqueue.player.ScanRegistrationFlow
import com.abcccc.maimaiqueue.player.ScanRegistrationRules
import com.abcccc.maimaiqueue.player.ScanStep
import com.abcccc.maimaiqueue.player.ThreadSleepWaiter
import com.abcccc.maimaiqueue.player.app.AppGraph
import com.abcccc.maimaiqueue.player.app.appGraph
import com.abcccc.maimaiqueue.player.app.data.VenueAddresses
import com.abcccc.maimaiqueue.player.app.data.VenueRepository
import com.abcccc.maimaiqueue.player.app.reminders.ReminderPermission
import com.abcccc.maimaiqueue.player.app.storage.AddressVenues
import com.abcccc.maimaiqueue.player.app.storage.SavedVenue
import com.abcccc.maimaiqueue.player.app.storage.addressVenues
import com.abcccc.maimaiqueue.player.app.storage.entriesAt
import com.abcccc.maimaiqueue.player.app.storage.legacySource
import com.abcccc.maimaiqueue.player.app.storage.lookup
import com.abcccc.maimaiqueue.player.app.storage.matches
import com.abcccc.maimaiqueue.player.app.storage.matchesDirectoryEntry
import com.abcccc.maimaiqueue.player.app.storage.sameServer
import com.abcccc.maimaiqueue.player.app.storage.sharesSessionWithAnother
import com.abcccc.maimaiqueue.player.app.storage.SecureTokens
import com.abcccc.maimaiqueue.player.app.update.AppUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI

/**
 * 扫码 of 在现场扫码后可以操作 (1.4.1, maintainer 2026-12-15): the on-site code read is sent for
 * the confirmation alone, never for a new registration; afterwards the app goes back to
 * [returnTo], the detail sheet open before (null: the queue page itself), with the result.
 */
data class OnSiteConfirmScan(val returnTo: DetailSheet?)

/** Where the app is (the pages of design 二 that are not tabs or sheets). */
sealed interface Screen {
    /** S1: no venue saved yet. */
    data object Welcome : Screen

    /**
     * S2, 输入机厅地址; [fromVenueSystem] when 添加机厅 opened it from 当前机厅, so 返回 goes back
     * there with its page still on the stack.
     */
    data class VenueAddress(val fromVenueSystem: Boolean = false) : Screen

    /** S3, S3-b, S3-c. */
    data object Login : Screen

    /** The four tabs. */
    data object Main : Screen

    /**
     * C1, full screen; [returnTo] is where 返回 goes. [confirmOnSite]: opened from 扫码 of
     * 在现场扫码后可以操作 (1.4.1), for the on-site confirmation alone.
     */
    data class Scan(val returnTo: Screen, val confirmOnSite: OnSiteConfirmScan? = null) : Screen

    /** J1–J3-a: the code of 使用移动设备登记 (AppState.scanJoin). */
    data object ScanJoin : Screen

    /** J4, J4-a: 线上登记 (AppState.onlineJoin). */
    data object OnlineJoin : Screen
    data object OtherOnlineJoin : Screen

    /** S4 (AppState.binding). */
    data object AccountBinding : Screen

    /** S5 (AppState.creation). */
    data object ProfileCreation : Screen

    data object Theme : Screen

    /** P2–P6, P8 (AppState.profilePage). */
    data object Profile : Screen

    /** Q6 机厅与系统. */
    data object VenueSystem : Screen
}

/** The sheets over the camera (design 3.7). */
sealed interface ScanSheet {
    /** C2: the code belongs to another venue. */
    data class OtherVenue(val link: QrLink, val venue: SavedVenue) : ScanSheet

    /** C2-a: the session of the code has ended; [detail] is the server's reason, if any. */
    data class Ended(val detail: String) : ScanSheet

    /** C2-c: a code of 使用移动设备登记 read before signing in at this venue. */
    data class SignInFirst(val link: QrLink) : ScanSheet

    /** The venue the code names does not answer. */
    data object Unreachable : ScanSheet

    /**
     * A code of 绑定玩家账户 or 创建玩家账户 that cannot be used, with the website's title and the
     * server's sentence; [note] under [noteTitle], what the website's card adds (a kept profile's check-in).
     */
    data class Failed(val title: String, val text: String, val noteTitle: String? = null, val note: String = "") : ScanSheet

    /**
     * The terminal's code refused a new registration of a signed-in player already in the queue
     * (the website's ALREADY_QUEUED): the registration's status as that page shows it.
     */
    data class AlreadyQueued(val status: AlreadyQueuedStatus) : ScanSheet

    /** 确认在现场终端操作 (终端操作前扫码认证, 1.4.0): the terminal's code of one operation, at [step]. */
    data class OperationConfirmation(val link: QrLink, val step: OperationConfirmationStep) : ScanSheet
}

/**
 * Whether a binding code names the profile this device keeps (the website's bindingReplacesKept):
 * by the player number where both have one, otherwise by the QQ.
 */
fun keptProfileIsSame(keptPublicPlayerId: String?, keptQqNumber: String?, publicPlayerId: String?, qqNumber: String?): Boolean =
    if (!keptPublicPlayerId.isNullOrEmpty() && !publicPlayerId.isNullOrEmpty()) {
        keptPublicPlayerId == publicPlayerId
    } else {
        keptQqNumber == qqNumber
    }

/** The status box of the website's 已在排队 after the terminal's code: a bold line and where the registration is. */
data class AlreadyQueuedStatus(val title: String, val line: String)

/** The website's alreadyQueuedStatus: the line also names the others of the same position. */
fun alreadyQueuedStatus(registration: com.abcccc.maimaiqueue.player.AccountRegistration): AlreadyQueuedStatus {
    val playing = registration.position == com.abcccc.maimaiqueue.player.RegistrationPlace.PLAYING
    val place = if (playing) {
        "游玩位置 ${registration.machineId}"
    } else {
        "位置 ${registration.machineId}${registration.positionIndex?.takeIf { it != 0 } ?: ""}"
    }
    val minutes = registration.estimatedWaitMinutes
    val title = when {
        registration.onlineRegistrationPendingCheckIn -> "线上登记仍待现场签到"
        playing -> "现在轮到你游玩"
        minutes == null -> "正在排队"
        minutes <= 0 -> "很快可以游玩"
        else -> "${com.abcccc.maimaiqueue.player.WaitEstimateCopy.formatWaitAmount(minutes)}后游玩"
    }
    val partners = registration.partnerDisplayIds
    val together = if (partners.isEmpty()) "" else {
        "${if (playing) "正在与" else "将与"}${partners.joinToString("、") { "“$it”" }}共同游玩"
    }
    val location = if (registration.machineName.isBlank()) place else "${registration.machineName} 的$place"
    val line = if (together.isEmpty()) location else "$location\n$together"
    return AlreadyQueuedStatus(title, com.abcccc.maimaiqueue.player.MachineConfigurations.formatMiddleDots(line))
}

/** The codes of a refused new registration after which the website tells a queued player where they are (JOIN_REFUSAL_CODES). */
val JOIN_REFUSAL_CODES = setOf("REGISTRATION_CLOSED", "ONLINE_REGISTRATION_DISABLED", "MACHINE_STOPPED", "MACHINE_FULL", "SYNC_DISABLED")

/** The website's page for a code that can only check in (CHECK_IN_ONLY): its sentence, and the title without the server's reason. */
const val CHECK_IN_ONLY_TEXT = "已经在排队的登记不受影响。"
const val CHECK_IN_ONLY_FALLBACK_TITLE = "当前不接收新的排队登记"
/** The title of the website's card that tells a kept profile how it checks in. */
const val KEPT_CHECK_IN_CARD_TITLE = "已有线上登记"

/** The title of 不能新登记时扫码, as the website words it (checkInOnlyTitle): the server's reason without its full stop. */
fun checkInOnlyTitle(reason: String?): String = (reason?.takeIf(String::isNotEmpty) ?: CHECK_IN_ONLY_FALLBACK_TITLE).removeSuffix("。")

/** Where 确认在现场终端操作 stands (the website's OperationConfirmationPage states). */
sealed interface OperationConfirmationStep {
    data object Loading : OperationConfirmationStep
    /** Signed out, or signed in only with a profile kept on this phone. */
    data object SignIn : OperationConfirmationStep
    data class Ready(
        val request: com.abcccc.maimaiqueue.player.OperationConfirmationRequest,
        val submitting: Boolean = false,
        val error: String = ""
    ) : OperationConfirmationStep
    data object Done : OperationConfirmationStep
    /** [retry]: the server did not answer; 重试 reads it again. */
    data class Failed(val text: String, val retry: Boolean) : OperationConfirmationStep
}

enum class LoginStep { QQ, PASSWORD, UNBOUND }

/** The two-step sign-in of the website (PlayerAccountDialog.vue), for one venue. */
class LoginState {
    var step by mutableStateOf(LoginStep.QQ)
    var qq by mutableStateOf("")
    var password by mutableStateOf("")
    var error by mutableStateOf("")
    var submitting by mutableStateOf(false)
    /** [error] is about what was typed: the field turns red. Not so when the server could not be reached. */
    var fieldError by mutableStateOf(false)
    var forgotPasswordVisible by mutableStateOf(false)
    /** PROFILE or NONE when the QQ number has no 玩家账户; null from servers before 2026-11-29. */
    var lookupState by mutableStateOf<String?>(null)
    /** The lookup offers 在此设备上记住这份资料 (A1, 1.4.0), with the card of that profile. */
    var canRemember by mutableStateOf(false)
    var lookupProfile by mutableStateOf<com.abcccc.maimaiqueue.player.LookupProfile?>(null)

    fun reset() {
        step = LoginStep.QQ
        password = ""
        error = ""
        forgotPasswordVisible = false
    }
}

/** What the screens share: the current venue, its data, and where the app is. */
class AppState(private val context: Context) {
    private val graph: AppGraph = context.appGraph
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    internal val navigation = PlayerNavigation()
    // The init block sets screen, whose setter clears the parent form.
    var ownJoinParent by mutableStateOf<OnlineJoinController?>(null)
        private set

    var screen: Screen
        get() = navigation.top.screen
        set(value) {
            if (screen is Screen.VenueAddress && screen != value) clearAddressChoices()
            navigation.show(value, venue != null)
            if (value != Screen.OtherOnlineJoin) ownJoinParent = null
        }
    private var activeTab by mutableStateOf(AppTab.QUEUE)
    var scanOpenedFrom by mutableStateOf(AppTab.QUEUE)
        private set
    var tab: AppTab
        get() = activeTab
        set(value) {
            if (value == AppTab.SCAN && activeTab != AppTab.SCAN) scanOpenedFrom = activeTab
            activeTab = value
        }
    var venue by mutableStateOf<SavedVenue?>(null)
        private set
    var repository by mutableStateOf<VenueRepository?>(null)
        private set
    var signedIn by mutableStateOf(false)
        private set
    /** The phone keeps a profile of this venue without an account (在此设备上记住这份资料, 1.4.0). */
    var profileKept by mutableStateOf(false)
        private set

    /**
     * The sheet a button of the ongoing notification asked for (design 4.4), opened once the queue
     * tab shows the player's registration; see [openFromNotification].
     */
    var notificationAction by mutableStateOf<com.abcccc.maimaiqueue.player.QueueActionMode?>(null)

    /**
     * A tap in the notification bar: the queue tab, and [action]'s sheet there. A page where the
     * player is typing or choosing (a join, a profile page, signing in) is left as it is, so that
     * nothing they entered is lost (design 3.3); the app only comes to the front.
     */
    fun openFromNotification(action: com.abcccc.maimaiqueue.player.QueueActionMode?, scan: Boolean = false) {
        val current = screen
        val leavable = current == Screen.Main || current == Screen.VenueSystem || current is Screen.Scan
        if (!leavable) return
        // 扫码签到 of the notification opens the 扫码 tab, as tapping the tab does.
        tab = if (scan) AppTab.SCAN else AppTab.QUEUE
        screen = Screen.Main
        notificationAction = action
    }

    // S2
    var address by mutableStateOf("")
    var addressError by mutableStateOf("")
    var addressChecking by mutableStateOf(false)
        private set
    var addressChoices by mutableStateOf<List<SavedVenue>>(emptyList())
        private set
    private var addressRequest = 0

    private fun clearAddressChoices() {
        addressRequest++
        addressChecking = false
        addressChoices = emptyList()
        addressError = ""
    }

    fun editAddress(value: String) {
        clearAddressChoices()
        address = value
    }

    val login = LoginState()

    // 玩家资料
    var remindersEnabled by mutableStateOf(graph.preferences.remindersEnabled)
        private set
    var remindersError by mutableStateOf("")
    var privacyError by mutableStateOf("")
    var signOutVisible by mutableStateOf(false)
    /** A5 绑定玩家账户 and A6 取消记住这份玩家资料？ of a kept profile. */
    var keptBindingVisible by mutableStateOf(false)
    var forgetKeptVisible by mutableStateOf(false)

    /** 排队期间在这台手机上提醒; [allowed] is whether the system lets the app post notifications. */
    fun setReminders(enabled: Boolean, allowed: Boolean) {
        if (enabled && !allowed) {
            remindersError = REMINDERS_BLOCKED
            graph.preferences.remindersEnabled = false
            remindersEnabled = false
            return
        }
        remindersError = ""
        graph.preferences.remindersEnabled = enabled
        remindersEnabled = enabled
        if (enabled) {
            if (!repository?.state?.value?.accountQueue?.registrations.isNullOrEmpty()) {
                com.abcccc.maimaiqueue.player.app.reminders.ReminderService.start(context)
            }
        } else {
            com.abcccc.maimaiqueue.player.app.reminders.ReminderService.stop(context)
        }
    }

    /** A privacy switch, saved at once; it springs back with the reason when the save fails. */
    fun setPrivacy(field: String, value: Boolean) {
        val api = api() ?: return
        val account = repository?.state?.value?.account ?: return
        privacyError = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    api.updateProfile(org.json.JSONObject().put(field, value), account.profile.profileRevision)
                }
            } catch (error: Exception) {
                privacyError = messageOf(error)
            }
            repository?.markAccountStale()
            repository?.refresh()
        }
    }

    // 机厅与系统 (Q6)
    val venueSystem = VenueSystemState()

    var savedVenues by mutableStateOf(graph.preferences.venues())
        private set

    fun venueLoginKind(saved: SavedVenue): String? = graph.tokens.kind(saved.sessionKey)

    /** Forget just this phone's access. Nothing here changes a registration or deletes a profile. */
    fun removeVenue(saved: SavedVenue) {
        if (saved !in savedVenues) return
        val here = venue?.queueKey == saved.queueKey
        val lastOnServer = !saved.sharesSessionWithAnother(savedVenues)
        val token = if (lastOnServer) graph.tokens.read(saved.sessionKey) else null
        val kept = venueLoginKind(saved) == SecureTokens.MEMORY
        if (here) {
            com.abcccc.maimaiqueue.player.app.reminders.ReminderService.stop(context)
            com.abcccc.maimaiqueue.player.app.reminders.ReminderService.forgetTerminalOffline(context)
        }
        if (lastOnServer) graph.tokens.remove(saved.sessionKey)
        val next = graph.preferences.removeVenue(saved)
        savedVenues = graph.preferences.venues()
        queueCache(saved).delete()
        if (token != null) {
            // Use only the old session, even if this venue is added and signed in to again.
            scope.launch(Dispatchers.IO) {
                val api = PlayerApi(saved.origin, graph.http, saved.key) { token }
                try {
                    if (kept) api.forgetProfile() else api.logout()
                } catch (_: Exception) {
                    // The local removal is complete even when the server cannot be reached.
                }
            }
        }
        if (!here) return
        notificationAction = null
        ownActions.banner = null
        profileBanner = null
        detailToReopen = null
        venueSystem.versions = null
        venueSystem.selectedVersion = null
        address = ""
        addressError = ""
        login.reset()
        login.qq = ""
        tab = AppTab.QUEUE
        if (next == null) {
            signedIn = false
            profileKept = false
            repository = null
            venue = null
            screen = Screen.Welcome
        } else {
            open(next)
            screen = Screen.Main
            scope.launch { repository?.refresh() }
        }
    }

    private var venueSystemRequest = 0

    fun openVenueSystem() = showVenueSystem(null)

    private fun showVenueSystem(knownVenues: List<SavedVenue>?) {
        screen = Screen.VenueSystem
        val source = venue ?: return
        val request = ++venueSystemRequest
        venueSystem.available = knownVenues
        // Reading the public list must not depend on the server's version check.
        if (knownVenues == null) scope.launch {
            val available = availableVenues(source)
            if (request == venueSystemRequest && venue == source) venueSystem.available = available
        }
        val api = graph.api(source)
        venueSystem.loading = true
        scope.launch {
            try {
                val versions = withContext(Dispatchers.IO) { api.readVersions() }
                if (venue?.queueKey == source.queueKey) {
                    venueSystem.versions = versions
                    venueSystem.error = false
                }
            } catch (_: Exception) {
                if (venue?.queueKey == source.queueKey) venueSystem.error = true
            } finally {
                if (venue?.queueKey == source.queueKey) venueSystem.loading = false
            }
        }
    }

    /** Only a row the player selected becomes saved and current. */
    fun switchToVenue(saved: SavedVenue) {
        useVenue(saved)
        venueSystem.versions = null
        venueSystem.selectedVersion = null
        screen = Screen.Main
        tab = AppTab.QUEUE
        scope.launch { repository?.refresh() }
    }

    // The pages of 玩家资料's rows (P2–P6, P8)
    var profilePage by mutableStateOf<ProfileEditState?>(null)
        private set
    var notificationsError by mutableStateOf("")
    /** The result banner of P1 (design 1.5), after a page saved. */
    var profileBanner by mutableStateOf<ResultBanner?>(null)

    /** The tab a page goes back to: 玩家资料, whose rows open them, unless opened from elsewhere. */
    private var profileReturnTab = AppTab.PROFILE

    fun openProfilePage(page: ProfilePage, returnTab: AppTab = AppTab.PROFILE) {
        notificationsError = ""
        profilePage = ProfileEditState(page, repository?.state?.value?.account?.profile)
        profileReturnTab = returnTab
        screen = Screen.Profile
    }

    fun leaveProfilePage() {
        profilePage = null
        screen = Screen.Main
        tab = profileReturnTab
        profileReturnTab = AppTab.PROFILE
    }

    // 发现新版本 (P9, design 4.8)

    /** The highest build closed with 暂不更新, kept on the phone (MobileUpdatePrompt.shouldOpen). */
    var declinedUpdateVersionCode by mutableLongStateOf(graph.preferences.declinedUpdateVersionCode)
        private set

    /** 暂不更新, or the sheet closed by dragging it down or going back: this build is not offered again. */
    fun declineUpdate(update: MobileUpdate) {
        val declined = MobileUpdatePrompt.declined(graph.preferences.declinedUpdateVersionCode, update)
        graph.preferences.declinedUpdateVersionCode = declined
        declinedUpdateVersionCode = declined
    }

    /** 下载更新: the download starts and 应用详情 shows it; going back returns to the tab the sheet was over. */
    fun downloadUpdate(context: Context) {
        val api = api() ?: return
        AppUpdater.downloadOffered(context, api)
        openProfilePage(ProfilePage.APP_DETAILS, returnTab = tab)
    }

    /** 保存玩家资料 (P2, P3, 默认游玩偏好) and 修改密码 (P6), with the website's checks. */
    fun saveProfilePage() {
        val state = profilePage ?: return
        val api = api() ?: return
        val account = repository?.state?.value?.account ?: return
        if (state.saving) return
        state.error = ""
        state.errorField = null
        if (state.page == ProfilePage.PASSWORD) {
            if (state.newPassword != state.confirmation) {
                state.error = "两次输入的密码不一致。"
                return
            }
            state.saving = true
            scope.launch {
                try {
                    val message = withContext(Dispatchers.IO) {
                        api.changePassword(state.currentPassword, state.newPassword, state.confirmation)
                    }
                    // Done is done: back, with the result over the page, as after every other change.
                    leaveProfilePage()
                    profileBanner = ResultBanner(BannerKind.SUCCESS, "密码已修改", message.removePrefix("密码已修改").trimStart('，', '。'))
                } catch (error: Exception) {
                    state.error = messageOf(error)
                } finally {
                    state.saving = false
                }
            }
            return
        }
        val changes = org.json.JSONObject()
        when (state.page) {
            ProfilePage.NICKNAME_GENDER -> {
                val nickname = state.nickname.trim()
                if (nickname.isEmpty()) {
                    state.error = "请填写昵称。"
                    state.errorField = ProfileField.NICKNAME
                    return
                }
                if (nickname != state.originalNickname) changes.put("nickname", nickname)
                if (state.gender != state.originalGender) changes.put("gender", state.gender)
            }
            ProfilePage.QQ -> {
                val qq = state.qq.trim()
                if (qq != state.originalQq) {
                    if (!Regex("^\\d{5,12}$").matches(qq)) {
                        state.error = if (qq.isEmpty()) "请输入 QQ 号。" else "QQ 号应为 5 至 12 位数字。"
                        state.errorField = ProfileField.QQ
                        return
                    }
                    if (state.currentPassword.isEmpty()) {
                        state.error = "修改 QQ 号前需要输入当前账户密码。"
                        state.errorField = ProfileField.PASSWORD
                        return
                    }
                    changes.put("qq_number", qq).put("current_password", state.currentPassword)
                }
                if (state.qqVisibility != state.originalVisibility) changes.put("qq_visibility", state.qqVisibility)
            }
            ProfilePage.PREFERENCE -> if (state.preference != state.originalPreference) changes.put("default_preference", state.preference)
            else -> return
        }
        if (changes.length() == 0) {
            leaveProfilePage()
            return
        }
        state.saving = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.updateProfile(changes, account.profile.profileRevision) }
                repository?.markAccountStale()
                repository?.refresh()
                leaveProfilePage()
                profileBanner = ResultBanner(BannerKind.SUCCESS, "资料已保存", "现场终端会在下一次与服务端同步后更新。")
            } catch (error: Exception) {
                state.error = messageOf(error)
            } finally {
                state.saving = false
            }
        }
    }

    /** A switch of P4, saved at once; it springs back with the reason when the save fails. */
    fun setNotification(fields: Map<String, Boolean>) {
        val api = api() ?: return
        val account = repository?.state?.value?.account ?: return
        notificationsError = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.updateProfile(org.json.JSONObject(fields), account.profile.profileRevision) }
            } catch (error: Exception) {
                notificationsError = messageOf(error)
            }
            repository?.markAccountStale()
            repository?.refresh()
        }
    }

    /** 退出登录 (P7): the app forgets the token whatever the server answers. */
    fun signOut() {
        val api = api()
        val saved = venue ?: return
        signOutVisible = false
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { api?.logout() } }
            graph.tokens.remove(saved.sessionKey)
            if (venue?.sessionKey != saved.sessionKey) return@launch
            signedIn = false
            com.abcccc.maimaiqueue.player.app.reminders.ReminderService.stop(context)
            // Also where the reminders do not run (the system ended them): no recovery of an
            // offline terminal is told afterwards, perhaps to another account.
            com.abcccc.maimaiqueue.player.app.reminders.ReminderService.forgetTerminalOffline(context)
            repository?.forgetAccount()
            repository?.refresh()
        }
    }

    /** Why the picture chosen was not taken, under the profile's card. */
    var avatarError by mutableStateOf("")

    /** 点按头像修改头像: uploads the picked picture (at most 8 MB; the server crops it). */
    fun uploadAvatar(bytes: ByteArray, contentType: String) {
        val api = api() ?: return
        val account = repository?.state?.value?.account ?: return
        avatarError = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { api.uploadAvatar(bytes, contentType, account.profile.profileRevision) }
                profileBanner = ResultBanner(BannerKind.SUCCESS, "头像已更新", "")
            } catch (error: Exception) {
                avatarError = messageOf(error)
            }
            repository?.markAccountStale()
            repository?.refresh()
        }
    }

    /** 操作日志 of the current venue. */
    var logs by mutableStateOf(LogsState())
        private set

    /** The sheets of one's own registration and the result banner. */
    var ownActions by mutableStateOf(OwnActions(apiOf = { null }, repositoryOf = { null }))
        private set

    /** 玩家操作现场队列 (1.4.0): the confirmations of a position's operations and their sending. */
    var queueOperations by mutableStateOf(QueueOperations(apiOf = { null }, repositoryOf = { null }, showBanner = {}))
        private set

    init {
        graph.preferences.currentVenue()?.let { saved ->
            open(saved)
            // Preserve offline startup. A verified directory can retire an old target, but
            // cannot give its cache or login to another venue at the same address.
            val opened = repository
            scope.launch {
                val choices = availableVenues(saved) ?: return@launch
                if (repository !== opened) return@launch
                val current = choices.find(saved::matchesDirectoryEntry)
                if (current == null) {
                    if (screen == Screen.Main && tab == AppTab.QUEUE) showVenueSystem(choices)
                } else if (saved.key == null) {
                    useVenue(current)
                    repository?.refresh()
                }
            }
        }
        screen = if (venue == null) Screen.Welcome else Screen.Main
    }

    fun api(): PlayerApi? = venue?.let { graph.api(it) }

    private suspend fun availableVenues(source: SavedVenue): List<SavedVenue>? = withContext(Dispatchers.IO) {
        runCatching {
            graph.discovery(source.origin).readVenueDirectory()?.entriesAt(source.origin)
        }.getOrNull()
    }

    private fun queueCache(saved: SavedVenue) = File(context.cacheDir, saved.cacheName)

    private fun open(saved: SavedVenue) {
        venueSystem.available = null
        venue = saved
        val kind = graph.tokens.read(saved.sessionKey)?.let { graph.tokens.kind(saved.sessionKey) }
        signedIn = kind == SecureTokens.ACCOUNT
        profileKept = kind == SecureTokens.MEMORY
        val scopedApi = graph.api(saved)
        val scopedRepository = VenueRepository(
            venue = saved,
            api = scopedApi,
            reader = { graph.tokens.read(saved.sessionKey)?.let { graph.tokens.kind(saved.sessionKey) } },
            cacheFile = queueCache(saved),
            onKeptProfileEnded = {
                // Only the kept profile's token: a sign-in written meanwhile stays.
                graph.tokens.removeIfKind(saved.sessionKey, SecureTokens.MEMORY)
                com.abcccc.maimaiqueue.player.app.reminders.ReminderService.forgetTerminalOffline(context)
                scope.launch {
                    if (venue?.sessionKey == saved.sessionKey && graph.tokens.read(saved.sessionKey) == null) profileKept = false
                }
            }
        )
        repository = scopedRepository
        // An operation already being followed may finish after a switch. Its retry and refresh
        // must both keep the original transport, repository and result banner.
        val actions = OwnActions(apiOf = { scopedApi }, repositoryOf = { scopedRepository })
        ownActions = actions
        queueOperations = QueueOperations(
            apiOf = { scopedApi }, repositoryOf = { scopedRepository }, showBanner = { actions.banner = it }
        )
        logs = LogsState()
    }

    /** Read the public directory first. Only a directory 404 uses the legacy version check. */
    fun checkAddress() {
        if (addressChecking) return
        // An empty field is not an address that cannot be reached.
        if (address.isBlank()) {
            addressError = ADDRESS_MISSING
            return
        }
        // The address is tidied here, when 继续 is pressed, and the field shows the tidied form.
        address = VenueAddresses.normalize(address, keepLocalHttp = com.abcccc.maimaiqueue.player.app.BuildConfig.DEBUG || com.abcccc.maimaiqueue.player.app.BuildConfig.TEST_BUILD)
        val origin = originOf(address) ?: run {
            addressError = ADDRESS_UNREACHABLE
            return
        }
        clearAddressChoices()
        val request = addressRequest
        addressChecking = true
        val previous = savedVenues.lastOrNull { it.origin == origin }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val api = graph.discovery(origin)
                    val directory = api.readVenueDirectory()
                    if (directory != null) directory.addressVenues(origin, previous)
                    else legacyVenue(api, origin)?.let { AddressVenues(listOf(it), it) }
                }.getOrNull()
            }
            if (request != addressRequest || screen !is Screen.VenueAddress) return@launch
            addressChecking = false
            when {
                result == null -> addressError = ADDRESS_UNREACHABLE
                result.choices.isEmpty() -> addressError = "当前没有可用的机厅。"
                result.automatic != null -> finishAddress(result.automatic)
                else -> addressChoices = result.choices
            }
        }
    }

    fun chooseAddressVenue(saved: SavedVenue) {
        if (screen is Screen.VenueAddress && saved in addressChoices) finishAddress(saved)
    }

    private fun finishAddress(saved: SavedVenue) {
        useVenue(saved)
        if (signedIn || profileKept) {
            screen = Screen.Main
            tab = AppTab.QUEUE
        } else {
            screen = Screen.Login
        }
    }

    private fun legacyVenue(api: PlayerApi, origin: String): SavedVenue? {
        if (api.readVersions().components.isEmpty()) return null
        val snapshot = runCatching {
            QueueSnapshot.normalizeSnapshotFields(api.readQueueStatus(), System.currentTimeMillis())
        }.getOrNull()
        return SavedVenue(origin, snapshot?.venue?.name.orEmpty(), snapshot?.venue?.code.orEmpty())
    }

    /** Only resolve an unambiguous target. A directory may require an explicit choice. */
    fun findVenue(origin: String, scannedCode: String? = null): SavedVenue? {
        val api = graph.discovery(origin)
        return try {
            val directory = api.readVenueDirectory()
            if (directory != null) {
                val here = graph.preferences.currentVenue()
                val known = here?.takeIf { it.origin == origin }
                    ?: graph.preferences.venues().lastOrNull { it.origin == origin }
                return directory.lookup(origin, known, scannedCode)
            }
            legacyVenue(api, origin)?.takeIf { scannedCode == null || it.code == scannedCode }
        } catch (_: Exception) {
            null
        }
    }

    fun useVenue(saved: SavedVenue) {
        val legacy = saved.legacySource(savedVenues)
        if (venue != null && venue?.queueKey != saved.queueKey && venue != legacy) {
            notificationAction = null
            detailToReopen = null
            profileBanner = null
            onSiteConfirmResult = null
            onSiteConfirmSheet = null
            scanJoin = null
            onlineJoin = null
            ownJoinParent = null
            linkAfterSignIn = null
            binding = null
            creation = null
            // A confirmation scan must not reopen the old venue's registration sheet.
            val scan = screen as? Screen.Scan
            if (scan?.confirmOnSite != null) screen = scan.copy(confirmOnSite = OnSiteConfirmScan(null))
        }
        legacy?.let { old ->
            graph.tokens.migrateLegacySession(old.sessionKey, saved.sessionKey)
            val cache = queueCache(saved)
            if (!cache.exists()) queueCache(old).renameTo(cache)
        }
        graph.preferences.saveVenue(saved)
        savedVenues = graph.preferences.venues()
        open(saved)
    }

    /** 继续 of S3: is a web account bound to this QQ number? */
    fun lookUpLogin() {
        val api = api() ?: return
        if (login.submitting) return
        val qq = login.qq.trim()
        if (!Regex("^\\d{5,12}$").matches(qq)) {
            login.error = if (qq.isEmpty()) "请输入 QQ 号。" else "QQ 号应为 5 至 12 位数字。"
            login.fieldError = true
            return
        }
        login.submitting = true
        login.error = ""
        login.forgotPasswordVisible = false
        scope.launch {
            try {
                val lookup = withContext(Dispatchers.IO) { api.loginLookupResult(qq) }
                login.lookupState = lookup.state
                login.canRemember = lookup.canRemember && lookup.state == "PROFILE"
                login.lookupProfile = lookup.profile
                login.step = if (lookup.bound) LoginStep.PASSWORD else LoginStep.UNBOUND
                login.password = ""
            } catch (error: Exception) {
                login.error = messageOf(error)
                login.fieldError = error is PlayerApiException
            } finally {
                login.submitting = false
            }
        }
    }

    /** 登录 of S3-b. */
    fun signIn() {
        val api = api() ?: return
        val saved = venue ?: return
        if (login.submitting) return
        login.submitting = true
        login.error = ""
        scope.launch {
            try {
                val session = withContext(Dispatchers.IO) {
                    api.login(login.qq.trim(), login.password).also { forgetKeptProfileOnServer(api, saved) }
                }
                graph.tokens.write(saved.sessionKey, session.token, session.expiresAtSeconds)
                com.abcccc.maimaiqueue.player.app.reminders.ReminderService.forgetTerminalOffline(context)
                signedIn = true
                profileKept = false
                repository?.clearKeptEnded()
                login.password = ""
                login.reset()
                repository?.forgetAccount()
                screen = Screen.Main
                tab = AppTab.QUEUE
                // 登录后继续 of C2-c: the code read before signing in goes on, once the new
                // sign-in has been read (the old one may still be marked as expired until then).
                val pending = linkAfterSignIn
                linkAfterSignIn = null
                if (pending != null && saved.matches(pending)) {
                    tab = AppTab.SCAN
                    readScan {
                        repository?.refresh()
                        continueWith(pending)
                    }
                } else {
                    launch { repository?.refresh() }
                }
            } catch (error: Exception) {
                login.error = messageOf(error)
                login.fieldError = error is PlayerApiException
            } finally {
                login.submitting = false
            }
        }
    }

    /**
     * 在此设备上记住这份资料 of A1 (1.4.0): the phone keeps the profile of the QQ without an account
     * and shows 排队状态, where 我的排队 shows its registrations. A code read before (C2-c) goes on
     * as it does after signing in.
     */
    fun rememberProfile() {
        val api = api() ?: return
        val saved = venue ?: return
        if (login.submitting) return
        login.submitting = true
        login.error = ""
        scope.launch {
            try {
                val memory = withContext(Dispatchers.IO) { api.rememberProfile(login.qq.trim()) }
                graph.tokens.write(saved.sessionKey, memory.token, memory.kept.expiresAtSeconds, SecureTokens.MEMORY)
                com.abcccc.maimaiqueue.player.app.reminders.ReminderService.forgetTerminalOffline(context)
                signedIn = false
                profileKept = true
                login.reset()
                repository?.forgetAccount()
                repository?.clearKeptEnded()
                screen = Screen.Main
                tab = AppTab.QUEUE
                val pending = linkAfterSignIn
                linkAfterSignIn = null
                if (pending != null && saved.matches(pending)) {
                    tab = AppTab.SCAN
                    readScan {
                        repository?.refresh()
                        continueWith(pending)
                    }
                } else {
                    launch { repository?.refresh() }
                }
            } catch (error: Exception) {
                login.error = messageOf(error)
                login.fieldError = error is PlayerApiException
            } finally {
                login.submitting = false
            }
        }
    }

    /** 取消记住 of A6: the phone forgets the profile whatever the server answers, as 退出登录 does. */
    fun forgetKeptProfile() {
        val api = api()
        val saved = venue ?: return
        forgetKeptVisible = false
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { api?.forgetProfile() } }
            graph.tokens.removeIfKind(saved.sessionKey, SecureTokens.MEMORY)
            if (venue?.sessionKey != saved.sessionKey) return@launch
            profileKept = false
            com.abcccc.maimaiqueue.player.app.reminders.ReminderService.stop(context)
            com.abcccc.maimaiqueue.player.app.reminders.ReminderService.forgetTerminalOffline(context)
            repository?.forgetAccount()
            repository?.refresh()
        }
    }

    /** 扫描二维码 of A5: the camera, for the terminal's code of 绑定玩家账户. */
    fun scanForKeptBinding() {
        keptBindingVisible = false
        screen = Screen.Main
        tab = AppTab.SCAN
    }

    /**
     * 登录 of A7 and of a kept profile that is no longer usable: the sign-in, with the QQ filled in
     * when the profile was bound elsewhere; otherwise the QQ is entered again.
     */
    fun signInAfterKeptProfileEnded() {
        val ended = repository?.state?.value?.keptEnded
        login.reset()
        login.qq = if (ended?.bound == true) ended.qqNumber.orEmpty() else ""
        screen = Screen.Login
        if (login.qq.isNotEmpty()) lookUpLogin()
    }

    /**
     * Before the phone takes a sign-in: a profile it kept is forgotten on the server too, so that
     * it no longer counts among the profile's five devices (on IO; failures do not matter: the
     * server lets it lapse).
     */
    private fun forgetKeptProfileOnServer(api: PlayerApi, saved: SavedVenue) {
        if (graph.tokens.read(saved.sessionKey) != null && graph.tokens.kind(saved.sessionKey) == SecureTokens.MEMORY) {
            try {
                api.forgetProfile()
            } catch (_: Exception) {
                // Best effort. The server expires the saved profile if it cannot be reached.
            }
        }
    }

    /** What 我的排队 and the scan treat as the player's own: a sign-in still accepted, or a kept profile. */
    private val ownProfileAvailable: Boolean
        get() = (signedIn && repository?.state?.value?.sessionExpired != true) || profileKept

    /**
     * 扫码 of 在现场扫码后可以操作 (1.4.1): the camera for the on-site confirmation alone; [returnTo],
     * the detail sheet open now, comes back afterwards.
     */
    fun scanToConfirmOnSite(returnTo: DetailSheet?) {
        onSiteConfirmResult = null
        onSiteConfirmSheet = null
        screen = Screen.Scan(Screen.Main, OnSiteConfirmScan(returnTo))
    }

    /** The detail sheet to open again after the scan of 在现场扫码后可以操作; the queue page takes it. */
    var detailToReopen by mutableStateOf<DetailSheet?>(null)

    /**
     * What the scan of 在现场扫码后可以操作 came to, shown where the gate was on the detail sheet it
     * went back to, as the website shows it (the page's banner would sit under the sheet); cleared
     * when the sheet changes.
     */
    var onSiteConfirmResult by mutableStateOf<ResultBanner?>(null)

    /** The sheet [onSiteConfirmResult] belongs to: it is shown there only, as long as that sheet stays open. */
    var onSiteConfirmSheet by mutableStateOf<DetailSheet?>(null)

    /**
     * The end of the scan of 在现场扫码后可以操作: back where it was opened, with [result]; with
     * none, the sheet itself says what may be done (a join refused by a server before 1.4.1).
     */
    private fun finishOnSiteConfirm(confirm: OnSiteConfirmScan, result: ResultBanner?) {
        scanSheet = null
        screen = Screen.Main
        tab = AppTab.QUEUE
        if (confirm.returnTo != null) {
            onSiteConfirmSheet = confirm.returnTo
            detailToReopen = confirm.returnTo
            onSiteConfirmResult = result
        } else if (result != null) {
            ownActions.banner = result
        }
    }

    /** The banner of what the on-site confirmation came to: 已在现场确认, or why not (1.4.1). */
    private fun onSiteConfirmationBanner(result: com.abcccc.maimaiqueue.player.OnSiteConfirmationResult): ResultBanner =
        ResultBanner(if (result.ok) BannerKind.SUCCESS else BannerKind.FAILURE, result.title, result.text)

    // 扫码 (design 3.7)
    /** The sheet over the camera (C2, C2-a, C2-c). */
    var scanSheet by mutableStateOf<ScanSheet?>(null)
    /** Moves on when 重新扫码 is pressed, so that the same code is read again. */
    var scanRescan by mutableIntStateOf(0)
        private set
    /** A code has been read and what it leads to is on its way (the loading page of 扫码). */
    var scanReading by mutableStateOf(false)
        private set
    private var scanJob: kotlinx.coroutines.Job? = null
    private var scanReadings = 0

    /** At first use and across servers, a code for joining only picks the venue. */
    private val QrLink.onlyPicksVenue: Boolean
        get() = kind == QrLinkKind.MOBILE_REGISTRATION || kind == QrLinkKind.ON_SITE
    /** A code of 使用移动设备登记 read before signing in; 登录后继续 goes on with it. */
    private var linkAfterSignIn: QrLink? = null

    /** J1–J3-a of the code being handled; kept while waiting in the background. */
    var scanJoin by mutableStateOf<ScanJoinState?>(null)
        private set
    /** N3 允许 maimai Q 在后台运行, once after reminders were first switched on when asked. */
    var backgroundExplanationVisible by mutableStateOf(false)
    private val mainThread = Handler(Looper.getMainLooper())

    /** What a link read by 扫码 leads to; see design 3.7. Returns false when it is not one of the terminal's. */
    fun handleScannedText(text: String): Boolean {
        val link = QrLinks.parse(text) ?: return false
        if (scanReading || scanSheet != null) return true
        readScan {
            val current = venue
            if (current == null || !current.matches(link) || (current.key == null && link.venueCode != null)) {
                val found = withContext(Dispatchers.IO) { findVenue(link.serverOrigin, link.venueCode) }
                if (venue != current && venue?.matches(link) != true) return@readScan
                when {
                    found == null -> showScanSheet(ScanSheet.Unreachable)
                    current != null && current.matches(link) && current.sameServer(found) -> {
                        useVenue(found)
                        continueWith(link)
                    }
                    // The first venue needs no question: the code names it (S1 扫码).
                    current == null -> {
                        useVenue(found)
                        if (link.onlyPicksVenue) {
                            // Maintainer 2026-11-30: at the start the scan only picks the venue, as
                            // 输入机厅地址 does, and goes on to the next step; it does not lead into
                            // the queue. The player joins by scanning again once inside the app.
                            scanSheet = null
                            linkAfterSignIn = null
                            if (signedIn) {
                                screen = Screen.Main
                                tab = AppTab.QUEUE
                            } else {
                                screen = Screen.Login
                            }
                        } else {
                            // The codes of 绑定玩家账户 and 创建玩家账户 are for that purpose.
                            continueWith(link)
                        }
                    }
                    else -> showScanSheet(ScanSheet.OtherVenue(link, found))
                }
                return@readScan
            }
            continueWith(link)
        }
        return true
    }

    /** Runs [work] on a code that was read, with the loading page until a page or a sheet takes over. */
    private fun readScan(work: suspend () -> Unit) {
        val reading = ++scanReadings
        scanReading = true
        scanJob = scope.launch {
            try {
                work()
            } finally {
                // Only its own: the page may have been left and another code read meanwhile.
                if (reading == scanReadings) scanReading = false
            }
        }
    }

    /** 返回 and the tabs of 扫码: what the code read last leads to does not come up afterwards. */
    fun leaveScan(to: Screen, toTab: AppTab? = null) {
        // Back from the scan of 在现场扫码后可以操作: to the sheet it was opened from.
        val confirm = (screen as? Screen.Scan)?.confirmOnSite
        if (confirm != null && to == Screen.Main && (toTab == null || toTab == AppTab.QUEUE)) detailToReopen = confirm.returnTo
        scanReadings += 1
        scanJob?.cancel()
        scanJob = null
        scanReading = false
        scanSheet = null
        toTab?.let { tab = it }
        screen = to
    }

    /** 扫码 as a root tab, as maimaid's Scanner: switching to it is a tab change, not a page push. */
    fun openScanTab() {
        screen = Screen.Main
        tab = AppTab.SCAN
    }

    /** A same-server switch resumes the scan. Across servers joining still only picks a venue. */
    fun switchVenue(sheet: ScanSheet.OtherVenue) {
        if (scanSheet != sheet) return
        val resume = venue?.sameServer(sheet.venue) == true
        scanSheet = null
        useVenue(sheet.venue)
        if (!resume && sheet.link.onlyPicksVenue) {
            linkAfterSignIn = null
            screen = Screen.Main
            tab = AppTab.QUEUE
            return
        }
        readScan { continueWith(sheet.link) }
    }

    /** The sheets are drawn over the camera only, so the camera is shown when one is not. */
    private fun showScanSheet(sheet: ScanSheet) {
        // Over the 扫码 tab the sheet stays on that tab; elsewhere the camera is shown as a page.
        val onScanTab = screen == Screen.Main && tab == AppTab.SCAN
        if (screen !is Screen.Scan && !onScanTab) screen = Screen.Scan(Screen.Main)
        scanSheet = sheet
    }

    /** 重新扫码 and 关闭 of the sheets over the camera. */
    fun closeScanSheet(rescan: Boolean) {
        scanSheet = null
        if (rescan) scanRescan += 1
    }

    // 线上登记 (J4)
    /** The online join on screen or waiting in the background. */
    var onlineJoin by mutableStateOf<OnlineJoinController?>(null)
        private set

    /**
     * 线上登记 of J0: with the own profile when signed in (SELF), otherwise, or with [audience]
     * OTHER, for someone else by QQ number. A join whose result is still open is shown again.
     * [machineId]: the machine whose details it was opened from.
     */
    fun openOnlineJoin(audience: OnlineJoinAudience? = null, qq: String = "", machineId: String? = null) {
        val api = api() ?: return
        val data = repository?.state?.value
        val ownQq = data?.account?.profile?.qqNumber?.takeIf { signedIn && data.sessionExpired != true && it.isNotEmpty() }
            ?: data?.keptProfile?.profile?.qqNumber?.takeIf { profileKept && it.isNotEmpty() }
        val chosen = audience ?: if (ownQq != null) OnlineJoinAudience.SELF else OnlineJoinAudience.OTHER
        val previous = onlineJoin
        if (audience == null && previous != null && previous.audience == chosen &&
            previous.state.step in listOf(OnlineJoinStep.PENDING, OnlineJoinStep.REJECTED, OnlineJoinStep.UNKNOWN)
        ) {
            previous.inBackground = false
            screen = Screen.OnlineJoin
            return
        }
        val controller = OnlineJoinController(
            audience = chosen,
            scope = scope,
            api = api,
            contextOf = ::onlineJoinContext,
            locationsOf = { QueueSnapshot.registrationLocations(repository?.state?.value?.snapshot?.machines.orEmpty()) },
            current = { it === onlineJoin },
            onBackgroundResult = { banner ->
                ownActions.banner = banner
                onlineJoin = null
            },
            onSuccess = { join ->
                repository?.refreshAfterChange()
                if (join.audience == OnlineJoinAudience.SELF && !join.inBackground && !graph.preferences.reminderAsked) {
                    join.reminderTick = true
                }
            },
            presetMachineId = machineId
        )
        controller.qq = qq
        if (screen == Screen.OnlineJoin && chosen == OnlineJoinAudience.OTHER) {
            ownJoinParent = previous?.takeIf { it.audience == OnlineJoinAudience.SELF }
        }
        onlineJoin = controller
        screen = if (ownJoinParent != null) Screen.OtherOnlineJoin else Screen.OnlineJoin
        controller.start(if (chosen == OnlineJoinAudience.SELF) ownQq else null)
    }

    /** The queue page as it is now, for the online join's checks. */
    private fun onlineJoinContext(): OnlineJoinContext? {
        val data = repository?.state?.value ?: return null
        val snapshot = data.snapshot ?: return null
        return OnlineJoinContext(
            queueId = snapshot.fields.queueId,
            machineConfigurationRevision = snapshot.fields.machineConfigurationRevision,
            machines = snapshot.machines,
            groups = snapshot.layout.groups,
            state = QueueSnapshot.pageState(snapshot, System.currentTimeMillis(), loading = false, loadError = data.loadError),
            businessHours = snapshot.fields.businessHours,
            queueOperations = snapshot.fields.capabilities.queueOperations
        )
    }

    /** Return through confirmation, lookup and the original personal form when present. */
    fun backFromOnlineJoin() {
        val join = onlineJoin ?: return
        if (join.audience == OnlineJoinAudience.OTHER && join.state.step == OnlineJoinStep.CONFIRM) {
            openOnlineJoin(OnlineJoinAudience.OTHER, join.qq)
            return
        }
        ownJoinParent?.let {
            onlineJoin = it
            screen = Screen.OnlineJoin
            return
        }
        onlineJoin = null
        screen = Screen.Main
        tab = AppTab.QUEUE
    }

    /** 重新读取本人资料 / 重新查询. */
    fun retryOnlineJoin() {
        val join = onlineJoin ?: return
        openOnlineJoin(join.audience, if (join.audience == OnlineJoinAudience.OTHER) join.qq else "")
    }

    /** 在后台等待 of the online join. */
    fun onlineJoinInBackground() {
        val join = onlineJoin ?: return
        join.inBackground = true
        screen = Screen.Main
        tab = AppTab.QUEUE
    }

    /** 返回 of the sign-in page drops a code waiting for it. */
    fun forgetLinkAfterSignIn() {
        linkAfterSignIn = null
    }

    /** 登录后继续 of C2-c. */
    fun signInFor(sheet: ScanSheet.SignInFirst) {
        scanSheet = null
        linkAfterSignIn = sheet.link
        login.reset()
        screen = Screen.Login
    }

    private suspend fun continueWith(link: QrLink) {
        when (link.kind) {
            // A sign-in the server no longer accepts counts as none (C2-c, not an error later).
            QrLinkKind.MOBILE_REGISTRATION -> if (ownProfileAvailable) {
                openScanJoin(link)
            } else {
                showScanSheet(ScanSheet.SignInFirst(link))
            }
            QrLinkKind.ACCOUNT_BINDING -> openBinding(link)
            QrLinkKind.PROFILE_CREATION -> openCreation(link)
            // The on-site code (S7) needs the player's sign-in as the scan code does: C2-c first.
            // The scan of 在现场扫码后可以操作 (1.4.1) is sent all the same and goes back to the
            // sheet it came from with the server's reason, as the website's does: never C2-c, after
            // which the code would be read as an ordinary scan.
            QrLinkKind.ON_SITE -> {
                val confirm = (screen as? Screen.Scan)?.confirmOnSite
                if (ownProfileAvailable || confirm != null) {
                    openOnSite(link, confirm = confirm)
                } else {
                    showScanSheet(ScanSheet.SignInFirst(link))
                }
            }
            // A terminal's operation is confirmed by the registration's own account (a kept profile cannot).
            QrLinkKind.OPERATION_CONFIRMATION -> if (signedIn && repository?.state?.value?.sessionExpired != true) {
                readOperationConfirmation(link)
            } else {
                showScanSheet(ScanSheet.OperationConfirmation(link, OperationConfirmationStep.SignIn))
            }
        }
    }

    /** Reads the operation a terminal's code names (contract 十二): what is shown, or why not. */
    private suspend fun readOperationConfirmation(link: QrLink) {
        val api = api() ?: return
        val token = link.token
        showScanSheet(ScanSheet.OperationConfirmation(link, OperationConfirmationStep.Loading))
        val step = try {
            val request = withContext(Dispatchers.IO) { api.readOperationConfirmation(token) }
            when (request.status) {
                "CONFIRMED" -> OperationConfirmationStep.Done
                "EXPIRED", "CANCELLED" -> OperationConfirmationStep.Failed(com.abcccc.maimaiqueue.player.OperationConfirmationRequest.EXPIRED_TEXT, retry = false)
                else -> OperationConfirmationStep.Ready(request)
            }
        } catch (error: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            operationConfirmationFailure(error)
        }
        if (scanSheet is ScanSheet.OperationConfirmation) showScanSheet(ScanSheet.OperationConfirmation(link, step))
    }

    private fun operationConfirmationFailure(error: Exception): OperationConfirmationStep {
        val apiError = error as? com.abcccc.maimaiqueue.player.PlayerApiException
        return when {
            apiError?.status == 401 -> {
                scope.launch { repository?.refresh() }
                OperationConfirmationStep.SignIn
            }
            apiError?.status == 404 -> OperationConfirmationStep.Failed(
                apiError.message?.takeIf(String::isNotBlank) ?: com.abcccc.maimaiqueue.player.OperationConfirmationRequest.NOT_FOUND_TEXT,
                retry = false
            )
            apiError?.status == 410 -> OperationConfirmationStep.Failed(
                apiError.message?.takeIf(String::isNotBlank) ?: com.abcccc.maimaiqueue.player.OperationConfirmationRequest.EXPIRED_TEXT,
                retry = false
            )
            apiError != null && (apiError.status ?: 0) < 500 -> OperationConfirmationStep.Failed(messageOf(error), retry = false)
            else -> OperationConfirmationStep.Failed(messageOf(error), retry = true)
        }
    }

    /** 确认 of 确认在现场终端操作: the terminal then goes on by itself. */
    fun confirmOperation(sheet: ScanSheet.OperationConfirmation) {
        val ready = sheet.step as? OperationConfirmationStep.Ready ?: return
        if (ready.submitting || !ready.request.canConfirm) return
        val api = api() ?: return
        val token = sheet.link.token
        scanSheet = sheet.copy(step = ready.copy(submitting = true, error = ""))
        scope.launch {
            val step = try {
                withContext(Dispatchers.IO) { api.confirmOperation(token) }
                OperationConfirmationStep.Done
            } catch (error: Exception) {
                val apiError = error as? com.abcccc.maimaiqueue.player.PlayerApiException
                when (apiError?.status) {
                    401, 404, 410 -> operationConfirmationFailure(error)
                    403 -> ready.copy(
                        request = ready.request.copy(
                            canConfirm = false,
                            refusal = apiError.message?.takeIf(String::isNotBlank)
                                ?: com.abcccc.maimaiqueue.player.OperationConfirmationRequest.REFUSAL_TEXT
                        ),
                        submitting = false
                    )
                    else -> ready.copy(submitting = false, error = messageOf(error))
                }
            }
            val current = scanSheet as? ScanSheet.OperationConfirmation
            if (current != null && current.link == sheet.link) scanSheet = current.copy(step = step)
        }
    }

    /** 重试 of 确认在现场终端操作 when the server did not answer. */
    fun retryOperationConfirmation(sheet: ScanSheet.OperationConfirmation) {
        readScan { readOperationConfirmation(sheet.link) }
    }

    /** 登录玩家账户 of 确认在现场终端操作: the code is read again once signed in. */
    fun signInForOperation(sheet: ScanSheet.OperationConfirmation) {
        scanSheet = null
        linkAfterSignIn = sheet.link
        login.reset()
        screen = Screen.Login
    }

    /** 返回队列 of 确认在现场终端操作. */
    fun leaveOperationConfirmation() {
        leaveScan(Screen.Main, AppTab.QUEUE)
    }

    /**
     * The terminal's on-site code (design 3.7): the server checks the player's waiting online
     * registration in, or opens a scan session, which goes on as the code of 使用移动设备登记.
     * With [confirm] (the scan of 在现场扫码后可以操作, 1.4.1) the code is sent for the on-site
     * confirmation alone: never a scan session or the join page, and back where it was opened.
     */
    private suspend fun openOnSite(link: QrLink, sentAgainAfterJoin: Boolean = false, confirm: OnSiteConfirmScan? = null) {
        val api = api() ?: return
        val payload = com.abcccc.maimaiqueue.player.OnSiteCodeRequest.payload(
            java.util.UUID.randomUUID().toString(),
            link,
            confirmOnSite = confirm != null
        )
        // Whether the player is already in the queue (U35) is read meanwhile, not afterwards.
        val queue = scope.async { repository?.refresh() }
        val answer = try {
            // Not given up half way: a check-in the server has sent on is followed to its end.
            // (NonCancellable on the outside: a withContext that changes threads drops the result
            // of a cancelled coroutine when it comes back.)
            withContext(kotlinx.coroutines.NonCancellable) {
                withContext(Dispatchers.IO) {
                    // The same request, with the same request_id, while it gets no answer, and
                    // while the server waits for the player's online registration made a moment ago;
                    // without confirm_on_site for a server before 1.4.1, and without
                    // accepts_on_site_confirmed too for one before 1.4.0, which refuse them.
                    com.abcccc.maimaiqueue.player.OnSiteCodeRequest.sendWhileSyncing(ThreadSleepWaiter) {
                        com.abcccc.maimaiqueue.player.OnSiteCodeRequest.sendToAnyServer(payload) { sent ->
                            com.abcccc.maimaiqueue.player.CommandDelivery.retryWhileConnectionLost(ThreadSleepWaiter) { api.openOnSite(sent) }
                        }
                    }
                }
            }.let(com.abcccc.maimaiqueue.player.OnSiteAnswer::fromJson)
        } catch (error: Exception) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val apiError = error as? com.abcccc.maimaiqueue.player.PlayerApiException
            if (apiError?.status == 401) scope.launch { repository?.refresh() }
            if (confirm != null) {
                // The scan of 在现场扫码后可以操作 goes back to the sheet with the reason, as the
                // website's leaveConfirmScan does (review 2026-12-16), a sign-in that has ended
                // too (请先登录玩家账户。): it never turns into an ordinary scan. A new registration
                // refused by a server before 1.4.1 kept the scan all the same: back without a reason,
                // as on the website.
                finishOnSiteConfirm(
                    confirm,
                    if (apiError?.code in JOIN_REFUSAL_CODES) {
                        null
                    } else {
                        onSiteConfirmationBanner(com.abcccc.maimaiqueue.player.PlayerQueueActions.onSiteConfirmationError(messageOf(error)))
                    }
                )
            } else if (apiError?.status == 401) {
                showScanSheet(ScanSheet.SignInFirst(link))
            } else if (profileKept) {
                // As the website's pages for a kept profile (CHECK_IN_ONLY, ON_SITE_ERROR): the
                // reason, and the card that says how a kept profile checks in. Its title says that
                // there is an online registration, so it is left out when the queue has none
                // (maintainer 2026-12-27: what is fixed and what depends on the state are kept apart).
                queue.await()
                val noneWaits = repository?.state?.value?.accountQueue?.registrations?.none { it.onlineRegistrationPendingCheckIn } == true
                val note = if (noneWaits) "" else com.abcccc.maimaiqueue.player.OnlineCheckInCopy.KEPT_PROFILE_CHECK_IN
                showScanSheet(
                    if (apiError?.code == "CHECK_IN_ONLY") {
                        ScanSheet.Failed(checkInOnlyTitle(apiError.message), CHECK_IN_ONLY_TEXT, KEPT_CHECK_IN_CARD_TITLE, note)
                    } else {
                        ScanSheet.Failed(ON_SITE_FAILED_TITLE, messageOf(error), KEPT_CHECK_IN_CARD_TITLE, note)
                    }
                )
            } else {
                // A signed-in player whose registration has already checked in, refused a new
                // registration, is told where it is, as the website does (ALREADY_QUEUED); any
                // other refusal keeps the server's reason, which 已在排队 would hide.
                val own = if (apiError?.code in JOIN_REFUSAL_CODES) {
                    queue.await()
                    repository?.state?.value?.accountQueue?.registrations?.firstOrNull()
                } else {
                    null
                }
                if (own != null && !own.onlineRegistrationPendingCheckIn) {
                    showScanSheet(ScanSheet.AlreadyQueued(alreadyQueuedStatus(own)))
                } else {
                    // The website's title over the server's sentence (an outdated code, an old terminal, ...).
                    showScanSheet(ScanSheet.Failed(ON_SITE_FAILED_TITLE, messageOf(error)))
                }
            }
            return
        }
        if (answer !is com.abcccc.maimaiqueue.player.OnSiteAnswer.CheckIn) kotlinx.coroutines.currentCoroutineContext().ensureActive()
        when (answer) {
            is com.abcccc.maimaiqueue.player.OnSiteAnswer.Join -> {
                // A new registration offered while the queue read meanwhile holds the player's own,
                // waiting for its check-in: the server had not received it yet. The code checks in
                // now (once; as the website, 2026-12-06).
                if (!sentAgainAfterJoin) {
                    queue.await()
                    val waiting = repository?.state?.value?.accountQueue?.registrations.orEmpty()
                        .any { it.onlineRegistrationPendingCheckIn }
                    if (waiting && profileKept) {
                        // A kept profile is checked in by binding on the terminal (A3), not by this code.
                        showScanSheet(
                            ScanSheet.Failed(
                                com.abcccc.maimaiqueue.player.OnlineCheckInCopy.KEPT_PROFILE_CHECK_IN_TITLE,
                                com.abcccc.maimaiqueue.player.OnlineCheckInCopy.KEPT_PROFILE_CHECK_IN_STEPS
                            )
                        )
                        return
                    }
                    if (waiting) {
                        openOnSite(link, sentAgainAfterJoin = true, confirm = confirm)
                        return
                    }
                }
                if (confirm != null) {
                    // A server before 1.4.1 (it took the request without confirm_on_site and offered
                    // a new registration): the scan of 在现场扫码后可以操作 never leads to the join
                    // page or 已在排队; the account's queue, read again now, says what came of it.
                    queue.await()
                    repository?.refresh()
                    val access = repository?.state?.value?.accountQueue?.queue?.playerQueueActions
                    finishOnSiteConfirm(
                        confirm,
                        onSiteConfirmationBanner(com.abcccc.maimaiqueue.player.PlayerQueueActions.onSiteConfirmationOutcome(null, access))
                    )
                    return
                }
                openScanJoin(
                    link.forRegistration(answer.sessionToken, answer.registrationUrl),
                    justOpened = true,
                    queue = queue
                )
            }
            // A signed-in player already in the queue: confirmed at the venue for 玩家操作现场队列
            // (1.4.0, contract 五 2), back on 排队状态 with the green banner.
            // The scan of 在现场扫码后可以操作 goes back to the sheet it was opened from (1.4.1);
            // a refusal (not queueing, blocked, …) says why there.
            is com.abcccc.maimaiqueue.player.OnSiteAnswer.OnSiteConfirmed -> {
                val banner = onSiteConfirmationBanner(
                    com.abcccc.maimaiqueue.player.PlayerQueueActions.onSiteConfirmationResult(answer.allowed, answer.reasonText)
                )
                if (confirm != null) {
                    finishOnSiteConfirm(confirm, banner)
                } else {
                    screen = Screen.Main
                    tab = AppTab.QUEUE
                    scanSheet = null
                    ownActions.banner = banner
                }
                queue.await()
                repository?.refresh()
            }
            is com.abcccc.maimaiqueue.player.OnSiteAnswer.CheckIn -> {
                // Left meanwhile: the result comes as the banner of 排队状态 only.
                val left = !kotlinx.coroutines.currentCoroutineContext().isActive
                if (!left) {
                    screen = Screen.Main
                    tab = AppTab.QUEUE
                }
                ownActions.followCheckIn(api, answer.commandId, background = left)
            }
            null -> showScanSheet(ScanSheet.Failed(ON_SITE_FAILED_TITLE, ScanRegistrationFlow.SESSION_UNREADABLE))
        }
    }

    // S4 扫码绑定玩家账户, S5 扫码创建玩家账户
    var binding by mutableStateOf<BindingState?>(null)
        private set
    var creation by mutableStateOf<CreationState?>(null)
        private set

    /** The nickname of the account signed in now, for the note that completing switches accounts (design 3.7). */
    fun signedInNickname(): String? =
        repository?.state?.value?.account?.profile?.nickname?.takeIf { signedIn && repository?.state?.value?.sessionExpired != true }

    /**
     * The profile the phone keeps, when a code of another one is scanned (plan 第八章: 此设备当前记住的是…);
     * null for the code of the kept profile itself, which the player is binding: told by the
     * player number, or by the QQ while either has no number yet (the website's bindingReplacesKept).
     */
    fun keptNicknameOtherThan(publicPlayerId: String?, qqNumber: String?): String? {
        val kept = repository?.state?.value?.keptProfile?.profile?.takeIf { profileKept } ?: return null
        if (keptProfileIsSame(kept.publicPlayerId, kept.qqNumber, publicPlayerId, qqNumber)) return null
        return kept.nickname
    }

    /** The profile the phone keeps, for 创建玩家账户, which always makes another one. */
    fun keptNickname(): String? = repository?.state?.value?.keptProfile?.profile?.takeIf { profileKept }?.nickname

    private suspend fun openBinding(link: QrLink) {
        val api = api() ?: return
        try {
            val read = withContext(Dispatchers.IO) { api.readBinding(link.token) }
            binding = BindingState(link.token, read)
            screen = Screen.AccountBinding
        } catch (left: kotlinx.coroutines.CancellationException) {
            throw left
        } catch (error: Exception) {
            // The website's binding dialog shows the server's sentence under its title.
            showScanSheet(ScanSheet.Failed("绑定玩家账户", messageOf(error)))
        }
    }

    /** 确认绑定 of S4. */
    fun submitBinding() {
        val state = binding ?: return
        val api = api() ?: return
        if (state.submitting) return
        if (state.password != state.confirmation) {
            state.error = "两次输入的密码不一致。"
            return
        }
        state.submitting = true
        state.error = ""
        scope.launch {
            try {
                val done = withContext(Dispatchers.IO) { api.completeBinding(state.token, state.password) }
                binding = null
                signedInWith(done.session)
                val checkIn = done.checkInCommandId
                when {
                    // From 扫码签到 on the terminal: the check-in is on its way there.
                    checkIn != null -> api()?.let { ownActions.followCheckIn(it, checkIn) }
                    done.checkInError != null -> ownActions.banner = ResultBanner(
                        BannerKind.FAILURE,
                        com.abcccc.maimaiqueue.player.OnSiteCheckInFollower.AFTER_BINDING_FAILED_TITLE,
                        com.abcccc.maimaiqueue.player.OnSiteCheckInFollower.afterBindingFailed(done.checkInError.orEmpty())
                    )
                    // The website's title once the account is bound.
                    else -> ownActions.banner = ResultBanner(BannerKind.SUCCESS, "玩家账户已绑定", "")
                }
            } catch (error: Exception) {
                state.error = messageOf(error)
            } finally {
                state.submitting = false
            }
        }
    }

    private suspend fun openCreation(link: QrLink) {
        val api = api() ?: return
        try {
            val session = withContext(Dispatchers.IO) { api.readProfileCreation(link.token) }
            if (session.status != "OPEN") {
                showScanSheet(ScanSheet.Failed("无法继续创建玩家账户", CREATION_ALREADY_DONE))
                return
            }
            creation = CreationState(link.token, session.venue.name).also {
                it.draft = it.draft.copy(notifications = it.draft.notifications.copy(fourKinds = session.fourNotificationKinds))
            }
            screen = Screen.ProfileCreation
        } catch (left: kotlinx.coroutines.CancellationException) {
            throw left
        } catch (error: Exception) {
            showScanSheet(ScanSheet.Failed("无法继续创建玩家账户", messageOf(error)))
        }
    }

    /** 重新打开 of S5's end states: the session is read again, the answers kept. */
    fun reopenCreation() {
        val state = creation ?: return
        val api = api() ?: return
        scope.launch {
            try {
                val session = withContext(Dispatchers.IO) { api.readProfileCreation(state.token) }
                if (session.status != "OPEN") {
                    state.outcome = CreationOutcome.REJECTED
                    state.outcomeDetail = CREATION_ALREADY_DONE
                } else {
                    state.outcome = CreationOutcome.FORM
                }
            } catch (error: Exception) {
                state.outcome = if ((error as? PlayerApiException)?.status?.let { it >= 500 } != false) CreationOutcome.SUBMIT_ERROR else CreationOutcome.REJECTED
                state.outcomeDetail = messageOf(error)
            }
        }
    }

    /** 确认创建并绑定 of S5; a refusal about a field goes back to that field's step. */
    fun submitCreation() {
        val state = creation ?: return
        val api = api() ?: return
        if (state.submitting || !state.draft.valid) return
        state.submitting = true
        state.error = ""
        scope.launch {
            try {
                val session = withContext(Dispatchers.IO) { api.completeProfileCreation(state.token, state.draft) }
                creation = null
                signedInWith(session)
                // As 玩家账户已绑定: whose it is stands in 我的排队 above.
                ownActions.banner = ResultBanner(BannerKind.SUCCESS, "玩家账户已创建", "")
            } catch (error: Exception) {
                val code = (error as? PlayerApiException)?.code
                if (code in com.abcccc.maimaiqueue.player.ProfileCreationDraft.FORM_ERROR_CODES) {
                    state.error = messageOf(error)
                    state.step = when (code) {
                        "QQ_ALREADY_USED" -> CreationStep.CONTACT
                        "NICKNAME_ALREADY_USED" -> CreationStep.IDENTITY
                        else -> CreationStep.PASSWORD
                    }
                    state.reviewing = true
                } else {
                    val status = (error as? PlayerApiException)?.status
                    state.outcome = if (status == null || status >= 500) CreationOutcome.SUBMIT_ERROR else CreationOutcome.REJECTED
                    state.outcomeDetail = messageOf(error).ifEmpty { "玩家资料创建未能完成。" }
                }
            } finally {
                state.submitting = false
            }
        }
    }

    /** 返回 of S4 and S5 (and 返回排队状态 of S5's end states). */
    fun leaveAccountFlow() {
        binding = null
        creation = null
        screen = if (venue == null) Screen.Welcome else Screen.Main
        tab = AppTab.QUEUE
    }

    /** After S4 or S5: the app keeps the new session, replacing any other, and shows 排队状态. */
    private suspend fun signedInWith(session: com.abcccc.maimaiqueue.player.PlayerSession) {
        val saved = venue ?: return
        // Binding the kept profile ended it on the server already; another one is forgotten here.
        api()?.let { api -> withContext(Dispatchers.IO) { forgetKeptProfileOnServer(api, saved) } }
        graph.tokens.write(saved.sessionKey, session.token, session.expiresAtSeconds)
        com.abcccc.maimaiqueue.player.app.reminders.ReminderService.forgetTerminalOffline(context)
        signedIn = true
        profileKept = false
        repository?.clearKeptEnded()
        repository?.forgetAccount()
        screen = Screen.Main
        tab = AppTab.QUEUE
        repository?.refresh()
    }

    /** Opens the code's session; an ended one is said over the camera (C2-a), the rest on J1–J3-a. */
    private suspend fun openScanJoin(
        link: QrLink,
        justOpened: Boolean = false,
        queue: kotlinx.coroutines.Deferred<Unit?> = scope.async { repository?.refresh() }
    ) {
        val api = api() ?: return
        val join = ScanJoinState(link)
        val flow = ScanRegistrationFlow(
            api,
            link.token,
            ThreadSleepWaiter,
            onConfirming = { mainThread.post { join.flow?.let { join.state = it.state } } }
        )
        join.flow = flow
        val opened = withContext(Dispatchers.IO) { flow.open(justOpened) }
        if (opened.signInNeeded) {
            scope.launch { repository?.refresh() }
            showScanSheet(ScanSheet.SignInFirst(link))
            return
        }
        if (opened.step == ScanStep.REJECTED) {
            showScanSheet(ScanSheet.Ended(opened.resultDetail))
            return
        }
        startJoin(join, opened)
        if (opened.step == ScanStep.CONFIRM || opened.step == ScanStep.COMPLETE) {
            // U35 (maintainer 2026-11-29): a player already in the queue is told so at once, with
            // the page of the online join, instead of after 完成并加入排队.
            queue.await()
            repository?.state?.value?.accountQueue?.registrations?.firstOrNull()?.let { own ->
                join.alreadyQueued = alreadyQueuedText(own)
            }
        }
        scanJoin = join
        screen = Screen.ScanJoin
        scope.launch { followScanJoin(join) }
    }

    /** U35's sentence of where the player's own registration is, with its check-in when it still waits for one. */
    private fun alreadyQueuedText(own: com.abcccc.maimaiqueue.player.AccountRegistration): String {
        val existing = org.json.JSONObject()
            .put("registration_id", own.registrationId)
            .put("machine_id", own.machineId)
            .put("position", own.position?.name ?: org.json.JSONObject.NULL)
            .put("position_index", own.positionIndex ?: org.json.JSONObject.NULL)
        val place = com.abcccc.maimaiqueue.player.OnlineJoinRules.existingRegistrationText(
            existing,
            QueueSnapshot.registrationLocations(repository?.state?.value?.snapshot?.machines.orEmpty())
        )
        return "当前在$place。" +
            if (own.onlineRegistrationPendingCheckIn) {
                OnlineCheckInCopy.existingText(own.onlineCheckIn) +
                    OnlineCheckInCopy.turnNotice(own.onlineCheckIn, own.temporaryAwaySkippedTurns)
            } else {
                ""
            }
    }

    private fun startJoin(join: ScanJoinState, opened: com.abcccc.maimaiqueue.player.ScanState) {
        join.state = opened
        val session = opened.data?.session
        val profile = opened.profile
        if (session != null && profile != null) {
            join.choices = ScanRegistrationRules.initialChoices(session, profile)
            join.completion = ScanRegistrationRules.initialCompletion(profile)
            join.completing = opened.step == ScanStep.COMPLETE
        }
    }

    /** 重试 of 无法继续移动设备登记. */
    fun retryScanJoin() {
        val join = scanJoin ?: return
        val flow = join.flow ?: return
        join.state = com.abcccc.maimaiqueue.player.ScanState(ScanStep.LOADING)
        scope.launch {
            startJoin(join, withContext(Dispatchers.IO) { flow.open() })
            followScanJoin(join)
        }
    }

    /** A machine of 排队机台 for a code without one (design J1-p2); the choices follow the machine. */
    fun chooseScanMachine(machineId: String) {
        val join = scanJoin ?: return
        val flow = join.flow ?: return
        val before = join.state.data?.session
        val chosen = flow.chooseMachine(machineId)
        join.state = chosen
        val session = chosen.data?.session ?: return
        val profile = chosen.profile ?: return
        if (before == null || session.machineId == before.machineId) return
        val initial = ScanRegistrationRules.initialChoices(session, profile)
        // A preference chosen on this page stays when the new machine asks for one too.
        val keepsPreference = ScanRegistrationRules.needsCurrentPreference(before, profile) &&
            ScanRegistrationRules.needsCurrentPreference(session, profile)
        join.choices = initial.copy(
            selectedPreference = if (keepsPreference) join.choices.selectedPreference else initial.selectedPreference,
            allowsPassing = join.choices.allowsPassing,
            rememberPreference = join.choices.rememberPreference
        )
        // 可能无法在闭店前游玩 is asked again for the new machine's wait.
        join.closingAcknowledged = false
    }

    /** 继续核对 of 补全资料. */
    fun continueScanCompletion() {
        val join = scanJoin ?: return
        val flow = join.flow ?: return
        join.state = flow.continueCompletion(join.completion)
        join.showingCompletion = false
    }

    /** 返回 of J1 and J1-a: back to 补全资料 when that came first, otherwise to 排队状态. */
    fun backFromScanJoin() {
        val join = scanJoin ?: return
        if (join.state.step == ScanStep.CONFIRM && join.completing && !join.showingCompletion) {
            join.showingCompletion = true
            return
        }
        leaveJoin()
    }

    /** 完成并加入排队; 可能无法在闭店前游玩 is asked first when the wait runs past closing (J5). */
    fun submitScanJoin() {
        val join = scanJoin ?: return
        val flow = join.flow ?: return
        val data = join.state.data ?: return
        val session = data.session ?: return
        if (join.state.step != ScanStep.CONFIRM) return
        if (ScanRegistrationRules.needsClosingWarning(data, session, join.closingAcknowledged, System.currentTimeMillis())) {
            join.closingWarningVisible = true
            return
        }
        join.state = join.state.copy(step = ScanStep.SUBMITTING, errorDetail = "")
        scope.launch {
            join.state = withContext(Dispatchers.IO) { flow.submit(join.choices, if (join.completing) join.completion else null) }
            followScanJoin(join)
        }
    }

    /** Continue after the closing warning (J5). */
    fun confirmScanClosing() {
        val join = scanJoin ?: return
        join.closingWarningVisible = false
        join.closingAcknowledged = true
        submitScanJoin()
    }

    /** 重新提交: the same request again. */
    fun resendScanJoin() {
        val join = scanJoin ?: return
        val flow = join.flow ?: return
        join.state = join.state.copy(step = ScanStep.SUBMITTING)
        scope.launch {
            join.state = withContext(Dispatchers.IO) { flow.resend() }
            followScanJoin(join)
        }
    }

    /** 重新读取处理结果. */
    fun retryScanResult() {
        val join = scanJoin ?: return
        val flow = join.flow ?: return
        join.state = join.state.copy(step = ScanStep.PENDING)
        scope.launch {
            join.state = withContext(Dispatchers.IO) { flow.retryResult() }
            followScanJoin(join)
        }
    }

    /** Reads the result while it is pending (every 1.5 seconds, as the scan page), then ends the flow's waiting. */
    private suspend fun followScanJoin(join: ScanJoinState) {
        val flow = join.flow ?: return
        while (join.state.step == ScanStep.PENDING && scanJoin === join) {
            kotlinx.coroutines.delay(ScanRegistrationFlow.RESULT_POLL_INTERVAL_MS)
            if (scanJoin !== join) return
            join.state = withContext(Dispatchers.IO) { flow.pollResult() }
        }
        if (scanJoin !== join) return
        val step = join.state.step
        if (step == ScanStep.SUCCESS) {
            repository?.refreshAfterChange()
            if (!join.inBackground && !graph.preferences.reminderAsked) join.reminderTick = true
        }
        if (join.inBackground && step !in listOf(ScanStep.LOADING, ScanStep.SUBMITTING, ScanStep.PENDING)) {
            // 在后台等待 (design 1.5): the result comes as the banner of 排队状态.
            ownActions.banner = when (step) {
                ScanStep.SUCCESS -> ResultBanner(BannerKind.SUCCESS, "已加入排队", join.state.resultDetail)
                ScanStep.REJECTED -> ResultBanner(BannerKind.FAILURE, "这次登记没有执行", join.state.resultDetail)
                ScanStep.SUBMIT_ERROR -> ResultBanner(BannerKind.FAILURE, "暂时无法确认登记是否已经提交", join.state.resultDetail)
                ScanStep.RESULT_ERROR -> ResultBanner(BannerKind.FAILURE, "暂时无法读取处理结果", join.state.resultDetail)
                else -> ResultBanner(BannerKind.FAILURE, "无法继续使用这张二维码", join.state.errorDetail)
            }
            scanJoin = null
        }
    }

    /** 在后台等待 of J2: 排队状态 is shown and the waiting goes on. */
    fun scanJoinInBackground() {
        val join = scanJoin ?: return
        // As 在后台等待 of one's own operations (design 3.2): nothing until the result's banner.
        join.inBackground = true
        screen = Screen.Main
        tab = AppTab.QUEUE
    }

    /** The join page on screen (J1–J3-a or J4), which may ask the first-time reminder question. */
    private fun currentJoin(): JoinReminderQuestion? = when (screen) {
        Screen.ScanJoin -> scanJoin
        Screen.OnlineJoin, Screen.OtherOnlineJoin -> onlineJoin
        else -> null
    }

    /**
     * 查看排队状态 and the other ways back from a join. On J3 and J4's result the first-time tick
     * is applied here: [canNotify] says whether the system lets the app post notifications;
     * [askPermission] asks for it (Android 13 and later) and comes back through
     * [reminderPermissionAnswered].
     */
    fun leaveJoin(canNotify: Boolean = true, askPermission: (() -> Unit)? = null) {
        val join = currentJoin()
        val tick = join?.reminderTick
        if (join != null && tick != null) {
            if (!tick) {
                graph.preferences.reminderAsked = true
                setReminders(false, canNotify)
            } else if (canNotify) {
                graph.preferences.reminderAsked = true
                turnRemindersOn()
            } else if (askPermission != null) {
                askPermission()
                return
            } else {
                reminderPermissionAnswered(false)
                return
            }
        }
        if (screen == Screen.ScanJoin) scanJoin = null
        if ((screen == Screen.OnlineJoin || screen == Screen.OtherOnlineJoin) && onlineJoin?.state?.step != OnlineJoinStep.PENDING) onlineJoin = null
        screen = Screen.Main
        tab = AppTab.QUEUE
        scope.launch { repository?.refresh() }
    }

    /** The answer to the notification permission asked when leaving a join's result. */
    fun reminderPermissionAnswered(granted: Boolean) {
        val join = currentJoin() ?: return
        graph.preferences.reminderAsked = true
        if (granted) {
            turnRemindersOn()
            join.reminderTick = null
            leaveJoin()
        } else {
            // Design 3.5: the tick is cleared and the reason written under it; P5 can switch it on later.
            join.reminderTick = false
            join.reminderError = REMINDERS_BLOCKED
            graph.preferences.remindersEnabled = false
            remindersEnabled = false
        }
    }

    /** The system's question of [ReminderPermission.shouldAsk] is on screen (发现新版本 waits for it). */
    var askingToNotify by mutableStateOf(false)
        private set

    /**
     * Asks whether the app may post notifications, once, when it sees a registration that was not
     * made by a join from the app: J3 has asked the others.
     */
    fun askToNotify(allowed: Boolean, ask: () -> Unit) {
        val hasRegistration = !repository?.state?.value?.accountQueue?.registrations.isNullOrEmpty()
        if (askingToNotify || !ReminderPermission.shouldAsk(hasRegistration, remindersEnabled, allowed, graph.preferences.reminderAsked, canAsk = true)) return
        askingToNotify = true
        ask()
    }

    fun askToNotifyAnswered(granted: Boolean) {
        askingToNotify = false
        graph.preferences.reminderAsked = true
        // Refused: the switch of 玩家资料 is off, with the reason under it.
        if (granted) turnRemindersOn() else setReminders(true, allowed = false)
    }

    /** Whether the switch is shown on, and the reason under it when the system is in the way. */
    fun remindersShown(allowed: Boolean): Boolean =
        remindersEnabled && !ReminderPermission.isBlocked(remindersEnabled, allowed, graph.preferences.reminderAsked)

    fun remindersErrorShown(allowed: Boolean): String = remindersError.ifEmpty {
        if (ReminderPermission.isBlocked(remindersEnabled, allowed, graph.preferences.reminderAsked)) REMINDERS_BLOCKED else ""
    }

    private fun turnRemindersOn() {
        setReminders(true, allowed = true)
        com.abcccc.maimaiqueue.player.app.reminders.ReminderService.start(context)
        if (!graph.preferences.backgroundExplanationShown) {
            graph.preferences.backgroundExplanationShown = true
            backgroundExplanationVisible = true
        }
    }

    private fun messageOf(error: Exception): String = when (error) {
        is PlayerApiException -> error.message?.takeIf(String::isNotEmpty) ?: ConnectionLostException().message.orEmpty()
        else -> com.abcccc.maimaiqueue.player.CommandDelivery.CONNECTION_LOST_MESSAGE
    }

    companion object {
        const val ADDRESS_UNREACHABLE = "暂时无法连接这个地址。请核对地址后重试。"
        const val ADDRESS_MISSING = "请输入机厅地址。"
        const val REMINDERS_BLOCKED = "系统已关闭 maimai Q 的通知。请在系统设置中允许通知后再开启。"

        /** The website's title when its on-site code cannot be used (ON_SITE_ERROR). */
        const val ON_SITE_FAILED_TITLE = "无法继续使用这张二维码"

        /** The website's sentence when the creation code was already used. */
        const val CREATION_ALREADY_DONE = "玩家账户已创建。请使用 QQ 号和密码登录。"

        /** The origin of what the player typed; https:// is assumed when no scheme is given. */
        fun originOf(text: String): String? {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return null
            val withScheme = if (Regex("^[A-Za-z][A-Za-z0-9+.-]*://").containsMatchIn(trimmed)) trimmed else "https://$trimmed"
            return runCatching { QrLinks.origin(URI(withScheme)) }.getOrNull()
        }
    }
}
