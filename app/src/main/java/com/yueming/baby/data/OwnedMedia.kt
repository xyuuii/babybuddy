package com.yueming.baby.data

private const val UUID_V4 = "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"

internal enum class MediaFileSlot(val folder: String, private val pattern: Regex) {
    PHOTO("photos", Regex("photo-$UUID_V4\\.(jpg|png|webp|gif|heic)")),
    VIDEO("videos", Regex("video-$UUID_V4\\.(mp4|webm|3gp)")),
    THUMBNAIL("thumbnails", Regex("thumb_$UUID_V4\\.jpg"));

    fun accepts(name: String): Boolean {
        if (pattern.matches(name)) return true
        if (this != THUMBNAIL) return false
        // Previously imported thumbnails used the unsigned decimal URI hash.
        val hash = name.removePrefix("thumb_").removeSuffix(".jpg").toUIntOrNull() ?: return false
        return name == "thumb_$hash.jpg"
    }
}

internal enum class MediaNode { DIRECTORY, SINGLE_LINK_FILE, OTHER }

/** Match the original spelling, then inspect each component without following links. */
internal fun ownsMediaFile(
    filesRoot: String,
    path: String,
    slot: MediaFileSlot,
    inspect: (String) -> MediaNode
): Boolean {
    if (!filesRoot.startsWith('/') || filesRoot.endsWith('/')) return false
    val folder = "$filesRoot/${slot.folder}"
    val prefix = "$folder/"
    if (!path.startsWith(prefix) || !slot.accepts(path.substring(prefix.length))) return false
    return inspect(filesRoot) == MediaNode.DIRECTORY &&
        inspect(folder) == MediaNode.DIRECTORY &&
        inspect(path) == MediaNode.SINGLE_LINK_FILE
}
