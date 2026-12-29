package com.abcccc.maimaiqueue

import java.net.URLDecoder
import java.util.Base64
import org.json.JSONObject
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** A server before venue registration may omit the whole venue object. */
internal fun onSiteVenueCode(payload: JSONObject, expectedVenueId: String?): String? {
    if (!payload.has("venue")) return null
    val venue = requireNotNull(parseTerminalInstallationVenue(payload.getJSONObject("venue")))
    require(venue.status == "ACTIVE" && (expectedVenueId == null || venue.id == expectedVenueId))
    return venue.code
}

/**
 * The terminal's on-site codes (1.1.0, server S7; mockup docs/mockups/join-qr-mockup.html): a link
 * to the venue's website with `on_site=<minute>.<signature>` and, on step 2 of the join flow,
 * `machine=<A>`. The terminal works the code out itself every minute, so it needs no request to
 * the server to show one; the server accepts a code for a few minutes only, so a photo of it sent
 * to someone away from the venue soon goes stale (plan 7.1).
 *
 * The signature is HMAC-SHA256 over the terminal, the minute and the machine under a key derived
 * from the sync token, which the terminal and the server share (cloud-server/app.py,
 * on_site_code_signature).
 */
/**
 * How far the device's clock may be set before the codes are asked for again: the server accepts
 * a code three minutes old to one minute ahead, and a correction this large already risks a
 * code taken for stale (review 2026-12-16).
 */
internal const val ON_SITE_CODE_CLOCK_JUMP_MILLIS = 15_000L

internal class OnSiteCodes(
    /** The website's page that reads the code (the server's PUBLIC_SITE_URL). */
    val siteUrl: String,
    private val key: ByteArray,
    private val deviceId: String,
    private val stepMillis: Long,
    /** The server's clock minus this tablet's, so that the minutes are the server's. */
    private val serverOffsetMillis: Long,
    private val venueCode: String? = null
) {
    /** The minute of [nowMillis] by the server's clock. */
    fun step(nowMillis: Long): Long = Math.floorDiv(nowMillis + serverOffsetMillis, stepMillis)

    /** How long until the next code, from [nowMillis]. */
    fun millisUntilNextStep(nowMillis: Long): Long =
        stepMillis - Math.floorMod(nowMillis + serverOffsetMillis, stepMillis)

    /** The link of the code of [step], for [machineId] or for no machine (home page, step 1). */
    fun link(step: Long, machineId: MachineId?): String = buildString {
        val base = siteUrl.substringBefore('#')
        append(base.substringBefore('?')).append('?')
        // Match the server's URL builder without re-encoding deployment parameters.
        for (part in base.substringAfter('?', "").split('&')) {
            val key = part.substringBefore('=')
            val decoded = runCatching { URLDecoder.decode(key, "UTF-8") }.getOrDefault(key)
            if (part.isNotEmpty() && decoded !in QR_PARAMETERS) append(part).append('&')
        }
        if (venueCode != null) append("venue=").append(venueCode).append('&')
        append(PARAMETER).append('=').append(code(step, machineId?.name))
        if (machineId != null) append("&machine=").append(machineId.name)
        if ('#' in siteUrl) append('#').append(siteUrl.substringAfter('#'))
    }

    fun code(step: Long, machineId: String?): String = "$step.${signature(key, deviceId, step, machineId)}"

    companion object {
        /** Debug builds only (MainActivity, debug_on_site_codes): show the codes without a server. */
        @Volatile
        var debugPreview = false

        /** Made-up codes for [debugPreview]: not accepted by any server. */
        fun debugCodes(): OnSiteCodes = OnSiteCodes(
            siteUrl = "https://queue.example.test/queue-status",
            key = key("debug-preview-".repeat(3)),
            deviceId = "debug-preview",
            stepMillis = 60_000L,
            serverOffsetMillis = 0L
        )

        /** The link's parameter, as the website and the player app read it. */
        const val PARAMETER = "on_site"
        private val QR_PARAMETERS = setOf(
            "venue", "venue_id", "machine", PARAMETER, "mobile_registration",
            "player_profile_creation", "account_binding", "operation_confirmation"
        )
        private const val KEY_LABEL = "maimai-q/on-site-code/v1"

        fun key(syncToken: String): ByteArray =
            hmac(syncToken.toByteArray(Charsets.UTF_8), KEY_LABEL.toByteArray(Charsets.UTF_8))

        /** 16 characters: the first 12 bytes of the HMAC, base64url. */
        fun signature(key: ByteArray, deviceId: String, step: Long, machineId: String?): String {
            val message = "$deviceId\n$step\n${machineId.orEmpty()}".toByteArray(Charsets.UTF_8)
            return Base64.getUrlEncoder().encodeToString(hmac(key, message).copyOf(12))
        }

        private fun hmac(key: ByteArray, message: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(key, "HmacSHA256"))
                doFinal(message)
            }
    }
}
