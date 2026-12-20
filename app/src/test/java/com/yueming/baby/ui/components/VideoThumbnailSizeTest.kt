package com.yueming.baby.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoThumbnailSizeTest {
    @Test
    fun landscapeAndPortraitFramesKeepTheirAspectRatio() {
        assertEquals(320 to 180, videoThumbnailSize(1920, 1080, 320))
        assertEquals(180 to 320, videoThumbnailSize(1080, 1920, 320))
        assertEquals(400 to 225, videoThumbnailSize(3840, 2160, 400))
        assertEquals(225 to 400, videoThumbnailSize(2160, 3840, 400))
    }

    @Test
    fun smallFramesAreNotEnlarged() {
        assertEquals(160 to 90, videoThumbnailSize(160, 90, 320))
        assertEquals(320 to 320, videoThumbnailSize(320, 320, 320))
    }

    @Test
    fun sizesRoundToTheNearestPixelAndStayPositive() {
        assertEquals(320 to 213, videoThumbnailSize(1001, 667, 320))
        assertEquals(1 to 320, videoThumbnailSize(1, 4096, 320))
        assertEquals(400 to 1, videoThumbnailSize(4096, 1, 400))
    }
}
