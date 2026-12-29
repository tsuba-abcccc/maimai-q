package com.abcccc.maimaiqueue

/**
 * A deterministic Lamport clock for one ordinary player-profile field.
 * Wall-clock time is deliberately excluded because terminals can have a
 * wrong clock or reconnect after a long offline period.
 */
data class PlayerProfileFieldClock(
    val counter: Long,
    val writerId: String,
    val changeId: String
) : Comparable<PlayerProfileFieldClock> {
    init {
        require(counter > 0L) { "counter must be positive" }
        require(writerId.isNotBlank()) { "writerId must not be blank" }
        require(changeId.isNotBlank()) { "changeId must not be blank" }
    }

    override fun compareTo(other: PlayerProfileFieldClock): Int =
        compareValuesBy(this, other, PlayerProfileFieldClock::counter)
            .takeIf { it != 0 }
            ?: writerId.compareTo(other.writerId)
                .takeIf { it != 0 }
            ?: changeId.compareTo(other.changeId)
}

internal fun shouldApplyPlayerProfileFieldClock(
    incoming: PlayerProfileFieldClock,
    local: PlayerProfileFieldClock?
): Boolean = local == null || incoming > local

internal fun mergePlayerProfileFieldClocks(
    local: Map<String, PlayerProfileFieldClock>,
    incoming: Map<String, PlayerProfileFieldClock>
): Map<String, PlayerProfileFieldClock> = buildMap {
    putAll(local)
    incoming.forEach { (field, clock) ->
        if (shouldApplyPlayerProfileFieldClock(clock, local[field])) put(field, clock)
    }
}

internal fun PlayerProfile.withFieldClock(
    field: String,
    clock: PlayerProfileFieldClock
): PlayerProfile = copy(fieldClocks = fieldClocks + (field to clock))

internal object PlayerProfileSyncField {
    const val NICKNAME = "nickname"
    const val GENDER = "gender"
    const val DEFAULT_PREFERENCE = "default_preference"
    const val QQ_NUMBER = "qq_number"
    const val QQ_VISIBILITY = "qq_visibility"
    const val NOTIFICATION_PREFERENCES = "notification_preferences"
    const val TERMINAL_EDITING_ALLOWED = "terminal_editing_allowed"
    const val TERMINAL_OPERATION_ALLOWED = "terminal_operation_allowed"
    const val VISITED_VENUES_PUBLIC = "visited_venues_public"
    const val LAST_JOINED_MACHINE = "last_joined_machine"
}
