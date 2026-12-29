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

/** The fields that ordinary terminal and web edits may change in the shared profile. */
internal fun playerProfileFieldValues(profile: PlayerProfile): Map<String, Any?> = mapOf(
    PlayerProfileSyncField.NICKNAME to profile.nickname,
    PlayerProfileSyncField.GENDER to profile.gender,
    PlayerProfileSyncField.DEFAULT_PREFERENCE to profile.defaultPreference,
    PlayerProfileSyncField.QQ_NUMBER to profile.normalizedQqNumber(),
    PlayerProfileSyncField.QQ_VISIBILITY to profile.qqVisibility,
    PlayerProfileSyncField.NOTIFICATION_PREFERENCES to profile.notificationPreferences,
    PlayerProfileSyncField.TERMINAL_EDITING_ALLOWED to profile.terminalEditingAllowed,
    PlayerProfileSyncField.TERMINAL_OPERATION_ALLOWED to profile.terminalOperationAllowed,
    PlayerProfileSyncField.VISITED_VENUES_PUBLIC to profile.visitedVenuesPublic,
    PlayerProfileSyncField.LAST_JOINED_MACHINE to profile.lastJoinedMachineStableId
)

/**
 * Stamps local edits without overwriting a clock that arrived from another
 * writer. [nextClock] is called once for each changed field that needs a local
 * winner.
 */
internal fun stampChangedPlayerProfileFields(
    previous: PlayerProfile?,
    updated: PlayerProfile,
    nextClock: () -> PlayerProfileFieldClock
): PlayerProfile {
    val before = previous?.let(::playerProfileFieldValues).orEmpty()
    val after = playerProfileFieldValues(updated)
    val clocks = updated.fieldClocks.toMutableMap()
    after.forEach { (field, value) ->
        if (previous == null || before[field] != value) {
            val incomingClock = updated.fieldClocks[field]
            val previousClock = previous?.fieldClocks?.get(field)
            if (incomingClock == null || incomingClock == previousClock) {
                clocks[field] = nextClock()
            }
        }
    }
    return updated.copy(fieldClocks = clocks)
}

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
