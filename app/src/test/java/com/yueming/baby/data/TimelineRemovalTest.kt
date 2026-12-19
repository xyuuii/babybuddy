package com.yueming.baby.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class TimelineRemovalTest {
    private val a = TimelineRecord(
        "record", "a", "2026-03-06", "春游", "虚构记录", "play",
        photos = listOf("/a/photo.jpg"), videos = listOf("/a/video.mp4")
    )
    private val b = a.copy(id = "other", babyId = "b", title = "画画")
    private val photo = PhotoEntry("photo", "a", "/a/photo.jpg", "说明", a.date, a.id)
    private val video = PhotoEntry("video", "a", "/a/video.mp4", "说明", a.date, a.id, mediaType = "video")
    private val other = photo.copy(id = "otherPhoto", babyId = "b", timelineRecordId = b.id)
    private val records = listOf(a, b)
    private val wall = listOf(photo, video, other)

    @Test
    fun rejectsMissingOwnersAndDuplicateOrStaleRecordsBeforeConfirmation() {
        assertNull(TimelineRemoval.capture("", a, records, wall))
        assertNull(TimelineRemoval.capture("b", a, records, wall))
        assertNull(TimelineRemoval.capture("a", a, listOf(a, b.copy(id = a.id)), wall))
        assertNull(TimelineRemoval.capture("a", a, listOf(a.copy(title = "改过了")), wall))
        val legacy = a.copy(babyId = "")
        assertNull(TimelineRemoval.capture("a", legacy, listOf(legacy), emptyList()))
        val noId = a.copy(id = "")
        assertNull(TimelineRemoval.capture("a", noId, listOf(noId), emptyList()))
    }

    @Test
    fun rejectsAmbiguousLinksWrongBabyAndSameFileNameInAnotherFolder() {
        for (invalid in listOf(
            other.copy(id = photo.id), other.copy(timelineRecordId = a.id),
            photo.copy(id = "new", url = "/unrelated/photo.jpg"), photo.copy(id = "")
        )) {
            assertNull(TimelineRemoval.capture("a", a, records, wall + invalid))
        }
    }

    @Test
    fun rechecksTheWholeRequestWhenTheUserConfirms() {
        val request = requireNotNull(TimelineRemoval.capture("a", a, records, wall))
        assertEquals(2, request.mediaCount)
        assertNull(request.confirmedMedia("b", records, wall))
        assertNull(request.confirmedMedia("a", listOf(b), wall))
        assertNull(request.confirmedMedia("a", records + b.copy(id = a.id), wall))
        assertNull(request.confirmedMedia("a", listOf(a.copy(title = "新标题")), wall))
        assertNull(request.confirmedMedia("a", records, wall - photo))
        assertNull(request.confirmedMedia("a", records, wall + photo.copy(id = "extra")))
        assertNull(request.confirmedMedia("a", records, listOf(photo.copy(caption = "另改的说明"), video)))
        assertNull(request.confirmedMedia("a", records, listOf(photo.copy(url = "https://demo.invalid/a"), video)))
    }

    @Test
    fun retainedIndependentPhotosAndChangesToOthersAreOutsideTheDeletion() {
        val standalone = photo.copy(id = "manual", timelineRecordId = null)
        val request = requireNotNull(TimelineRemoval.capture("a", a, records, wall + standalone))
        val refreshed = photo.copy()
        val latestWall = listOf(standalone, other.copy(caption = "改过了"), video, refreshed)
        val linked = requireNotNull(request.confirmedMedia("a", records.reversed(), latestWall))
        assertEquals(setOf(photo.id, video.id), linked.map { it.id }.toSet())
        assertSame(refreshed, linked.single { it.id == photo.id })
    }

    @Test
    fun acceptsAnExistingExactRemoteAliasButNeverRecreatesAnAbsentWallEntry() {
        val migrated = photo.copy(url = "https://demo.invalid/files/media/photo.jpg", remotePath = photo.url)
        val request = requireNotNull(TimelineRemoval.capture("a", a, records, listOf(migrated)))
        assertEquals(listOf(migrated), request.confirmedMedia("a", records, listOf(migrated)))
        val detached = requireNotNull(TimelineRemoval.capture("a", a, records, listOf(other)))
        assertEquals(emptyList<PhotoEntry>(), detached.confirmedMedia("a", records, listOf(other)))
    }
}
