import Foundation
import SwiftUI

/// One stamp placed on a card.
struct PlacedStamp: Codable, Equatable {
  /// The local day it was earned on (start of that day).
  var day: Date
  /// Image name in Assets.xcassets/Stamps, without the "stamp-" prefix.
  var art: String
  /// Random tilt between −7° and 7°, so the card looks hand-stamped.
  var tilt: Double
  /// About half the stamps get a green postmark with the date.
  var postmark: Bool
}

/// The card for one calendar month.
struct StampCard: Codable, Equatable, Identifiable {
  /// "2026-12"
  var month: String
  var stamps: [PlacedStamp] = []
  /// The discount code, picked once when the card is filled, then kept.
  var code: String?

  var id: String { month }
  var isFull: Bool { stamps.count >= StampBook.slots }
}

/// The stamp card on Activity.
///
/// A stamp is earned for each day with at least 1 hour of blocking (local
/// midnight to midnight), one per day. 20 stamps in a calendar month fill the
/// card, which gives a FORME discount code. Everything is worked out from the
/// block history on this iPhone and saved in a file here. Nothing is sent anywhere.
final class StampBook: ObservableObject {
  static let slots = 20
  static let dailyGoal: TimeInterval = 3_600

  @Published private(set) var cards: [StampCard] = []

  let catalog = StampCatalog.load()
  private let codes = RewardCodes.load()

  private let fileURL: URL = {
    let folder = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
    try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    return folder.appendingPathComponent("stamps.json")
  }()

  init() {
    if let data = try? Data(contentsOf: fileURL),
      let saved = try? JSONDecoder().decode([StampCard].self, from: data)
    {
      cards = saved
    }
  }

  // MARK: - Questions

  /// This month's card (empty if nothing is stamped yet).
  func currentCard(now: Date = Date()) -> StampCard {
    let key = Self.monthKey(now)
    return cards.first { $0.month == key } ?? StampCard(month: key)
  }

  /// Earlier months' cards, newest first.
  func pastCards(now: Date = Date()) -> [StampCard] {
    let key = Self.monthKey(now)
    return cards.filter { $0.month < key }.sorted { $0.month > $1.month }
  }

  func stampedToday(now: Date = Date()) -> Bool {
    let today = Calendar.current.startOfDay(for: now)
    return currentCard(now: now).stamps.contains { $0.day == today }
  }

  /// True when today has an hour blocked and no stamp yet.
  func canStamp(blockedToday: TimeInterval, now: Date = Date()) -> Bool {
    blockedToday >= Self.dailyGoal && !stampedToday(now: now) && !currentCard(now: now).isFull
  }

  func color(now: Date = Date()) -> Color {
    catalog.color(month: Calendar.current.component(.month, from: now))
  }

  // MARK: - Stamping

  /// Places today's stamp. The picture is a surprise until now.
  /// Returns false if today's stamp isn't ready.
  @discardableResult
  func stamp(blockedToday: TimeInterval, now: Date = Date()) -> Bool {
    guard canStamp(blockedToday: blockedToday, now: now) else { return false }

    var card = currentCard(now: now)
    let order = catalog.order(month: card.month)
    // The next picture not on the card yet. Repeats only if the month runs out of pictures.
    let placed = Set(card.stamps.map(\.art))
    let art =
      order.first { !placed.contains($0) }
      ?? (order.isEmpty ? "core-benbulben" : order[card.stamps.count % order.count])
    card.stamps.append(
      PlacedStamp(
        day: Calendar.current.startOfDay(for: now),
        art: art,
        tilt: Double.random(in: -7...7),
        postmark: Bool.random()
      )
    )

    if card.isFull, card.code == nil {
      card.code = codes.pick(month: card.month)
    }

    if let index = cards.firstIndex(where: { $0.month == card.month }) {
      cards[index] = card
    } else {
      cards.append(card)
    }
    save()
    return true
  }

  // MARK: - Helpers

  static func monthKey(_ date: Date) -> String {
    let parts = Calendar.current.dateComponents([.year, .month], from: date)
    return String(format: "%04d-%02d", parts.year ?? 0, parts.month ?? 0)
  }

  /// "December" for "2026-12".
  static func monthName(_ key: String) -> String {
    let parts = key.split(separator: "-").compactMap { Int($0) }
    guard parts.count == 2,
      let date = Calendar.current.date(from: DateComponents(year: parts[0], month: parts[1], day: 1))
    else { return key }
    return date.formatted(.dateTime.month(.wide))
  }

  private func save() {
    // Keep two years of cards; older ones are dropped.
    cards = Array(cards.sorted { $0.month < $1.month }.suffix(24))
    if let data = try? JSONEncoder().encode(cards) {
      try? data.write(to: fileURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }
  }
}

/// The list of stamp pictures, read from stamps.json in the app.
struct StampCatalog {
  struct Month: Decodable {
    /// The county this month's stamps come from, or nil if it has none yet.
    var county: String?
    var color: String
    var stamps: [String]
  }

  /// What a stamp shows, for its back.
  struct About: Decodable {
    var title: String
    var place: String
    var text: String
  }

  struct Reward: Decodable {
    var percent: Int
    var shopURL: String
  }

  private struct File: Decodable {
    var core: [String]
    var months: [String: Month]
    var about: [String: About]
    var reward: Reward
  }

  var core: [String] = []
  var months: [Int: Month] = [:]
  var about: [String: About] = [:]
  var reward = Reward(percent: 10, shopURL: "https://forme-official.com")

  static func load() -> StampCatalog {
    guard let url = Bundle.main.url(forResource: "stamps", withExtension: "json"),
      let data = try? Data(contentsOf: url),
      let file = try? JSONDecoder().decode(File.self, from: data)
    else { return StampCatalog() }

    var catalog = StampCatalog()
    catalog.core = file.core
    catalog.about = file.about
    catalog.reward = file.reward
    for (key, month) in file.months {
      if let number = Int(key) { catalog.months[number] = month }
    }
    return catalog
  }

  /// The order this month's stamps come out in: the month's own stamps first,
  /// then the core set, each shuffled. The same month always gives the same
  /// order, so the next picture stays a surprise but never changes.
  func order(month key: String) -> [String] {
    let number = Int(key.split(separator: "-").last ?? "") ?? 0
    var generator = SeededGenerator(seed: UInt64(bitPattern: key.hashValueStable))
    let themed = (months[number]?.stamps ?? []).shuffled(using: &generator)
    let rest = core.shuffled(using: &generator)
    return themed + rest
  }

  func color(month: Int) -> Color {
    Color(hexString: months[month]?.color ?? "") ?? Color(hex: 0x2D5A3D)
  }

  /// "Sligo" for "2027-01".
  func county(month key: String) -> String? {
    months[Int(key.split(separator: "-").last ?? "") ?? 0]?.county
  }
}

/// The month's single-use discount codes, read from reward-codes.json.
struct RewardCodes {
  private var byMonth: [String: [String]] = [:]

  static func load() -> RewardCodes {
    guard let url = Bundle.main.url(forResource: "reward-codes", withExtension: "json"),
      let data = try? Data(contentsOf: url),
      let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
    else { return RewardCodes() }

    var codes = RewardCodes()
    for (key, value) in object {
      if let list = value as? [String] { codes.byMonth[key] = list }
    }
    return codes
  }

  /// A random code for that month, or nil if none were added to the app.
  func pick(month: String) -> String? {
    byMonth[month]?.randomElement()
  }
}

// MARK: - Small helpers

/// A repeatable shuffle, so a month's stamp order never changes.
struct SeededGenerator: RandomNumberGenerator {
  private var state: UInt64

  init(seed: UInt64) { state = seed == 0 ? 0x9E37_79B9_7F4A_7C15 : seed }

  mutating func next() -> UInt64 {
    // SplitMix64
    state &+= 0x9E37_79B9_7F4A_7C15
    var z = state
    z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
    z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
    return z ^ (z >> 31)
  }
}

extension String {
  /// Swift's hashValue changes every launch; this one doesn't.
  var hashValueStable: Int64 {
    var hash: Int64 = 5381
    for byte in utf8 { hash = (hash &* 33) &+ Int64(byte) }
    return hash
  }
}

extension Color {
  /// "#2D5A3D"
  init?(hexString: String) {
    let text = hexString.trimmingCharacters(in: CharacterSet(charactersIn: "#"))
    guard text.count == 6, let value = UInt32(text, radix: 16) else { return nil }
    self.init(hex: value)
  }
}
