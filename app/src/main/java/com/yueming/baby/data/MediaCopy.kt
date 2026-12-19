package com.yueming.baby.data

import java.io.File
import java.io.InputStream
import java.nio.file.Files

/** Publish a new media file only after both streams have closed successfully. */
internal fun copyPickedMedia(destination: File, openInput: () -> InputStream?): String? {
    val directory = destination.parentFile ?: return null
    val pending = File.createTempFile(".import-", ".part", directory)
    try {
        val bytes = (openInput() ?: return null).use { input ->
            pending.outputStream().use { output -> input.copyTo(output) }
        }
        if (bytes <= 0L || pending.length() != bytes) return null
        Files.move(pending.toPath(), destination.toPath())
        return destination.absolutePath
    } finally {
        pending.delete()
    }
}
