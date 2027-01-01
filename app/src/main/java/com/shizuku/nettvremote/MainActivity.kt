package com.shizuku.nettvremote

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.shizuku.nettvremote.ui.RemoteApp
import com.shizuku.nettvremote.ui.RemoteTheme

class MainActivity : ComponentActivity() {
    private val model: RemoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // Turning the phone or reopening the app from the recents must not send it again.
        val reopened = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !reopened) openShared(intent)
        setContent { RemoteTheme { RemoteApp(model) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openShared(intent)
    }

    private fun openShared(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.take(MAX_SHARED_TEXT)
        if (!text.isNullOrBlank()) model.openShared(text)
    }

    override fun onStart() {
        super.onStart()
        model.onShown()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) model.onHidden()
    }

    private companion object {
        const val MAX_SHARED_TEXT = 4_000
    }
}
