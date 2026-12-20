package com.yueming.baby.data

import com.yueming.baby.data.entity.PhotoEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaCleanupTest {
    private val file = "/app/photos/local.jpg"
    private val path = "/data/media/photos/one.jpg"
    private val url = "https://example.invalid/$path"
    private val local = PhotoEntry("one", "a", file, "caption", "2026-01-01", mediaType = "photo")
    private val indexed = PhotoEntity(
        id = "one", babyId = "a", url = file, caption = "caption", date = local.date,
        timelineRecordId = null, tags = "[]", localOriginalPath = file, sha256 = "original",
        createdAt = 1, updatedAt = 2
    )
    private val remote = local.copy(url = url, remotePath = path, remoteUrl = url, sha256 = "original")
    private val synced = indexed.copy(url = url, remotePath = path, remoteUrl = url)

    private fun policy(
        target: PhotoEntry = local,
        row: PhotoEntity = indexed,
        current: PhotoEntity? = row,
        wall: List<PhotoEntry> = emptyList(),
        records: List<TimelineRecord> = emptyList(),
        avatars: List<BabyInfo> = emptyList(),
        sharedIndex: Boolean = false,
        confirmedPath: String? = null,
        location: CleanupLocation? = confirmedPath?.let {
            CleanupLocation.resolve("https://example.invalid$it", "https://example.invalid", "/data/media")
        }
    ) = target.cleanupPolicy(row, current, wall, records, avatars, sharedIndex, location) {
        it.takeIf { ref -> ref.endsWith(path) }?.let { path }
    }

    @Test fun matchingLocalAndSyncedRowsRemainEligible() {
        assertEquals(MediaCleanup.REMOVE, policy())
        assertEquals(MediaCleanup.REMOVE, policy(remote, synced, confirmedPath = path))
        assertEquals(MediaCleanup.REMOVE, policy(wall = listOf(local.copy(id = "two", url = "/other"))))
    }

    @Test fun sameIdWithDifferentIdentityCannotSupplyPaths() {
        for (replacement in listOf(
            indexed.copy(babyId = "b"), indexed.copy(babyId = ""), indexed.copy(url = "/new"),
            indexed.copy(localOriginalPath = "/new"), indexed.copy(timelineRecordId = "new"),
            indexed.copy(mediaType = "video"), indexed.copy(remotePath = path),
            indexed.copy(localThumbPath = "/other-thumb")
        )) {
            assertEquals(MediaCleanup.KEEP_ALL, policy(row = replacement))
        }
        assertEquals(MediaCleanup.KEEP_ALL, policy(local.copy(babyId = ""), indexed.copy(babyId = "")))
        assertEquals(MediaCleanup.KEEP_ALL, policy(local.copy(url = ""), indexed.copy(url = "")))
    }

    @Test fun remoteRequiresMatchingPathOwnerAndKnownHash() {
        assertEquals(MediaCleanup.KEEP_ALL, policy(remote, synced))
        assertEquals(MediaCleanup.KEEP_ALL, policy(remote, synced, confirmedPath = "/changed"))
        for (replacement in listOf(
            synced.copy(sha256 = "different"), synced.copy(sha256 = null),
            synced.copy(remotePath = "/new"), synced.copy(remoteUrl = "https://other.invalid/new"),
            synced.copy(babyId = "b")
        )) {
            assertEquals(MediaCleanup.KEEP_ALL, policy(remote, replacement, confirmedPath = path))
        }
    }

    @Test fun uploadAndRestoredUrlsReferToTheSameFileWithEitherStorageRoot() {
        val base = "https://example.invalid/dav"
        for (root in listOf("babybuddy/data/media", "/babybuddy/data/media")) {
            val storedPath = "$root/photos/one.jpg"
            val storedUrl = "$base/$storedPath"
            val photo = remote.copy(url = storedUrl, remoteUrl = storedUrl, remotePath = storedPath)
            val row = synced.copy(url = storedUrl, remoteUrl = storedUrl, remotePath = storedPath)
            val intended = "/babybuddy/data/media/photos/one.jpg"
            for (displayed in listOf(storedUrl, "$base$intended")) {
                val location = requireNotNull(CleanupLocation.resolve(displayed, "$base/", root))
                assertEquals(intended, location.path)
                assertEquals(MediaCleanup.REMOVE, policy(photo.copy(url = displayed), row, location = location))
                assertEquals(MediaCleanup.KEEP_FILES, policy(photo.copy(url = displayed), row,
                    location = location, wall = listOf(local.copy(id = "alt", url = "$base$intended"))))
            }
        }
    }

    @Test fun ambiguousOrDifferentStorageLocationsAreNotCleanupTargets() {
        val base = "https://example.invalid/dav"
        for (reference in listOf(
            "https://else.invalid/dav$path", "$base-copy$path", "$base/data/media-old/photos/one.jpg",
            "$base/data/media/photos/", "$base/data/media/photos/../one.jpg",
            "$base/data/media/videos/..", "$base/data/media/photos/one.jpg?preview",
            "$base/data/media/photos/one%2Ftwo.jpg", "$base///data/media/photos/one.jpg"
        )) {
            assertEquals(null, CleanupLocation.resolve(reference, base, "/data/media"))
        }
        val other = requireNotNull(CleanupLocation.resolve("$base/data/media/videos/other.mp4", base, "/data/media"))
        assertEquals(MediaCleanup.KEEP_ALL, policy(remote, synced, location = other))
    }

    @Test fun lateReplacementOrReinsertCancelsEvenAfterRemoteWait() {
        assertEquals(MediaCleanup.REMOVE, policy(remote, synced, confirmedPath = path))
        for (latest in listOf(null, synced.copy(localOriginalPath = "/new"), synced.copy(updatedAt = 3))) {
            assertEquals(MediaCleanup.KEEP_ALL, policy(remote, synced, latest, confirmedPath = path))
        }
        assertEquals(MediaCleanup.KEEP_ALL, policy(wall = listOf(local.copy(babyId = "b", url = "/new"))))
        assertEquals(MediaCleanup.KEEP_ALL, policy(wall = listOf(local)))
    }

    @Test fun timelineReferencesAcrossProfilesProtectBothKindsOfMedia() {
        val record = TimelineRecord("timeline", "b", local.date, "test", "", "test")
        for (entry in listOf(
            record.copy(photos = listOf(file)), record.copy(photos = listOf("file://$file")), record.copy(videos = listOf(url)),
            record.copy(photos = listOf(path)), record.copy(videos = listOf("https://old.invalid$path"))
        )) {
            assertEquals(MediaCleanup.KEEP_FILES, policy(remote, synced, records = listOf(entry), confirmedPath = path))
        }
        assertEquals(MediaCleanup.REMOVE, policy(records = listOf(record.copy(photos = listOf("/other")))))
    }

    @Test fun retainedAlbumAvatarAndDatabasePathsStayInUse() {
        val other = local.copy(id = "other", babyId = "b")
        assertEquals(MediaCleanup.KEEP_FILES, policy(wall = listOf(other)))
        assertEquals(MediaCleanup.KEEP_FILES, policy(avatars = listOf(BabyInfo(id = "b", avatar = file))))
        assertEquals(MediaCleanup.KEEP_FILES, policy(sharedIndex = true))
        val withThumbnails = synced.copy(localThumbPath = "/thumb", localPreviewPath = "/preview")
        assertEquals(setOf(url, path, file, "/thumb", "/preview"), withThumbnails.mediaReferences().toSet())
        assertEquals(MediaCleanup.KEEP_FILES, policy(remote.copy(thumbnailPath = "/thumb"), withThumbnails,
            wall = listOf(other.copy(url = "/different", thumbnailPath = "/preview")), confirmedPath = path))
    }

    @Test fun matchingUnknownHashesAndRecoveredNamesDoNotProveRemoteOwnership() {
        for (missing in listOf(null, "", " ")) {
            assertEquals(MediaCleanup.KEEP_FILES, policy(remote.copy(sha256 = missing),
                synced.copy(sha256 = missing), confirmedPath = path))
        }
        assertEquals(MediaCleanup.KEEP_FILES, policy(remote.copy(id = "remote-recovered"),
            synced.copy(id = "remote-recovered"), confirmedPath = path))
        assertEquals(MediaCleanup.KEEP_FILES, policy(remote.copy(mediaType = "video"),
            synced.copy(mediaType = "video"), confirmedPath = path))
    }
}
