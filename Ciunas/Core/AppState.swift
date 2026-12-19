import FamilyControls
import SwiftUI

/// A short message shown to the user in a popup.
struct Notice {
  let title: String
  let text: String
}

/// Everything the screens need to know, and every action they can take.
///
/// Blocking stops only with the paired key, or with an emergency unblock
/// (a few each month, after an "Are you sure?" step).
final class AppState: ObservableObject {
  private enum Keys {
    static let selection = "chosenApps"
    static let stopAppDeletion = "stopAppDeletion"
    static let pairedKey = "pairedKeyID"
    static let timerMinutes = "timerMinutes"
    static let breakMinutes = "breakMinutes"
  }

  @Published var selection: FamilyActivitySelection {
    didSet { saveSelection() }
  }

  @Published var stopAppDeletion: Bool {
    didSet { UserDefaults.standard.set(stopAppDeletion, forKey: Keys.stopAppDeletion) }
  }

  /// Chosen on Home before starting. 0 means no timer: only the key stops it.
  @Published var timerMinutes: Int {
    didSet { UserDefaults.standard.set(timerMinutes, forKey: Keys.timerMinutes) }
  }

  /// Set in Settings. 0 means breaks are off.
  @Published var breakMinutes: Int {
    didSet { UserDefaults.standard.set(breakMinutes, forKey: Keys.breakMinutes) }
  }

  @Published private(set) var hasPairedKey: Bool
  @Published private(set) var isBlocking: Bool
  @Published private(set) var endsAt: Date? = nil
  @Published private(set) var breakEndsAt: Date? = nil
  @Published private(set) var screenTimeAllowed: Bool
  @Published private(set) var sessions: [BlockSession]
  @Published private(set) var emergencyLeft: Int
  @Published var notice: Notice?

  private let reader = KeyReader()
  private let store = SessionStore()

  init() {
    selection = Self.loadSelection()
    // On unless the user has switched it off.
    stopAppDeletion = UserDefaults.standard.object(forKey: Keys.stopAppDeletion) as? Bool ?? true
    timerMinutes = UserDefaults.standard.integer(forKey: Keys.timerMinutes)
    breakMinutes = UserDefaults.standard.integer(forKey: Keys.breakMinutes)
    hasPairedKey = Keychain.read(Keys.pairedKey) != nil
    BlockControl.reconcile()
    isBlocking = BlockControl.isBlocking()
    screenTimeAllowed = AuthorizationCenter.shared.authorizationStatus == .approved
    sessions = store.sessions
    emergencyLeft = EmergencyUnblocks.remaining()
    readBlockState()
    syncSessionWithBlock()
  }

  // MARK: - What the screens show

  var chosenCount: Int {
    selection.applicationTokens.count
      + selection.categoryTokens.count
      + selection.webDomainTokens.count
  }

  var hasChosenApps: Bool { chosenCount > 0 }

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
    BlockControl.reconcile()
    isBlocking = BlockControl.isBlocking()
    readBlockState()
    screenTimeAllowed = AuthorizationCenter.shared.authorizationStatus == .approved
    hasPairedKey = Keychain.read(Keys.pairedKey) != nil
    emergencyLeft = EmergencyUnblocks.remaining()
    syncSessionWithBlock()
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

  // MARK: - Key

  /// Pairs a key, or replaces the paired key. Never while blocking.
  func pairKey(then done: @escaping (Bool) -> Void = { _ in }) {
    guard !isBlocking else { return }

    reader.scan(
      prompt: "Hold the top of your iPhone near your Ciúnas.",
      onRead: { [weak self] id in
        guard let self else { return }
        if Keychain.save(id, for: Keys.pairedKey) {
          self.hasPairedKey = true
          done(true)
        } else {
          self.notice = Notice(title: "Could not save your Ciúnas", text: "Please try again.")
          done(false)
        }
      },
      onFail: { [weak self] message in
        self?.notice = Notice(title: "Ciúnas not read", text: message)
        done(false)
      }
    )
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

  /// The only way to stop. It needs the paired key.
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

  /// Stops blocking without the key, using up one of this month's free unblocks.
  /// The screen asks "Are you sure?" before calling this.
  func emergencyUnblock() {
    guard isBlocking else { return }
    guard EmergencyUnblocks.useOne() else {
      emergencyLeft = EmergencyUnblocks.remaining()
      notice = Notice(
        title: "No emergency unblocks left",
        text: "You get \(EmergencyUnblocks.freePerMonth) each month. They refill on \(EmergencyUnblocks.nextRefillText())."
      )
      return
    }
    emergencyLeft = EmergencyUnblocks.remaining()
    BlockControl.stop()
    refresh()
  }

  // MARK: - Helpers

  /// Keeps the Activity record in step with the real block.
  /// For example, if blocking was removed outside the app, the open session is closed.
  private func syncSessionWithBlock() {
    if isBlocking, store.open == nil {
      store.begin()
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

    let next = [endsAt, breakEndsAt].compactMap { $0 }.min()
    if let next {
      let wait = max(1, next.timeIntervalSinceNow + 1)
      DispatchQueue.main.asyncAfter(deadline: .now() + wait) { [weak self] in
        self?.refresh()
      }
    }
  }

  private func scanForPairedKey(prompt: String, then action: @escaping () -> Void) {
    guard let pairedID = Keychain.read(Keys.pairedKey) else {
      notice = Notice(title: "No Ciúnas paired", text: "Pair your Ciúnas in Settings first.")
      return
    }

    reader.scan(
      prompt: prompt,
      expectedID: pairedID,
      onRead: { _ in action() },
      onFail: { [weak self] message in
        self?.notice = Notice(title: "Ciúnas not read", text: message)
      }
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
