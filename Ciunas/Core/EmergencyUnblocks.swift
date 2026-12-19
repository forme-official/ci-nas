import Foundation

/// Counts the free emergency unblocks: 3 each calendar month.
///
/// Kept in the Keychain, so deleting and reinstalling Ciúnas does not refill them.
/// They refill on the 1st of each month. Unused ones do not carry over.
enum EmergencyUnblocks {
  static let freePerMonth = 3

  private enum Keys {
    static let month = "emergencyMonth"
    static let used = "emergencyUsed"
  }

  /// How many are left this month.
  static func remaining(now: Date = Date()) -> Int {
    max(0, freePerMonth - used(now: now))
  }

  /// Uses one. Returns false if none are left or it could not be saved,
  /// in which case blocking must not stop.
  static func useOne(now: Date = Date()) -> Bool {
    let count = used(now: now)
    guard count < freePerMonth else { return false }
    // Keep the later month if the clock was moved back.
    let month = max(Keychain.read(Keys.month) ?? "", monthKey(for: now))
    return Keychain.save(month, for: Keys.month)
      && Keychain.save(String(count + 1), for: Keys.used)
  }

  /// The day the count goes back to 3: the 1st of next month.
  static func nextRefill(now: Date = Date()) -> Date {
    let calendar = Calendar.current
    let startOfMonth = calendar.date(from: calendar.dateComponents([.year, .month], from: now)) ?? now
    return calendar.date(byAdding: .month, value: 1, to: startOfMonth) ?? now
  }

  /// "1 December"
  static func nextRefillText(now: Date = Date()) -> String {
    nextRefill(now: now).formatted(.dateTime.day().month(.wide))
  }

  // MARK: - Helpers

  /// How many were used in the month that `now` falls in.
  /// A saved month later than now (the clock was moved back) still counts,
  /// so moving the clock back does not refill them.
  private static func used(now: Date) -> Int {
    guard let savedMonth = Keychain.read(Keys.month),
      let used = Keychain.read(Keys.used).flatMap(Int.init)
    else {
      return 0
    }
    // "2026-11" style keys sort in date order as plain text.
    return savedMonth >= monthKey(for: now) ? used : 0
  }

  private static func monthKey(for date: Date) -> String {
    let parts = Calendar.current.dateComponents([.year, .month], from: date)
    return String(format: "%04d-%02d", parts.year ?? 0, parts.month ?? 0)
  }
}
