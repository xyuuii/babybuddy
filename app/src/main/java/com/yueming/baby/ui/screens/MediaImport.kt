package com.yueming.baby.ui.screens

import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.yueming.baby.data.DataManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun Context.importPickedMedia(uri: Uri, isVideo: Boolean = false): String? {
    val path = withContext(Dispatchers.IO) {
        if (isVideo) DataManager.copyVideoToInternalStorage(uri)
        else DataManager.copyPhotoToInternalStorage(uri)
    }
    if (path == null) Toast.makeText(this, "导入失败，请重试", Toast.LENGTH_SHORT).show()
    return path
}
