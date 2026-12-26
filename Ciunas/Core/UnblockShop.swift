import Foundation
import StoreKit

/// Bought emergency unblocks that have not been used yet.
///
/// Kept in the Keychain on this iPhone, so a paid one is not lost by
/// deleting the app. Unlike the free ones, they do not run out each month.
enum BoughtUnblocks {
  private struct Record: Codable {
    var left = 0
    /// Purchases already added, so the same one can never count twice.
    var added: [UInt64] = []
  }

  private static let key = "boughtUnblocks"

  static func remaining() -> Int { load().left }

  /// Uses one. Returns false if there are none or it could not be saved.
  static func useOne() -> Bool {
    var record = load()
    guard record.left > 0 else { return false }
    record.left -= 1
    return save(record)
  }

  /// Adds a purchase. Returns true once it is safely saved (now or earlier).
  static func add(count: Int, purchase: UInt64) -> Bool {
    var record = load()
    if record.added.contains(purchase) { return true }
    record.left += count
    record.added = Array((record.added + [purchase]).suffix(100))
    return save(record)
  }

  private static func load() -> Record {
    guard let text = Keychain.read(key),
      let record = try? JSONDecoder().decode(Record.self, from: Data(text.utf8))
    else {
      return Record()
    }
    return record
  }

  private static func save(_ record: Record) -> Bool {
    guard let data = try? JSONEncoder().encode(record) else { return false }
    return Keychain.save(String(decoding: data, as: UTF8.self), for: key)
  }
}

/// Sells one emergency unblock at a time through Apple's In-App Purchase.
/// Apple handles the payment. Ciúnas never sees who paid or how.
@MainActor
enum UnblockShop {
  /// Must match the consumable in-app purchase in App Store Connect.
  /// The price is set there, not here.
  static let productID = "ciunas.unblock.one"

  enum Outcome {
    case bought
    /// Waiting for approval, such as Ask to Buy. It is added when approved.
    case waiting
    case cancelled
    case failed
    /// Paid, but not saved on this iPhone yet. Apple sends it again later.
    case notSaved
  }

  /// The price in the buyer's own currency, or nil if the App Store can't be reached.
  static func price() async -> String? {
    await product()?.displayPrice
  }

  static func buyOne() async -> Outcome {
    guard let product = await product() else { return .failed }
    do {
      switch try await product.purchase() {
      case .success(let result):
        guard case .verified = result else { return .failed }
        return await receive(result) ? .bought : .notSaved
      case .pending:
        return .waiting
      case .userCancelled:
        return .cancelled
      @unknown default:
        return .failed
      }
    } catch {
      return .failed
    }
  }

  /// Picks up purchases that finish outside the buy button: approved later,
  /// or paid just before the app closed. Runs for as long as the app does.
  static func listen(onChange: @escaping @MainActor () -> Void) -> Task<Void, Never> {
    Task { @MainActor in
      for await result in Transaction.updates {
        _ = await receive(result)
        onChange()
      }
    }
  }

  private static func product() async -> Product? {
    try? await Product.products(for: [productID]).first
  }

  /// Adds a purchase once, and only then tells Apple it was delivered.
  private static func receive(_ result: VerificationResult<Transaction>) async -> Bool {
    guard case .verified(let transaction) = result, transaction.productID == productID else {
      return false
    }
    // Refunded: nothing to add.
    if transaction.revocationDate == nil {
      guard
        BoughtUnblocks.add(count: transaction.purchasedQuantity, purchase: transaction.id)
      else { return false }
    }
    await transaction.finish()
    return true
  }
}
