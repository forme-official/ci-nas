package com.formeofficial.ciunas

import android.graphics.Color
import android.nfc.NfcAdapter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.formeofficial.ciunas.ui.CiunasApp
import com.formeofficial.ciunas.ui.CiunasTheme

class MainActivity : ComponentActivity() {
    private val state: AppState by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent { CiunasTheme { CiunasApp(state) } }
    }

    override fun onResume() {
        super.onResume()
        state.refresh()
        // On the whole time Ciúnas is open, so a touch never opens a web page instead.
        // The ID is ignored unless a scan is showing. Nothing is ever written to the tag.
        NfcAdapter.getDefaultAdapter(this)?.enableReaderMode(
            this,
            { tag -> runOnUiThread { state.tagTouched(tag.id) } },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V or
                NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            null,
        )
    }

    override fun onPause() {
        NfcAdapter.getDefaultAdapter(this)?.disableReaderMode(this)
        super.onPause()
    }
}
