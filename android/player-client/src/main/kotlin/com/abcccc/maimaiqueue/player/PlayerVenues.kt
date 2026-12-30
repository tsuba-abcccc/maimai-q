package com.abcccc.maimaiqueue.player

import org.json.JSONObject

private val UUID_TEXT = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
internal val PUBLIC_VENUE_CODE = Regex("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{8}")

/** A venue is stable across renames. Never use just the server address as a queue key. */
data class PlayerVenueKey(val instanceId: String, val venueId: String) {
    init {
        require(UUID_TEXT.matches(instanceId) && UUID_TEXT.matches(venueId))
    }

    val storageKey: String get() = "$instanceId:$venueId"
}

data class PlayerVenue(
    val key: PlayerVenueKey,
    val code: String,
    val name: String,
    val city: String = "",
    val description: String = ""
)

sealed interface VenueChoice {
    data class Selected(val venue: PlayerVenue) : VenueChoice
    data class ConfirmScan(val target: PlayerVenue) : VenueChoice
    data object Choose : VenueChoice
    data object Unavailable : VenueChoice
}

/** Only enabled venues are returned by the public directory. No queue is read to choose one. */
class PlayerVenueDirectory private constructor(val instanceId: String, val venues: List<PlayerVenue>) {
    /** A saved id from a different instance never migrates by matching name or public code. */
    fun resolve(
        current: PlayerVenueKey? = null,
        legacyCode: String? = null,
        scannedCode: String? = null
    ): VenueChoice {
        if (venues.isEmpty()) return VenueChoice.Unavailable
        val saved = when {
            current != null -> venues.find { it.key == current }
            !legacyCode.isNullOrEmpty() -> venues.find { it.code == legacyCode }
            else -> venues.singleOrNull()
        }
        if (scannedCode != null) {
            val target = venues.find { it.code == scannedCode } ?: return VenueChoice.Unavailable
            return if (saved == target) VenueChoice.Selected(target) else VenueChoice.ConfirmScan(target)
        }
        return saved?.let(VenueChoice::Selected) ?: VenueChoice.Choose
    }

    companion object {
        fun parse(source: JSONObject): PlayerVenueDirectory {
            val instanceId = requireNotNull(source.obj("instance")?.string("instance_id"))
            require(UUID_TEXT.matches(instanceId))
            val entries = requireNotNull(source.optJSONArray("venues"))
            val venues = buildList {
                for (index in 0 until entries.length()) {
                    val entry = requireNotNull(entries.optJSONObject(index))
                    require(entry.string("status") == "ACTIVE")
                    val id = requireNotNull(entry.string("id"))
                    val code = requireNotNull(entry.string("code"))
                    require(PUBLIC_VENUE_CODE.matches(code))
                    add(
                        PlayerVenue(
                            PlayerVenueKey(instanceId, id),
                            code,
                            entry.string("name").orEmpty(),
                            entry.string("city").orEmpty(),
                            entry.string("description").orEmpty()
                        )
                    )
                }
            }
            require(venues.distinctBy { it.code }.size == venues.size)
            require(venues.distinctBy { it.key }.size == venues.size)
            return PlayerVenueDirectory(instanceId, venues)
        }
    }
}
