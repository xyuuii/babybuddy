package com.yueming.baby.ui.components

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImportThumbnailTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun repeatedImportsDoNotShareAThumbnail() {
        val first = requireNotNull(saveImportThumbnail(folder.root) { it.write(1); true })
        val second = requireNotNull(saveImportThumbnail(folder.root) { it.write(2); true })
        assertNotEquals(first, second)
        assertEquals(1, File(first).readBytes().single().toInt())
        assertEquals(2, File(second).readBytes().single().toInt())
    }

    @Test fun emptyOrInterruptedEncodesLeaveNoCacheEntry() {
        assertNull(saveImportThumbnail(folder.root) { true })
        assertNull(saveImportThumbnail(folder.root) { it.write(1); false })
        assertThrows(IOException::class.java) {
            saveImportThumbnail(folder.root) { it.write(1); throw IOException("interrupted") }
        }
        assertEquals(0, folder.root.listFiles()?.size)
    }
}
