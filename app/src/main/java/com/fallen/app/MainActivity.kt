package com.fallen.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import com.fallen.presentation.theme.StudyTheme

internal data class LearningLaunch(val review: Boolean, val widget: Boolean, val wordId: String?, val owner: String?)

class MainActivity : ComponentActivity() {
    private var launch by mutableStateOf<LearningLaunch?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readLaunch(intent)
        setContent {
            StudyTheme {
                val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }
                LearningEntry(launch = launch, onLaunchHandled = { launch = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readLaunch(intent)
    }

    private fun readLaunch(intent: Intent) {
        val review = intent.getBooleanExtra(REVIEW, false)
        val widget = intent.getBooleanExtra(WIDGET, false)
        if (review || widget) launch = LearningLaunch(review, widget, intent.getStringExtra(WORD), intent.getStringExtra(OWNER))
        listOf(REVIEW, WIDGET, WORD, OWNER).forEach(intent::removeExtra)
    }

    companion object {
        internal const val REVIEW = "fallen.review"
        internal const val WIDGET = "fallen.widget"
        internal const val WORD = "fallen.word"
        internal const val OWNER = "fallen.owner"
    }
}
