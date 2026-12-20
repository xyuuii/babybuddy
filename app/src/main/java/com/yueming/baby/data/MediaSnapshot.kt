package com.yueming.baby.data

// Gson can populate non-null Kotlin fields with null in older snapshots. Normalize before copy().
internal fun TimelineRecord.readableRecord() = copy(
    id = id.orEmpty(), babyId = babyId.orEmpty(), date = date.orEmpty(),
    title = title.orEmpty(), description = description.orEmpty(), category = category.orEmpty(),
    tags = tags.orEmpty().filterNotNull(),
    photos = photos.orEmpty().filterNotNull().filter { it.isNotBlank() },
    videos = videos.orEmpty().filterNotNull().filter { it.isNotBlank() }
)

internal fun PhotoEntry.readablePhoto() = copy(
    id = id.orEmpty(), babyId = babyId.orEmpty(), url = url.orEmpty(),
    caption = caption.orEmpty(), date = date.orEmpty(), tags = tags.orEmpty().filterNotNull()
)

internal fun PhotoEntry.isLocalImport() =
    url.startsWith("/") && remotePath.isNullOrBlank() && remoteUrl.isNullOrBlank()

// A denied or inconclusive stat is not evidence that the file is absent.
internal fun missingLocalImport(path: String): Boolean =
    runCatching { java.nio.file.Files.notExists(java.io.File(path).toPath()) }.getOrDefault(false)

// A remote snapshot is not an upload receipt. Only a definitely absent local copy yields to
// an existing remote row for this exact profile and media id. Never synthesize a remote URL.
internal fun List<PhotoEntry>.keepingLocalImports(
    current: List<PhotoEntry>,
    missing: (String) -> Boolean = ::missingLocalImport
): List<PhotoEntry> {
    val pending = current.filter { it.isLocalImport() }
    if (pending.isEmpty()) return this
    val remoteKeys = filter { it.id.isNotBlank() && it.babyId.isNotBlank() &&
        (it.url.startsWith("https://", true) || it.url.startsWith("http://", true))
    }.mapTo(mutableSetOf()) { it.babyId to it.id }
    val localKeys = pending.mapTo(mutableSetOf()) { it.babyId to it.id }
    val kept = pending.filterNot { (it.babyId to it.id) in remoteKeys && missing(it.url) }
    val keptKeys = kept.mapTo(mutableSetOf()) { it.babyId to it.id }
    return kept + filterNot {
        val key = it.babyId to it.id
        key in keptKeys || (key in localKeys && it.isLocalImport())
    }
}

internal fun canRecoverMedia(savedPhotos: String?) = savedPhotos?.trim() != "[]"

internal fun confirmsMissingMedia(status: Int?) = status == 404

// Resolve against the latest profile after both the picker and the file copy have returned.
internal fun List<BabyInfo>.pickerOwner(launchedId: String?, activeId: String): BabyInfo? {
    if (launchedId.isNullOrBlank() || launchedId != activeId) return null
    return singleOrNull { it.id == launchedId }
}

// Only an actual empty list permits the existing recovery path. Never invent an owner for a partial row.
internal fun List<PhotoEntry?>?.remotePhotoRows(): List<PhotoEntry>? = this?.map { row ->
    if (row == null || row.id.isNullOrBlank() || row.babyId.isNullOrBlank() || row.url.isNullOrBlank()) return null
    row.readablePhoto()
}

internal fun List<TimelineRecord?>?.remoteTimelineRows(): List<TimelineRecord>? = this?.map { row ->
    if (row == null || row.id.isNullOrBlank() || row.babyId.isNullOrBlank()) return null
    row.readableRecord()
}
