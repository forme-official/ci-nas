import Foundation
import Security

/// Small values that must survive deleting and reinstalling the app.
///
/// Stored in the iPhone's Keychain, on this device only. Nothing here is
/// synced to iCloud or included in backups restored to another device.
enum Keychain {
  private static let service = "com.forme-official.ciunas"

  static func read(_ key: String) -> String? {
    var query = baseQuery(for: key)
    query[kSecReturnData as String] = true
    query[kSecMatchLimit as String] = kSecMatchLimitOne

    var item: CFTypeRef?
    guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess,
      let data = item as? Data
    else {
      return nil
    }
    return String(data: data, encoding: .utf8)
  }

  @discardableResult
  static func save(_ value: String, for key: String) -> Bool {
    SecItemDelete(baseQuery(for: key) as CFDictionary)

    var item = baseQuery(for: key)
    item[kSecValueData as String] = Data(value.utf8)
    item[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
    return SecItemAdd(item as CFDictionary, nil) == errSecSuccess
  }

  private static func baseQuery(for key: String) -> [String: Any] {
    return [
      kSecClass as String: kSecClassGenericPassword,
      kSecAttrService as String: service,
      kSecAttrAccount as String: key,
    ]
  }
}
