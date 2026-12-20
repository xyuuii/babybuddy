package com.yueming.baby.ui.screens

import com.yueming.baby.data.PhotoEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaGridTest {
    @Test fun duplicateIdsDoNotAliasKeysOrOpenTheWrongPage() {
        val first = PhotoEntry("same", "baby", "/a", "", "")
        val entries = listOf(first, first.copy(url = "/b"), first.copy(id = "header-", url = "/c"))
        val grid = buildGalleryGridItems(entries)
        assertEquals(grid.size, grid.distinctBy { it.key }.size)
        val pages = grid.filterIsInstance<GalleryGridItem.Media>()
        assertEquals(listOf(0, 1, 2), pages.map { it.sortedIndex })
        assertEquals(entries, pages.map { entries[it.sortedIndex] })
    }

    @Test fun emptyAndMalformedDatesStayReadable() {
        assertTrue(buildGalleryGridItems(emptyList()).isEmpty())
        val header = buildGalleryGridItems(listOf(PhotoEntry("one", "baby", "/a", "", ""))).first()
        assertEquals("未标记日期", (header as GalleryGridItem.Header).label)
        assertEquals("未标记日期", timelineMonthLabel(""))
        assertEquals("未标记日期", timelineMonthLabel("2025-02-29"))
        assertEquals("2024年 2月", timelineMonthLabel("2024-02-29"))
    }
}
