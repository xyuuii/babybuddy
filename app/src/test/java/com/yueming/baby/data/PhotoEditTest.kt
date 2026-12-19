package com.yueming.baby.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoEditTest {
    private val item = PhotoEntry("one", "a", "/image", "first", "2024-02-29")

    @Test fun noCrossProfileOrDuplicateEdits() {
        val other = item.copy(babyId = "b")
        assertNull(listOf(item, other).applyPhotoEdit("a", item, "new", null))
        assertNull(listOf(item).applyPhotoEdit("b", item, "new", null))
        assertNull(listOf(other).applyPhotoEdit("a", item, "new", null))
        assertNull(listOf(item).applyPhotoEdit("", item, null, ""))
        assertNull(emptyList<PhotoEntry>().applyPhotoEdit("a", item, "new", null))
    }

    @Test fun replacementOrConflictingEditIsNotOverwritten() {
        for (next in listOf(item.copy(url = "/new"), item.copy(createdAt = 2L),
            item.copy(sha256 = "new"), item.copy(caption = "another edit"))) {
            assertNull(listOf(next).applyPhotoEdit("a", item, "new", null))
        }
        assertNull(listOf(item.copy(date = "2024-03-01")).applyPhotoEdit("a", item, null, ""))
    }

    @Test fun untouchedFieldsStayCurrent() {
        val renamed = item.copy(caption = "another edit")
        assertEquals(renamed.copy(date = ""), listOf(renamed).applyPhotoEdit("a", item, null, ""))
        val restamped = item.copy(date = "2024-04-05")
        assertEquals(restamped.copy(caption = "new"), listOf(restamped).applyPhotoEdit("a", item, "new", null))
    }
}
