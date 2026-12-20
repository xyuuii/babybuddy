package com.yueming.baby.data

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineMediaTest {
    private val first = "/test/a/image.jpg"
    private val second = "/test/b/image.jpg"
    private val third = "/test/c/image.jpg"
    private val video = "/test/clip.mp4"
    private val record = TimelineRecord(
        id = "test-record", babyId = "test-baby", date = "2026-03-08",
        title = "春游", description = "去公园", category = "play",
        photos = listOf(first, second), videos = listOf(video)
    )
    private val originals = record.mediaChanges(null, emptyList()).added
    private val edited = originals.first().copy(
        date = "2026-03-06", caption = "树下的风筝", tags = listOf("日记"),
        thumbnailPath = "/test/thumb", sha256 = "synthetic", createdAt = 12L, updatedAt = 34L
    )
    private val wall = listOf(originals[2], edited, originals[1])

    private fun TimelineMediaChanges.applyTo(entries: List<PhotoEntry>): List<PhotoEntry> =
        added.reversed() + entries.filterNot { it in removed }

    @Test
    fun legacyRecordWithoutOwnerCanStillBeEditedUnderTheSameProfile() {
        val legacy = record.copy(babyId = "")
        val form = legacy.copy(description = "编辑旧记录")
        val target = listOf(legacy).timelineEditTarget(legacy, form, "A", "A")
        assertSame(legacy, target)
        assertEquals("", target?.babyId)
        assertNull(listOf(legacy).timelineEditTarget(legacy, form, "A", "B"))
        assertNull(listOf(legacy).timelineEditTarget(legacy, form, "", ""))
    }

    @Test
    fun changedProfileRemovedOrAmbiguousRecordNeverAcceptsAStaleEditor() {
        val form = record.copy(babyId = "", description = "修改")
        val active = record.babyId
        assertSame(record, listOf(record).timelineEditTarget(record, form, active, active))
        assertNull(listOf(record).timelineEditTarget(record, form, active, "other"))
        assertNull(listOf(record).timelineEditTarget(record, form, "other", "other"))
        assertNull(listOf(record).timelineEditTarget(record, form.copy(babyId = "other"), active, active))
        assertNull(emptyList<TimelineRecord>().timelineEditTarget(record, form, active, active))
        assertNull(listOf(record, record).timelineEditTarget(record, form, active, active))
        assertNull(listOf(record.copy(title = "改过了")).timelineEditTarget(record, form, active, active))
        val uploaded = record.copy(photos = listOf("https://example.invalid/a/image.jpg", second))
        assertSame(uploaded, listOf(uploaded).timelineEditTarget(record, form, active, active))
    }

    @Test
    fun textOnlyEditDoesNotRebuildReorderOrReuploadMediaEvenAfterReopening() {
        val updated = record.copy(description = "去公园放风筝")
        val changes = updated.mediaChanges(record, wall)
        assertTrue(changes.removed.isEmpty())
        assertTrue(changes.added.isEmpty())
        val gson = Gson()
        val reopened = gson.fromJson(gson.toJson(changes.applyTo(wall)), Array<PhotoEntry>::class.java)
        assertEquals(wall, reopened.toList())
    }

    @Test
    fun addingBeforeRetainedPhotosAndRemovingVideoKeepsIndependentDetailsAndIds() {
        val updated = record.copy(
            date = "2026-03-09", title = "放风筝", photos = listOf(third, first), videos = emptyList()
        )
        val changes = updated.mediaChanges(record, wall)
        assertEquals(setOf(second, video), changes.removed.map { it.url }.toSet())
        val added = changes.added.single()
        assertTrue(wall.none { it.id == added.id })
        assertEquals(third, added.url)
        assertEquals(updated.date, added.date)
        assertEquals("放风筝 - 照片1", added.caption)
        assertEquals(record.id, added.timelineRecordId)
        assertEquals(listOf(added, edited), changes.applyTo(wall))
        assertEquals(TimelineMediaChanges(), updated.mediaChanges(updated, changes.applyTo(wall)))
    }

    @Test
    fun reorderDoesNotRestoreAPhotoDeletedOnTheWallOrDuplicateAnExistingItem() {
        val standalone = edited.copy(id = "standalone", timelineRecordId = null, url = third)
        val missingFirst = listOf(originals[1], originals[2], standalone)
        val reordered = record.copy(photos = listOf(second, first, third))
        assertEquals(TimelineMediaChanges(), reordered.mediaChanges(record, missingFirst))
        val added = record.copy(photos = listOf(third, third), videos = listOf(video, "/test/new.mp4"))
            .mediaChanges(record, wall).added
        assertEquals(listOf(third, "/test/new.mp4"), added.map { it.url })
        assertEquals("video", added.last().mediaType)
        assertEquals(listOf("play", "视频"), added.last().tags)
    }

    @Test
    fun removalUsesExactReferencesAndOnlyTheEditedBabyAndRecord() {
        val migrated = edited.copy(url = "https://new.invalid/photos/x", remoteUrl = first)
        val independent = edited.copy(id = "independent", timelineRecordId = null)
        val sibling = edited.copy(id = "sibling", babyId = "other-baby")
        val other = edited.copy(id = "other", timelineRecordId = "other-record")
        val items = listOf(migrated, independent, sibling, other, originals[1])
        val updated = record.copy(photos = listOf(second))
        val changes = updated.mediaChanges(record, items)
        assertEquals(listOf(migrated), changes.removed)
        assertEquals(items.drop(1), changes.applyTo(items))
    }

    @Test
    fun lateSuccessMergesOnlyTransferFieldsIntoCurrentPhoto() {
        val pending = originals.first()
        val result = wall.uploadedMedia(pending, "https://test.invalid/p", "media/p", "photo", "new", 56L)
        assertEquals(
            edited.copy(
                url = "https://test.invalid/p", remoteUrl = "https://test.invalid/p",
                remotePath = "media/p", sha256 = "new", updatedAt = 56L
            ),
            result
        )
        assertSame(edited, wall.currentMedia(pending))
        assertNull(listOfNotNull(result).currentMedia(pending))
    }

    @Test
    fun delayedReceiptCannotRecreateRemovedMediaOrOverwriteReplacement() {
        val pending = originals.first()
        val empty = record.copy(photos = emptyList(), videos = emptyList())
        val afterRemoval = empty.mediaChanges(record, wall).applyTo(wall)
        assertTrue(afterRemoval.isEmpty())
        val reattached = empty.copy(photos = listOf(first)).mediaChanges(empty, afterRemoval).added
        assertNotEquals(pending.id, reattached.single().id)
        for (items in listOf(
            afterRemoval, reattached, listOf(pending.copy(url = third)), listOf(pending, pending.copy(url = third)),
            listOf(pending.copy(babyId = "other")), listOf(pending.copy(timelineRecordId = "other"))
        )) {
            assertNull(items.currentMedia(pending))
            assertNull(items.uploadedMedia(pending, "https://test.invalid/old", "old", "photo", "late", 99L))
        }
    }

    @Test
    fun dialogOpenedBeforeUploadKeepsCurrentReferencesIncludingMixedEdits() {
        val remote = "https://example.invalid/a/image.jpg"
        val current = record.copy(photos = listOf(remote, second))
        val live = wall.map { if (it.id == edited.id) edited.copy(url = remote, remoteUrl = remote) else it }
        val text = record.copy(title = "改标题").resolveEditedAttachments(record, current, wall, live) ?: error("Expected a valid upload")
        assertEquals(current.photos, text.photos)
        assertEquals(TimelineMediaChanges(), text.mediaChanges(current, live))

        val mixed = record.copy(photos = listOf(third, first)).resolveEditedAttachments(record, current, wall, live) ?: error("Expected a valid upload")
        assertEquals(listOf(third, remote), mixed.photos)
        val changes = mixed.mediaChanges(current, live)
        assertEquals(second, changes.removed.single().url)
        assertEquals(third, changes.added.single().url)
        assertSame(live[1], changes.applyTo(live).last())
    }

    @Test fun mixedEditCannotDetachUnseenAdditionsOrRestoreRemovedAttachments() {
        val draft = record.copy(photos = listOf(first, third))
        for (now in listOf(
            listOf(first), listOf(first, second, "/new"), listOf(first, "/new"), listOf(second, first)
        )) {
            val synced = record.copy(photos = now)
            val latest = synced.mediaChanges(null, emptyList()).added
            assertNull(draft.resolveEditedAttachments(record, synced, wall, latest))
            assertEquals(now, record.copy(title = "改标题").resolveEditedAttachments(record, synced, wall, latest)?.photos)
        }
    }

    @Test fun ambiguousOrUnrelatedReceiptsCannotAuthorizeAttachmentEdits() {
        val url = "https://example.invalid/a"
        val current = record.copy(photos = listOf(url, second))
        val draft = record.copy(photos = listOf(first, third))
        val receipt = edited.copy(url = url, remoteUrl = url)
        for (latest in listOf(listOf(receipt, receipt), listOf(receipt.copy(babyId = "other")),
            listOf(receipt.copy(timelineRecordId = null)), listOf(receipt.copy(remoteUrl = null)))) {
            assertNull(draft.resolveEditedAttachments(record, current, wall, latest))
        }
    }

    @Test fun matchingUrlAndIdAloneCannotOverwriteKnownReplacement() {
        for (replacement in listOf(edited.copy(sha256 = "new"), edited.copy(createdAt = 20),
            edited.copy(mediaType = "video"))) {
            assertNull(listOf(replacement).currentMedia(edited))
        }
        assertSame(edited, listOf(edited).currentMedia(edited.copy(caption = "older")))
    }
}
