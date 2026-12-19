package com.yueming.baby.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Synthetic path strings and node classifications only. No filesystem operations. */
class OwnedMediaTest {
    private val root = "/synthetic/app/files"
    private val id = "00000000-0000-4000-8000-000000000001"
    private val photo = "$root/photos/photo-$id.jpg"
    private val video = "$root/videos/video-$id.mp4"
    private val thumb = "$root/thumbnails/thumb_$id.jpg"

    private fun accepts(path: String, slot: MediaFileSlot) =
        ownsMediaFile(root, path, slot) { if (it == path) MediaNode.SINGLE_LINK_FILE else MediaNode.DIRECTORY }

    @Test fun acceptsOnlyTheFormatsGeneratedForTheOriginalKind() {
        for (ext in listOf("jpg", "png", "webp", "gif", "heic")) {
            assertTrue(accepts("$root/photos/photo-$id.$ext", MediaFileSlot.PHOTO))
        }
        for (ext in listOf("mp4", "webm", "3gp")) {
            assertTrue(accepts("$root/videos/video-$id.$ext", MediaFileSlot.VIDEO))
        }
        assertFalse(accepts(photo, MediaFileSlot.VIDEO))
        assertFalse(accepts(video, MediaFileSlot.PHOTO))
        assertFalse(accepts(thumb, MediaFileSlot.PHOTO))
        assertFalse(accepts(photo, MediaFileSlot.THUMBNAIL))
    }

    @Test fun acceptsUniqueAndLegacyThumbnailsButNotThePlaybackCache() {
        for (suffix in listOf(id, "0", "42", "4294967295")) {
            assertTrue(accepts("$root/thumbnails/thumb_$suffix.jpg", MediaFileSlot.THUMBNAIL))
        }
        for (name in listOf("vthumb_42.jpg", "thumb_0042.jpg", "thumb_-1.jpg", "thumb_4294967296.jpg",
            "thumb_.jpg", "thumb_$id.png", "thumb_42.jpg.part", "thumb_42.jpg/next")) {
            assertFalse(accepts("$root/thumbnails/$name", MediaFileSlot.THUMBNAIL))
        }
    }

    @Test fun unrelatedAndIndirectPathsAreRejectedBeforeAnyInspection() {
        for (path in listOf(
            root, "$root/photos", "$root/settings.json", "$root/backup/photo-$id.jpg",
            "$root-other/photos/photo-$id.jpg", "$root/photos/../photos/photo-$id.jpg",
            "$root/photos//photo-$id.jpg", "$root/photos/child/photo-$id.jpg",
            "$root/photos/photo-unknown.jpg", "$root/photos/photo-$id.mp4", "$photo.tmp",
            "$root/photos/.import-123.part", "photos/photo-$id.jpg", "file://$photo", ""
        )) {
            assertFalse(ownsMediaFile(root, path, MediaFileSlot.PHOTO) { error("Unexpected inspection") })
        }
    }

    @Test fun noFollowChecksStopAtTheFirstLinkOrSpecialNode() {
        val chain = listOf(root, "$root/photos", photo)
        for ((index, blocked) in chain.withIndex()) {
            val inspected = mutableListOf<String>()
            assertFalse(ownsMediaFile(root, photo, MediaFileSlot.PHOTO) { path ->
                inspected += path
                when (path) {
                    blocked -> MediaNode.OTHER
                    photo -> MediaNode.SINGLE_LINK_FILE
                    else -> MediaNode.DIRECTORY
                }
            })
            assertEquals(chain.take(index + 1), inspected)
        }
    }

    @Test fun evenAValidLookingFilenameMustBeASingleLinkRegularFile() {
        for ((path, slot) in listOf(photo to MediaFileSlot.PHOTO, video to MediaFileSlot.VIDEO,
            thumb to MediaFileSlot.THUMBNAIL)) {
            for (bad in listOf(MediaNode.DIRECTORY, MediaNode.OTHER)) {
                assertFalse(ownsMediaFile(root, path, slot) { if (it == path) bad else MediaNode.DIRECTORY })
            }
        }
    }
}
