package com.summora.app.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LibraryTabTest {

    @Test
    fun testTabIndicesAndMapping() {
        assertEquals(0, LibraryTab.SAVED.index)
        assertEquals(1, LibraryTab.FOLLOWING.index)
        assertEquals(2, LibraryTab.HISTORY.index)

        assertEquals("Saved", LibraryTab.SAVED.title)
        assertEquals("Following", LibraryTab.FOLLOWING.title)
        assertEquals("History", LibraryTab.HISTORY.title)

        assertEquals(LibraryTab.SAVED, LibraryTab.fromIndex(0))
        assertEquals(LibraryTab.FOLLOWING, LibraryTab.fromIndex(1))
        assertEquals(LibraryTab.HISTORY, LibraryTab.fromIndex(2))

        // Out-of-bounds fallback defaults to SAVED
        assertEquals(LibraryTab.SAVED, LibraryTab.fromIndex(-1))
        assertEquals(LibraryTab.SAVED, LibraryTab.fromIndex(99))
    }

    @Test
    fun testFollowingAndHistoryAreDistinct() {
        assertNotEquals(LibraryTab.FOLLOWING, LibraryTab.HISTORY)
        assertNotEquals(LibraryTab.FOLLOWING.index, LibraryTab.HISTORY.index)
        assertEquals(1, LibraryTab.FOLLOWING.index)
        assertEquals(2, LibraryTab.HISTORY.index)
    }

    @Test
    fun testTabStateTypes() {
        val loading = LibraryTabState.Loading
        val success = LibraryTabState.Success(listOf("item1", "item2"))
        val emptySuccess = LibraryTabState.Success(emptyList<String>())
        val error = LibraryTabState.Error("Network error")

        assertEquals(2, success.items.size)
        assertEquals(0, emptySuccess.items.size)
        assertEquals("Network error", error.message)
        assertEquals(LibraryTabState.Loading, loading)
    }
}
