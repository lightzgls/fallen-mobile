package vn.fallen.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import vn.fallen.mobile.feature.home.HomeScreen
import vn.fallen.mobile.ui.theme.FallenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FallenTheme {
                HomeScreen()
            }
        }
    }
}
