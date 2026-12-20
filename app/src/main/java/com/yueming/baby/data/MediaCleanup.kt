package com.yueming.baby.data

import com.yueming.baby.data.entity.PhotoEntity

/** A replacement owns its row; a shared attachment still owns the file. */
internal enum class MediaCleanup { KEEP_ALL, KEEP_FILES, REMOVE }

// The uploader joins base + "/" + path while the viewer trims a leading slash.
// Only these two spellings are interchangeable, under the same configured root.
internal class CleanupLocation private constructor(base: String, val path: String) {
    val paths = listOf(path, path.removePrefix("/"))
    val urls = listOf("$base$path", "$base/$path")

    companion object {
        fun resolve(url: String, server: String, mediaRoot: String): CleanupLocation? {
            val base = server.trimEnd('/')
            if (base.isBlank() || !url.startsWith("$base/")) return null
            val relative = url.removePrefix("$base/").removePrefix("/")
            val prefix = mediaRoot.trim('/') + "/"
            if (prefix == "/" || !relative.startsWith(prefix)) return null
            if (relative.any { it in "%?#\\" || it.isISOControl() }) return null
            if (relative.split('/').any { it.isBlank() || it == "." || it == ".." }) return null
            val parts = relative.removePrefix(prefix).split('/')
            if (parts.size != 2 || parts[0] !in listOf("photos", "videos")) return null
            return CleanupLocation(base, "/$relative")
        }
    }
}

internal fun PhotoEntity.mediaReferences(remote: CleanupLocation? = null): List<String> =
    (listOfNotNull(url, remoteUrl, remotePath, localOriginalPath, localThumbPath, localPreviewPath) +
        remote?.paths.orEmpty() + remote?.urls.orEmpty())
        .filter { it.isNotBlank() }.distinct()

internal fun PhotoEntry.cleanupPolicy(
    original: PhotoEntity,
    current: PhotoEntity?,
    wall: List<PhotoEntry>,
    timeline: List<TimelineRecord>,
    babies: List<BabyInfo>,
    otherRowUsesFile: Boolean,
    remote: CleanupLocation?,
    remoteKey: (String) -> String?
): MediaCleanup {
    if (original != current || id.isNullOrBlank() || babyId.isNullOrBlank() || url.isNullOrBlank() ||
        original.id != id || original.babyId != babyId ||
        original.timelineRecordId != timelineRecordId || wall.any { it.id == id } ||
        (mediaType != null && mediaType != original.mediaType) ||
        (createdAt > 0 && createdAt != original.createdAt) ||
        (sha256 != null && sha256 != original.sha256) ||
        (original.localThumbPath != null && original.localThumbPath != thumbnailPath)
    ) return MediaCleanup.KEEP_ALL

    if (remote == null) {
        if (!url.startsWith("/") || original.url != url || original.localOriginalPath != url ||
            remotePath != null || remoteUrl != null || original.remotePath != null || original.remoteUrl != null
        ) return MediaCleanup.KEEP_ALL
    } else if (url !in remote.urls || original.url !in remote.urls || original.remotePath !in remote.paths ||
        (remotePath != null && remotePath !in remote.paths) || (remoteUrl != null && remoteUrl !in remote.urls) ||
        (original.remoteUrl != null && original.remoteUrl !in remote.urls) || original.sha256 != sha256
    ) return MediaCleanup.KEEP_ALL

    // Folder recovery and imported indexes may describe files the app never uploaded.
    // Such rows can be detached, but are not proof that we own a remote DELETE target.
    if (remote != null) {
        val folder = when (original.mediaType) {
            "photo" -> "photos"
            "video" -> "videos"
            else -> return MediaCleanup.KEEP_FILES
        }
        val name = remote.path.substringAfterLast('/')
        if (sha256.isNullOrBlank() || !remote.path.endsWith("/$folder/$name") ||
            name.substringBeforeLast('.', "") != id || name.substringAfterLast('.').isBlank()
        ) return MediaCleanup.KEEP_FILES
    }

    val refs = original.mediaReferences(remote)
    fun uses(path: String?): Boolean = !path.isNullOrBlank() &&
        (path in refs || (path.startsWith("file:/") && runCatching { java.net.URI(path).path }.getOrNull() in refs) ||
            (remote != null && remoteKey(path) in remote.paths))
    if (otherRowUsesFile || babies.any { uses(it.avatar) } ||
        wall.any { uses(it.url) || uses(it.remoteUrl) || uses(it.remotePath) || uses(it.thumbnailPath) } ||
        timeline.any { it.photos.orEmpty().any(::uses) || it.videos.orEmpty().any(::uses) }
    ) return MediaCleanup.KEEP_FILES
    return MediaCleanup.REMOVE
}
