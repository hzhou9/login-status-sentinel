package com.insuranceai.loginsentinel.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class PreferencesManager(context: Context) {

    private val sharedPreferences: SharedPreferences = createPreferences(context.applicationContext)

    fun getEndpointUrl(): String = sharedPreferences.getString(KEY_ENDPOINT_URL, DEFAULT_ENDPOINT) ?: DEFAULT_ENDPOINT

    fun setEndpointUrl(url: String) {
        sharedPreferences.edit().putString(KEY_ENDPOINT_URL, url).apply()
    }

    fun getAlarmSoundUri(): Uri? = sharedPreferences.getString(KEY_ALARM_URI, null)?.takeIf { it.isNotBlank() }?.let(Uri::parse)

    fun setAlarmSoundUri(uri: Uri?) {
        sharedPreferences.edit().putString(KEY_ALARM_URI, uri?.toString()).apply()
    }

    private fun createPreferences(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (error: Exception) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://wc.policyagentai.com/login-status"
        private const val PREFS_NAME = "login_status_sentinel_prefs"
        private const val KEY_ENDPOINT_URL = "endpoint_url"
        private const val KEY_ALARM_URI = "alarm_uri"
    }
}
