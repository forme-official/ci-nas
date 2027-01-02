import FamilyControls
import SwiftUI
import UserNotifications

/// A short message shown to the user in a popup.
struct Notice {
  let title: String
  let text: String
}

/// Everything the screens need to know, and every action they can take.
///
/// Blocking stops only with a paired Ciúnas, or with an emergency unblock
/// (a few each month, after an "Are you sure?" step).
final class AppState: ObservableObject {
  private enum Keys {
    static let selection = "chosenApps"
    static let stopAppDeletion = "stopAppDeletion"
    static let timerMinutes = "timerMinutes"
    static let breakMinutes = "breakMinutes"
    static let freeUnblocksOn = "emergencyAllowed"
    static let remindersOn = "remindersOn"
    static let reminderMinutes = "reminderMinutes"
    static let scheduleOn = "scheduleOn"
    static let scheduleTimes = "scheduleTimes"
  }

  @Published var selection: FamilyActivitySelection {
    didSet {
      saveSelection()
      syncReminders()
      syncSchedule()
    }
  }

  @Published var stopAppDeletion: Bool {
    didSet {
      UserDefaults.standard.set(stopAppDeletion, forKey: Keys.stopAppDeletion)
      syncSchedule()
    }
  }

  /// Chosen on Home before starting. 0 means no timer: only the key stops it.
  @Published var timerMinutes: Int {
    didSet { UserDefaults.standard.set(timerMinutes, forKey: Keys.timerMinutes) }
  }

  /// Set in Settings. 0 means breaks are off.
  @Published var breakMinutes: Int {
    didSet { UserDefaults.standard.set(breakMinutes, forKey: Keys.breakMinutes) }
  }

  /// Set in Settings, on by default. Off means no free emergency unblocks:
  /// one has to be bought.
  @Published var freeUnblocksOn: Bool {
    didSet { UserDefaults.standard.set(freeUnblocksOn, forKey: Keys.freeUnblocksOn) }
  }

  /// Off until switched on in setup or Settings.
  @Published private(set) var remindersOn: Bool {
    didSet {
      UserDefaults.standard.set(remindersOn, forKey: Keys.remindersOn)
      syncReminders()
    }
  }

  /// Time on the chosen apps before the reminder.
  @Published var reminderMinutes: Int {
    didSet {
      UserDefaults.standard.set(reminderMinutes, forKey: Keys.reminderMinutes)
      syncReminders()
    }
  }

  /// Off until switched on in Settings.
  @Published private(set) var scheduleOn: Bool
  @Published private(set) var scheduleTimes: Schedule.Times
  /// True while a scheduled block runs: the schedule can't be changed then.
  @Published private(set) var scheduleRunning = false

  /// Every Ciúnas paired with this iPhone. Any of them starts and stops blocking.
  @Published private(set) var pairedTags: [PairedTag]
  @Published private(set) var isBlocking: Bool {
    didSet { if !scanning { shownBlocking = isBlocking } }
  }
  /// What Home shows. It waits for Apple's scan sheet to close, so the change is seen.
  @Published private(set) var shownBlocking = false
  /// True while Apple's scan sheet is up.
  @Published private(set) var scanning = false {
    didSet { if !scanning { shownBlocking = isBlocking } }
  }
  @Published private(set) var endsAt: Date? = nil
  @Published private(set) var breakEndsAt: Date? = nil
  @Published private(set) var screenTimeAllowed: Bool
  @Published private(set) var sessions: [BlockSession]
  /// Free emergency unblocks left this month.
  @Published private(set) var emergencyLeft: Int
  /// Bought ones not used yet. Used only after the free ones.
  @Published private(set) var boughtLeft: Int
  /// Price of one more, once the App Store has been asked.
  @Published private(set) var unblockPrice: String?
  /// True while waiting for the App Store.
  @Published private(set) var shopBusy = false
  @Published var notice: Notice?

  private let reader = KeyReader()
  private let store = SessionStore()
  private var purchaseListener: Task<Void, Never>?
  private var wakeUp: Task<Void, Never>?

  init() {
    selection = Self.loadSelection()
    // On unless the user has switched it off.
    stopAppDeletion = UserDefaults.standard.object(forKey: Keys.stopAppDeletion) as? Bool ?? true
    timerMinutes = UserDefaults.standard.integer(forKey: Keys.timerMinutes)
    breakMinutes = UserDefaults.standard.integer(forKey: Keys.breakMinutes)
    freeUnblocksOn = UserDefaults.standard.object(forKey: Keys.freeUnblocksOn) as? Bool ?? true
    remindersOn = UserDefaults.standard.bool(forKey: Keys.remindersOn)
    reminderMinutes =
      UserDefaults.standard.object(forKey: Keys.reminderMinutes) as? Int ?? Reminders.defaultMinutes
    scheduleOn = UserDefaults.standard.bool(forKey: Keys.scheduleOn)
    scheduleTimes =
      UserDefaults.standard.data(forKey: Keys.scheduleTimes)
      .flatMap { try? JSONDecoder().decode(Schedule.Times.self, from: $0) } ?? Schedule.Times()
    pairedTags = PairedTags.load()
    BlockControl.reconcile(
      screenTimeOff: AuthorizationCenter.shared.authorizationStatus != .approved)
    Schedule.startIfDue()
    isBlocking = BlockControl.isBlocking()
    screenTimeAllowed = AuthorizationCenter.shared.authorizationStatus == .approved
    sessions = store.sessions
    emergencyLeft = EmergencyUnblocks.remaining()
    boughtLeft = BoughtUnblocks.remaining()
    readBlockState()
    syncSessionWithBlock()
    syncReminders()
    syncSchedule()
    shownBlocking = isBlocking
    Task { @MainActor [weak self] in
      self?.purchaseListener = UnblockShop.listen { [weak self] in self?.refresh() }
    }
  }

  // MARK: - What the screens show

  var chosenCount: Int {
    selection.applicationTokens.count
      + selection.categoryTokens.count
      + selection.webDomainTokens.count
  }

  var hasChosenApps: Bool { chosenCount > 0 }

  var hasPairedKey: Bool { !pairedTags.isEmpty }

  var canStart: Bool {
    screenTimeAllowed && hasChosenApps && hasPairedKey
  }

  /// What still needs doing before blocking can start, if anything.
  var missingStep: String? {
    if !screenTimeAllowed { return "Allow Screen Time in Settings first." }
    if !hasChosenApps { return "Choose apps to block in Settings first." }
    if !hasPairedKey { return "Pair your Ciúnas in Settings first." }
    return nil
  }

  /// When the current block started, if known.
  var blockStarted: Date? {
    isBlocking ? store.open?.start : nil
  }

  var isOnBreak: Bool { breakEndsAt != nil }

  var canTakeBreak: Bool { isBlocking && !isOnBreak && breakMinutes > 0 }

  /// Called whenever the app comes to the front.
  func refresh() {
    BlockControl.reconcile(
      screenTimeOff: AuthorizationCenter.shared.authorizationStatus != .approved)
    Schedule.startIfDue()
    isBlocking = BlockControl.isBlocking()
    readBlockState()
    screenTimeAllowed = AuthorizationCenter.shared.authorizationStatus == .approved
    pairedTags = PairedTags.load()
    emergencyLeft = EmergencyUnblocks.remaining()
    boughtLeft = BoughtUnblocks.remaining()
    syncSessionWithBlock()
    syncReminders()
    syncSchedule()
  }

  // MARK: - Screen Time permission

  func askForScreenTime(then done: @escaping (Bool) -> Void = { _ in }) {
    Task {
      do {
        try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        await MainActor.run {
          self.screenTimeAllowed = true
          done(true)
        }
      } catch {
        await MainActor.run {
          self.screenTimeAllowed = false
          self.notice = Notice(
            title: "Screen Time was not allowed",
            text: "Ciúnas cannot block apps without it. Please try again and tap Allow."
          )
          done(false)
        }
      }
    }
  }

  // MARK: - Reminders

  /// Asks to send notifications, the only time Ciúnas does, then switches reminders on.
  func turnOnReminders(then done: @escaping () -> Void = {}) {
    Task { @MainActor in
      let allowed =
        (try? await UNUserNotificationCenter.current().requestAuthorization(options: [
          .alert, .sound,
        ])) ?? false
      remindersOn = allowed
      if !allowed {
        notice = Notice(
          title: "Notifications are off",
          text: "To get reminders, open your iPhone's Settings, then Notifications, then Ciúnas, and allow them. Then turn reminders on again."
        )
      }
      done()
    }
  }

  func turnOffReminders() {
    remindersOn = false
  }

  private func syncReminders() {
    Reminders.sync(minutes: remindersOn ? reminderMinutes : nil, selection: selection)
  }

  // MARK: - Schedule

  func saveSchedule(_ times: Schedule.Times) {
    guard !scheduleRunning, times.isValid else { return }
    scheduleTimes = times
    scheduleOn = true
    UserDefaults.standard.set(true, forKey: Keys.scheduleOn)
    UserDefaults.standard.set(try? JSONEncoder().encode(times), forKey: Keys.scheduleTimes)
    syncSchedule()
    readBlockState()
  }

  func turnOffSchedule() {
    guard !scheduleRunning else { return }
    scheduleOn = false
    UserDefaults.standard.set(false, forKey: Keys.scheduleOn)
    syncSchedule()
  }

  private func syncSchedule() {
    Schedule.sync(
      times: scheduleOn && hasPairedKey ? scheduleTimes : nil, selection: selection,
      stopAppDeletion: stopAppDeletion)
  }

  // MARK: - Key

  /// Pairs a Ciúnas and adds it to the list. Never while blocking.
  func pairKey(then done: @escaping (Bool) -> Void = { _ in }) {
    guard !isBlocking else { return }

    // Reported once the sheet has closed, so the tick can be seen.
    var result: Bool?
    scanning = true
    reader.scan(
      prompt: "Hold the top of your iPhone near your Ciúnas.",
      onRead: { [weak self] id in
        guard let self else { return }
        // Setup moves on in this case too, for example after reinstalling.
        if let known = self.pairedTags.first(where: { $0.id == id }) {
          self.notice = Notice(
            title: "Already paired", text: "This one is \(known.name). It is ready to use.")
          result = true
          return
        }
        let tag = PairedTag(id: id, name: PairedTags.nextName(for: self.pairedTags))
        result = self.saveTags(self.pairedTags + [tag])
      },
      onFail: { [weak self] message in
        self?.notice = Notice(title: "Ciúnas not read", text: message)
        result = false
      },
      onClose: { [weak self] in
        self?.scanning = false
        if let result { done(result) }
      }
    )
  }

  func renameTag(_ tag: PairedTag, to name: String) {
    let name = name.trimmingCharacters(in: .whitespacesAndNewlines)
    guard !isBlocking, !name.isEmpty else { return }
    saveTags(pairedTags.map { $0.id == tag.id ? PairedTag(id: tag.id, name: name) : $0 })
  }

  func removeTag(_ tag: PairedTag) {
    guard !isBlocking else { return }
    saveTags(pairedTags.filter { $0.id != tag.id })
  }

  @discardableResult
  private func saveTags(_ tags: [PairedTag]) -> Bool {
    let saved = PairedTags.save(tags)
    pairedTags = PairedTags.load()
    // With no Ciúnas left, nothing could stop a scheduled block early.
    if pairedTags.isEmpty { turnOffSchedule() }
    if !saved {
      notice = Notice(title: "Could not save your Ciúnas", text: "Please try again.")
    }
    return saved
  }

  // MARK: - Start

  func startFromPhone() {
    guard canStart, !isBlocking else { return }
    startBlocking()
  }

  func startWithKey() {
    guard canStart, !isBlocking else { return }
    scanForPairedKey(prompt: "Hold your iPhone near your Ciúnas to start blocking.") {
      [weak self] in
      self?.startBlocking()
    }
  }

  private func startBlocking() {
    let now = Date()
    let end = timerMinutes > 0 ? now.addingTimeInterval(Double(timerMinutes) * 60) : nil
    do {
      try BlockControl.start(
        selection: selection, stopAppDeletion: stopAppDeletion, endsAt: end, now: now)
    } catch {
      notice = Notice(
        title: "Blocking did not start",
        text: "Your iPhone would not set the timer. Please try again, or start with no timer."
      )
      return
    }
    isBlocking = BlockControl.isBlocking()
    readBlockState()
    if isBlocking {
      store.begin(at: now)
      sessions = store.sessions
    }
  }

  // MARK: - Break

  /// Lifts the block for the break length set in Settings.
  /// Blocking comes back by itself when the time is up.
  func takeBreak() {
    guard canTakeBreak else { return }
    do {
      try BlockControl.startBreak(minutes: breakMinutes)
    } catch {
      notice = Notice(
        title: "The break did not start",
        text: "Your iPhone would not set the break timer. Blocking is still on."
      )
    }
    refresh()
  }

  // MARK: - Stop

  /// The only way to stop. It needs a paired Ciúnas.
  func stopWithKey() {
    guard isBlocking else { return }
    scanForPairedKey(prompt: "Hold your iPhone near your Ciúnas to stop blocking.") {
      [weak self] in
      guard let self else { return }
      BlockControl.stop()
      self.refresh()
    }
  }

  // MARK: - Emergency unblock

  /// Free ones that can be used now: none if they are switched off.
  var freeLeft: Int { freeUnblocksOn ? emergencyLeft : 0 }

  /// Stops blocking without a Ciúnas. Uses a free unblock first, then a bought one.
  /// The screen asks "Are you sure?" before calling this.
  func emergencyUnblock() {
    guard isBlocking else { return }
    guard (freeUnblocksOn && EmergencyUnblocks.useOne()) || BoughtUnblocks.useOne() else {
      refresh()
      notice = Notice(
        title: "No emergency unblocks left",
        text: freeUnblocksOn
          ? "You get \(EmergencyUnblocks.freePerMonth) each month. They refill on \(EmergencyUnblocks.nextRefillText())."
          : "Free unblocks are turned off in Settings."
      )
      return
    }
    BlockControl.stop()
    refresh()
  }

  /// Asks the App Store for the current price, just before offering to sell one.
  @MainActor
  func loadUnblockPrice() async {
    guard !shopBusy else { return }
    shopBusy = true
    unblockPrice = await UnblockShop.price()
    shopBusy = false
  }

  /// Buys one emergency unblock and uses it straight away.
  /// If blocking ended in the meantime, it is kept for next time.
  @MainActor
  func buyUnblock() async {
    guard isBlocking, !shopBusy else { return }
    shopBusy = true
    let outcome = await UnblockShop.buyOne()
    shopBusy = false
    refresh()

    switch outcome {
    case .bought:
      emergencyUnblock()
    case .cancelled:
      break
    case .waiting:
      notice = Notice(
        title: "Waiting for approval",
        text: "Your unblock will be added once the purchase is approved. Blocking is still on."
      )
    case .notSaved:
      notice = Notice(
        title: "Almost there",
        text: "Your purchase went through but was not added yet. Close Ciúnas and open it again to get it."
      )
    case .failed:
      notice = Notice(
        title: "The purchase did not go through",
        text: "Check your internet connection and try again. Blocking is still on."
      )
    }
  }

  // MARK: - Helpers

  /// Keeps the Activity record in step with the real block.
  /// For example, if blocking was removed outside the app, the open session is closed.
  private func syncSessionWithBlock() {
    store.merge(BlockControl.takeEndedBlocks())
    if isBlocking, store.open == nil {
      store.begin(at: BlockControl.state.startedAt ?? Date())
    } else if !isBlocking, let open = store.open {
      // Use the real end time, for example when a timer ran out while the app was closed.
      let ended = BlockControl.state.lastEndedAt
      if let ended, ended >= open.start {
        store.finish(at: ended)
      } else {
        store.finish()
      }
    }
    sessions = store.sessions
  }

  /// Copies the timer and break times for the screens, and sets a wake-up
  /// so the screen updates on time if the app is open when one ends.
  private func readBlockState() {
    let current = BlockControl.state
    endsAt = isBlocking ? current.endsAt : nil
    breakEndsAt = isBlocking && BlockControl.isOnBreak() ? current.breakEndsAt : nil

    scheduleRunning = isBlocking && (current.scheduleEndsAt ?? .distantPast) > Date()

    let nextStart = scheduleOn ? Schedule.nextStart(scheduleTimes, after: Date()) : nil
    wakeUp?.cancel()
    if let next = [endsAt, breakEndsAt, nextStart].compactMap({ $0 }).min() {
      let wait = max(1, next.timeIntervalSinceNow + 1)
      wakeUp = Task { @MainActor [weak self] in
        try? await Task.sleep(for: .seconds(wait))
        if !Task.isCancelled { self?.refresh() }
      }
    }
  }

  private func scanForPairedKey(prompt: String, then action: @escaping () -> Void) {
    guard hasPairedKey else {
      notice = Notice(title: "No Ciúnas paired", text: "Pair your Ciúnas in Settings first.")
      return
    }

    scanning = true
    reader.scan(
      prompt: prompt,
      allowedIDs: Set(pairedTags.map(\.id)),
      onRead: { _ in action() },
      onFail: { [weak self] message in
        self?.notice = Notice(title: "Ciúnas not read", text: message)
      },
      onClose: { [weak self] in self?.scanning = false }
    )
  }

  private func saveSelection() {
    if let data = try? JSONEncoder().encode(selection) {
      UserDefaults.standard.set(data, forKey: Keys.selection)
    }
  }

  private static func loadSelection() -> FamilyActivitySelection {
    guard let data = UserDefaults.standard.data(forKey: Keys.selection),
      let selection = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data)
    else {
      return FamilyActivitySelection()
    }
    return selection
  }
}
