package app.shopping.data

object Ordering {
    /** Unchecked items in list order. */
    fun unchecked(items: List<Item>): List<Item> =
        items.filter { !it.checked }.sortedWith(compareBy<Item> { it.position }.thenBy { it.id })

    /**
     * Checked items, newest ticked first. Uses the provider's updated time and falls back
     * to the locally stored tick time when the provider gives none (0).
     */
    fun completed(items: List<Item>, localTickMs: Map<String, Long>): List<Item> =
        items.filter { it.checked }
            .sortedWith(
                compareByDescending<Item> { tickTime(it, localTickMs) }
                    .thenBy { it.position }
                    .thenBy { it.id },
            )

    fun tickTime(item: Item, localTickMs: Map<String, Long>): Long =
        if (item.updatedMs > 0) item.updatedMs else localTickMs[item.id] ?: 0L
}
