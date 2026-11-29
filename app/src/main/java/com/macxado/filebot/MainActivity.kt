package com.macxado.filebot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.macxado.filebot.net.Prefs
import com.macxado.filebot.ui.App
import com.macxado.filebot.ui.S

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        S.init(this)
        Prefs.init(this)
        setContent { App() }
    }
}
