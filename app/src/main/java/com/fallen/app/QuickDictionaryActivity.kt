package com.fallen.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.fallen.presentation.theme.FallenTheme

/** Text selection/share fallback stays over the originating app. No overlay permission. */
class QuickDictionaryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
            else -> null
        }?.toString()?.trim()?.take(100).orEmpty()
        setContent {
            FallenTheme { LearningEntry(initialQuery = text, quick = true, onClose = { finish() }) }
        }
        window.setLayout((resources.displayMetrics.widthPixels * .94f).toInt(), (resources.displayMetrics.heightPixels * .8f).toInt())
    }
}
