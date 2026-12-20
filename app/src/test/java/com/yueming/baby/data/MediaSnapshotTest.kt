package com.yueming.baby.data

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class MediaSnapshotTest {
    private val pending = PhotoEntry("one", "a", "/app/photos/1.jpg", "caption", "", thumbnailPath = "/thumb")
    private val remote = pending.copy(url = "https://example.invalid/one.jpg", remotePath = "/media/photos/one.jpg")

    @Test fun absentLocalCopyCannotSuppressAnExistingRemoteEntryOfTheSameOwner() {
        val other = remote.copy(babyId = "b")
        for (incoming in listOf(listOf(remote, other), listOf(remote, other, pending))) {
            assertEquals(listOf(remote, other), incoming.keepingLocalImports(listOf(pending)) { true })
            assertEquals(listOf(pending, other), incoming.keepingLocalImports(listOf(pending)) { false })
        }
        assertEquals(listOf(pending, other), listOf(other).keepingLocalImports(listOf(pending)) { true })
        assertEquals(listOf(pending), emptyList<PhotoEntry>().keepingLocalImports(listOf(pending)) { true })
    }

    @Test fun mergeKeepsPendingCopyForRetryWithoutClaimingOtherProfiles() {
        val other = remote.copy(babyId = "b")
        val merged = listOf(remote, other, pending).keepingLocalImports(listOf(pending)) { false }
        assertEquals(listOf(pending, other), merged)
        assertEquals(listOf(other), merged.filterNot { it.isLocalImport() })
        assertEquals(listOf(pending), emptyList<PhotoEntry>().keepingLocalImports(listOf(pending)))
        assertEquals(listOf(remote), listOf(remote).keepingLocalImports(emptyList()))
    }

    @Test fun onlyConfirmedNotFoundCanPruneARemoteEntry() {
        for (code in listOf(null, 200, 302, 401, 403, 405, 429, 500, 503)) {
            assertFalse(confirmsMissingMedia(code))
        }
        assertTrue(confirmsMissingMedia(404))
    }

    @Test fun emptySnapshotIsNotPermissionToResurrectOldMedia() {
        assertFalse(canRecoverMedia("[]"))
        assertFalse(canRecoverMedia(" []\n"))
        assertTrue(canRecoverMedia(null))
        assertTrue(canRecoverMedia("incomplete"))
    }

    @Test fun pickerOwnerMustStillExistExactlyOnceAfterCopy() {
        val owner = BabyInfo(id = "a")
        val switched = BabyInfo(id = "b")
        val profiles = listOf(owner, switched)
        assertEquals(owner, profiles.pickerOwner("a", "a"))
        assertNull(profiles.pickerOwner("a", "b"))
        assertNull(profiles.pickerOwner(null, "a"))
        assertNull(listOf(switched).pickerOwner("a", "a"))
        assertNull(listOf(owner, owner).pickerOwner("a", "a"))
        assertNull(listOf(BabyInfo()).pickerOwner("", ""))
    }

    @Test fun avatarUsesLatestProfileFieldsAndRejectsLateSwitch() {
        val original = BabyInfo(id = "a", name = "first")
        val edited = original.copy(name = "latest")
        val profiles = listOf(edited, BabyInfo(id = "b"))
        val launched = original.id
        val avatar = profiles.pickerOwner(launched, "a")?.copy(avatar = "/app/copied.jpg")
        assertEquals(edited.copy(avatar = "/app/copied.jpg"), avatar)
        assertNull(profiles.pickerOwner(launched, "b")?.copy(avatar = "/app/copied.jpg"))
    }

    @Test fun olderJsonWithMissingFieldsIsSafeBeforeCopyAndAttachmentOperations() {
        val record = Gson().fromJson(
            """{"id":"r","babyId":"a","photos":[null,"","/app/p.jpg"],"videos":null}""",
            TimelineRecord::class.java
        ).readableRecord()
        assertEquals(listOf("/app/p.jpg"), record.photos)
        assertTrue(record.tags.isEmpty() && record.videos.isEmpty())
        assertEquals(1, record.mediaChanges(null, emptyList()).added.size)
        val photo = Gson().fromJson(
            """{"id":"p","url":"/app/p.jpg","tags":[null,"ok"]}""", PhotoEntry::class.java
        ).readablePhoto()
        assertEquals(listOf("ok"), photo.tags)
        assertEquals("", photo.date)
        assertEquals("", photo.babyId)
    }

    @Test fun brokenRowsDoNotTurnIntoAnEmptyRemoteAlbumOrAdoptTheActiveProfile() {
        val missing: List<PhotoEntry?>? = null
        assertNull(missing.remotePhotoRows())
        assertNull(listOf<PhotoEntry?>(null).remotePhotoRows())
        assertNull(listOf(remote, null).remotePhotoRows())
        assertNull(listOf(remote.copy(babyId = "")).remotePhotoRows())
        assertNull(listOf(remote.copy(id = "")).remotePhotoRows())
        assertNull(listOf(remote.copy(url = "")).remotePhotoRows())
        assertNull(listOf(Gson().fromJson("""{"id":"one","url":"/demo"}""", PhotoEntry::class.java)).remotePhotoRows())
        assertEquals(emptyList<PhotoEntry>(), emptyList<PhotoEntry>().remotePhotoRows())
        assertEquals(listOf(remote), listOf(remote).remotePhotoRows())
    }

    @Test fun brokenTimelineCannotClearExistingRecordsButOptionalFieldsRemainCompatible() {
        val entry = Gson().fromJson("""{"id":"one","babyId":"A","photos":null}""", TimelineRecord::class.java)
        assertNull(listOf<TimelineRecord?>(null).remoteTimelineRows())
        assertNull(listOf(entry, null).remoteTimelineRows())
        assertNull(listOf(entry.readableRecord().copy(babyId = "")).remoteTimelineRows())
        assertEquals("A", listOf(entry).remoteTimelineRows()?.single()?.babyId)
        assertEquals(emptyList<String>(), listOf(entry).remoteTimelineRows()?.single()?.photos)
        assertEquals(emptyList<TimelineRecord>(), emptyList<TimelineRecord>().remoteTimelineRows())
    }
}
