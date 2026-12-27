package com.mmetem55.vardimi.data

import android.app.backup.BackupManager
import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.mmetem55.vardimi.Native
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted on-device key-value store backed by the native Rust vault
 * (ChaCha20 + HMAC-SHA256 Encrypt-then-MAC) and an Android Keystore AES-256-GCM
 * key wrapper. Stored in `vardimi_vault.xml` (included in Android Auto Backup).
 *
 * If a backup is restored on a different device where the original hardware-bound
 * Keystore key is unavailable, reads safely return null instead of crashing.
 */
object SecureStore {
    private const val PREF_NAME = "vardimi_vault"
    private const val KEY_ALIAS = "vardimi_vault_wrap_v1"
    private const val KEY_WRAPPED_MASTER = "__mk__"
    private const val KEY_WRAPPED_IV = "__iv__"

    private val rng = SecureRandom()
    private var prefs: SharedPreferences? = null
    private var appCtx: Context? = null
    @Volatile private var masterKey: ByteArray? = null

    fun init(ctx: Context) {
        val c = ctx.applicationContext
        appCtx = c
        prefs = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        masterKey = runCatching { loadOrCreateMasterKey() }.getOrNull()
    }

    private fun getOrCreateWrapKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(spec)
        }.generateKey()
    }

    private fun loadOrCreateMasterKey(): ByteArray {
        val p = prefs ?: error("SecureStore not initialized")
        val wrapKey = getOrCreateWrapKey()
        val encB64 = p.getString(KEY_WRAPPED_MASTER, null)
        val ivB64 = p.getString(KEY_WRAPPED_IV, null)
        if (!encB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            val dec = runCatching {
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, wrapKey, GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP)))
                c.doFinal(Base64.decode(encB64, Base64.NO_WRAP))
            }.getOrNull()
            if (dec != null && dec.size == 32) return dec
        }
        val fresh = ByteArray(32).also { rng.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey)
        val wrapped = cipher.doFinal(fresh)
        p.edit()
            .putString(KEY_WRAPPED_MASTER, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(KEY_WRAPPED_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
        appCtx?.let { runCatching { BackupManager.dataChanged(it.packageName) } }
        return fresh
    }

    fun putBytes(key: String, plain: ByteArray): Boolean {
        val p = prefs ?: return false
        val mk = masterKey ?: return false
        val nonce = ByteArray(12).also { rng.nextBytes(it) }
        val sealed = runCatching { Native.vaultSeal(mk, nonce, plain) }.getOrNull() ?: return false
        p.edit().putString(key, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
        appCtx?.let { runCatching { BackupManager.dataChanged(it.packageName) } }
        return true
    }

    fun getBytes(key: String): ByteArray? {
        val p = prefs ?: return null
        val mk = masterKey ?: return null
        val b64 = p.getString(key, null) ?: return null
        val sealed = runCatching { Base64.decode(b64, Base64.NO_WRAP) }.getOrNull() ?: return null
        return runCatching { Native.vaultOpen(mk, sealed) }.getOrNull()
    }

    fun putString(key: String, value: String): Boolean = putBytes(key, value.toByteArray(Charsets.UTF_8))

    fun getString(key: String): String? = getBytes(key)?.toString(Charsets.UTF_8)

    fun remove(key: String) {
        prefs?.edit()?.remove(key)?.apply()
        appCtx?.let { runCatching { BackupManager.dataChanged(it.packageName) } }
    }
}
