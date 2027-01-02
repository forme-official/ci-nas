package com.formeofficial.ciunas

import android.app.Application
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.formeofficial.ciunas.core.BlockService
import com.formeofficial.ciunas.core.EmergencyUnblocks
import com.formeofficial.ciunas.core.InstalledApps
import com.formeofficial.ciunas.core.PairedTag
import com.formeofficial.ciunas.core.PairedTags
import com.formeofficial.ciunas.core.Permissions
import com.formeofficial.ciunas.core.Store

/** A short message shown in a popup, with an optional second button. */
class Notice(
    val title: String,
    val text: String,
    val actionLabel: String? = null,
    val action: (Context) -> Unit = {},
)

/** A scan in progress, shown as the "Ready to scan" sheet. */
class Scan(
    val prompt: String,
    /** If set, any other Ciúnas is refused. */
    val allowedIds: Set<String>?,
    val onRead: (String) -> Unit,
)

/**
 * Everything the screens need to know, and every action they can take.
 *
 * Blocking stops only with a paired Ciúnas, or with an emergency unblock
 * (3 each month, after an "Are you sure?" step).
 */
class AppState(application: Application) : AndroidViewModel(application) {
    private val context: Context get() = getApplication()
    private val store = Store(application)

    var setupDone by mutableStateOf(store.setupDone)
        private set
    var chosenApps by mutableStateOf(store.chosenApps)
        private set
    var pairedTags by mutableStateOf(store.pairedTags)
        private set
    var blockStartedAt by mutableStateOf(store.blockStartedAt)
        private set
    var unblocksLeft by mutableStateOf(store.unblocks.remaining())
        private set
    var canSeeOpenApp by mutableStateOf(false)
        private set
    var canCoverApps by mutableStateOf(false)
        private set
    var notice by mutableStateOf<Notice?>(null)
    var scan by mutableStateOf<Scan?>(null)
        private set
    /** Why the last tag was refused, shown inside the scan sheet. */
    var scanProblem by mutableStateOf<String?>(null)
        private set
    /** True for a moment after a good read, while the sheet shows its tick. */
    var scanRead by mutableStateOf(false)
        private set

    val isBlocking: Boolean get() = blockStartedAt > 0
    val allowed: Boolean get() = canSeeOpenApp && canCoverApps
    val hasPairedTag: Boolean get() = pairedTags.isNotEmpty()

    /** What still has to be done before blocking can start, or null if ready. */
    val missingStep: String?
        get() = when {
            !allowed -> "Allow Ciúnas to block apps in Settings first."
            chosenApps.isEmpty() -> "Choose apps to block in Settings first."
            !hasPairedTag -> "Pair your Ciúnas in Settings first."
            else -> null
        }

    init {
        refresh()
    }

    /** Called whenever the app comes to the front. */
    fun refresh() {
        canSeeOpenApp = Permissions.canSeeOpenApp(context)
        canCoverApps = Permissions.canCoverApps(context)
        blockStartedAt = store.blockStartedAt
        unblocksLeft = store.unblocks.remaining()
        // Forget apps that have been uninstalled. Not while blocking, in case one is only updating.
        if (!isBlocking) {
            val installed = chosenApps.filter { InstalledApps.isInstalled(context, it) }.toSet()
            if (installed != chosenApps) chooseApps(installed)
        }
        BlockService.sync(context)
    }

    fun finishSetup() {
        store.setupDone = true
        setupDone = true
    }

    fun chooseApps(apps: Set<String>) {
        if (isBlocking) return
        store.chosenApps = apps
        chosenApps = apps
    }

    /** Opens the Android page for whichever permission is still missing. */
    fun askForMissingPermission(from: Context) {
        if (!canSeeOpenApp) Permissions.askToSeeOpenApp(from) else Permissions.askToCoverApps(from)
    }

    // Ciúnas

    /** Pairs a Ciúnas and adds it to the list. Never while blocking. */
    fun pair(then: () -> Unit = {}) {
        if (isBlocking) return
        startScan("Hold your Ciúnas to the back of your phone.", allowedIds = null) { id ->
            val known = pairedTags.find { it.id == id }
            if (known != null) {
                notice = Notice("Already paired", "This one is ${known.name}. It is ready to use.")
            } else {
                saveTags(pairedTags + PairedTag(id, PairedTags.nextName(pairedTags)))
            }
            then()
        }
    }

    fun rename(tag: PairedTag, name: String) {
        if (isBlocking || name.isBlank()) return
        saveTags(pairedTags.map { if (it.id == tag.id) it.copy(name = name.trim()) else it })
    }

    fun remove(tag: PairedTag) {
        if (isBlocking) return
        saveTags(pairedTags.filter { it.id != tag.id })
    }

    private fun saveTags(tags: List<PairedTag>) {
        store.pairedTags = tags
        pairedTags = tags
    }

    // Start and stop

    fun startFromPhone() {
        if (missingStep != null || isBlocking) return
        setBlocking(System.currentTimeMillis())
    }

    fun startWithTag() {
        if (missingStep != null || isBlocking) return
        startScan("Hold your Ciúnas to the back of your phone to start blocking.", pairedIds()) {
            startFromPhone()
        }
    }

    /** The only way to stop, apart from an emergency unblock. It needs a paired Ciúnas. */
    fun stopWithTag() {
        if (!isBlocking) return
        startScan("Hold your Ciúnas to the back of your phone to stop blocking.", pairedIds()) {
            setBlocking(0)
        }
    }

    /** Stops without a Ciúnas. The screen asks "Are you sure?" before calling this. */
    fun emergencyUnblock() {
        if (!isBlocking) return
        val after = store.unblocks.useOne() ?: return refresh()
        store.unblocks = after
        unblocksLeft = after.remaining()
        setBlocking(0)
    }

    private fun setBlocking(startedAt: Long) {
        store.blockStartedAt = startedAt
        blockStartedAt = startedAt
        BlockService.sync(context)
    }

    private fun pairedIds() = pairedTags.map { it.id }.toSet()

    // Scanning

    private fun startScan(prompt: String, allowedIds: Set<String>?, onRead: (String) -> Unit) {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        notice = when {
            adapter == null -> Notice("No NFC", "This phone cannot read your Ciúnas.")
            !adapter.isEnabled -> Notice(
                "NFC is off",
                "Your phone uses NFC to read your Ciúnas. Switch it on, then come back and try again.",
                actionLabel = "Open settings",
                action = { it.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
            )
            else -> {
                scanProblem = null
                scanRead = false
                scan = Scan(prompt, allowedIds, onRead)
                null
            }
        }
    }

    /** Called with the chip's ID whenever a tag touches the phone. Ignored unless scanning. */
    fun tagTouched(bytes: ByteArray) {
        val current = scan ?: return
        if (scanRead) return
        val id = PairedTags.idOf(bytes)
        when {
            id == null -> scanProblem = "This kind of tag cannot be used as a Ciúnas."
            current.allowedIds != null && id !in current.allowedIds ->
                scanProblem = "That Ciúnas is not paired with this phone."
            else -> {
                scanProblem = null
                scanRead = true
                current.onRead(id)
            }
        }
    }

    fun closeScan() {
        scan = null
    }
}
