package com.abcccc.maimaiqueue.player.app.storage

import androidx.core.content.edit
import android.content.Context
import com.abcccc.maimaiqueue.player.PlayerVenueDirectory
import com.abcccc.maimaiqueue.player.PlayerVenueKey
import com.abcccc.maimaiqueue.player.QrLink
import com.abcccc.maimaiqueue.player.VenueChoice
import com.abcccc.maimaiqueue.player.ReminderMemory
import org.json.JSONArray
import org.json.JSONObject

/** A venue the app has been used at (design 3.4: several can be kept; one is current). */
data class SavedVenue(
    /** Where the venue's server answers, as https://queue.example.com. */
    val origin: String,
    val name: String,
    val code: String,
    val key: PlayerVenueKey? = null,
    val city: String = "",
    val description: String = ""
) {
    val queueKey: String get() = key?.storageKey ?: origin
    // Keep credentials bound to their network origin even if a different host advertises the same id.
    val sessionKey: String get() = key?.let { "$origin#${it.instanceId}" } ?: origin
    val cacheName: String get() = key?.let { "queue-${it.instanceId}-${it.venueId}.json" }
        ?: "queue-${origin.hashCode()}.json"

    fun toJson(): JSONObject = JSONObject().put("origin", origin).put("name", name).put("code", code).apply {
        put("city", city)
        put("description", description)
        key?.let { put("instance_id", it.instanceId).put("venue_id", it.venueId) }
    }

    companion object {
        fun fromJson(source: JSONObject): SavedVenue? {
            val origin = (source.opt("origin") as? String)?.takeIf(String::isNotEmpty) ?: return null
            val key = if (source.has("instance_id") || source.has("venue_id")) {
                runCatching { PlayerVenueKey(source.getString("instance_id"), source.getString("venue_id")) }
                    .getOrNull() ?: return null
            } else null
            return SavedVenue(
                origin,
                source.optString("name"),
                source.optString("code"),
                key,
                source.optString("city"),
                source.optString("description")
            )
        }
    }
}

internal fun SavedVenue.matches(link: QrLink): Boolean =
    origin == link.serverOrigin && (link.venueCode == null || code == link.venueCode)

internal fun SavedVenue.sameServer(target: SavedVenue): Boolean =
    origin == target.origin && (key == null || key.instanceId == target.key?.instanceId)

/** Lookup only. The caller must confirm a different scan target before saving or opening it. */
internal fun PlayerVenueDirectory.lookup(
    origin: String, current: SavedVenue?, scannedCode: String? = null
): SavedVenue? {
    val here = current?.takeIf { it.origin == origin }
    val target = when (val choice = resolve(here?.key, here?.code, scannedCode)) {
        is VenueChoice.Selected -> choice.venue
        is VenueChoice.ConfirmScan -> choice.target
        VenueChoice.Choose, VenueChoice.Unavailable -> return null
    }
    return SavedVenue(origin, target.name, target.code, target.key, target.city, target.description)
}

/** An address may have no active venues, a single automatic choice, or a list to show.
 * Entering an address never saves all the returned venues. */
internal data class AddressVenues(val choices: List<SavedVenue>, val automatic: SavedVenue?)

internal fun PlayerVenueDirectory.entriesAt(origin: String): List<SavedVenue> =
    venues.map { SavedVenue(origin, it.name, it.code, it.key, it.city, it.description) }

internal fun PlayerVenueDirectory.addressVenues(origin: String, previous: SavedVenue?): AddressVenues {
    val choices = entriesAt(origin)
    // When a stored venue disappears, even the last remaining one needs a deliberate tap.
    return AddressVenues(choices, if (choices.size == 1) lookup(origin, previous) else null)
}

/** Match an existing saved row to this server's directory without using its display name. */
internal fun SavedVenue.matchesDirectoryEntry(entry: SavedVenue): Boolean =
    origin == entry.origin && (if (key != null) key == entry.key else code.isNotEmpty() && code == entry.code)

internal fun SavedVenue.sharesSessionWithAnother(venues: List<SavedVenue>): Boolean =
    venues.any { it.sessionKey == sessionKey && it.queueKey != queueKey }

/** A matching address alone is insufficient to migrate the old queue or credentials. */
internal fun SavedVenue.legacySource(venues: List<SavedVenue>): SavedVenue? =
    if (key == null || code.isEmpty()) null else venues.singleOrNull {
        it.key == null && it.origin == origin && it.code == code
    }

internal fun updatedVenues(venues: List<SavedVenue>, selected: SavedVenue): List<SavedVenue> {
    val legacy = selected.legacySource(venues)
    return venues.filterNot { it.queueKey == selected.queueKey || it == legacy } + selected
}

/** saveVenue puts the most recently visited venue last. A removal never switches away
 * from a venue the user is keeping, even if several venues have the same name. */
internal fun venueAfterRemoval(venues: List<SavedVenue>, current: SavedVenue?, removed: SavedVenue): SavedVenue? =
    current?.takeUnless { it.queueKey == removed.queueKey } ?: venues.lastOrNull { it.queueKey != removed.queueKey }

/** What the app keeps on the phone besides the tokens: venues, reminder state, the switch of 排队提醒. */
class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("player_app", Context.MODE_PRIVATE)

    @Synchronized
    fun venues(): List<SavedVenue> {
        val raw = prefs.getString(VENUES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.let(SavedVenue::fromJson) }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun currentVenue(): SavedVenue? {
        val key = prefs.getString(CURRENT, null)
        val venues = venues()
        return if (key == null) venues.singleOrNull() else venues.find { it.queueKey == key }
    }

    /** Persist the selection and any unambiguous migration in one preference edit. */
    @Synchronized
    fun saveVenue(venue: SavedVenue, makeCurrent: Boolean = true) {
        val saved = venues()
        val legacy = venue.legacySource(saved)
        val next = updatedVenues(saved, venue)
        prefs.edit {
            putString(VENUES, JSONArray(next.map(SavedVenue::toJson)).toString())
            if (makeCurrent || (legacy != null && prefs.getString(CURRENT, null) == legacy.queueKey)) {
                putString(CURRENT, venue.queueKey)
            }
            if (legacy != null) {
                val old = legacy.queueKey
                if (!prefs.contains(memoryKey(venue.queueKey))) {
                    prefs.getString(memoryKey(old), null)?.let { putString(memoryKey(venue.queueKey), it) }
                }
                if (prefs.contains(offlineNoticeKey(old)) && !prefs.contains(offlineNoticeKey(venue.queueKey))) {
                    putLong(offlineNoticeKey(venue.queueKey), prefs.getLong(offlineNoticeKey(old), -1L))
                }
                remove(memoryKey(old))
                remove(offlineNoticeKey(old))
            }
        }
    }

    /** Keep the saved list and the current venue in the same preference edit. */
    @Synchronized
    fun removeVenue(removed: SavedVenue): SavedVenue? {
        val saved = venues()
        val next = venueAfterRemoval(saved, currentVenue(), removed)
        val remaining = saved.filterNot { it.queueKey == removed.queueKey }
        prefs.edit {
            putString(VENUES, JSONArray(remaining.map(SavedVenue::toJson)).toString())
            if (next == null) remove(CURRENT) else putString(CURRENT, next.queueKey)
            remove(memoryKey(removed.queueKey))
            remove(offlineNoticeKey(removed.queueKey))
        }
        return next
    }

    /** 排队期间在这台手机上提醒 (P5). On until the player switches it off. */
    var remindersEnabled: Boolean
        get() = prefs.getBoolean(REMINDERS, true)
        set(value) = prefs.edit { putBoolean(REMINDERS, value) }

    /** Whether the explanation of 允许 maimai Q 在后台运行 (N3) was shown once. */
    var backgroundExplanationShown: Boolean
        get() = prefs.getBoolean(BACKGROUND_EXPLAINED, false)
        set(value) = prefs.edit { putBoolean(BACKGROUND_EXPLAINED, value) }

    /**
     * Whether the player was asked 排队期间在这台手机上提醒 once (design 3.5): by J3 after the first
     * join from the app, or by the system's question when the app first saw a registration.
     */
    var reminderAsked: Boolean
        get() = prefs.getBoolean(JOIN_REMINDER_ASKED, false)
        set(value) = prefs.edit { putBoolean(JOIN_REMINDER_ASKED, value) }

    /**
     * The highest build closed with 暂不更新 in 发现新版本 (P9, design 4.8), or 0: that build and
     * older ones are not offered again; the blue dot on 应用详情 stays.
     */
    var declinedUpdateVersionCode: Long
        get() = prefs.getLong(UPDATE_DECLINED, 0L)
        set(value) = prefs.edit { putLong(UPDATE_DECLINED, value) }

    @Synchronized
    fun reminderMemory(origin: String): ReminderMemory =
        ReminderMemory.fromJson(prefs.getString(memoryKey(origin), null)?.let { runCatching { JSONObject(it) }.getOrNull() })

    @Synchronized
    fun saveReminderMemory(origin: String, memory: ReminderMemory) {
        prefs.edit { putString(memoryKey(origin), memory.toJson().toString()) }
    }

    /** The offline period of the terminal whose notification was shown (现场终端离线, 1.4.0); null for none. */
    @Synchronized
    fun offlineNoticeSince(origin: String): Long? =
        prefs.getLong(offlineNoticeKey(origin), -1L).takeIf { it >= 0 }

    @Synchronized
    fun saveOfflineNoticeSince(origin: String, since: Long?) {
        prefs.edit { if (since == null) remove(offlineNoticeKey(origin)) else putLong(offlineNoticeKey(origin), since) }
    }

    /**
     * Forgets the offline periods told of at every venue (the reminders stopped, or the account
     * changed); true where there was one, whose notification may still be shown.
     */
    @Synchronized
    fun forgetOfflineNotices(): Boolean {
        val keys = prefs.all.keys.filter { it.startsWith(OFFLINE_NOTICE_PREFIX) }
        if (keys.isEmpty()) return false
        prefs.edit { keys.forEach { remove(it) } }
        return true
    }

    private fun offlineNoticeKey(origin: String) = "$OFFLINE_NOTICE_PREFIX$origin"
    private fun memoryKey(origin: String) = "reminder_memory:$origin"

    private companion object {
        const val OFFLINE_NOTICE_PREFIX = "offline_notice_since:"
        const val VENUES = "venues"
        const val CURRENT = "current_venue"
        const val REMINDERS = "reminders_enabled"
        const val BACKGROUND_EXPLAINED = "background_explained"
        const val JOIN_REMINDER_ASKED = "join_reminder_asked"
        const val UPDATE_DECLINED = "update_declined_version_code"
    }
}
