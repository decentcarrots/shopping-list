package app.shopping.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Todoist backend. A Todoist list is a project; an item is a task.
 * Changes apply to a local cache and an ordered queue, which [sync] pushes to Todoist.
 * Local ids stay stable for the UI; [idMap] maps local ids to server ids once created.
 * Cache and queue are persisted (encrypted prefs) so they survive process death.
 */
class TodoistBackend(
    private val prefs: Prefs,
    private val api: TodoistApi,
    private val now: () -> Long = System::currentTimeMillis,
) : Backend {
    override val provider = Provider.TODOIST
    private val mutex = Mutex()

    private sealed class Op {
        data class CreateProject(val localId: String, val name: String) : Op()
        data class Add(val localId: String, val projectId: String, val content: String) : Op()
        data class Toggle(val itemId: String, val checked: Boolean) : Op()
        data class Delete(val itemId: String) : Op()
    }

    private var projects = mutableListOf<ShopList>()
    private val tasks = mutableMapOf<String, MutableList<Item>>()
    private val idMap = mutableMapOf<String, String>()
    private val queue = mutableListOf<Op>()
    private var loaded = false

    private fun server(id: String) = idMap[id] ?: id
    private fun local(serverId: String) = idMap.entries.firstOrNull { it.value == serverId }?.key ?: serverId
    private fun isPendingLocal(id: String) = id.startsWith(LOCAL) && !idMap.containsKey(id)

    override suspend fun resume(): Boolean = mutex.withLock {
        load()
        // Validate the token; offline is fine if we have a cache.
        try {
            projects = mergeProjects(api.projects())
            persist()
            false
        } catch (e: BackendException) {
            if (e.code == ErrorCode.NETWORK) true else throw e
        }
    }

    override suspend fun sync(activeListId: String?) = mutex.withLock {
        load()
        flush()
        projects = mergeProjects(api.projects())
        if (activeListId != null && !isPendingLocal(activeListId)) {
            val sid = server(activeListId)
            if (projects.none { it.id == activeListId } && !api.projectExists(sid)) {
                tasks.remove(activeListId)
                persist()
                throw BackendException(ErrorCode.MISSING, "List not found")
            }
            val active = api.activeTasks(sid)
            val until = now() + 60_000
            val done = api.completedTasks(sid, until - COMPLETED_WINDOW_MS, until)
            val fresh = (active + done).distinctBy { it.id }.map {
                Item(local(it.id), it.content, it.checked, it.childOrder, it.updatedMs)
            }
            // Keep any changes queued after the flush started (none while we hold the lock).
            tasks[activeListId] = fresh.toMutableList()
        }
        persist()
    }

    private suspend fun flush() {
        while (queue.isNotEmpty()) {
            val op = queue.first()
            try {
                when (op) {
                    is Op.CreateProject -> idMap[op.localId] = api.createProject(op.name).id
                    // Queue order guarantees a list created offline is created before its items.
                    is Op.Add -> idMap[op.localId] = api.createTask(server(op.projectId), op.content).id
                    is Op.Toggle -> if (!isPendingLocal(op.itemId)) {
                        if (op.checked) api.close(server(op.itemId)) else api.reopen(server(op.itemId))
                    }
                    is Op.Delete -> if (!isPendingLocal(op.itemId)) api.deleteTask(server(op.itemId))
                }
            } catch (e: BackendException) {
                // Item or project gone on the server: drop the op, keep going.
                if (e.code != ErrorCode.MISSING) {
                    persist()
                    throw e
                }
            }
            queue.removeAt(0)
            persist()
        }
    }

    private fun mergeProjects(remote: List<TProject>): MutableList<ShopList> {
        val out = remote.map { ShopList(local(it.id), it.name, it.shared) }.toMutableList()
        queue.filterIsInstance<Op.CreateProject>().forEach { out.add(0, ShopList(it.localId, it.name)) }
        return out
    }

    override suspend fun lists(): List<ShopList> = mutex.withLock { load(); projects.toList() }

    override suspend fun createList(title: String): ShopList = mutex.withLock {
        load()
        val id = LOCAL + UUID.randomUUID()
        queue += Op.CreateProject(id, title)
        val l = ShopList(id, title)
        projects.add(0, l)
        tasks[id] = mutableListOf()
        persist()
        l
    }

    override suspend fun items(listId: String): Pair<String, List<Item>> = mutex.withLock {
        load()
        val title = projects.firstOrNull { it.id == listId }?.title
        val list = tasks[listId]
        if (title == null && list == null) throw BackendException(ErrorCode.MISSING, "List not found")
        (title ?: prefs.listTitle(Provider.TODOIST) ?: "") to (list?.toList() ?: emptyList())
    }

    override suspend fun add(listId: String, text: String): Item = mutex.withLock {
        load()
        val list = tasks.getOrPut(listId) { mutableListOf() }
        val pos = (list.maxOfOrNull { it.position } ?: 0L) + 1
        val item = Item(LOCAL + UUID.randomUUID(), text, false, pos, now())
        list += item
        queue += Op.Add(item.id, listId, text)
        persist()
        item
    }

    override suspend fun toggle(listId: String, itemId: String, checked: Boolean) = mutex.withLock {
        load()
        tasks[listId]?.let { list ->
            val i = list.indexOfFirst { it.id == itemId }
            if (i >= 0) list[i] = list[i].copy(checked = checked, updatedMs = now())
        }
        queue += Op.Toggle(itemId, checked)
        persist()
    }

    override suspend fun delete(listId: String, itemId: String) = mutex.withLock {
        load()
        tasks[listId]?.removeAll { it.id == itemId }
        queue += Op.Delete(itemId)
        persist()
    }

    override suspend fun signOut() = mutex.withLock {
        projects.clear(); tasks.clear(); idMap.clear(); queue.clear()
        prefs.todoistState = null
        loaded = true
    }

    // ------------------------------------------------------------ persistence

    private fun load() {
        if (loaded) return
        loaded = true
        val raw = prefs.todoistState ?: return
        runCatching {
            val o = JSONObject(raw)
            projects = o.optJSONArray("projects").objects().map {
                ShopList(it.getString("id"), it.optString("title"), it.optBoolean("shared"))
            }.toMutableList()
            o.optJSONObject("tasks")?.let { t ->
                t.keys().forEach { k ->
                    tasks[k] = t.getJSONArray(k).objects().map {
                        Item(it.getString("id"), it.optString("text"), it.optBoolean("checked"),
                            it.optLong("position"), it.optLong("updated"))
                    }.toMutableList()
                }
            }
            o.optJSONObject("idMap")?.let { m -> m.keys().forEach { idMap[it] = m.getString(it) } }
            o.optJSONArray("queue").objects().forEach {
                queue += when (it.getString("t")) {
                    "cp" -> Op.CreateProject(it.getString("id"), it.getString("name"))
                    "add" -> Op.Add(it.getString("id"), it.getString("p"), it.getString("c"))
                    "tg" -> Op.Toggle(it.getString("id"), it.getBoolean("v"))
                    else -> Op.Delete(it.getString("id"))
                }
            }
        }
    }

    private fun persist() {
        val o = JSONObject()
        o.put("projects", JSONArray(projects.map {
            JSONObject().put("id", it.id).put("title", it.title).put("shared", it.shared)
        }))
        val t = JSONObject()
        tasks.forEach { (k, v) ->
            t.put(k, JSONArray(v.map {
                JSONObject().put("id", it.id).put("text", it.text).put("checked", it.checked)
                    .put("position", it.position).put("updated", it.updatedMs)
            }))
        }
        o.put("tasks", t)
        o.put("idMap", JSONObject(idMap as Map<*, *>))
        o.put("queue", JSONArray(queue.map {
            when (it) {
                is Op.CreateProject -> JSONObject().put("t", "cp").put("id", it.localId).put("name", it.name)
                is Op.Add -> JSONObject().put("t", "add").put("id", it.localId).put("p", it.projectId).put("c", it.content)
                is Op.Toggle -> JSONObject().put("t", "tg").put("id", it.itemId).put("v", it.checked)
                is Op.Delete -> JSONObject().put("t", "del").put("id", it.itemId)
            }
        }))
        prefs.todoistState = o.toString()
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    companion object {
        private const val LOCAL = "local-"
        private const val COMPLETED_WINDOW_MS = 89L * 24 * 60 * 60 * 1000
    }
}
