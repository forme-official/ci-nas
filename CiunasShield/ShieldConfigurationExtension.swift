// Adapted from Foqos (FoqosShieldConfig), MIT License, Copyright (c) 2024 Ali Waseem.

import ManagedSettings
import ManagedSettingsUI
import UIKit

/// Sets the look of the screen iOS shows over a blocked app, in Ciúnas colours.
///
/// iOS runs this on its own when a blocked app is opened. It only sets text and
/// colours: it cannot unblock anything. The one button simply closes the app.
class ShieldConfigurationExtension: ShieldConfigurationDataSource {
  override func configuration(shielding application: Application) -> ShieldConfiguration {
    shield(for: application.localizedDisplayName)
  }

  override func configuration(
    shielding application: Application, in category: ActivityCategory
  ) -> ShieldConfiguration {
    shield(for: application.localizedDisplayName)
  }

  override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
    shield(for: webDomain.domain)
  }

  override func configuration(
    shielding webDomain: WebDomain, in category: ActivityCategory
  ) -> ShieldConfiguration {
    shield(for: webDomain.domain)
  }

  // MARK: - The look

  // Same colours as the app (Theme.swift), which this extension cannot see.
  private let background = UIColor(red: 0x0F / 255, green: 0x14 / 255, blue: 0x12 / 255, alpha: 1)
  private let text = UIColor(red: 0xF1 / 255, green: 0xF4 / 255, blue: 0xF1 / 255, alpha: 1)
  private let secondary = UIColor(red: 0xC5 / 255, green: 0xCE / 255, blue: 0xC8 / 255, alpha: 1)
  private let mint = UIColor(red: 0x8E / 255, green: 0xDD / 255, blue: 0xB0 / 255, alpha: 1)
  private let onMint = UIColor(red: 0x0B / 255, green: 0x1A / 255, blue: 0x12 / 255, alpha: 1)

  private func shield(for name: String?) -> ShieldConfiguration {
    let what = name.map { "\($0) is" } ?? "This app is"
    let icon = UIImage(systemName: "lock")?
      .withTintColor(mint, renderingMode: .alwaysOriginal)

    return ShieldConfiguration(
      backgroundBlurStyle: .dark,
      backgroundColor: background,
      icon: icon,
      title: ShieldConfiguration.Label(text: "A quiet moment", color: text),
      subtitle: ShieldConfiguration.Label(
        text: "\(what) blocked by Ciúnas. Only your Ciúnas switches it back on.",
        color: secondary
      ),
      primaryButtonLabel: ShieldConfiguration.Label(text: "Close", color: onMint),
      primaryButtonBackgroundColor: mint
    )
  }
}
