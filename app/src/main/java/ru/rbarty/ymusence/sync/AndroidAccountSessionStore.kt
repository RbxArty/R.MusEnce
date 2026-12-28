package ru.rbarty.ymusence.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject
import ru.rbarty.ymusence.shared.SupabaseAccountClient

/** Encrypts account tokens with a non-exportable Android Keystore key. */
object AndroidAccountSessionStore {
    private const val PREFS = "rmusence_account_secure"
    private const val KEY_ALIAS = "rmusence.account.session.v1"
    private const val SESSION_KEY = "encrypted_session"
    private const val IV_LENGTH = 12

    fun save(context: Context, session: SupabaseAccountClient.AccountSession) {
        val json = JSONObject()
            .put("access", session.accessToken)
            .put("refresh", session.refreshToken)
            .put("expires", session.expiresAtEpochSeconds)
            .put("user", session.userId)
            .put("email", session.email)
            .put("avatarUrl", session.avatarUrl)
            .toString()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        check(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(SESSION_KEY, encoded).commit()
        ) { "Could not persist the encrypted account session." }
    }

    fun load(context: Context): SupabaseAccountClient.AccountSession? = runCatching {
        val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(SESSION_KEY, null) ?: return null
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        require(bytes.size > IV_LENGTH)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, IV_LENGTH)))
        val json = JSONObject(String(cipher.doFinal(bytes.copyOfRange(IV_LENGTH, bytes.size)), Charsets.UTF_8))
        SupabaseAccountClient.AccountSession(
            accessToken = json.getString("access"),
            refreshToken = json.getString("refresh"),
            expiresAtEpochSeconds = json.getLong("expires"),
            userId = json.getString("user"),
            email = json.optString("email").takeIf { it.isNotBlank() },
            avatarUrl = json.optString("avatarUrl").takeIf { it.isNotBlank() }
        )
    }.getOrElse {
        // A reset or invalidated Keystore key must not permanently block a new sign-in.
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(SESSION_KEY).apply()
        null
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(SESSION_KEY).commit()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        runCatching { store.getKey(KEY_ALIAS, null) as? SecretKey }.getOrNull()?.let { return it }
        // Remove a stale/inaccessible alias before generating a replacement key.
        runCatching { store.deleteEntry(KEY_ALIAS) }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
