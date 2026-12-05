//
//  MainActivity.kt
//  crate
//
//  The single activity: hosts the root view and receives archives other apps
//  hand over ("Open with CRATE").
//

package com.inkcreative.crate.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import com.inkcreative.crate.platform.PlatformFile
import com.inkcreative.crate.platform.PlatformHaptics
import com.inkcreative.crate.viewmodels.CrateViewModel

class MainActivity : ComponentActivity() {
    private val model: CrateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PlatformHaptics.attach(window.decorView)
        setContent {
            // System bar icons follow CRATE's own theme, not the system's.
            val dark = AppSettings.isSilentStage
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            ContentView(model)
        }
        if (savedInstanceState == null) open(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri: Uri = intent.data ?: return
        model.openArchive(PlatformFile(uri))
    }
}
