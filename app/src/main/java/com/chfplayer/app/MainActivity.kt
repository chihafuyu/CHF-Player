package com.chfplayer.app

import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.chfplayer.app.ui.navigation.AppNav
import com.chfplayer.app.ui.theme.CHFTheme

/** Shared flags so the activity can offer PiP while the player screen is up. */
object PipState {
    var activePlayer = mutableStateOf(false)
    var isInPip = mutableStateOf(false)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as CHFPlayerApplication).container
        setContent {
            CHFTheme {
                AppNav(container)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PipState.activePlayer.value) {
            try {
                val params =
                    android.app.PictureInPictureParams
                        .Builder()
                        .setAspectRatio(Rational(16, 9))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.setSeamlessResizeEnabled(true)
                }
                enterPictureInPictureMode(params.build())
            } catch (_: Exception) {
                // PiP is best-effort; playback continues in the background activity.
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PipState.isInPip.value = isInPictureInPictureMode
    }
}
