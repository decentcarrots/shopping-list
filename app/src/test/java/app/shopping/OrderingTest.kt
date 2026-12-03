package app.shopping

import app.shopping.data.Item
import app.shopping.data.Ordering
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderingTest {
    private fun item(id: String, checked: Boolean, pos: Long = 0, updated: Long = 0) =
        Item(id, id, checked, pos, updated)

    @Test fun uncheckedByPosition() {
        val items = listOf(item("c", false, 3), item("a", false, 1), item("x", true, 0), item("b", false, 2))
        assertEquals(listOf("a", "b", "c"), Ordering.unchecked(items).map { it.id })
    }

    @Test fun completedNewestFirst() {
        val items = listOf(item("old", true, updated = 100), item("new", true, updated = 300), item("mid", true, updated = 200))
        assertEquals(listOf("new", "mid", "old"), Ordering.completed(items, emptyMap()).map { it.id })
    }

    @Test fun completedFallsBackToLocalTickTime() {
        val items = listOf(item("server", true, updated = 200), item("local", true, updated = 0), item("none", true, updated = 0))
        val local = mapOf("local" to 500L)
        assertEquals(listOf("local", "server", "none"), Ordering.completed(items, local).map { it.id })
    }

    @Test fun providerTimeWinsOverLocal() {
        val items = listOf(item("a", true, updated = 100), item("b", true, updated = 200))
        assertEquals(listOf("b", "a"), Ordering.completed(items, mapOf("a" to 999L)).map { it.id })
    }

    @Test fun completedExcludesUnchecked() {
        val items = listOf(item("a", false, updated = 900), item("b", true, updated = 1))
        assertEquals(listOf("b"), Ordering.completed(items, emptyMap()).map { it.id })
    }

    @Test fun tiesAreStable() {
        val items = listOf(item("b", true, pos = 2, updated = 5), item("a", true, pos = 1, updated = 5))
        assertEquals(listOf("a", "b"), Ordering.completed(items, emptyMap()).map { it.id })
    }

    @Test fun keepSortMapsToDisplayOrder() {
        // Keep shows higher sort first; KeepBackend stores position = -sort.
        val items = listOf(item("low", false, pos = -10), item("high", false, pos = -30))
        assertEquals(listOf("high", "low"), Ordering.unchecked(items).map { it.id })
    }

    @Test fun handlesManyItems() {
        val items = (1..250).map { item("i$it", it % 3 == 0, pos = (251 - it).toLong(), updated = it.toLong()) }
        val unchecked = Ordering.unchecked(items)
        val completed = Ordering.completed(items, emptyMap())
        assertEquals(250, unchecked.size + completed.size)
        assertEquals("i250", unchecked.first().id)
        assertEquals("i249", completed.first().id)
    }
}
