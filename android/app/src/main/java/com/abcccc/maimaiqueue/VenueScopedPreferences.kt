package com.abcccc.maimaiqueue

import android.content.Context
import android.content.SharedPreferences

/**
 * Selects the local store for the currently verified venue. The old unscoped
 * store is migrated only once, before any venue-scoped data has been written.
 * This keeps an existing single-venue installation while preventing a later
 * venue rebind from carrying the old queue or logs into the new venue.
 */
internal class VenueScopedPreferences(
    context: Context,
    private val legacyName: String,
    private val scopedPrefix: String,
    private val legacyKeys: Set<String>,
    private val installationRepository: LocalTerminalInstallationRepository
) {
    private val appContext = context.applicationContext
    private val lock = Any()

    fun current(): SharedPreferences = synchronized(lock) {
        val venueContext = installationRepository.getIdentity().venueContextOrNull()
            ?: return@synchronized legacyPreferences()
        val scoped = appContext.getSharedPreferences(
            scopedPreferencesName(venueContext),
            Context.MODE_PRIVATE
        )
        migrateLegacyIfNeeded(venueContext, scoped)
        scoped
    }

    private fun legacyPreferences(): SharedPreferences = appContext.getSharedPreferences(
        legacyName,
        Context.MODE_PRIVATE
    )

    private fun scopedPreferencesName(venueContext: TerminalVenueContext): String =
        venueScopedPreferencesName(scopedPrefix, venueContext)

    private fun migrateLegacyIfNeeded(
        venueContext: TerminalVenueContext,
        scoped: SharedPreferences
    ) {
        val legacy = legacyPreferences()
        val alreadyMigrated = legacy.getString(KEY_MIGRATED_CONTEXT, null) != null
        val scopedHasData = legacyKeys.any(scoped::contains)
        if (alreadyMigrated || scopedHasData || !legacyKeys.any(legacy::contains)) return

        val editor = scoped.edit()
        legacyKeys.forEach { key ->
            if (legacy.contains(key)) {
                when (val value = legacy.all[key]) {
                    is String -> editor.putString(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Set<*> -> editor.putStringSet(
                        key,
                        value.filterIsInstance<String>().toSet()
                    )
                }
            }
        }
        if (!editor.commit()) return
        legacy.edit()
            .remove(KEY_MIGRATED_CONTEXT)
            .apply {
                legacyKeys.forEach(::remove)
                putString(KEY_MIGRATED_CONTEXT, venueContext.storageKey)
            }
            .commit()
    }

    private companion object {
        const val KEY_MIGRATED_CONTEXT = "__venue_context_migrated"
    }
}

internal fun venueScopedPreferencesName(
    scopedPrefix: String,
    venueContext: TerminalVenueContext
): String = "${scopedPrefix}_${venueContext.storageKey.replace(':', '_')}"
