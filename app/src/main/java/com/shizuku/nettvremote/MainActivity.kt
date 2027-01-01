package com.shizuku.nettvremote

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.shizuku.nettvremote.ui.ConnectScreen
import com.shizuku.nettvremote.ui.RemoteScreen
import com.shizuku.nettvremote.ui.RemoteTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            RemoteTheme {
                val model: RemoteViewModel = viewModel()
                LifecycleEventEffect(Lifecycle.Event.ON_START) { model.onAppVisible() }
                when (val status = model.status) {
                    is Status.Connected -> RemoteScreen(model, status)
                    else -> ConnectScreen(model, status)
                }
            }
        }
    }
}
