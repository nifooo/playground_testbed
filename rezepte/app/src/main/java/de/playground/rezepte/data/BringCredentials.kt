package de.playground.rezepte.data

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
 * Speichert das Bring!-Login verschlüsselt: Der AES-Schlüssel liegt im Android-Keystore
 * (verlässt das Gerät nie), in den Einstellungen steht nur der verschlüsselte Text.
 * Nicht Teil der Daten-Sicherung (ZIP).
 */
class BringCredentials(context: Context) {

    private val prefs = context.getSharedPreferences("bring", Context.MODE_PRIVATE)

    fun save(email: String, password: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val enc = cipher.doFinal("$email\n$password".toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("data", Base64.encodeToString(enc, Base64.NO_WRAP))
            .apply()
    }

    /** (E-Mail, Passwort) oder null, wenn nicht angemeldet (oder z. B. nach Gerätewechsel nicht lesbar). */
    fun load(): Pair<String, String>? = try {
        val iv = prefs.getString("iv", null)
        val data = prefs.getString("data", null)
        if (iv == null || data == null) null
        else {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            val text = String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8)
            text.substringBefore('\n') to text.substringAfter('\n')
        }
    } catch (e: Exception) {
        clear()
        null
    }

    fun email(): String? = load()?.first

    var listUuid: String?
        get() = prefs.getString("list", null)
        set(v) = prefs.edit().putString("list", v).apply()

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    private companion object {
        const val ALIAS = "bring-login"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
