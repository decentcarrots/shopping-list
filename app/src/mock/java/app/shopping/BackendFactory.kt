package app.shopping

import android.os.Bundle
import app.shopping.data.PythonBridge
import app.shopping.data.TodoistApi

/**
 * Mock variant (debug only): fake in-memory Keep bridge and fake Todoist API.
 * Test controls come from launch-intent extras, e.g.
 *   adb shell am start -n app.shopping.mock/app.shopping.MainActivity \
 *     --ef mock_fail_rate 0 --ez mock_offline true --ez mock_reset true
 *   --es mock_remove_list "Camping trip"   (simulate a deleted shared list)
 */
object BackendFactory {
    const val IS_MOCK = true
    const val KEEP_MODULE = "mock_keep_bridge"

    fun todoistApi(token: String): TodoistApi = FakeTodoistApi.also { it.token = token }

    suspend fun applyTestControls(extras: Bundle?, keepBridge: PythonBridge) {
        if (extras == null) return
        val known = listOf("mock_fail_rate", "mock_offline", "mock_reset", "mock_remove_list")
        if (known.none { extras.containsKey(it) }) return
        val rate = extras.getFloat("mock_fail_rate", 0.1f)
        val offline = extras.getBoolean("mock_offline", false)
        val reset = extras.getBoolean("mock_reset", false)
        FakeTodoistApi.configure(rate.toDouble(), offline, reset)
        runCatching { keepBridge.call("configure", rate.toDouble(), offline, reset) }
        extras.getString("mock_remove_list")?.let { title ->
            FakeTodoistApi.removeProjectNamed(title)
            runCatching {
                val arr = keepBridge.call("lists").getJSONArray("lists")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.optString("title") == title) keepBridge.call("remove_list", o.getString("id"))
                }
            }
        }
    }
}
