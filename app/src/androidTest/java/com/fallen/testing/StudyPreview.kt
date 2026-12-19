package com.fallen.testing

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

internal fun ComposeContentTestRule.studyPreview(name: String) {
    val prefix = InstrumentationRegistry.getArguments().getString("preview") ?: return
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    File(context.getExternalFilesDir(null), "$prefix-$name.png").outputStream().use {
        onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
    }
}
