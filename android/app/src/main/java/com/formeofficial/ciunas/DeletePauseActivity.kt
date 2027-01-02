package com.formeofficial.ciunas

import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.formeofficial.ciunas.core.Store
import com.formeofficial.ciunas.ui.CiunasTheme
import com.formeofficial.ciunas.ui.DeletePauseScreen

/**
 * Shown when someone goes to delete an app while blocking is on. It makes them
 * wait a minute, then lets them. Google Play does not allow an app to stop
 * itself being deleted, so there is always a way through.
 */
class DeletePauseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { goHome() }
        setContent {
            CiunasTheme {
                DeletePauseScreen(
                    onKeep = ::goHome,
                    onDelete = {
                        openUntil = SystemClock.elapsedRealtime() + OPEN_FOR
                        goHome()
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!Store(this).block.at(System.currentTimeMillis()).isOn) finish()
    }

    override fun onStop() {
        super.onStop()
        // Leaving it starts the wait again next time.
        if (!isChangingConfigurations) finish()
    }

    companion object {
        const val WAIT_SECONDS = 60
        const val OPEN_MINUTES = 5
        private const val OPEN_FOR = OPEN_MINUTES * 60_000L
        private var openUntil = 0L

        /** True for a few minutes after someone waited and chose to delete. */
        fun isDeletingOpen(): Boolean = SystemClock.elapsedRealtime() < openUntil
    }
}
