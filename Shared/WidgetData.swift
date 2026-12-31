import Foundation

/// What the Home Screen widget needs, kept in the space shared by Ciúnas and
/// its extensions. It never leaves this iPhone.
struct WidgetData: Codable {
  struct Span: Codable {
    var start: Date
    var end: Date
  }

  struct Stamp: Codable {
    var art: String
    var tilt: Double
  }

  /// The month the stamps belong to, such as "2027-01".
  var month = ""
  var stamps: [Stamp] = []
  var stampedDay: Date?
  /// Month number → county, so a new month can be named before Ciúnas is opened.
  var counties: [Int: String] = [:]
  /// Finished blocks from the last two days.
  var finished: [Span] = []

  static let appGroup = "group.com.forme-official.ciunas"
  private static let key = "widgetData"

  private static var shared: UserDefaults {
    UserDefaults(suiteName: appGroup) ?? .standard
  }

  static func load() -> WidgetData {
    shared.data(forKey: key).flatMap { try? JSONDecoder().decode(WidgetData.self, from: $0) }
      ?? WidgetData()
  }

  func save() {
    if let data = try? JSONEncoder().encode(self) {
      Self.shared.set(data, forKey: Self.key)
    }
  }

  // MARK: - Blocked today

  /// The parts of BlockControl's saved state that the widget reads.
  private struct Running: Decodable {
    var isOn: Bool
    var startedAt: Date?
    var endsAt: Date?
  }

  /// The block running now, including one a schedule started while Ciúnas was closed.
  static func running() -> (start: Date, endsAt: Date?)? {
    guard let data = shared.data(forKey: "blockState"),
      let state = try? JSONDecoder().decode(Running.self, from: data),
      state.isOn, let start = state.startedAt
    else { return nil }
    return (start, state.endsAt)
  }

  /// Time blocked since midnight, as it will stand at `now`.
  func blockedToday(now: Date) -> TimeInterval {
    var spans = finished
    // Blocks that ended while Ciúnas was closed and aren't in Activity yet.
    if let data = Self.shared.data(forKey: "endedBlocks"),
      let ended = try? JSONDecoder().decode([Span].self, from: data)
    {
      spans += ended
    }
    if let running = Self.running() {
      let end = min(now, running.endsAt ?? now)
      if end > running.start { spans.append(Span(start: running.start, end: end)) }
    }

    // Counted once, even if the same block is listed twice.
    var total: TimeInterval = 0
    var counted = Calendar.current.startOfDay(for: now)
    for span in spans.sorted(by: { $0.start < $1.start }) {
      let from = max(span.start, counted)
      let to = min(span.end, now)
      if to > from {
        total += to.timeIntervalSince(from)
        counted = to
      }
    }
    return total
  }
}
