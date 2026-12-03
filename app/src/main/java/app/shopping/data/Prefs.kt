package app.shopping.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject
import java.security.SecureRandom

/**
 * All secrets and settings, stored in EncryptedSharedPreferences.
 * Construct off the main thread: key setup touches the keystore and disk.
 * Token values are never logged.
 */
class Prefs(context: Context) {
    private val sp: SharedPreferences = open(context.applicationContext)

    private fun open(ctx: Context): SharedPreferences {
        fun create(): SharedPreferences {
            val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            return EncryptedSharedPreferences.create(
                ctx, FILE, key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
        return try {
            create()
        } catch (e: Exception) {
            // Keystore entry lost (e.g. restored backup): start again rather than crash.
            ctx.deleteSharedPreferences(FILE)
            create()
        }
    }

    var provider: Provider?
        get() = sp.getString("provider", null)?.let { runCatching { Provider.valueOf(it) }.getOrNull() }
        set(v) = sp.edit().putString("provider", v?.name).apply()

    var keepEmail: String?
        get() = sp.getString("keep_email", null)
        set(v) = sp.edit().putString("keep_email", v).apply()

    var keepToken: String?
        get() = sp.getString("keep_token", null)
        set(v) = sp.edit().putString("keep_token", v).apply()

    var todoistToken: String?
        get() = sp.getString("todoist_token", null)
        set(v) = sp.edit().putString("todoist_token", v).apply()

    /** Random 16-hex-digit device id for Google auth, generated once. Call off the main thread. */
    val androidId: String
        @Synchronized get() {
            sp.getString("android_id", null)?.let { return it }
            val bytes = ByteArray(8).also { SecureRandom().nextBytes(it) }
            val id = bytes.joinToString("") { "%02x".format(it) }
            sp.edit().putString("android_id", id).commit()
            return id
        }

    fun hasToken(p: Provider): Boolean = when (p) {
        Provider.KEEP -> !keepToken.isNullOrEmpty() && !keepEmail.isNullOrEmpty()
        Provider.TODOIST -> !todoistToken.isNullOrEmpty()
    }

    fun clearToken(p: Provider) {
        when (p) {
            Provider.KEEP -> sp.edit().remove("keep_token").apply()
            Provider.TODOIST -> sp.edit().remove("todoist_token").apply()
        }
    }

    fun listId(p: Provider): String? = sp.getString("list_id_${p.name}", null)
    fun listTitle(p: Provider): String? = sp.getString("list_title_${p.name}", null)
    fun setList(p: Provider, id: String?, title: String?) {
        sp.edit().putString("list_id_${p.name}", id).putString("list_title_${p.name}", title).apply()
    }

    var themePreset: String?
        get() = sp.getString("theme_preset", null)
        set(v) = sp.edit().putString("theme_preset", v).apply()

    /** Custom text colour as ARGB, or null for the preset's own text colour. */
    var themeCustomText: Long?
        get() = if (sp.contains("theme_custom_text")) sp.getLong("theme_custom_text", 0) else null
        set(v) = if (v == null) sp.edit().remove("theme_custom_text").apply()
        else sp.edit().putLong("theme_custom_text", v).apply()

    fun tickTimes(): Map<String, Long> {
        val raw = sp.getString("tick_times", null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.getLong(it) }
        }.getOrDefault(emptyMap())
    }

    fun putTickTime(itemId: String, ms: Long) {
        val m = tickTimes().toMutableMap()
        m[itemId] = ms
        // Keep the newest 500 to bound storage.
        val trimmed = m.entries.sortedByDescending { it.value }.take(500)
        sp.edit().putString("tick_times", JSONObject(trimmed.associate { it.key to it.value }).toString()).apply()
    }

    var todoistState: String?
        get() = sp.getString("todoist_state", null)
        set(v) = sp.edit().putString("todoist_state", v).apply()

    companion object {
        private const val FILE = "shopping_secure"
    }
}
