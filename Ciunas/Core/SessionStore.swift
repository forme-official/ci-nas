import Foundation

/// One block, from start to stop. `end` is nil while it is still running.
struct BlockSession: Codable, Identifiable, Equatable {
  var id = UUID()
  var start: Date
  var end: Date?

  func length(now: Date = Date()) -> TimeInterval {
    (end ?? now).timeIntervalSince(start)
  }

  /// How much of this session falls between `from` and `to`.
  func overlap(from: Date, to: Date, now: Date = Date()) -> TimeInterval {
    let lower = max(start, from)
    let upper = min(end ?? now, to)
    return max(0, upper.timeIntervalSince(lower))
  }
}

/// Keeps the list of blocks, for the Activity screen.
///
/// Only start and stop times are saved, in a file on this iPhone.
/// Nothing about which apps were used is ever recorded, and nothing is sent anywhere.
final class SessionStore {
  /// Older sessions are dropped; Activity only shows the last 4 weeks.
  private let keepDays = 60

  private(set) var sessions: [BlockSession] = []

  private let fileURL: URL = {
    let folder = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
    try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    return folder.appendingPathComponent("sessions.json")
  }()

  init() {
    if let data = try? Data(contentsOf: fileURL),
      let saved = try? JSONDecoder().decode([BlockSession].self, from: data)
    {
      sessions = saved
    }
  }

  var open: BlockSession? {
    sessions.last(where: { $0.end == nil })
  }

  func begin(at date: Date = Date()) {
    // Never leave two sessions open at once.
    finish(at: date)
    sessions.append(BlockSession(start: date))
    save()
  }

  func finish(at date: Date = Date()) {
    var changed = false
    for index in sessions.indices where sessions[index].end == nil {
      sessions[index].end = date
      changed = true
    }
    if changed { save() }
  }

  /// Adds blocks that finished while the app may have been closed,
  /// such as scheduled ones.
  func merge(_ ended: [EndedBlock]) {
    guard !ended.isEmpty else { return }
    for block in ended {
      if let index = sessions.firstIndex(where: { abs($0.start.timeIntervalSince(block.start)) < 90 }) {
        sessions[index].end = block.end
      } else {
        sessions.append(BlockSession(start: block.start, end: block.end))
      }
    }
    sessions.sort { $0.start < $1.start }
    save()
  }

  private func save() {
    let cutoff = Date().addingTimeInterval(-Double(keepDays) * 86_400)
    sessions.removeAll { ($0.end ?? Date()) < cutoff }
    if let data = try? JSONEncoder().encode(sessions) {
      try? data.write(to: fileURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }
  }
}
