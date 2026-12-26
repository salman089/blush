package com.blushstudio.draw

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.blushstudio.draw.ui.BlushApp
import com.blushstudio.draw.ui.Rotation

/** Lets the drawing screen save when the app leaves the foreground. */
object AppHooks {
    var onPause: (() -> Unit)? = null
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Rotation.apply(this)
        setContent { BlushApp() }
    }

    override fun onPause() {
        AppHooks.onPause?.invoke()
        super.onPause()
    }
}
