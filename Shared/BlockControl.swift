import DeviceActivity
import FamilyControls
import Foundation
import ManagedSettings

/// The current block, saved where both the app and the monitor extension can read it.
struct BlockState: Codable {
  var isOn = false
  /// The apps to block again when a break ends.
  var selection = FamilyActivitySelection()
  var stopAppDeletion = true
  /// When the block ends by itself, if the user set a timer before starting.
  var endsAt: Date?
  /// When the current break ends, if one is running.
  var breakEndsAt: Date?
  /// When the last block ended, so Activity records the right time
  /// even if the app was closed when a timer ran out.
  var lastEndedAt: Date?
  /// When the current block began, which may be while Ciúnas was closed.
  var startedAt: Date?
  /// Set while a scheduled block is running, to the schedule's end time.
  var scheduleEndsAt: Date?
}

/// A finished block, waiting for the app to add it to Activity.
struct EndedBlock: Codable {
  var start: Date
  var end: Date
}

/// Starts, pauses and stops blocking, and finishes timers and breaks.
///
/// Timers and breaks are handed to iOS (DeviceActivity), which wakes the
/// CiunasMonitor extension when they end, even if Ciúnas is closed.
/// The extension then calls `reconcile`, and so does the app whenever it opens.
enum BlockControl {
  static let appGroup = "group.com.forme-official.ciunas"

  /// iOS refuses timers shorter than this.
  static let shortestMinutes = 15

  private static let stateKey = "blockState"
  private static let timerActivity = DeviceActivityName("ciunas.timer")
  private static let breakActivity = DeviceActivityName("ciunas.break")
  /// Starts when the break ends. A second wake-up, in case iOS misses the first.
  private static let backActivity = DeviceActivityName("ciunas.back")
  private static let blocker = Blocker()

  private static var shared: UserDefaults {
    UserDefaults(suiteName: appGroup) ?? .standard
  }

  static var state: BlockState {
    get {
      guard let data = shared.data(forKey: stateKey),
        let saved = try? JSONDecoder().decode(BlockState.self, from: data)
      else {
        return BlockState()
      }
      return saved
    }
    set {
      if let data = try? JSONEncoder().encode(newValue) {
        shared.set(data, forKey: stateKey)
      }
    }
  }

  // MARK: - Questions

  static func isEndOfBreak(_ name: DeviceActivityName) -> Bool { name == backActivity }

  /// On, including during a break.
  static func isBlocking(now: Date = Date()) -> Bool {
    if blocker.isBlocking { return true }
    let current = state
    return current.isOn && (current.endsAt ?? .distantFuture) > now
  }

  static func isOnBreak(now: Date = Date()) -> Bool {
    let current = state
    guard current.isOn, let end = current.breakEndsAt else { return false }
    return end > now
  }

  // MARK: - Actions

  /// Starts blocking. If `endsAt` is set, the timer is handed to iOS first,
  /// so if iOS refuses it nothing has started.
  static func start(
    selection: FamilyActivitySelection,
    stopAppDeletion: Bool,
    endsAt: Date?,
    now: Date = Date()
  ) throws {
    let center = DeviceActivityCenter()
    center.stopMonitoring([timerActivity, breakActivity, backActivity])
    if let endsAt {
      try monitor(timerActivity, from: now, until: endsAt)
    }

    blocker.start(selection: selection, stopAppDeletion: stopAppDeletion)

    var next = state
    next.isOn = true
    next.selection = selection
    next.stopAppDeletion = stopAppDeletion
    next.endsAt = endsAt
    next.breakEndsAt = nil
    next.startedAt = now
    next.scheduleEndsAt = nil
    state = next
  }

  /// Starts a block from the schedule. If one is already running it carries on,
  /// and is not allowed to end before the schedule's end time.
  static func startScheduled(
    selection: FamilyActivitySelection, stopAppDeletion: Bool, until end: Date, now: Date = Date()
  ) {
    var next = state
    if next.isOn, isBlocking(now: now) {
      if let current = next.endsAt, current < end { next.endsAt = end }
    } else {
      blocker.start(selection: selection, stopAppDeletion: stopAppDeletion)
      next.isOn = true
      next.selection = selection
      next.stopAppDeletion = stopAppDeletion
      next.endsAt = end
      next.breakEndsAt = nil
      next.startedAt = now
    }
    next.scheduleEndsAt = end
    state = next
  }

  /// Ends the block completely: with the key, an emergency unblock, or the timer.
  static func stop(at date: Date = Date()) {
    DeviceActivityCenter().stopMonitoring([timerActivity, breakActivity, backActivity])
    blocker.stop()

    var next = state
    if next.isOn, let started = next.startedAt, date > started {
      remember(EndedBlock(start: started, end: date))
    }
    next.isOn = false
    next.endsAt = nil
    next.breakEndsAt = nil
    next.startedAt = nil
    next.scheduleEndsAt = nil
    next.lastEndedAt = date
    state = next
  }

  /// Lifts the block for a set time. iOS brings it back when the time is up.
  static func startBreak(minutes: Int, now: Date = Date()) throws {
    var next = state
    guard next.isOn, next.breakEndsAt == nil, blocker.isBlocking else { return }

    let end = now.addingTimeInterval(Double(minutes) * 60)
    try monitor(breakActivity, from: now, until: end)
    try? monitor(
      backActivity, from: end, until: end.addingTimeInterval(Double(shortestMinutes) * 60))

    // Saved before the apps open, so nothing can mistake the break for the end of the block.
    next.breakEndsAt = end
    state = next
    blocker.pause()
  }

  /// Puts things right: ends a block whose timer has run out, and brings
  /// blocking back after a break. Safe to call at any time.
  ///
  /// - Parameter early: how many seconds early an end still counts. iOS can
  ///   wake the extension a little before the exact second.
  /// - Parameter screenTimeOff: true if the app knows Ciúnas has lost its Screen Time access.
  static func reconcile(
    now: Date = Date(), early: TimeInterval = 0, screenTimeOff: Bool = false
  ) {
    var current = state
    guard current.isOn else { return }
    let due = now.addingTimeInterval(early)

    if let end = current.endsAt, end <= due {
      stop(at: end)
      return
    }

    if let breakEnd = current.breakEndsAt {
      guard breakEnd <= due else { return }  // Still on a break.
      // Block again first. Only then is the break marked as over: the app and the
      // extension can both be here at once, and neither may see a gap between the two.
      blocker.start(selection: current.selection, stopAppDeletion: current.stopAppDeletion)
      current.breakEndsAt = nil
      state = current
      DeviceActivityCenter().stopMonitoring([breakActivity, backActivity])
      return
    }

    if !blocker.isBlocking {
      if screenTimeOff {
        // Blocking was removed outside Ciúnas, by turning off Screen Time access.
        stop(at: now)
      } else {
        // It should be on, so put it back. Never treat this as the end of the block.
        blocker.start(selection: current.selection, stopAppDeletion: current.stopAppDeletion)
      }
    }
  }

  // MARK: - Finished blocks

  private static let endedKey = "endedBlocks"

  private static var endedBlocks: [EndedBlock] {
    shared.data(forKey: endedKey).flatMap { try? JSONDecoder().decode([EndedBlock].self, from: $0) }
      ?? []
  }

  private static func remember(_ block: EndedBlock) {
    let blocks = Array((endedBlocks + [block]).suffix(200))
    shared.set(try? JSONEncoder().encode(blocks), forKey: endedKey)
  }

  /// Hands over the finished blocks, once.
  static func takeEndedBlocks() -> [EndedBlock] {
    let blocks = endedBlocks
    shared.removeObject(forKey: endedKey)
    return blocks
  }

  // MARK: - Helpers

  private static func monitor(_ name: DeviceActivityName, from start: Date, until end: Date) throws {
    let calendar = Calendar.current
    let parts: Set<Calendar.Component> = [.year, .month, .day, .hour, .minute, .second]
    let schedule = DeviceActivitySchedule(
      intervalStart: calendar.dateComponents(parts, from: start),
      intervalEnd: calendar.dateComponents(parts, from: end),
      repeats: false
    )
    try DeviceActivityCenter().startMonitoring(name, during: schedule)
  }
}
