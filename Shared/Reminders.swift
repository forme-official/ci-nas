import DeviceActivity
import FamilyControls
import Foundation
import UserNotifications

/// "Ciúnas?": one gentle reminder a day, after a set time on the chosen apps.
///
/// iOS does the counting and only tells Ciúnas that the time has been reached.
/// Ciúnas never sees which apps were used or for how long, and saves no usage:
/// just the setting, the apps to watch, and the day it last reminded.
enum Reminders {
  static let choices = [30, 60, 120, 180]
  static let defaultMinutes = 60
  /// "Remind me again" choices. 15 is the shortest iOS allows.
  static let againChoices = [15, 30, 60]

  static let category = "ciunas.reminder"
  static let openAction = "ciunas.open"
  private static let againPrefix = "ciunas.again."
  private static let daily = DeviceActivityName("ciunas.reminder")
  private static let again = DeviceActivityName("ciunas.reminder.again")
  private static let configKey = "reminderConfig"
  private static let lastDayKey = "reminderLastDay"

  private struct Config: Codable {
    var minutes: Int
    var selection: FamilyActivitySelection
  }

  private static var shared: UserDefaults {
    UserDefaults(suiteName: BlockControl.appGroup) ?? .standard
  }

  static func label(_ minutes: Int) -> String {
    switch minutes {
    case ..<60: return "\(minutes) minutes"
    case 60: return "1 hour"
    default: return "\(minutes / 60) hours"
    }
  }

  // MARK: - Watching

  /// Makes iOS watch what the settings say. `minutes` is nil when reminders are off.
  /// Restarting resets iOS's count, so it only happens when something changed.
  static func sync(minutes: Int?, selection: FamilyActivitySelection) {
    let center = DeviceActivityCenter()
    let nothingChosen =
      selection.applicationTokens.isEmpty && selection.categoryTokens.isEmpty
      && selection.webDomainTokens.isEmpty

    guard let minutes, !nothingChosen else {
      center.stopMonitoring([daily, again])
      shared.removeObject(forKey: configKey)
      return
    }

    if let saved = savedConfig, saved.minutes == minutes, saved.selection == selection,
      center.activities.contains(daily)
    {
      return
    }

    center.stopMonitoring([daily, again])
    let config = Config(minutes: minutes, selection: selection)
    do {
      try center.startMonitoring(
        daily,
        during: DeviceActivitySchedule(
          intervalStart: DateComponents(hour: 0, minute: 0),
          intervalEnd: DateComponents(hour: 23, minute: 59),
          repeats: true
        ),
        events: [DeviceActivityEvent.Name("limit"): event(selection, minutes: minutes)]
      )
      shared.set(try? JSONEncoder().encode(config), forKey: configKey)
    } catch {
      // Tried again the next time Ciúnas is opened.
      shared.removeObject(forKey: configKey)
    }
  }

  /// "Remind me again": after this many more minutes on the chosen apps, today only.
  static func remindAgain(after minutes: Int, now: Date = Date()) {
    let calendar = Calendar.current
    guard let config = savedConfig,
      let end = calendar.date(bySettingHour: 23, minute: 59, second: 0, of: now),
      // Too close to midnight for iOS to watch. Tomorrow starts fresh.
      end.timeIntervalSince(now) >= 15 * 60
    else { return }

    let parts: Set<Calendar.Component> = [.year, .month, .day, .hour, .minute, .second]
    let center = DeviceActivityCenter()
    center.stopMonitoring([again])
    try? center.startMonitoring(
      again,
      during: DeviceActivitySchedule(
        intervalStart: calendar.dateComponents(parts, from: now),
        intervalEnd: calendar.dateComponents(parts, from: end),
        repeats: false
      ),
      events: [DeviceActivityEvent.Name("\(minutes)"): event(config.selection, minutes: minutes)]
    )
  }

  // MARK: - Reminding

  /// Called by the monitor extension when iOS says a time has been reached.
  static func reached(_ event: DeviceActivityEvent.Name, of activity: DeviceActivityName) {
    guard activity == daily || activity == again, let config = savedConfig,
      !BlockControl.isBlocking()
    else { return }

    let text: String
    if activity == daily {
      // Once a day, even if iOS reports the limit twice.
      let today = Calendar.current.startOfDay(for: Date()).timeIntervalSince1970
      guard shared.double(forKey: lastDayKey) != today else { return }
      shared.set(today, forKey: lastDayKey)
      text = "That's \(label(config.minutes)) on your chosen apps today."
    } else {
      guard let minutes = Int(event.rawValue) else { return }
      text = "That's another \(label(minutes)) on your chosen apps."
    }

    let content = UNMutableNotificationContent()
    content.title = "Ciúnas?"
    content.body = text
    content.sound = .default
    content.categoryIdentifier = category
    UNUserNotificationCenter.current().add(
      UNNotificationRequest(identifier: category, content: content, trigger: nil))
  }

  /// The buttons shown when a reminder is pressed and held.
  static func registerButtons() {
    var actions = againChoices.map { minutes in
      UNNotificationAction(
        identifier: againPrefix + "\(minutes)", title: "Remind me in \(minutes) min")
    }
    actions.append(
      UNNotificationAction(identifier: openAction, title: "Open Ciúnas", options: .foreground))
    UNUserNotificationCenter.current().setNotificationCategories([
      UNNotificationCategory(identifier: category, actions: actions, intentIdentifiers: [])
    ])
  }

  /// The minutes for a "Remind me in…" button, or nil for anything else.
  static func againMinutes(for action: String) -> Int? {
    action.hasPrefix(againPrefix) ? Int(action.dropFirst(againPrefix.count)) : nil
  }

  // MARK: - Helpers

  private static var savedConfig: Config? {
    shared.data(forKey: configKey).flatMap { try? JSONDecoder().decode(Config.self, from: $0) }
  }

  private static func event(_ selection: FamilyActivitySelection, minutes: Int)
    -> DeviceActivityEvent
  {
    DeviceActivityEvent(
      applications: selection.applicationTokens,
      categories: selection.categoryTokens,
      webDomains: selection.webDomainTokens,
      threshold: DateComponents(minute: minutes)
    )
  }
}
