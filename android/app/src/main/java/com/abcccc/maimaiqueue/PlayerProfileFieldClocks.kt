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
    PlayerProfileSyncField.VENUE_VISIT_VISIBILITY to profile.venueVisitVisibility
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
    val clocks = mergePlayerProfileFieldClocks(previous?.fieldClocks.orEmpty(), updated.fieldClocks).toMutableMap()
    after.forEach { (field, value) ->
        if (previous == null || before[field] != value) {
            val incomingClock = updated.fieldClocks[field]
            val previousClock = previous?.fieldClocks?.get(field)
            if (incomingClock == null || !shouldApplyPlayerProfileFieldClock(incomingClock, previousClock)) {
                clocks[field] = nextClock()
            }
        }
    }
    return updated.copy(fieldClocks = clocks)
}

/** A terminal can fetch another venue's changes before uploading its own.
 * The aggregate revision does not establish an order between independent edits.
 * Account permissions and identities come from the server, even at equal revision.
 */
internal fun reconcileClockedProfile(local: PlayerProfile, cloud: PlayerProfile): PlayerProfile {
    if (cloud.fieldClocks.isEmpty()) return cloud
    val clocks = cloud.fieldClocks.toMutableMap()
    fun localWins(field: String): Boolean {
        val clock = local.fieldClocks[field] ?: return false
        if (!cloud.canEditOnTerminal ||
            (field == PlayerProfileSyncField.QQ_NUMBER && cloud.webAccountBound) ||
            !shouldApplyPlayerProfileFieldClock(clock, cloud.fieldClocks[field])
        ) return false
        clocks[field] = clock
        return true
    }
    val lastUsed = listOfNotNull(local.lastUsedAtMillis, cloud.lastUsedAtMillis).maxOrNull()
    val newerJoin = (local.lastJoinedAtMillis ?: 0L) > (cloud.lastJoinedAtMillis ?: 0L)
    return cloud.copy(
        nickname = if (localWins(PlayerProfileSyncField.NICKNAME)) local.nickname else cloud.nickname,
        gender = if (localWins(PlayerProfileSyncField.GENDER)) local.gender else cloud.gender,
        defaultPreference = if (localWins(PlayerProfileSyncField.DEFAULT_PREFERENCE)) local.defaultPreference else cloud.defaultPreference,
        qqNumber = if (localWins(PlayerProfileSyncField.QQ_NUMBER)) local.qqNumber else cloud.qqNumber,
        qqVisibility = if (localWins(PlayerProfileSyncField.QQ_VISIBILITY)) local.qqVisibility else cloud.qqVisibility,
        notificationPreferences = if (localWins(PlayerProfileSyncField.NOTIFICATION_PREFERENCES)) {
            local.notificationPreferences
        } else cloud.notificationPreferences,
        venueVisitVisibility = if (localWins(PlayerProfileSyncField.VENUE_VISIT_VISIBILITY)) {
            local.venueVisitVisibility
        } else cloud.venueVisitVisibility,
        fieldClocks = clocks.toMap(),
        setupVersion = maxOf(local.setupVersion, cloud.setupVersion),
        usageCount = maxOf(local.usageCount, cloud.usageCount),
        lastUsedAtMillis = lastUsed,
        recentUsageAtMillis = normalizeRecentUsageTimestamps(local.recentUsageAtMillis + cloud.recentUsageAtMillis, lastUsed),
        lastJoinedAtMillis = if (newerJoin) local.lastJoinedAtMillis else cloud.lastJoinedAtMillis,
        lastJoinedMachineStableId = if (newerJoin) local.lastJoinedMachineStableId else cloud.lastJoinedMachineStableId,
        lastAllowsPassing = if (local.revision > cloud.revision) local.lastAllowsPassing else cloud.lastAllowsPassing,
        revision = maxOf(local.revision, cloud.revision),
        updatedAtMillis = maxOf(local.updatedAtMillis, cloud.updatedAtMillis)
    )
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
    const val VENUE_VISIT_VISIBILITY = "venue_visit_visibility"
    const val LAST_JOINED_MACHINE = "last_joined_machine"
}
