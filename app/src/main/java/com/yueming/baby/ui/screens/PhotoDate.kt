package com.yueming.baby.ui.screens

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

internal fun parsePhotoDate(raw: String): LocalDate? = try {
    LocalDate.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE)
} catch (_: DateTimeParseException) {
    null
}

internal fun canSavePhotoDate(original: String, edited: String): Boolean {
    if (edited == original || edited.isBlank()) return true
    // ISO_LOCAL_DATE also accepts proleptic year zero and extended signed years.
    return edited.length == 10 && (parsePhotoDate(edited)?.year ?: 0) > 0
}

internal fun saveIfPhotoDateValid(original: String, edited: String, save: (String?) -> Unit) {
    if (!canSavePhotoDate(original, edited)) return
    // DataManager leaves the stored date intact when it receives null.
    save(if (edited == original) null else edited.ifBlank { "" })
}

internal fun timelineMonthLabel(raw: String): String =
    parsePhotoDate(raw)?.let { "${it.year}年 ${it.monthValue}月" } ?: "未标记日期"
