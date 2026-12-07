package com.daytraderdesk.app.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores optional Alpaca Paper API keys inside Android's hardware-backed Keystore
 * (AES-256-GCM) so credentials never touch trader/config.json, git, or LLM cloud context.
 */
class SecureVault(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "daytrader_secure_vault",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var analysisOnlyMode: Boolean
        get() = prefs.getBoolean("analysis_only_mode", true)
        set(value) = prefs.edit().putBoolean("analysis_only_mode", value).apply()

    var paperOnlyLock: Boolean
        get() = prefs.getBoolean("paper_only_lock", true)
        set(value) = prefs.edit().putBoolean("paper_only_lock", value).apply()

    var alpacaKeyId: String
        get() = prefs.getString("alpaca_key_id", "") ?: ""
        set(value) = prefs.edit().putString("alpaca_key_id", value.trim()).apply()

    var alpacaSecretKey: String
        get() = prefs.getString("alpaca_secret_key", "") ?: ""
        set(value) = prefs.edit().putString("alpaca_secret_key", value.trim()).apply()

    fun clearCredentials() {
        prefs.edit()
            .remove("alpaca_key_id")
            .remove("alpaca_secret_key")
            .putBoolean("analysis_only_mode", true)
            .putBoolean("paper_only_lock", true)
            .apply()
    }
}
