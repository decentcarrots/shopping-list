package app.shopping.data

enum class Provider(val label: String) {
    KEEP("Google Keep"),
    TODOIST("Todoist"),
}

data class ShopList(
    val id: String,
    val title: String,
    val shared: Boolean = false,
)

/**
 * A list item, provider-neutral.
 * [position]: smaller comes first among unchecked items.
 * [updatedMs]: provider's last-updated / completed time, 0 if unknown.
 */
data class Item(
    val id: String,
    val text: String,
    val checked: Boolean,
    val position: Long,
    val updatedMs: Long,
    /** Stable UI key: stays the same when a just-added item gets its real id. */
    val key: String = id,
)

enum class ErrorCode { AUTH, NETWORK, MISSING, ERROR }

class BackendException(val code: ErrorCode, message: String) : Exception(message)

/**
 * One interface for Google Keep and Todoist so screens never depend on the provider.
 * Mutations apply locally first and never need the network; [sync] pushes and pulls,
 * and throws [BackendException] with [ErrorCode.NETWORK] when offline.
 */
interface Backend {
    val provider: Provider

    /** Restores the session from stored credentials. Returns true if it is offline. */
    suspend fun resume(): Boolean

    suspend fun sync(activeListId: String?)
    suspend fun lists(): List<ShopList>
    suspend fun createList(title: String): ShopList

    /** Returns the list title and items from local state; throws MISSING if the list is gone. */
    suspend fun items(listId: String): Pair<String, List<Item>>
    suspend fun add(listId: String, text: String): Item
    suspend fun toggle(listId: String, itemId: String, checked: Boolean)
    suspend fun delete(listId: String, itemId: String)

    /** Forgets local session state (tokens are cleared by the caller). */
    suspend fun signOut()
}
