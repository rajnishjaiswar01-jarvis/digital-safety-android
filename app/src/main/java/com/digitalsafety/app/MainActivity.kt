package com.digitalsafety.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.digitalsafety.app.core.theme.DigitalSafetyTheme
import com.digitalsafety.app.navigation.AppNavigation

/**
 * Single-activity host.
 *
 * All screens are Compose destinations managed by Navigation Compose.
 * Edge-to-edge enabled for modern Android look.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            DigitalSafetyTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavigation()
                }
            }
        }
    }
}
