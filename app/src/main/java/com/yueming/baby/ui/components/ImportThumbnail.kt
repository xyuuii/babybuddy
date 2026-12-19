package com.yueming.baby.ui.components

import java.io.File
import java.io.OutputStream
import java.util.UUID

/** Two imports of the same picker URI have independent lifetimes in the album. */
internal fun saveImportThumbnail(folder: File, write: (OutputStream) -> Boolean): String? {
    val file = File(folder, "thumb_${UUID.randomUUID()}.jpg")
    if (!file.createNewFile()) return null
    var completed = false
    return try {
        completed = file.outputStream().use(write) && file.length() > 0
        if (completed) file.absolutePath else null
    } finally {
        if (!completed) file.delete()
    }
}
