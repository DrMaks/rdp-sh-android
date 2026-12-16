package sh.rdp.android.data.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.KeyStore

class SecurePrefs(context: Context) {

    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences by lazy {
        createPrefs(appContext)
    }

    private fun buildEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun createPrefs(context: Context): SharedPreferences {
        // Ensure no legacy unencrypted fallback file remains on disk.
        wipeLegacyPlaintextPrefs(context)
        return try {
            buildEncryptedPrefs(context)
        } catch (_: Throwable) {
            // Recover once from corrupted Keystore / AEADBadTagException by wiping
            // the corrupted encrypted prefs file and master key alias (forcing re-auth).
            runCatching { context.deleteSharedPreferences(FILE_NAME) }
            runCatching {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                if (keyStore.containsAlias(MasterKey.DEFAULT_MASTER_KEY_ALIAS)) {
                    keyStore.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
                }
            }
            try {
                buildEncryptedPrefs(context)
            } catch (retryError: Throwable) {
                throw IllegalStateException(
                    "Unable to initialize encrypted credential storage.",
                    retryError
                )
            }
        }
    }

    private fun wipeLegacyPlaintextPrefs(context: Context) {
        runCatching {
            context.getSharedPreferences(LEGACY_FALLBACK_FILE_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
        runCatching { context.deleteSharedPreferences(LEGACY_FALLBACK_FILE_NAME) }
    }

    var apiKey: String?
        get() = prefs.getString(KEY_API_KEY, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_API_KEY) else putString(KEY_API_KEY, value.trim())
            }.apply()
        }

    fun saveApiKey(key: String) {
        val trimmed = key.trim()
        prefs.edit().apply {
            putBoolean(KEY_DEMO_MODE, false)
            if (trimmed.isBlank()) remove(KEY_API_KEY) else putString(KEY_API_KEY, trimmed)
        }.apply()
    }

    var isDemoMode: Boolean
        get() = prefs.getBoolean(KEY_DEMO_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_DEMO_MODE, value).apply()

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS, true)
        set(value) = prefs.edit().putBoolean(KEY_HAPTICS, value).apply()

    var confirmDangerActions: Boolean
        get() = prefs.getBoolean(KEY_CONFIRM_DANGER, true)
        set(value) = prefs.edit().putBoolean(KEY_CONFIRM_DANGER, value).apply()

    var autoRefreshEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_REFRESH, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_REFRESH, value).apply()

    val isAuthenticated: Boolean
        get() = isDemoMode || !apiKey.isNullOrBlank()

    fun maskedApiKey(): String {
        val key = apiKey ?: return "Not configured"
        return when {
            key.length <= 12 -> "••••••••"
            key.length <= 16 -> "••••••••${key.takeLast(4)}"
            else -> "${key.take(4)}••••••••${key.takeLast(4)}"
        }
    }

    fun clearAuth() {
        prefs.edit()
            .remove(KEY_API_KEY)
            .putBoolean(KEY_DEMO_MODE, false)
            .apply()
        wipeLegacyPlaintextPrefs(appContext)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val FILE_NAME = "rdp_sh_secure_prefs"
        private const val LEGACY_FALLBACK_FILE_NAME = "rdp_sh_prefs"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_DEMO_MODE = "demo_mode"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_CONFIRM_DANGER = "confirm_danger"
        private const val KEY_AUTO_REFRESH = "auto_refresh"
    }
}
