package com.yueming.baby.data

import com.yueming.baby.data.DataManager.MediaUploadEvent
import com.yueming.baby.data.DataManager.MediaUploadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUploadEventTest {
    @Test
    fun localImportNeedsNeitherRetryNorRemoteSuccess() {
        val local = MediaUploadEvent("photo-a", MediaUploadStatus.LOCAL_ONLY, "上传失败")
        assertNull(local.failureMessage)
        assertFalse(local.success)
        assertNull(local.remoteUrl)
    }

    @Test
    fun realFailuresKeepRetryRegardlessOfMessage() {
        for (message in listOf("NAS 未配置", "验证失败", "")) {
            val failure = MediaUploadEvent("photo-b", MediaUploadStatus.FAILED, message)
            assertEquals(message, failure.failureMessage)
            assertFalse(failure.success)
        }
    }

    @Test
    fun verifiedUploadClearsFailure() {
        val verified = MediaUploadEvent("photo-b", MediaUploadStatus.VERIFIED, "已验证")
        assertTrue(verified.success)
        assertNull(verified.failureMessage)
    }
}
