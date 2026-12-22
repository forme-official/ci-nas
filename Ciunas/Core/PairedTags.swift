import Foundation

/// One Ciúnas paired with this iPhone. Any paired Ciúnas can start and stop blocking.
struct PairedTag: Codable, Identifiable, Equatable {
  /// The ID number built into its chip at the factory. It never changes.
  let id: String
  /// Shown in Settings, such as "Ciúnas 1" or "Car".
  var name: String
}

/// The list of paired Ciúnas, kept in the Keychain on this iPhone only.
enum PairedTags {
  private static let listKey = "pairedTags"
  /// Where earlier versions kept the ID of the one paired Ciúnas.
  private static let oldSingleKey = "pairedKeyID"

  static func load() -> [PairedTag] {
    if let text = Keychain.read(listKey),
      let tags = try? JSONDecoder().decode([PairedTag].self, from: Data(text.utf8))
    {
      return tags
    }
    // Updating from a version with one Ciúnas: carry it over, so nobody has to pair again.
    if let oldID = Keychain.read(oldSingleKey) {
      return [PairedTag(id: oldID, name: "Ciúnas 1")]
    }
    return []
  }

  static func save(_ tags: [PairedTag]) -> Bool {
    guard let data = try? JSONEncoder().encode(tags) else { return false }
    return Keychain.save(String(decoding: data, as: UTF8.self), for: listKey)
  }

  /// "Ciúnas 1", "Ciúnas 2" and so on: the first one not in use.
  static func nextName(for tags: [PairedTag]) -> String {
    var number = 1
    while tags.contains(where: { $0.name == "Ciúnas \(number)" }) { number += 1 }
    return "Ciúnas \(number)"
  }
}
