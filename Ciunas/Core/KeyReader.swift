// Adapted from Foqos (NFCScannerUtil.swift), MIT License, Copyright (c) 2024 Ali Waseem.

import CoreNFC
import Foundation

/// Reads a Ciúnas key.
///
/// A key is recognised by the ID number built into its chip at the factory.
/// Nothing is ever written to the key, and the ID never changes.
final class KeyReader: NSObject, NFCTagReaderSessionDelegate {
  private var session: NFCTagReaderSession?
  private var allowedIDs: Set<String>?
  private var onRead: ((String) -> Void)?
  private var onFail: ((String) -> Void)?
  private var onClose: (() -> Void)?
  private var finished = false

  /// Roughly how long Apple's sheet stays up after a good read, so the screen
  /// can wait for it before animating.
  private static let sheetCloseAfterRead = 1.2
  private static let sheetCloseOtherwise = 0.4

  /// Opens the iPhone's "Ready to Scan" sheet.
  /// - Parameter allowedIDs: if set, any other key is refused inside the scan sheet.
  /// - Parameter onClose: called once the sheet has gone, however the scan ended.
  func scan(
    prompt: String,
    allowedIDs: Set<String>? = nil,
    onRead: @escaping (String) -> Void,
    onFail: @escaping (String) -> Void,
    onClose: @escaping () -> Void
  ) {
    guard NFCReaderSession.readingAvailable else {
      onFail("This iPhone cannot read your Ciúnas.")
      onClose()
      return
    }

    self.allowedIDs = allowedIDs
    self.onRead = onRead
    self.onFail = onFail
    self.onClose = onClose
    finished = false

    session = NFCTagReaderSession(
      pollingOption: [.iso14443, .iso15693],
      delegate: self,
      queue: nil
    )
    session?.alertMessage = prompt
    session?.begin()
  }

  // MARK: - NFCTagReaderSessionDelegate

  func tagReaderSessionDidBecomeActive(_ session: NFCTagReaderSession) {}

  func tagReaderSession(_ session: NFCTagReaderSession, didInvalidateWithError error: Error) {
    // Fires however the scan ended. The sheet is still sliding away at this point.
    let close = onClose
    let wait = finished ? Self.sheetCloseAfterRead : Self.sheetCloseOtherwise
    DispatchQueue.main.asyncAfter(deadline: .now() + wait) { close?() }

    // We already handled this scan (read, or refused inside the sheet).
    guard !finished else { return }

    var message = "Your Ciúnas was not read. Please try again."
    if let readerError = error as? NFCReaderError {
      switch readerError.code {
      case .readerSessionInvalidationErrorUserCanceled:
        return  // The user pressed Cancel. Not an error.
      case .readerSessionInvalidationErrorSessionTimeout:
        message = "No Ciúnas was found in time. Please try again."
      default:
        break
      }
    }

    DispatchQueue.main.async {
      self.onFail?(message)
    }
  }

  func tagReaderSession(_ session: NFCTagReaderSession, didDetect tags: [NFCTag]) {
    guard let tag = tags.first else { return }

    session.connect(to: tag) { error in
      if error != nil {
        self.finished = true
        session.invalidate(errorMessage: "Hold your Ciúnas still and try again.")
        return
      }

      guard let id = Self.identifier(of: tag) else {
        self.finished = true
        session.invalidate(errorMessage: "This kind of tag cannot be used as a Ciúnas.")
        return
      }

      if let allowedIDs = self.allowedIDs, !allowedIDs.contains(id) {
        self.finished = true
        session.invalidate(errorMessage: "That Ciúnas is not paired with this iPhone.")
        return
      }

      self.finished = true
      session.alertMessage = "Ciúnas read."
      session.invalidate()

      DispatchQueue.main.async {
        self.onRead?(id)
      }
    }
  }

  private static func identifier(of tag: NFCTag) -> String? {
    let data: Data
    switch tag {
    case .miFare(let miFare):
      data = miFare.identifier
    case .iso15693(let iso15693):
      data = iso15693.identifier
    case .iso7816(let iso7816):
      data = iso7816.identifier
    case .feliCa(let feliCa):
      data = feliCa.currentIDm
    @unknown default:
      return nil
    }

    guard !data.isEmpty else { return nil }
    return data.map { String(format: "%02X", $0) }.joined()
  }
}
