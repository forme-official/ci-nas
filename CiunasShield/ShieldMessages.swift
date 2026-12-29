import Foundation

/// The lines shown on a blocked app. Change the wording here.
enum ShieldMessages {
  private static let anyTime = [
    "Nothing new in there.",
    "It'll all still be there later.",
    "Get back to what you were just doing.",
    "That was a habit, not a decision.",
    "Look up for a minute.",
    "Stick the kettle on instead.",
    "Would you not go for a walk?",
    "Ah here. Again?",
    "Ah, come on now.",
  ]

  /// Mixed in from 22:00 to 06:00 only.
  private static let night = [
    "Go to sleep. It'll keep.",
    "Tomorrow you will be delighted.",
  ]

  private static let lastKey = "lastShieldMessage"

  /// One at random, never the same as the one before.
  static func next(now: Date = Date()) -> String {
    let hour = Calendar.current.component(.hour, from: now)
    let pool = (hour >= 22 || hour < 6) ? anyTime + night : anyTime
    let last = UserDefaults.standard.string(forKey: lastKey)
    let message = pool.filter { $0 != last }.randomElement() ?? anyTime[0]
    UserDefaults.standard.set(message, forKey: lastKey)
    return message
  }
}
