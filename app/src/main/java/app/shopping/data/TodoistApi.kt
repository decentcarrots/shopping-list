package app.shopping.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant

data class TProject(val id: String, val name: String, val shared: Boolean)

data class TTask(
    val id: String,
    val content: String,
    val checked: Boolean,
    val childOrder: Long,
    val updatedMs: Long,
)

/** The Todoist calls the app needs. Throws [BackendException] on failure. */
interface TodoistApi {
    suspend fun projects(): List<TProject>
    suspend fun projectExists(id: String): Boolean
    suspend fun createProject(name: String): TProject
    suspend fun activeTasks(projectId: String): List<TTask>
    suspend fun completedTasks(projectId: String, sinceMs: Long, untilMs: Long): List<TTask>
    suspend fun createTask(projectId: String, content: String): TTask
    suspend fun close(taskId: String)
    suspend fun reopen(taskId: String)
    suspend fun deleteTask(taskId: String)
}

internal fun isoToMs(s: String?): Long {
    if (s.isNullOrEmpty() || s == "null") return 0L
    return runCatching { Instant.parse(s).toEpochMilli() }
        .recoverCatching { Instant.parse(if (s.endsWith("Z")) s else s + "Z").toEpochMilli() }
        .getOrDefault(0L)
}

internal fun parseTask(o: JSONObject, checkedOverride: Boolean? = null): TTask {
    val completed = isoToMs(o.optString("completed_at", ""))
    val checked = checkedOverride ?: o.optBoolean("checked", false)
    return TTask(
        id = o.getString("id"),
        content = o.optString("content"),
        checked = checked,
        childOrder = o.optLong("child_order"),
        updatedMs = if (checked && completed > 0) completed else isoToMs(o.optString("updated_at", "")),
    )
}

internal fun parseProject(o: JSONObject) = TProject(o.getString("id"), o.optString("name"), o.optBoolean("is_shared"))

/** Official Todoist API v1 over HTTPS with a personal API token. */
class HttpTodoistApi(private val token: String) : TodoistApi {
    private val base = "https://api.todoist.com/api/v1"

    private suspend fun request(method: String, path: String, body: JSONObject? = null): String? =
        withContext(Dispatchers.IO) {
            val conn = (URL(base + path).openConnection() as HttpURLConnection)
            try {
                conn.requestMethod = method
                conn.connectTimeout = 15_000
                conn.readTimeout = 20_000
                conn.setRequestProperty("Authorization", "Bearer $token")
                conn.setRequestProperty("Accept", "application/json")
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = conn.responseCode
                when {
                    code in 200..299 -> conn.inputStream.bufferedReader().use { it.readText() }.ifEmpty { null }
                    code == 401 || code == 403 -> throw BackendException(ErrorCode.AUTH, "Todoist token rejected")
                    code == 404 -> throw BackendException(ErrorCode.MISSING, "Not found in Todoist")
                    code == 429 || code >= 500 -> throw BackendException(ErrorCode.NETWORK, "Todoist unavailable ($code)")
                    else -> throw BackendException(ErrorCode.ERROR, "Todoist error $code")
                }
            } catch (e: IOException) {
                throw BackendException(ErrorCode.NETWORK, "No connection to Todoist")
            } finally {
                conn.disconnect()
            }
        }

    private suspend fun paged(path: String, key: String = "results"): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        var cursor: String? = null
        var pages = 0
        do {
            val sep = if (path.contains('?')) "&" else "?"
            val p = path + sep + "limit=200" + (cursor?.let { "&cursor=" + enc(it) } ?: "")
            val o = JSONObject(request("GET", p) ?: "{}")
            val arr: JSONArray = o.optJSONArray(key) ?: JSONArray()
            for (i in 0 until arr.length()) out += arr.getJSONObject(i)
            cursor = o.optString("next_cursor", "").takeIf { it.isNotEmpty() && it != "null" }
            pages++
        } while (cursor != null && pages < 20)
        return out
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    override suspend fun projects(): List<TProject> =
        paged("/projects")
            .filter { !it.optBoolean("is_archived") && !it.optBoolean("is_deleted") }
            .map(::parseProject)

    override suspend fun projectExists(id: String): Boolean = try {
        val o = JSONObject(request("GET", "/projects/${enc(id)}") ?: "{}")
        !o.optBoolean("is_deleted") && !o.optBoolean("is_archived")
    } catch (e: BackendException) {
        if (e.code == ErrorCode.MISSING) false else throw e
    }

    override suspend fun createProject(name: String): TProject =
        parseProject(JSONObject(request("POST", "/projects", JSONObject().put("name", name))!!))

    override suspend fun activeTasks(projectId: String): List<TTask> =
        paged("/tasks?project_id=${enc(projectId)}").map { parseTask(it) }

    override suspend fun completedTasks(projectId: String, sinceMs: Long, untilMs: Long): List<TTask> {
        val since = Instant.ofEpochSecond(sinceMs / 1000).toString()
        val until = Instant.ofEpochSecond(untilMs / 1000).toString()
        return paged(
            "/tasks/completed/by_completion_date?project_id=${enc(projectId)}&since=${enc(since)}&until=${enc(until)}",
            key = "items",
        ).map { parseTask(it, checkedOverride = true) }
    }

    override suspend fun createTask(projectId: String, content: String): TTask =
        parseTask(JSONObject(request("POST", "/tasks", JSONObject().put("content", content).put("project_id", projectId))!!))

    override suspend fun close(taskId: String) {
        request("POST", "/tasks/${enc(taskId)}/close")
    }

    override suspend fun reopen(taskId: String) {
        request("POST", "/tasks/${enc(taskId)}/reopen")
    }

    override suspend fun deleteTask(taskId: String) {
        request("DELETE", "/tasks/${enc(taskId)}")
    }
}
