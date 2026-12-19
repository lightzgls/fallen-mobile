package com.fallen.app

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.fallen.BuildConfig
import com.fallen.presentation.theme.StudyTheme

internal data class LearningLaunch(val review: Boolean, val widget: Boolean, val wordId: String?, val owner: String?)

// Direct ComponentActivity; the FragmentActivity permission bug checked by this lint rule does not apply.
@android.annotation.SuppressLint("InvalidFragmentVersionForActivityResult")
class MainActivity : ComponentActivity() {
    private var launch by mutableStateOf<LearningLaunch?>(null)
    private val localNetworkPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        showApp()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readLaunch(intent)
        if (BuildConfig.USE_FIREBASE_EMULATORS && Build.VERSION.SDK_INT >= 37 &&
            checkSelfPermission(LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            // Paint the app's background behind the dialog; the app itself waits so its first calls can reach the emulator.
            setContent { StudyTheme(window) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) } }
            localNetworkPermission.launch(LOCAL_NETWORK)
        } else showApp()
    }

    private fun showApp() {
        setContent { StudyTheme(window) { LearningEntry(launch = launch, onLaunchHandled = { launch = null }) } }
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
        private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
        internal const val REVIEW = "fallen.review"
        internal const val WIDGET = "fallen.widget"
        internal const val WORD = "fallen.word"
        internal const val OWNER = "fallen.owner"
    }
}
