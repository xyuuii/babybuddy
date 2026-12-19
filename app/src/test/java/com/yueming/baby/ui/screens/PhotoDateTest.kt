package com.yueming.baby.ui.screens

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoDateTest {
    @Test
    fun leapYearsAndMonthEndsAreCheckedStrictly() {
        assertEquals(LocalDate.of(2000, 2, 29), parsePhotoDate("2000-02-29"))
        assertEquals(LocalDate.of(2024, 2, 29), parsePhotoDate("2024-02-29"))
        for (invalid in listOf("1900-02-29", "2023-02-29", "2024-02-30", "2024-04-31",
            "2024-00-01", "2024-13-01", "2024-01-00")) {
            assertNull(invalid, parsePhotoDate(invalid))
            assertFalse(invalid, canSavePhotoDate("", invalid))
        }
    }

    @Test
    fun malformedEditsNeverTriggerSave() {
        for (invalid in listOf("2024-02-", "2024-2-9", "24-02-09", "2024/02/09", "2024-02-09 ",
            "2024-02-09T12:00", "0000-01-01", "+10000-01-01", "２０２４-０２-０９")) {
            assertFalse(invalid, canSavePhotoDate("2024-01-01", invalid))
            saveIfPhotoDateValid("2024-01-01", invalid) { error("不应保存 $invalid") }
        }
    }

    @Test
    fun correctingAnInvalidDaySavesOnlyTheCorrectedValue() {
        val saved = mutableListOf<String?>()
        val original = "2024-01-31"
        saveIfPhotoDateValid(original, "2024-02-31") { saved.add(it) }
        assertTrue(saved.isEmpty())
        saveIfPhotoDateValid(original, "2024-02-29") { saved.add(it) }
        assertEquals(listOf("2024-02-29"), saved)
    }

    @Test
    fun unchangedLegacyDatesDoNotOverwriteStoredValues() {
        val saved = mutableListOf<String?>()
        for (original in listOf("2023-02-29", "旧相册", "", "2025-11-30")) {
            assertTrue(canSavePhotoDate(original, original))
            saveIfPhotoDateValid(original, original) { saved.add(it) }
        }
        assertEquals(listOf(null, null, null, null), saved)
        assertFalse(canSavePhotoDate("旧相册", "2025-11-31"))
        assertTrue(canSavePhotoDate("旧相册", "2025-11-30"))
    }

    @Test
    fun datesRemainOptionalAndNoCurrentDateCutoffIsAdded() {
        val saved = mutableListOf<String?>()
        for (value in listOf("", "   ", "0001-01-01", "9999-12-31")) {
            saveIfPhotoDateValid("2024-06-30", value) { saved.add(it) }
        }
        assertEquals(listOf("", "", "0001-01-01", "9999-12-31"), saved)
    }
}
