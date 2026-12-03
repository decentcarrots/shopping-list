package app.shopping

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.shopping.data.Backend
import app.shopping.data.BackendException
import app.shopping.data.ErrorCode
import app.shopping.data.Item
import app.shopping.data.KeepBackend
import app.shopping.data.Prefs
import app.shopping.data.Provider
import app.shopping.data.PythonBridge
import app.shopping.data.ShopList
import app.shopping.data.TodoistBackend
import app.shopping.ui.theme.Palette
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class Screen { LOADING, SETUP, KEEP_LOGIN, TODOIST_LOGIN, PICKER, MAIN }

data class ThemeState(val presetId: String = Palette.default.id, val customText: Long? = null) {
    val preset get() = Palette.byId(presetId)
    val background get() = preset.background
    val text get() = customText ?: preset.text
}

data class UiState(
    val screen: Screen = Screen.LOADING,
    val provider: Provider? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val lists: List<ShopList> = emptyList(),
    val listsLoading: Boolean = false,
    val listId: String? = null,
    val listTitle: String = "",
    val items: List<Item> = emptyList(),
    val itemsLoaded: Boolean = false,
    val tickTimes: Map<String, Long> = emptyMap(),
    val offline: Boolean = false,
    val theme: ThemeState = ThemeState(),
    val showCompleted: Boolean = false,
    val showSettings: Boolean = false,
    val keepEmail: String = "",
)

class MainViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(
        UiState(
            showCompleted = saved["showCompleted"] ?: false,
            showSettings = saved["showSettings"] ?: false,
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val prefsReady = CompletableDeferred<Prefs>()
    private val keepBridge = PythonBridge(app, BackendFactory.KEEP_MODULE)
    private var backend: Backend? = null
    private var resumed = false

    /** All backend work runs one at a time. */
    private val work = Mutex()
    private val pendingOps = AtomicInteger(0)

    /** Placeholder ids of just-added items mapped to their real ids, and back. */
    private val tempToReal = ConcurrentHashMap<String, String>()
    private val realToTemp = ConcurrentHashMap<String, String>()
    private fun rid(id: String) = tempToReal[id] ?: id
    private fun withKeys(items: List<Item>) = items.map { it.copy(key = realToTemp[it.id] ?: it.id) }

    init {
        viewModelScope.launch {
            val prefs = withContext(Dispatchers.IO) { Prefs(app) }
            val theme = ThemeState(prefs.themePreset ?: Palette.default.id, prefs.themeCustomText)
            _state.update {
                it.copy(theme = theme, tickTimes = prefs.tickTimes(), keepEmail = prefs.keepEmail.orEmpty())
            }
            prefsReady.complete(prefs)
            start(prefs.provider)
        }
    }

    private suspend fun prefs() = prefsReady.await()

    private suspend fun backendFor(p: Provider): Backend {
        val prefs = prefs()
        backend?.takeIf { it.provider == p }?.let { return it }
        val b = when (p) {
            Provider.KEEP -> KeepBackend(getApplication(), prefs, keepBridge)
            Provider.TODOIST -> TodoistBackend(prefs, BackendFactory.todoistApi(prefs.todoistToken.orEmpty()))
        }
        backend = b
        resumed = false
        return b
    }

    // ------------------------------------------------------------ navigation

    private suspend fun start(provider: Provider?) {
        val prefs = prefs()
        if (provider == null) {
            _state.update { it.copy(screen = Screen.SETUP, provider = null) }
            return
        }
        _state.update { it.copy(provider = provider) }
        if (!prefs.hasToken(provider)) {
            _state.update { it.copy(screen = loginScreen(provider)) }
            return
        }
        val listId = prefs.listId(provider)
        // Open straight into the saved list from cache, then resume in the background.
        if (listId != null) {
            _state.update {
                it.copy(screen = Screen.MAIN, listId = listId, listTitle = prefs.listTitle(provider).orEmpty(),
                    items = emptyList(), itemsLoaded = false)
            }
        } else {
            _state.update { it.copy(screen = Screen.PICKER, listsLoading = true) }
        }
        resumeSession(provider)
    }

    private fun loginScreen(p: Provider) = if (p == Provider.KEEP) Screen.KEEP_LOGIN else Screen.TODOIST_LOGIN

    private suspend fun resumeSession(provider: Provider) {
        val b = backendFor(provider)
        _state.update { it.copy(busy = true) }
        try {
            val offline = work.withLock { if (resumed) _state.value.offline else b.resume() }
            resumed = true
            _state.update { it.copy(offline = offline, busy = false) }
            afterResume()
        } catch (e: BackendException) {
            _state.update { it.copy(busy = false) }
            if (e.code == ErrorCode.NETWORK) {
                _state.update { it.copy(offline = true, listsLoading = false) }
                afterResume()
            } else {
                handle(e)
            }
        }
    }

    private suspend fun afterResume() {
        val s = _state.value
        if (s.screen == Screen.MAIN && s.listId != null) refreshItems() else if (s.screen == Screen.PICKER) loadLists()
    }

    fun chooseProvider(p: Provider) = viewModelScope.launch {
        val prefs = prefs()
        prefs.provider = p
        backend = null
        _state.update {
            it.copy(provider = p, message = null, listId = null, items = emptyList(), lists = emptyList(),
                showSettings = false, showCompleted = false, offline = false)
        }
        saveOverlays()
        start(p)
    }

    fun switchProvider() {
        _state.update { it.copy(screen = Screen.SETUP, showSettings = false, showCompleted = false, message = null) }
        saveOverlays()
    }

    fun openLists() = viewModelScope.launch {
        _state.update { it.copy(screen = Screen.PICKER, showSettings = false, showCompleted = false, message = null) }
        saveOverlays()
        loadLists()
    }

    fun showCompleted(show: Boolean) {
        _state.update { it.copy(showCompleted = show) }
        saveOverlays()
    }

    fun showSettings(show: Boolean) {
        _state.update { it.copy(showSettings = show) }
        saveOverlays()
    }

    private fun saveOverlays() {
        saved["showCompleted"] = _state.value.showCompleted
        saved["showSettings"] = _state.value.showSettings
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    // ------------------------------------------------------------ sign-in

    fun keepSignIn(email: String, oauthToken: String?, password: String?) = viewModelScope.launch {
        val prefs = prefs()
        val b = backendFor(Provider.KEEP) as KeepBackend
        _state.update { it.copy(busy = true, message = null, keepEmail = email) }
        try {
            val master = work.withLock {
                if (oauthToken != null) b.exchange(email, oauthToken) else b.masterLogin(email, password.orEmpty())
            }
            prefs.keepEmail = email
            prefs.keepToken = master
            prefs.provider = Provider.KEEP
            _state.update { it.copy(busy = false) }
            start(Provider.KEEP)
        } catch (e: BackendException) {
            _state.update { it.copy(busy = false, message = signInMessage(e)) }
        }
    }

    fun todoistSignIn(token: String) = viewModelScope.launch {
        val prefs = prefs()
        prefs.todoistToken = token.trim()
        prefs.provider = Provider.TODOIST
        backend = null
        val b = backendFor(Provider.TODOIST)
        _state.update { it.copy(busy = true, message = null) }
        try {
            work.withLock { b.resume() }.let { offline ->
                if (offline) throw BackendException(ErrorCode.NETWORK, "No connection to Todoist")
            }
            resumed = true
            _state.update { it.copy(busy = false) }
            start(Provider.TODOIST)
        } catch (e: BackendException) {
            prefs.clearToken(Provider.TODOIST)
            backend = null
            _state.update { it.copy(busy = false, message = signInMessage(e)) }
        }
    }

    private fun signInMessage(e: BackendException) = when (e.code) {
        ErrorCode.NETWORK -> "No connection. Check your network and try again."
        ErrorCode.AUTH -> e.message ?: "Sign-in failed"
        else -> "Something went wrong: ${e.message}"
    }

    fun signOut() = viewModelScope.launch {
        val prefs = prefs()
        val p = _state.value.provider ?: return@launch
        work.withLock { backend?.signOut() }
        prefs.clearToken(p)
        prefs.setList(p, null, null)
        backend = null
        _state.update {
            it.copy(screen = loginScreen(p), listId = null, items = emptyList(), lists = emptyList(),
                showSettings = false, showCompleted = false, offline = false, message = null)
        }
        saveOverlays()
    }

    // ------------------------------------------------------------ lists

    fun loadLists() = viewModelScope.launch {
        val p = _state.value.provider ?: return@launch
        val b = backendFor(p)
        _state.update { it.copy(listsLoading = true) }
        try {
            val lists = work.withLock {
                if (resumed) runCatching { b.sync(null) }.onFailure { markOffline(it) }.onSuccess { markOnline() }
                b.lists()
            }
            _state.update { it.copy(lists = lists, listsLoading = false) }
        } catch (e: BackendException) {
            _state.update { it.copy(listsLoading = false) }
            handle(e)
        }
    }

    fun selectList(l: ShopList) = viewModelScope.launch {
        val p = _state.value.provider ?: return@launch
        prefs().setList(p, l.id, l.title)
        _state.update {
            it.copy(screen = Screen.MAIN, listId = l.id, listTitle = l.title, items = emptyList(),
                itemsLoaded = false, message = null)
        }
        refreshItems()
        syncNow()
    }

    fun createList(title: String) = viewModelScope.launch {
        val t = title.trim()
        if (t.isEmpty()) return@launch
        val p = _state.value.provider ?: return@launch
        try {
            val l = work.withLock { backendFor(p).createList(t) }
            selectList(l)
        } catch (e: BackendException) {
            handle(e)
        }
    }

    // ------------------------------------------------------------ items

    private suspend fun refreshItems() {
        val s = _state.value
        val id = s.listId ?: return
        val p = s.provider ?: return
        try {
            val (title, items) = work.withLock { backendFor(p).items(id) }
            if (pendingOps.get() > 0 || _state.value.listId != id) return
            _state.update {
                it.copy(items = withKeys(items), itemsLoaded = true, listTitle = title.ifEmpty { it.listTitle })
            }
            if (title.isNotEmpty() && title != s.listTitle) prefs().setList(p, id, title)
        } catch (e: BackendException) {
            handle(e)
        }
    }

    /** One sync round: push local changes, pull, refresh. Called every 7 s while visible. */
    fun syncNow() = viewModelScope.launch { syncOnce() }

    suspend fun syncOnce() {
        val s = _state.value
        val p = s.provider ?: return
        if (s.screen != Screen.MAIN && s.screen != Screen.PICKER) return
        val b = backendFor(p)
        try {
            work.withLock {
                if (!resumed) {
                    val offline = b.resume()
                    resumed = true
                    if (offline) throw BackendException(ErrorCode.NETWORK, "offline")
                }
                b.sync(_state.value.listId.takeIf { _state.value.screen == Screen.MAIN })
            }
            markOnline()
        } catch (e: BackendException) {
            if (e.code == ErrorCode.NETWORK) markOffline(e) else handle(e)
        }
        when (_state.value.screen) {
            Screen.MAIN -> refreshItems()
            Screen.PICKER -> runCatching { work.withLock { b.lists() } }
                .onSuccess { l -> _state.update { it.copy(lists = l, listsLoading = false) } }
            else -> Unit
        }
    }

    private fun markOffline(t: Throwable) {
        if (t is BackendException && t.code != ErrorCode.NETWORK) return
        _state.update { it.copy(offline = true) }
    }

    private fun markOnline() = _state.update { it.copy(offline = false) }

    private fun mutate(local: (List<Item>) -> List<Item>, op: suspend (Backend, String) -> Unit) {
        val s = _state.value
        val id = s.listId ?: return
        val p = s.provider ?: return
        _state.update { it.copy(items = local(it.items)) }
        pendingOps.incrementAndGet()
        viewModelScope.launch {
            try {
                work.withLock { op(backendFor(p), id) }
            } catch (e: BackendException) {
                handle(e)
            } finally {
                pendingOps.decrementAndGet()
            }
            syncOnce()
        }
    }

    fun add(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val tempId = "pending-" + System.nanoTime()
        val pos = (_state.value.items.maxOfOrNull { it.position } ?: 0L) + 1
        val temp = Item(tempId, t, false, pos, System.currentTimeMillis())
        mutate({ it + temp }) { b, listId ->
            val real = b.add(listId, t)
            tempToReal[tempId] = real.id
            realToTemp[real.id] = tempId
            // Swap the placeholder for the real item, keeping its place and UI key.
            _state.update { st ->
                st.copy(items = st.items.map {
                    if (it.id == tempId) real.copy(position = pos, key = tempId, checked = it.checked) else it
                })
            }
            // Ticked or deleted before the add reached the backend: replay on the real id.
            val now = _state.value.items.firstOrNull { it.id == real.id }
            if (now == null) b.delete(listId, real.id) else if (now.checked) b.toggle(listId, real.id, true)
        }
    }

    fun setChecked(itemId: String, checked: Boolean) {
        val now = System.currentTimeMillis()
        if (checked) {
            _state.update { it.copy(tickTimes = it.tickTimes + (itemId to now)) }
            viewModelScope.launch(Dispatchers.IO) { prefs().putTickTime(itemId, now) }
        }
        mutate({ list -> list.map { if (it.id == itemId) it.copy(checked = checked, updatedMs = now) else it } }) { b, listId ->
            if (!rid(itemId).startsWith("pending-")) b.toggle(listId, rid(itemId), checked)
        }
    }

    fun delete(itemId: String) {
        mutate({ list -> list.filterNot { it.id == itemId } }) { b, listId ->
            if (!rid(itemId).startsWith("pending-")) b.delete(listId, rid(itemId))
        }
    }

    // ------------------------------------------------------------ theme

    fun setPreset(id: String) = viewModelScope.launch {
        val preset = Palette.byId(id)
        val custom = _state.value.theme.customText?.takeIf { it in Palette.swatchesFor(preset.background) }
        _state.update { it.copy(theme = ThemeState(preset.id, custom)) }
        prefs().themePreset = preset.id
        prefs().themeCustomText = custom
    }

    fun setCustomText(argb: Long?) = viewModelScope.launch {
        _state.update { it.copy(theme = it.theme.copy(customText = argb)) }
        prefs().themeCustomText = argb
    }

    // ------------------------------------------------------------ errors

    private suspend fun handle(e: BackendException) {
        val p = _state.value.provider
        when (e.code) {
            ErrorCode.NETWORK -> markOffline(e)
            ErrorCode.AUTH -> {
                if (p != null) {
                    prefs().clearToken(p)
                    backend?.signOut()
                }
                backend = null
                _state.update {
                    it.copy(screen = if (p != null) loginScreen(p) else Screen.SETUP, showSettings = false,
                        showCompleted = false, message = "Your sign-in has expired. Please sign in again.")
                }
                saveOverlays()
            }
            ErrorCode.MISSING -> {
                if (p != null) prefs().setList(p, null, null)
                _state.update {
                    it.copy(screen = Screen.PICKER, listId = null, items = emptyList(), showCompleted = false,
                        showSettings = false, message = "That list no longer exists. Pick another one.")
                }
                saveOverlays()
                loadLists()
            }
            ErrorCode.ERROR -> _state.update { it.copy(message = e.message ?: "Something went wrong") }
        }
    }

    suspend fun applyTestControls(extras: Bundle?) = BackendFactory.applyTestControls(extras, keepBridge)
}
