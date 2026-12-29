package com.abcccc.maimaiqueue.player.app.storage

import androidx.core.content.edit
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The sign-in token of each venue, encrypted with a key that never leaves the phone's key store
 * (design 3.4, 八). A token that cannot be read back (the key was reset, the app data restored
 * on another phone) is dropped: the player signs in again.
 *
 * Since 1.4.0 the token of a venue is either a sign-in's ([ACCOUNT]) or that of a profile kept on
 * this phone without an account ([MEMORY]); a venue has one or the other, never both.
 */
class SecureTokens(context: Context) {
    private val prefs = context.getSharedPreferences("player_sessions", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEY_STORE).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEY_STORE).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    @Synchronized
    fun write(venueOrigin: String, token: String, expiresAtSeconds: Long?, kind: String = ACCOUNT) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit {
            putString(tokenKey(venueOrigin), Base64.encodeToString(sealed, Base64.NO_WRAP))
            putLong(expiryKey(venueOrigin), expiresAtSeconds ?: 0L)
            putString(kindKey(venueOrigin), kind)
        }
    }

    /** [ACCOUNT] or [MEMORY] while a token is saved for the venue, otherwise null. */
    @Synchronized
    fun kind(venueOrigin: String): String? {
        if (!prefs.contains(tokenKey(venueOrigin))) return null
        // Tokens saved before 1.4.0 are all sign-ins.
        return prefs.getString(kindKey(venueOrigin), ACCOUNT)
    }

    @Synchronized
    fun read(venueOrigin: String): String? {
        val stored = prefs.getString(tokenKey(venueOrigin), null) ?: return null
        return try {
            val sealed = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_LENGTH))
            }
            String(cipher.doFinal(sealed, IV_LENGTH, sealed.size - IV_LENGTH), Charsets.UTF_8)
        } catch (_: Exception) {
            remove(venueOrigin)
            null
        }
    }

    /** Only called after the old public code and server address have both been verified. */
    @Synchronized
    fun migrateLegacySession(old: String, target: String) {
        if (old == target) return
        val value = prefs.getString(tokenKey(old), null) ?: return
        prefs.edit {
            if (!prefs.contains(tokenKey(target))) {
                putString(tokenKey(target), value)
                putLong(expiryKey(target), prefs.getLong(expiryKey(old), 0L))
                putString(kindKey(target), prefs.getString(kindKey(old), ACCOUNT))
            }
            remove(tokenKey(old)).remove(expiryKey(old)).remove(kindKey(old))
        }
    }

    /** Removes the venue's token only while it is of [kind]. */
    @Synchronized
    fun removeIfKind(venueOrigin: String, kind: String) {
        if (kind(venueOrigin) == kind) remove(venueOrigin)
    }

    @Synchronized
    fun remove(venueOrigin: String) {
        prefs.edit { remove(tokenKey(venueOrigin)).remove(expiryKey(venueOrigin)).remove(kindKey(venueOrigin)) }
    }

    private fun tokenKey(origin: String) = "token:$origin"
    private fun expiryKey(origin: String) = "expires:$origin"
    private fun kindKey(origin: String) = "kind:$origin"

    companion object {
        const val ACCOUNT = "ACCOUNT"
        const val MEMORY = "MEMORY"

        private const val KEY_STORE = "AndroidKeyStore"
        private const val ALIAS = "maimai-q-player-sessions"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
    }
}
