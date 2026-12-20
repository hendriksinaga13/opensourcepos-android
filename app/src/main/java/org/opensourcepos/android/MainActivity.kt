package org.opensourcepos.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.opensourcepos.android.ui.navigation.OsposAppRoot
import org.opensourcepos.android.ui.theme.OsposTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as OsposApplication
        setContent {
            OsposTheme {
                OsposAppRoot(container = app.container)
            }
        }
    }
}
