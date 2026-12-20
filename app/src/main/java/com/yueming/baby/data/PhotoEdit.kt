package com.yueming.baby.data

/** Only modify fields actually edited by the user. Never transfer an edit to a replacement. */
internal fun List<PhotoEntry>.applyPhotoEdit(
    activeBabyId: String,
    opened: PhotoEntry,
    caption: String?,
    date: String?
): PhotoEntry? {
    if (activeBabyId.isBlank() || opened.id.isBlank() || opened.babyId != activeBabyId) return null
    val current = singleOrNull { it.id == opened.id } ?: return null
    if (current.babyId != activeBabyId || current.url != opened.url ||
        current.timelineRecordId != opened.timelineRecordId || current.createdAt != opened.createdAt ||
        current.sha256 != opened.sha256 || current.mediaType != opened.mediaType
    ) return null
    if (caption != null && current.caption != opened.caption && current.caption != caption) return null
    if (date != null && current.date != opened.date && current.date != date) return null
    return current.copy(caption = caption ?: current.caption, date = date ?: current.date)
}
