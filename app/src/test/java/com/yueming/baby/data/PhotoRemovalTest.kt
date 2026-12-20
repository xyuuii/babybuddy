package com.yueming.baby.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoRemovalTest {
    private val first = PhotoEntry("one", "a", "/one", "花", "2026-02-01")
    private val second = first.copy(id = "two", url = "/two")
    private val other = first.copy(id = "else", babyId = "b", url = "/else")
    private val album = listOf(first, second, other)
    private fun capture(ids: Set<String>) = PhotoRemoval.capture("a", album, ids)

    @Test fun invalidSelectionNeverProducesAConfirmation() {
        assertNull(capture(emptySet()))
        assertNull(capture(setOf("one", "missing")))
        assertNull(capture(setOf("one", "else")))
        assertNull(PhotoRemoval.capture("a", album + first, setOf("one")))
    }

    @Test fun unassignedMediaOrMissingProfileCannotBeDeletedByGuessing() {
        assertNull(PhotoRemoval.capture("", album, setOf("one")))
        assertNull(PhotoRemoval.capture("a", listOf(first.copy(babyId = "")), setOf("one")))
    }

    @Test fun selectionDoesNotFollowAReusedIdBeforeConfirmation() {
        val selected = requireNotNull(PhotoRemoval.capture("a", listOf(first), setOf(first.id)))
        val replaced = listOf(first.copy(sha256 = "new", url = "/replacement"))
        assertNull(selected.remaining("a", replaced))
    }

    @Test fun changesToAnyConfirmedItemCancelTheWholeBatch() {
        val batch = requireNotNull(capture(setOf("one", "two")))
        assertNull(batch.remaining("b", album))
        assertNull(batch.remaining("a", album.drop(1)))
        assertNull(batch.remaining("a", listOf(first.copy(url = "/new"), second)))
        assertNull(batch.remaining("a", listOf(first, second.copy(date = "2026-02-02"))))
    }

    @Test fun lateDuplicateIdCannotRemoveAnItemFromAnotherProfile() {
        val single = requireNotNull(capture(setOf("one")))
        assertNull(single.remaining("a", album + other.copy(id = "one")))
        assertNull(single.remaining("a", listOf(other.copy(id = "one"))))
    }

    @Test fun updatedUnselectedItemsArePreservedInTheirCurrentOrder() {
        val single = requireNotNull(capture(setOf("one")))
        val updated = second.copy(caption = "新描述")
        assertEquals(listOf(other, updated), single.remaining("a", listOf(other, first, updated)))
        val batch = requireNotNull(capture(setOf("one", "two")))
        assertEquals(listOf(other), batch.remaining("a", album.reversed()))
    }
}
