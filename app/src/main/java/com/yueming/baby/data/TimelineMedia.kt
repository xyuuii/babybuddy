package com.yueming.baby.data

import java.util.UUID

/** The form has no owner field. A legacy unassigned entry must not be silently reassigned. */
internal fun List<TimelineRecord>.timelineEditTarget(
    opened: TimelineRecord,
    edited: TimelineRecord,
    openedBabyId: String,
    activeBabyId: String
): TimelineRecord? {
    if (opened.id.isNullOrBlank() || openedBabyId.isBlank() || openedBabyId != activeBabyId || opened.id != edited.id) return null
    val current = singleOrNull { it.id == opened.id } ?: return null
    if (current.babyId != opened.babyId || !belongsToBaby(current.babyId, activeBabyId)) return null
    if (!edited.babyId.isNullOrBlank() && edited.babyId != current.babyId) return null
    // Uploads can update URLs while the dialog is open, but do not overwrite newer text edits.
    if (current.copy(babyId = current.babyId.orEmpty(), photos = opened.photos, videos = opened.videos)
        != opened.copy(babyId = opened.babyId.orEmpty())) return null
    return current
}

/** An edit dialog may outlive an upload that replaced a local URL with a remote URL. */
internal fun TimelineRecord.resolveEditedAttachments(
    opened: TimelineRecord,
    current: TimelineRecord,
    openedPhotos: List<PhotoEntry>,
    currentPhotos: List<PhotoEntry>
): TimelineRecord? {
    fun resolve(edited: List<String>, before: List<String>, now: List<String>): List<String>? {
        if (edited == before) return now
        if (before == now) return edited

        // Two writers changed the same list. Only a proven in-place upload is safe to rebase.
        // Otherwise mediaChanges would detach attachments the editor never saw.
        if (before.size != now.size) return null
        val uploads = mutableMapOf<String, String>()
        for (index in before.indices) {
            val old = before[index]
            val url = now[index]
            if (old == url) continue
            if (!old.startsWith("/") || old in uploads) return null
            val original = openedPhotos.singleOrNull {
                it.timelineRecordId == id && it.babyId == babyId && it.url == old
            } ?: return null
            val uploaded = currentPhotos.singleOrNull { it.id == original.id } ?: return null
            if (uploaded.babyId != babyId || uploaded.timelineRecordId != id ||
                uploaded.url != url || uploaded.remoteUrl != url ||
                !(url.startsWith("https://") || url.startsWith("http://"))
            ) return null
            uploads[old] = url
        }
        return edited.map { uploads[it] ?: it }
    }

    return copy(
        photos = resolve(photos, opened.photos, current.photos) ?: return null,
        videos = resolve(videos, opened.videos, current.videos) ?: return null
    )
}

internal data class TimelineMediaChanges(
    val removed: List<PhotoEntry> = emptyList(),
    val added: List<PhotoEntry> = emptyList()
)

/** Existing wall entries own their metadata. Only newly attached URLs enter the upload path. */
internal fun TimelineRecord.mediaChanges(
    previous: TimelineRecord?,
    wall: List<PhotoEntry>
): TimelineMediaChanges {
    if (previous != null && previous.photos == photos && previous.videos == videos) {
        return TimelineMediaChanges()
    }
    val before = previous?.let { (it.photos + it.videos).toSet() }.orEmpty()
    val after = (photos + videos).toSet()
    val removed = wall.filter { entry ->
        entry.timelineRecordId == id && entry.babyId == babyId &&
            entry.references(before) && !entry.references(after)
    }
    // A previous attachment absent from the wall may have been removed there independently.
    val seen = before.toMutableSet()
    val added = mutableListOf<PhotoEntry>()
    fun attach(index: Int, url: String, kind: String) {
        if (!seen.add(url) || wall.any { it.url == url || it.remoteUrl == url || it.remotePath == url }) return
        val video = kind == "video"
        // Never reuse an earlier slot on edits: the old id also names remote files and upload receipts.
        val suffix = if (previous == null) index.toString() else UUID.randomUUID().toString()
        added += PhotoEntry(
            id = "$kind-$id-$suffix",
            babyId = babyId,
            url = url,
            caption = "$title - ${if (video) "视频" else "照片"}${index + 1}",
            date = date,
            timelineRecordId = id,
            tags = if (video) listOf(category, "视频") else listOf(category),
            mediaType = kind
        )
    }
    photos.forEachIndexed { index, url -> attach(index, url, "photo") }
    videos.forEachIndexed { index, url -> attach(index, url, "video") }
    return TimelineMediaChanges(removed, added)
}

private fun PhotoEntry.references(urls: Set<String>) =
    url in urls || remoteUrl in urls || remotePath in urls

/** Reject removed, replaced or already completed uploads, even if a stale worker still owns a copy. */
internal fun List<PhotoEntry>.currentMedia(source: PhotoEntry): PhotoEntry? =
    singleOrNull { it.id == source.id }?.takeIf {
        it.babyId == source.babyId && it.timelineRecordId == source.timelineRecordId && it.url == source.url &&
            (source.createdAt <= 0 || it.createdAt <= 0 || source.createdAt == it.createdAt) &&
            (source.sha256 == null || it.sha256 == null || source.sha256 == it.sha256) &&
            (source.mediaType == null || it.mediaType == null || source.mediaType == it.mediaType)
    }

internal fun List<PhotoEntry>.uploadedMedia(
    source: PhotoEntry,
    remoteUrl: String,
    remotePath: String,
    mediaType: String,
    sha256: String,
    updatedAt: Long
): PhotoEntry? = currentMedia(source)?.copy(
    url = remoteUrl,
    remoteUrl = remoteUrl,
    remotePath = remotePath,
    mediaType = mediaType,
    sha256 = sha256,
    updatedAt = updatedAt
)

/** What the user saw when requesting deletion, including all associated album items. */
internal class TimelineRemoval private constructor(
    val record: TimelineRecord,
    private val linked: Map<String, PhotoEntry>
) {
    val mediaCount: Int get() = linked.size

    fun confirmedMedia(
        activeBabyId: String,
        records: List<TimelineRecord>,
        photos: List<PhotoEntry>
    ): List<PhotoEntry>? {
        val current = capture(activeBabyId, record, records, photos) ?: return null
        if (current.linked != linked) return null
        return current.linked.values.toList()
    }

    companion object {
        fun capture(
            activeBabyId: String,
            record: TimelineRecord,
            records: List<TimelineRecord>,
            photos: List<PhotoEntry>
        ): TimelineRemoval? {
            if (activeBabyId.isBlank() || record.babyId != activeBabyId || record.id.isNullOrBlank()) return null
            if (records.singleOrNull { it.id == record.id } != record) return null
            val urls = (record.photos.orEmpty() + record.videos.orEmpty()).filter { it.isNotBlank() }.toSet()
            val linked = photos.filter { it.timelineRecordId == record.id }
            if (linked.any { it.id.isNullOrBlank() || it.babyId != activeBabyId || !it.references(urls) }) return null
            val byId = linked.associateBy { it.id }
            if (byId.size != linked.size || photos.count { it.id in byId } != linked.size) return null
            return TimelineRemoval(record, byId)
        }
    }
}
