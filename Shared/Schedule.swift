import DeviceActivity
import FamilyControls
import Foundation

/// One schedule: blocking starts by itself at a set time on chosen days.
///
/// iOS wakes the CiunasMonitor extension at the start and end times, even if
/// Ciúnas is closed. The app also checks when it opens, in case iOS missed one.
enum Schedule {
  struct Times: Codable, Equatable {
    /// Minutes after midnight.
    var start = 22 * 60 + 30
    var end = 7 * 60
    /// The days a block starts on, as Calendar numbers them: 1 is Sunday.
    var days: Set<Int> = [1, 2, 3, 4, 5, 6, 7]

    /// In minutes, going over midnight if the end is earlier than the start.
    var length: Int { (end - start + 1440) % 1440 }

    /// iOS won't watch anything shorter than 15 minutes.
    var isValid: Bool { !days.isEmpty && length >= 15 }
  }

  private struct Config: Codable {
    var times: Times
    var selection: FamilyActivitySelection
    var stopAppDeletion: Bool
    /// Windows that began before this are left alone, so switching the
    /// schedule on never blocks straight away.
    var savedAt: Date
  }

  private static let activity = DeviceActivityName("ciunas.schedule")
  private static let configKey = "scheduleConfig"
  private static let lastStartKey = "scheduleLastStart"

  private static var shared: UserDefaults {
    UserDefaults(suiteName: BlockControl.appGroup) ?? .standard
  }

  private static var saved: Config? {
    shared.data(forKey: configKey).flatMap { try? JSONDecoder().decode(Config.self, from: $0) }
  }

  static func isOurs(_ name: DeviceActivityName) -> Bool { name == activity }

  // MARK: - Settings

  /// Makes iOS watch what the settings say. `times` is nil when the schedule is off.
  static func sync(
    times: Times?, selection: FamilyActivitySelection, stopAppDeletion: Bool, now: Date = Date()
  ) {
    let center = DeviceActivityCenter()
    let nothingChosen =
      selection.applicationTokens.isEmpty && selection.categoryTokens.isEmpty
      && selection.webDomainTokens.isEmpty

    guard let times, times.isValid, !nothingChosen else {
      center.stopMonitoring([activity])
      shared.removeObject(forKey: configKey)
      return
    }

    let old = saved
    let sameTimes = old?.times == times
    let config = Config(
      times: times, selection: selection, stopAppDeletion: stopAppDeletion,
      savedAt: sameTimes ? old?.savedAt ?? now : now)
    shared.set(try? JSONEncoder().encode(config), forKey: configKey)

    if sameTimes, center.activities.contains(activity) { return }
    center.stopMonitoring([activity])
    do {
      try center.startMonitoring(
        activity,
        during: DeviceActivitySchedule(
          intervalStart: DateComponents(hour: times.start / 60, minute: times.start % 60),
          intervalEnd: DateComponents(hour: times.end / 60, minute: times.end % 60),
          repeats: true
        ))
    } catch {
      // Tried again the next time Ciúnas is opened.
    }
  }

  // MARK: - Starting

  /// Starts the block if a scheduled time is running and hasn't been started yet.
  /// After an early stop it stays off until the next one.
  static func startIfDue(now: Date = Date()) {
    BlockControl.reconcile(now: now)
    guard let config = saved,
      // iOS can wake the extension a little before the exact second.
      let window = window(config.times, at: now.addingTimeInterval(60)),
      window.start >= config.savedAt,
      shared.double(forKey: lastStartKey) != window.start.timeIntervalSince1970
    else { return }

    shared.set(window.start.timeIntervalSince1970, forKey: lastStartKey)
    BlockControl.startScheduled(
      selection: config.selection, stopAppDeletion: config.stopAppDeletion,
      until: window.end, now: now)
  }

  /// The next time a block is due to start, for keeping an open screen up to date.
  static func nextStart(_ times: Times, after now: Date) -> Date? {
    (0...7).lazy
      .compactMap { window(times, startingDaysFrom: $0, of: now)?.start }
      .first { $0 > now }
  }

  private static func window(_ times: Times, at date: Date) -> (start: Date, end: Date)? {
    // A block running now began today or, over midnight, yesterday.
    [0, -1].lazy
      .compactMap { window(times, startingDaysFrom: $0, of: date) }
      .first { $0.start <= date && date < $0.end }
  }

  private static func window(_ times: Times, startingDaysFrom offset: Int, of date: Date)
    -> (start: Date, end: Date)?
  {
    let calendar = Calendar.current
    guard
      let day = calendar.date(byAdding: .day, value: offset, to: calendar.startOfDay(for: date)),
      times.days.contains(calendar.component(.weekday, from: day)),
      let start = calendar.date(
        bySettingHour: times.start / 60, minute: times.start % 60, second: 0, of: day),
      let endDay = times.end > times.start ? day : calendar.date(byAdding: .day, value: 1, to: day),
      let end = calendar.date(
        bySettingHour: times.end / 60, minute: times.end % 60, second: 0, of: endDay)
    else { return nil }
    return (start, end)
  }
}
