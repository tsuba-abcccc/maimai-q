package com.abcccc.maimaiqueue.player.app.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.abcccc.maimaiqueue.player.TerminalOfflineNotice
import com.abcccc.maimaiqueue.player.NotificationKind
import com.abcccc.maimaiqueue.player.AccountRegistration
import com.abcccc.maimaiqueue.player.OngoingNotification
import com.abcccc.maimaiqueue.player.PlayerApiException
import com.abcccc.maimaiqueue.player.PlayerProfile
import com.abcccc.maimaiqueue.player.RegistrationPlace
import com.abcccc.maimaiqueue.player.ReminderButton
import com.abcccc.maimaiqueue.player.QueueActionMode
import com.abcccc.maimaiqueue.player.Reminder
import com.abcccc.maimaiqueue.player.ReminderSession
import com.abcccc.maimaiqueue.player.Reminders
import com.abcccc.maimaiqueue.player.TestNotice
import com.abcccc.maimaiqueue.player.app.R
import com.abcccc.maimaiqueue.player.app.appGraph
import com.abcccc.maimaiqueue.player.app.storage.SecureTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 排队提醒 while the player has a registration (design 3.5, 3.6, 4.4): a foreground service
 * with the ongoing notification, which reads the account's status lightly — every 15 seconds,
 * every 5 seconds once the registration is in the next group or playing (internal rule, not told
 * to players) — and posts the reminders that reading brings. It stops when the player has no
 * registration any more, signs out, or switches reminders off.
 *
 * The app starts it when it sees a registration while open: from Android 12 on, an app in the
 * background may not start a foreground service itself (design 3.5).
 */
class ReminderService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null

    /** A test of the terminal is shown ([TestNotice]). */
    private var testing = false
    /** The venue's token is a profile kept without an account (1.4.0). */
    private var keptProfile = false

    /** What the ongoing notification says, until the next reading. */
    private var lastOngoing = OngoingNotification("maimai Q", "")

    /**
     * The reminders were stopped: a reading still under way tells and keeps nothing more of the
     * terminal being offline. Set and read under [offlineLock], with what is told and kept.
     */
    private var stopped = false
    private val offlineLock = Any()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopReminding(removeNotification = true)
            return START_NOT_STICKY
        }
        startInForeground(lastOngoing)
        synchronized(offlineLock) { stopped = false }
        if (loop?.isActive != true) loop = scope.launch { run() }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun run() {
        val graph = appGraph
        var registrations: List<AccountRegistration> = emptyList()
        var terminalOnline = true
        var profile: PlayerProfile? = null
        var profileReadAt = 0L
        var since: String? = null
        var session: ReminderSession? = null
        var sessionVenueKey: String? = null
        /** The venue and token the last reading was made with. */
        var reader: String? = null
        while (scope.isActive) {
            val venue = graph.preferences.currentVenue()
            val token = venue?.let { graph.tokens.read(it.sessionKey) }
            if (venue == null || token == null || !graph.preferences.remindersEnabled) {
                stopReminding(removeNotification = true)
                return
            }
            // Another venue, or another sign-in on it (another account, a kept profile signed in to
            // an account): what was read and told for the one before does not hold for this one.
            val readerNow = "${venue.queueKey}\n$token"
            if (reader != null && reader != readerNow) {
                // Dismiss the old venue's visible alert without erasing other venues' saved state.
                cancelOfflineNotice(this)
                profile = null
                since = null
                registrations = emptyList()
                session = null
            }
            reader = readerNow
            val api = graph.api(venue)
            // A profile kept without an account (1.4.0) is told the same, read from its own
            // interfaces; its notification offers nothing that needs an account.
            val kept = graph.tokens.kind(venue.sessionKey) == SecureTokens.MEMORY
            keptProfile = kept
            var wait = NORMAL_INTERVAL_MS
            try {
                val now = System.currentTimeMillis()
                if (profile == null || now - profileReadAt > PROFILE_REFRESH_MS) {
                    profile = if (kept) api.readKeptProfile().profile else api.readAccount().profile
                    profileReadAt = now
                }
                if (session == null || sessionVenueKey != venue.queueKey) {
                    sessionVenueKey = venue.queueKey
                    session = ReminderSession(
                        official = { graph.preferences.reminderMemory(venue.queueKey) },
                        saveOfficial = { graph.preferences.saveReminderMemory(venue.queueKey, it) }
                    )
                }
                val status = if (kept) {
                    api.readKeptStatus(since, session.memory.lastEventCursor)
                } else {
                    api.readStatus(since, session.memory.lastEventCursor)
                }
                // An in-flight read from the previous venue cannot update the new one's notifications.
                if (graph.preferences.currentVenue()?.queueKey != venue.queueKey ||
                    graph.tokens.read(venue.sessionKey) != token
                ) continue
                since = status.version
                // The player's settings may have been changed in the test: read again with the next.
                if (session.reading(status.testData)) profileReadAt = 0L
                testing = session.testing
                // What a test said no longer holds once it is over, also one that ended while the
                // reminders did not run.
                if (!testing) cancelTestReminders()
                val memory = session.memory
                terminalOnline = status.terminalOnline
                status.registrations?.let { registrations = it }
                val decision = Reminders.decide(
                    memory = memory,
                    registrations = registrations,
                    events = status.events,
                    latestEventCursor = status.latestEventCursor,
                    settings = profile.notifications,
                    nowMillis = System.currentTimeMillis(),
                    notices = status.notices,
                    noticesSupported = status.noticesSupported
                )
                session.decided(decision.memory, registrations)
                decision.cancelled.forEach { tag -> NotificationManagerCompat.from(this).cancel(tag, reminderId()) }
                decision.reminders.forEach { post(it) }
                // 现场终端离线 (1.4.0, P12): while the terminal is offline the account's queue says
                // since when and whether it is worth telling; once per offline period.
                val notifiedSince = graph.preferences.offlineNoticeSince(venue.queueKey)
                if (!terminalOnline || notifiedSince != null) {
                    val context = if (terminalOnline) null else (if (kept) api.readKeptQueue() else api.readQueue()).queue
                    val offline = TerminalOfflineNotice.decide(
                        notifiedSince = notifiedSince,
                        terminalOnline = terminalOnline,
                        offlineSince = context?.terminalOfflineSince,
                        noticeApplies = context?.terminalOfflineNotice == true,
                        wanted = profile.notifications.wants(NotificationKind.VENUE),
                        queueing = registrations.any { !it.onlineRegistrationPendingCheckIn },
                        // On the server's clock, as terminal_offline_since is; the phone's against older servers.
                        nowMillis = context?.serverTimeMillis ?: System.currentTimeMillis()
                    )
                    synchronized(offlineLock) {
                        // Stopped meanwhile (退出登录, the switch, the queue left): nothing more.
                        if (!stopped) {
                            if (offline.cancelShown) cancelOfflineNotice(this)
                            // Kept as told only where the system showed it.
                            val remembered = offline.remembered(shown = offline.reminder?.let { post(it) } ?: false)
                            if (remembered != notifiedSince) graph.preferences.saveOfflineNoticeSince(venue.queueKey, remembered)
                        }
                    }
                }
                val shown = registrations.firstOrNull()
                if (session.over(registrations)) {
                    stopReminding(removeNotification = true)
                    return
                }
                startInForeground(
                    if (shown == null) {
                        OngoingNotification(TestNotice.NOTIFICATION, TestNotice.REGISTRATION_HIDDEN)
                    } else {
                        Reminders.ongoing(shown, terminalOnline, System.currentTimeMillis())
                    }
                )
                if (registrations.any { it.nextGroup || it.position == RegistrationPlace.PLAYING }) wait = CLOSE_INTERVAL_MS
            } catch (error: PlayerApiException) {
                if (graph.preferences.currentVenue()?.queueKey != venue.queueKey ||
                    graph.tokens.read(venue.sessionKey) != token
                ) continue
                when {
                    // A test whose terminal lacks the kept profile: the reminders wait it out.
                    kept && error.status == 401 && error.code == com.abcccc.maimaiqueue.player.PlayerApi.PROFILE_MEMORY_UNAVAILABLE -> Unit
                    error.status == 401 -> {
                        // 登录已失效 (design 3.4): the reminders stop, the notification says why.
                        // A kept profile that ended says the server's sentence instead (A7).
                        startInForeground(
                            if (kept) OngoingNotification(KEPT_PROFILE_ENDED, error.message.orEmpty()) else OngoingNotification(SIGNED_OUT, "")
                        )
                        stopReminding(removeNotification = false)
                        return
                    }
                    error.status == 429 -> wait = (error.retryAfterSeconds ?: 30) * 1000L
                }
            } catch (_: Exception) {
                // No answer: the last notification stays and the next reading comes as usual.
            }
            delay(wait)
        }
    }

    private fun build(ongoing: OngoingNotification): Notification =
        NotificationCompat.Builder(this, NotificationChannels.QUEUEING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ongoing.title)
            .setContentText(ongoing.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(ongoing.text))
            .setOngoing(true)
            .setSubText(TestNotice.NOTIFICATION.takeIf { testing })
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(NotificationTaps.queue(this))
            .addAction(0, "查看排队状态", NotificationTaps.queue(this))
            .apply {
                // The card's third round button; it opens the app, it does not act from here (design 4.4).
                val action = ongoing.action
                val label = ongoing.actionLabel
                if (action != null && label != null) addAction(0, label, NotificationTaps.ownAction(this@ReminderService, action))
                if (ongoing.scansToCheckIn) addAction(0, Reminders.SCAN_CHECK_IN, NotificationTaps.scan(this@ReminderService))
                ongoing.progress?.let { setProgress(PROGRESS_MAX, (it * PROGRESS_MAX).toInt(), false) }
            }
            .build()

    private fun startInForeground(shown: OngoingNotification) {
        // Without an account the card has no round buttons and no 扫码签到 (A2, A3).
        val ongoing = if (keptProfile) shown.copy(action = null, actionLabel = null, scansToCheckIn = false) else shown
        lastOngoing = ongoing
        val notification = build(ongoing)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(ONGOING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ONGOING_ID, notification)
        }
    }

    /** Posts [reminder]; false where the system does not show it (no permission, switched off). */
    private fun post(reminder: Reminder): Boolean {
        if (!canNotify(this)) return false
        val notification = NotificationCompat.Builder(this, NotificationChannels.of(reminder.kind))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminder.title)
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setSubText(TestNotice.NOTIFICATION.takeIf { testing })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setSilent(reminder.quiet)
            .setContentIntent(NotificationTaps.queue(this))
            .apply {
                when (reminder.button) {
                    ReminderButton.SCAN_TO_CHECK_IN ->
                        addAction(0, Reminders.SCAN_CHECK_IN, NotificationTaps.scan(this@ReminderService))
                    ReminderButton.CANCEL_TEMPORARY_LEAVE -> addAction(
                        0,
                        "取消暂时离开",
                        NotificationTaps.ownAction(this@ReminderService, QueueActionMode.CANCEL_TEMPORARY_LEAVE)
                    )
                    null -> Unit
                }
            }
            .build()
        try {
            // A later one of the same tag takes the place of the earlier one.
            NotificationManagerCompat.from(this).notify(reminder.tag, reminderId(), notification)
        } catch (_: SecurityException) {
            // The permission was withdrawn meanwhile.
            return false
        }
        return shows(this, NotificationChannels.of(reminder.kind))
    }

    private fun reminderId(): Int = if (testing) TEST_REMINDER_ID else REMINDER_ID

    private fun cancelTestReminders() {
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.activeNotifications.filter { it.id == TEST_REMINDER_ID }
            .forEach { notifications.cancel(it.tag, it.id) }
    }

    private fun stopReminding(removeNotification: Boolean) {
        // Every way the reminders stop (ACTION_STOP of 退出登录 or the switch, no registration any
        // more, 登录已失效): the offline period told of is forgotten, so that no recovery is told
        // later, perhaps to another account.
        synchronized(offlineLock) {
            stopped = true
            forgetTerminalOffline(this)
        }
        stopForeground(if (removeNotification) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    companion object {
        private const val ONGOING_ID = 1
        private const val REMINDER_ID = 2
        private const val TEST_REMINDER_ID = 3
        private const val PROGRESS_MAX = 1000
        private const val NORMAL_INTERVAL_MS = 15_000L
        private const val CLOSE_INTERVAL_MS = 5_000L
        private const val PROFILE_REFRESH_MS = 10 * 60_000L
        private const val ACTION_STOP = "com.abcccc.maimaiqueue.player.STOP_REMINDERS"

        /** 登录已失效 (design 3.4, a new sentence of the copy table). */
        const val SIGNED_OUT = "登录已失效，请重新登录。"
        const val KEPT_PROFILE_ENDED = "此设备不再记住这份玩家资料"

        /** Whether the system lets the app post notifications (Android 13 asks for it). */
        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

        /** Whether the system shows a notification of [channelId]: the app's notifications and the channel are on. */
        private fun shows(context: Context, channelId: String): Boolean {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
            val channel = context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(channelId) ?: return true
            return channel.importance != NotificationManager.IMPORTANCE_NONE
        }

        /** Takes away the notification of 现场终端离线 or 现场终端已恢复连接, wherever it was posted. */
        private fun cancelOfflineNotice(context: Context) {
            val notifications = NotificationManagerCompat.from(context)
            notifications.cancel(TerminalOfflineNotice.TAG, REMINDER_ID)
            notifications.cancel(TerminalOfflineNotice.TAG, TEST_REMINDER_ID)
        }

        /**
         * 现场终端离线 (1.4.0): forgets the offline periods told of, at every venue, and takes their
         * notification away: the reminders stopped, or another account signed in, and no recovery
         * will follow it. The app calls it at every sign-in and sign-out too, for a run of reminders
         * the system ended without stopping it.
         */
        fun forgetTerminalOffline(context: Context) {
            // Only an offline notification: a recovery told already stays where it is.
            if (context.appGraph.preferences.forgetOfflineNotices()) cancelOfflineNotice(context)
        }

        /** Starts reminding; call it while the app is in the foreground. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ReminderService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ReminderService::class.java).setAction(ACTION_STOP))
        }
    }
}
