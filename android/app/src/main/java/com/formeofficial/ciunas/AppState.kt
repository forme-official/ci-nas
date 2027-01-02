package com.formeofficial.ciunas

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.formeofficial.ciunas.core.BlockControl
import com.formeofficial.ciunas.core.BlockService
import com.formeofficial.ciunas.core.EmergencyUnblocks
import com.formeofficial.ciunas.core.InstalledApps
import com.formeofficial.ciunas.core.PairedTag
import com.formeofficial.ciunas.core.PairedTags
import com.formeofficial.ciunas.core.Permissions
import com.formeofficial.ciunas.core.Reminders
import com.formeofficial.ciunas.core.Schedule
import com.formeofficial.ciunas.core.ScheduleTimes
import com.formeofficial.ciunas.core.StampCards
import com.formeofficial.ciunas.core.StampCatalog
import com.formeofficial.ciunas.core.Store
import com.formeofficial.ciunas.core.UnblockShop
import com.formeofficial.ciunas.widget.StampWidget
import java.time.LocalDate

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
 * Blocking stops only with a paired Ciúnas, when a timer or the schedule runs
 * out, or with an emergency unblock (after an "Are you sure?" step).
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
    var block by mutableStateOf(store.block)
        private set
    var sessions by mutableStateOf(store.sessions)
        private set
    var cards by mutableStateOf(store.cards)
        private set

    // Settings
    var timerMinutes by mutableStateOf(store.timerMinutes)
        private set
    var breakMinutes by mutableStateOf(store.breakMinutes)
        private set
    var slowDeleting by mutableStateOf(store.slowDeleting)
        private set
    var freeUnblocksOn by mutableStateOf(store.freeUnblocksOn)
        private set
    var scheduleOn by mutableStateOf(store.scheduleOn)
        private set
    var scheduleTimes by mutableStateOf(store.scheduleTimes)
        private set
    var canStartOnTime by mutableStateOf(true)
        private set
    var remindersOn by mutableStateOf(store.remindersOn)
        private set
    var reminderMinutes by mutableStateOf(store.reminderMinutes)
        private set

    // Emergency unblocks
    private var freeThisMonth by mutableStateOf(store.unblocks.remaining())
    var boughtLeft by mutableStateOf(store.bought.left)
        private set
    /** Price of one more, once Google Play has been asked. */
    var unblockPrice by mutableStateOf<String?>(null)
        private set
    /** True while waiting for Google Play. */
    var shopBusy by mutableStateOf(false)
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

    val isBlocking: Boolean get() = block.isOn
    val isOnBreak: Boolean get() = block.breakEndsAt > 0
    val canTakeBreak: Boolean get() = isBlocking && !isOnBreak && breakMinutes > 0
    /** True while a scheduled block runs: the schedule can't be changed then. */
    val scheduleRunning: Boolean get() = isBlocking && block.scheduleEndsAt > 0
    /** Free unblocks that can be used now: none if they are switched off. */
    val freeLeft: Int get() = if (freeUnblocksOn) freeThisMonth else 0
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

    val catalog: StampCatalog = StampCatalog.get(application)
    private val main = Handler(Looper.getMainLooper())

    private val reloadSoon = Runnable { reload() }

    /** The service and Android's alarms change things too, such as when a timer runs out. */
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        main.removeCallbacks(reloadSoon)
        main.post(reloadSoon)
    }
    private var shop: UnblockShop? = null

    init {
        store.prefs.registerOnSharedPreferenceChangeListener(changes)
        refresh()
        if (store.purchaseOpen) shop().settle()
    }

    override fun onCleared() {
        store.prefs.unregisterOnSharedPreferenceChangeListener(changes)
        main.removeCallbacks(reloadSoon)
        shop?.close()
    }

    /** Called whenever the app comes to the front. */
    fun refresh() {
        canSeeOpenApp = Permissions.canSeeOpenApp(context)
        canCoverApps = Permissions.canCoverApps(context)
        canStartOnTime = Schedule.canStartOnTime(context)
        Schedule.sync(context)
        reload()
        // Forget apps that have been uninstalled. Not while blocking, in case one is only updating.
        if (!isBlocking) {
            val installed = chosenApps.filter { InstalledApps.isInstalled(context, it) }.toSet()
            if (installed != chosenApps) chooseApps(installed)
        }
        BlockService.sync(context)
        Reminders.check(context)
        StampWidget.update(context)
    }

    private fun reload() {
        val now = System.currentTimeMillis()
        block = store.block.at(now)
        sessions = store.sessions
        cards = store.cards
        chosenApps = store.chosenApps
        scheduleOn = store.scheduleOn
        scheduleTimes = store.scheduleTimes
        remindersOn = store.remindersOn
        freeThisMonth = store.unblocks.remaining()
        boughtLeft = store.bought.left
    }

    fun finishSetup() {
        store.setupDone = true
        setupDone = true
    }

    fun chooseApps(apps: Set<String>) {
        if (isBlocking) return
        store.chosenApps = apps
        chosenApps = apps
        Schedule.sync(context)
        Reminders.check(context)
    }

    // Settings

    fun changeTimer(minutes: Int) {
        store.timerMinutes = minutes
        timerMinutes = minutes
    }

    fun changeBreak(minutes: Int) {
        if (isBlocking) return
        store.breakMinutes = minutes
        breakMinutes = minutes
    }

    fun changeSlowDeleting(on: Boolean) {
        if (isBlocking) return
        store.slowDeleting = on
        slowDeleting = on
    }

    fun changeFreeUnblocks(on: Boolean) {
        if (isBlocking) return
        store.freeUnblocksOn = on
        freeUnblocksOn = on
    }

    // Schedule

    val scheduleVideoSeen: Boolean get() = store.scheduleVideoSeen

    fun videoSeen() {
        store.scheduleVideoSeen = true
    }

    fun saveSchedule(times: ScheduleTimes) {
        if (scheduleRunning || !times.isValid) return
        // A time already under way is left alone.
        if (!scheduleOn || times != scheduleTimes) store.scheduleSavedAt = System.currentTimeMillis()
        store.scheduleTimes = times
        store.scheduleOn = true
        Schedule.sync(context)
        reload()
        if (!canStartOnTime) askToStartOnTime()
    }

    fun turnOffSchedule() {
        if (scheduleRunning) return
        store.scheduleOn = false
        Schedule.sync(context)
        reload()
    }

    fun askToStartOnTime() {
        notice = Notice(
            "One more thing",
            "Android needs your OK for Ciúnas to start blocking at the exact time. On the next page, switch on Ciúnas. Without this, a schedule may start late or not at all.",
            actionLabel = "Open settings",
            action = Permissions::askToStartOnTime,
        )
    }

    // Reminders

    /** Call once notifications are allowed. */
    fun turnOnReminders() {
        store.remindersFrom = System.currentTimeMillis()
        store.remindersOn = true
        remindersOn = true
        Reminders.check(context)
    }

    fun turnOffReminders() {
        store.remindersOn = false
        remindersOn = false
        Reminders.check(context)
    }

    fun changeReminder(minutes: Int) {
        store.remindersFrom = System.currentTimeMillis()
        store.reminderMinutes = minutes
        reminderMinutes = minutes
        Reminders.check(context)
    }

    fun notificationsRefused() {
        notice = Notice(
            "Notifications are off",
            "To get reminders, allow notifications for Ciúnas in Android's settings. Then turn reminders on again.",
            actionLabel = "Open settings",
            action = Permissions::openNotificationSettings,
        )
    }

    // Stamps

    /** Places today's stamp. Returns false if it isn't ready. */
    fun stamp(blockedToday: Long): Boolean {
        val today = LocalDate.now()
        if (!StampCards.canStamp(StampCards.current(cards, today), blockedToday, today)) return false
        store.cards = StampCards.stamp(cards, catalog, today)
        cards = store.cards
        StampWidget.update(context)
        return true
    }

    var wonBackShown: Long by store::wonBackShown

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
        // With no Ciúnas left, nothing could stop a scheduled block early.
        if (tags.isEmpty()) turnOffSchedule()
    }

    // Start and stop

    fun startFromPhone() {
        if (missingStep != null || isBlocking) return
        BlockControl.start(context, timerMinutes)
        reload()
    }

    fun startWithTag() {
        if (missingStep != null || isBlocking) return
        startScan("Hold your Ciúnas to the back of your phone to start blocking.", pairedIds()) {
            startFromPhone()
        }
    }

    /** Lifts the block for the break length set in Settings. It comes back by itself. */
    fun takeBreak() {
        if (!canTakeBreak) return
        BlockControl.startBreak(context, breakMinutes)
        reload()
    }

    /** Needs a paired Ciúnas. */
    fun stopWithTag() {
        if (!isBlocking) return
        startScan("Hold your Ciúnas to the back of your phone to stop blocking.", pairedIds()) { stop() }
    }

    private fun stop() {
        BlockControl.stop(context)
        reload()
    }

    // Emergency unblock

    /**
     * Stops without a Ciúnas. Uses a free unblock first, then a bought one.
     * The screen asks "Are you sure?" before calling this.
     */
    fun emergencyUnblock() {
        if (!isBlocking) return
        val free = if (freeUnblocksOn) store.unblocks.useOne() else null
        if (free != null) {
            store.unblocks = free
        } else {
            store.bought = store.bought.useOne() ?: return reload()
        }
        stop()
    }

    /** Asks Google Play for the current price, just before offering to sell one. */
    fun loadUnblockPrice(then: () -> Unit) {
        if (shopBusy) return
        shopBusy = true
        shop().load { price ->
            shopBusy = false
            unblockPrice = price
            reload()
            then()
        }
    }

    fun buyUnblock(activity: Activity) {
        if (!isBlocking || shopBusy) return
        shopBusy = true
        shop().buy(activity)
    }

    private fun shop() = shop ?: UnblockShop(context, ::purchaseChanged).also { shop = it }

    private fun purchaseChanged(outcome: UnblockShop.Outcome) {
        shopBusy = false
        reload()
        when (outcome) {
            // Used straight away. If blocking ended in the meantime, it is kept for next time.
            UnblockShop.Outcome.BOUGHT -> emergencyUnblock()
            UnblockShop.Outcome.CANCELLED -> {}
            UnblockShop.Outcome.WAITING -> notice = Notice(
                "Waiting for approval",
                "Your unblock will be added once the purchase is approved. Blocking is still on.",
            )
            UnblockShop.Outcome.FAILED -> notice = Notice(
                "The purchase did not go through",
                "Check your internet connection and try again. Blocking is still on.",
            )
        }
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
