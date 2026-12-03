package app.shopping.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Google Keep through keep_bridge.py (or the mock bridge in the mock variant). */
class KeepBackend(
    context: Context,
    private val prefs: Prefs,
    private val bridge: PythonBridge,
) : Backend {
    override val provider = Provider.KEEP
    private val app = context.applicationContext

    /** Resolved off the main thread: noBackupFilesDir touches the disk. */
    private suspend fun statePath() = withContext(Dispatchers.IO) {
        File(app.noBackupFilesDir, "keep_state.json").absolutePath
    }

    private suspend fun androidId() = withContext(Dispatchers.IO) { prefs.androidId }

    suspend fun exchange(email: String, oauthToken: String): String =
        bridge.call("exchange", email, oauthToken, androidId()).getString("master_token")

    suspend fun masterLogin(email: String, password: String): String =
        bridge.call("master_login", email, password, androidId()).getString("master_token")

    override suspend fun resume(): Boolean {
        val email = prefs.keepEmail ?: throw BackendException(ErrorCode.AUTH, "Not signed in")
        val token = prefs.keepToken ?: throw BackendException(ErrorCode.AUTH, "Not signed in")
        return bridge.call("login", email, token, androidId(), statePath()).optBoolean("offline")
    }

    override suspend fun sync(activeListId: String?) {
        bridge.call("sync")
    }

    override suspend fun lists(): List<ShopList> {
        val arr = bridge.call("lists").getJSONArray("lists")
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ShopList(o.getString("id"), o.optString("title"), o.optBoolean("shared"))
        }
    }

    override suspend fun createList(title: String): ShopList {
        val o = bridge.call("create", title).getJSONObject("list")
        return ShopList(o.getString("id"), o.optString("title"), false)
    }

    override suspend fun items(listId: String): Pair<String, List<Item>> {
        val res = bridge.call("items", listId)
        val arr = res.getJSONArray("items")
        val items = (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
        return res.optString("title") to items
    }

    override suspend fun add(listId: String, text: String): Item =
        parse(bridge.call("add", listId, text).getJSONObject("item"))

    override suspend fun toggle(listId: String, itemId: String, checked: Boolean) {
        bridge.call("toggle", listId, itemId, checked)
    }

    override suspend fun delete(listId: String, itemId: String) {
        bridge.call("delete", listId, itemId)
    }

    override suspend fun signOut() {
        runCatching { bridge.call("logout") }
    }

    private fun parse(o: org.json.JSONObject) = Item(
        id = o.getString("id"),
        text = o.optString("text"),
        checked = o.optBoolean("checked"),
        // Keep shows higher sort values first.
        position = -o.optLong("sort"),
        updatedMs = o.optLong("updated"),
    )
}
