package app.shopping

import app.shopping.data.BackendException
import app.shopping.data.ErrorCode
import app.shopping.data.TProject
import app.shopping.data.TTask
import app.shopping.data.TodoistApi
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.random.Random

/** In-memory Todoist for the mock variant: latency, occasional failures, sample data. */
object FakeTodoistApi : TodoistApi {
    @Volatile var token: String = ""
    @Volatile private var failureRate = 0.1
    @Volatile private var forcedOffline = false

    private data class P(val id: String, var name: String, val shared: Boolean)
    private data class T(val id: String, val projectId: String, var content: String, var checked: Boolean,
                         val order: Long, var updated: Long)

    private val projects = mutableListOf<P>()
    private val tasks = mutableListOf<T>()

    init { seed() }

    @Synchronized
    private fun seed() {
        projects.clear(); tasks.clear()
        val now = System.currentTimeMillis()
        fun p(name: String, shared: Boolean, items: List<Pair<String, Boolean>>) {
            val pid = "tp-" + UUID.randomUUID().toString().take(8)
            projects += P(pid, name, shared)
            items.forEachIndexed { i, (c, done) ->
                tasks += T("tt-" + UUID.randomUUID().toString().take(10), pid, c, done, i.toLong() + 1, now - (i + 1) * 90_000L)
            }
        }
        p("Inbox", false, listOf("Call the plumber" to false))
        p("Weekly shop", true, listOf(
            "Oat milk" to false, "Sourdough" to false, "Apples" to false, "Pasta" to false,
            "Olive oil" to true, "Rice" to true,
        ))
        p("Hardware store", false, listOf("Screws 4x30" to false, "Sandpaper" to false))
    }

    fun configure(rate: Double, offline: Boolean, reset: Boolean) {
        failureRate = rate
        forcedOffline = offline
        if (reset) seed()
    }

    @Synchronized
    fun removeProjectNamed(name: String) {
        val ids = projects.filter { it.name == name }.map { it.id }.toSet()
        projects.removeAll { it.id in ids }
        tasks.removeAll { it.projectId in ids }
    }

    private suspend fun net() {
        delay(Random.nextLong(120, 450))
        if (forcedOffline || Random.nextDouble() < failureRate) {
            throw BackendException(ErrorCode.NETWORK, "No connection to Todoist")
        }
        if (token.isBlank() || token == "bad") throw BackendException(ErrorCode.AUTH, "Todoist token rejected")
    }

    override suspend fun projects(): List<TProject> {
        net(); synchronized(this) { return projects.map { TProject(it.id, it.name, it.shared) } }
    }

    override suspend fun projectExists(id: String): Boolean {
        net(); synchronized(this) { return projects.any { it.id == id } }
    }

    override suspend fun createProject(name: String): TProject {
        net()
        synchronized(this) {
            val p = P("tp-" + UUID.randomUUID().toString().take(8), name, false)
            projects += p
            return TProject(p.id, p.name, false)
        }
    }

    override suspend fun activeTasks(projectId: String): List<TTask> {
        net()
        synchronized(this) {
            return tasks.filter { it.projectId == projectId && !it.checked }
                .map { TTask(it.id, it.content, false, it.order, it.updated) }
        }
    }

    override suspend fun completedTasks(projectId: String, sinceMs: Long, untilMs: Long): List<TTask> {
        net()
        synchronized(this) {
            return tasks.filter { it.projectId == projectId && it.checked && it.updated in sinceMs until untilMs }
                .map { TTask(it.id, it.content, true, it.order, it.updated) }
        }
    }

    override suspend fun createTask(projectId: String, content: String): TTask {
        net()
        synchronized(this) {
            if (projects.none { it.id == projectId }) throw BackendException(ErrorCode.MISSING, "Not found")
            val order = (tasks.filter { it.projectId == projectId }.maxOfOrNull { it.order } ?: 0) + 1
            val t = T("tt-" + UUID.randomUUID().toString().take(10), projectId, content, false, order, System.currentTimeMillis())
            tasks += t
            return TTask(t.id, t.content, false, t.order, t.updated)
        }
    }

    private suspend fun setChecked(id: String, v: Boolean) {
        net()
        synchronized(this) {
            val t = tasks.firstOrNull { it.id == id } ?: throw BackendException(ErrorCode.MISSING, "Not found")
            t.checked = v
            t.updated = System.currentTimeMillis()
        }
    }

    override suspend fun close(taskId: String) = setChecked(taskId, true)
    override suspend fun reopen(taskId: String) = setChecked(taskId, false)

    override suspend fun deleteTask(taskId: String) {
        net()
        synchronized(this) {
            if (!tasks.removeAll { it.id == taskId }) throw BackendException(ErrorCode.MISSING, "Not found")
        }
    }
}
