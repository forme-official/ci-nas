package com.formeofficial.ciunas

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.formeofficial.ciunas.core.ShieldMessages
import com.formeofficial.ciunas.core.Store
import com.formeofficial.ciunas.ui.BlockedScreen
import com.formeofficial.ciunas.ui.CiunasTheme
import java.time.LocalTime

/** The screen shown over a blocked app. It cannot unblock anything: it only closes the app. */
class BlockedActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val message = ShieldMessages.next(LocalTime.now().hour)
        // Back would show the blocked app again for a moment.
        onBackPressedDispatcher.addCallback(this) { goHome() }
        setContent { CiunasTheme { BlockedScreen(message, onClose = ::goHome) } }
    }

    override fun onResume() {
        super.onResume()
        val block = Store(this).block.at(System.currentTimeMillis())
        if (!block.isOn || block.isOnBreak(System.currentTimeMillis())) finish()
    }

    override fun onStop() {
        super.onStop()
        // A fresh one, with a new message, next time.
        if (!isChangingConfigurations) finish()
    }
}

/** Shows the phone's Home screen. */
fun Activity.goHome() = startActivity(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
)
