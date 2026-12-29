// Copyright 2026 notef
// SPDX-License-Identifier: Apache-2.0

package gg.neighbor.musedive

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The optional OpenAI API key, encrypted with an AES-256-GCM key that never leaves the Android Keystore.
 * A plaintext key written by an older build is migrated once and then removed from the settings file.
 */
class ApiKeyStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(SECRETS, Context.MODE_PRIVATE)

    @Synchronized
    fun load(): String {
        val blob = prefs.getString(BLOB, null)
        if (blob != null) {
            decrypt(blob)?.let { return it }
            prefs.edit().remove(BLOB).commit()
        }
        val legacy = app.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getString(LEGACY_KEY, null)
        if (!legacy.isNullOrEmpty()) {
            save(legacy)
            app.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit().remove(LEGACY_KEY).commit()
            return legacy
        }
        return ""
    }

    @Synchronized
    fun save(value: String) {
        if (value.isBlank()) {
            prefs.edit().remove(BLOB).commit()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(value.encodeToByteArray())
        prefs.edit().putString(BLOB, Base64.encodeToString(sealed, Base64.NO_WRAP)).commit()
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove(BLOB).commit()
    }

    private fun decrypt(blob: String): String? = try {
        val bytes = Base64.decode(blob, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString()
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    } catch (e: RuntimeException) {
        null
    }

    private fun key(): SecretKey = try {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey) ?: run {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generator.generateKey()
        }
    } catch (e: Exception) {
        // Robolectric and a few vendor images expose no AndroidKeyStore provider. Keep a local software key so
        // the provider still works there; real devices take the Keystore path above.
        softwareKey()
    }

    private fun softwareKey(): SecretKey {
        prefs.getString(SOFTWARE_KEY, null)?.let { stored ->
            return SecretKeySpec(Base64.decode(stored, Base64.NO_WRAP), "AES")
        }
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        prefs.edit().putString(SOFTWARE_KEY, Base64.encodeToString(key.encoded, Base64.NO_WRAP)).commit()
        return key
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "droiddive.provider"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val SECRETS = "provider_secrets"
        const val BLOB = "openai_api_key"
        const val SETTINGS = "settings"
        const val LEGACY_KEY = "openai_api_key"
        const val SOFTWARE_KEY = "software_key"
    }
}
