package com.abcccc.maimaiqueue

import java.util.UUID

/**
 * Stable boundary for local data that belongs to one service instance and one
 * venue. The public venue code is intentionally excluded from this key because
 * it is a display and URL value rather than an immutable storage identity.
 */
internal data class TerminalVenueContext(
    val instanceId: String,
    val venueId: String
) {
    init {
        require(isUuid(instanceId)) { "instanceId must be a UUID" }
        require(isUuid(venueId)) { "venueId must be a UUID" }
    }

    val storageKey: String
        get() = "$instanceId:$venueId"

    companion object {
        private fun isUuid(value: String): Boolean = runCatching {
            UUID.fromString(value)
        }.isSuccess
    }
}

internal fun TerminalInstallationIdentity.venueContextOrNull(): TerminalVenueContext? {
    val instance = instanceId ?: return null
    val venue = venueId ?: return null
    return runCatching { TerminalVenueContext(instance, venue) }.getOrNull()
}
