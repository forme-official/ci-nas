import SwiftUI

/// The app's approved dark look (brief section 4b).
/// The FORME green and navy are for the logo and website, not the app.
enum Theme {
  static let background = Color(hex: 0x0F1412)
  static let card = Color(hex: 0x19211D)
  static let tile = Color(hex: 0x222C27)
  static let border = Color(hex: 0x2C3832)
  static let tabBar = Color(hex: 0x131A16)

  static let text = Color(hex: 0xF1F4F1)
  static let secondary = Color(hex: 0xC5CEC8)
  static let muted = Color(hex: 0xA3B0A8)

  static let mint = Color(hex: 0x8EDDB0)
  static let onMint = Color(hex: 0x0B1A12)

  /// Activity grid, low to high.
  static let grid = [
    Color(hex: 0x34423B), Color(hex: 0x2F5A45), Color(hex: 0x4E9A73), Color(hex: 0x8EDDB0),
  ]

  /// Light badge behind the FORME logo, whose black wordmark is unreadable on dark.
  static let logoBadge = Color(hex: 0xF0F1F0)
}

extension Color {
  init(hex: UInt32) {
    self.init(
      .sRGB,
      red: Double((hex >> 16) & 0xFF) / 255,
      green: Double((hex >> 8) & 0xFF) / 255,
      blue: Double(hex & 0xFF) / 255,
      opacity: 1
    )
  }
}

// MARK: - Buttons

/// Main button: mint, 56pt tall, 18pt corners.
struct PrimaryButtonStyle: ButtonStyle {
  @Environment(\.isEnabled) private var isEnabled

  func makeBody(configuration: Configuration) -> some View {
    configuration.label
      .font(.headline)
      .frame(maxWidth: .infinity, minHeight: 56)
      .background(Theme.mint.opacity(configuration.isPressed ? 0.8 : 1))
      .foregroundStyle(Theme.onMint)
      .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
      .opacity(isEnabled ? 1 : 0.4)
      .pressable(configuration.isPressed)
  }
}

/// Outlined mint button, used for "Tap Ciúnas to stop".
struct OutlineButtonStyle: ButtonStyle {
  func makeBody(configuration: Configuration) -> some View {
    configuration.label
      .font(.headline)
      .frame(maxWidth: .infinity, minHeight: 56)
      .foregroundStyle(Theme.mint)
      .overlay(
        RoundedRectangle(cornerRadius: 18, style: .continuous)
          .strokeBorder(Theme.mint, lineWidth: 1.5)
      )
      .opacity(configuration.isPressed ? 0.7 : 1)
      .pressable(configuration.isPressed)
  }
}

/// Text-only mint button, used for "Start from phone instead".
struct LinkButtonStyle: ButtonStyle {
  @Environment(\.isEnabled) private var isEnabled

  func makeBody(configuration: Configuration) -> some View {
    configuration.label
      .font(.subheadline.weight(.semibold))
      .foregroundStyle(Theme.mint)
      .frame(maxWidth: .infinity, minHeight: 48)
      .contentShape(Rectangle())
      .opacity(configuration.isPressed ? 0.6 : (isEnabled ? 1 : 0.4))
  }
}

/// Main buttons give a little under the finger. Not with Reduce Motion on.
private struct Pressable: ViewModifier {
  let isPressed: Bool
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  func body(content: Content) -> some View {
    content
      .scaleEffect(isPressed && !reduceMotion ? 0.97 : 1)
      .animation(.easeOut(duration: 0.1), value: isPressed)
  }
}

extension View {
  fileprivate func pressable(_ isPressed: Bool) -> some View {
    modifier(Pressable(isPressed: isPressed))
  }
}

// MARK: - Building blocks

/// A full-screen page that scrolls only when it can't fit, for example with
/// large text or on a small iPhone. When it fits, it is laid out as it is.
struct ScrollsIfNeeded<Content: View>: View {
  @ViewBuilder let content: Content

  var body: some View {
    ViewThatFits(in: .vertical) {
      content
      ScrollView { content }
    }
  }
}

extension View {
  /// Rounded dark card with a thin border.
  func cardStyle(radius: CGFloat = 24) -> some View {
    background(Theme.card)
      .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
      .overlay(
        RoundedRectangle(cornerRadius: radius, style: .continuous)
          .strokeBorder(Theme.border, lineWidth: 1)
      )
  }

  /// Large screen heading, as on Home, Activity and Settings.
  func screenTitle() -> some View {
    font(.system(size: 30, weight: .bold))
      .foregroundStyle(Theme.text)
  }
}

/// The small ? button. Tapping it shows a short explanation.
struct HelpButton: View {
  let title: String
  let text: String
  /// A second button in the popup, such as "Watch again".
  var extraTitle: String? = nil
  var extra: () -> Void = {}

  @State private var isShown = false

  var body: some View {
    Button {
      isShown = true
    } label: {
      Image(systemName: "questionmark.circle")
        .font(.title3)
        .foregroundStyle(Theme.muted)
        .frame(width: 44, height: 44)
    }
    .accessibilityLabel("What is \(title)?")
    .alert(title, isPresented: $isShown) {
      if let extraTitle {
        Button(extraTitle, action: extra)
      }
      Button("OK", role: .cancel) {}
    } message: {
      Text(text)
    }
  }
}

/// The small "Recommended" label.
struct RecommendedBadge: View {
  var body: some View {
    Text("Recommended")
      .font(.caption.weight(.semibold))
      .padding(.horizontal, 8)
      .padding(.vertical, 3)
      .background(Theme.tile)
      .foregroundStyle(Theme.mint)
      .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
  }
}

/// A drawing of the Ciúnas: the tile on its keyring, with the Benbulben layers.
/// It takes the colour of the text around it.
struct CiunasMark: View {
  var size: CGFloat = 22

  var body: some View {
    Image(size >= 44 ? "ciunas-tile" : "ciunas-tile-small")
      .resizable()
      .scaledToFit()
      .frame(width: size, height: size)
      .accessibilityHidden(true)
  }
}

/// Square icon on a tile, as used in Settings rows and the Home timers box.
struct IconTile: View {
  let systemName: String
  var size: CGFloat = 40

  /// The large 88pt version (setup pages) sits on a card with a border.
  private var isLarge: Bool { size >= 80 }
  private var radius: CGFloat { isLarge ? 28 : 12 }

  /// Pass this as `systemName` to show the Ciúnas itself.
  static let ciunas = "ciunas"

  @ViewBuilder
  private var glyph: some View {
    if systemName == Self.ciunas {
      CiunasMark(size: size * 0.6)
    } else {
      Image(systemName: systemName)
        .font(.system(size: size * 0.45))
    }
  }

  var body: some View {
    glyph
      .foregroundStyle(Theme.mint)
      .frame(width: size, height: size)
      .background(isLarge ? Theme.card : Theme.tile)
      .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
      .overlay(
        RoundedRectangle(cornerRadius: radius, style: .continuous)
          .strokeBorder(isLarge ? Theme.border : Color.clear, lineWidth: 1)
      )
      .accessibilityHidden(true)
  }
}

/// Big round lock shown on Home: grey and open when off, mint and closed when on.
/// While off, the outer ring pulses slowly to show it can be tapped
/// (not with Reduce Motion on).
struct LockCircle: View {
  let isOn: Bool
  var pulses = false

  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var pulse = false

  var body: some View {
    ZStack {
      Circle()
        .strokeBorder(isOn ? Theme.grid[1] : Theme.border, lineWidth: 1)
        .frame(width: 168, height: 168)
        .scaleEffect(pulse ? 1.06 : 1)
        .opacity(pulse ? 0.55 : 1)

      Circle()
        .fill(isOn ? Theme.mint : Theme.card)
        .overlay(
          Circle().strokeBorder(isOn ? Color.clear : Theme.border, lineWidth: 1)
        )
        .frame(width: 124, height: 124)

      Image(systemName: isOn ? "lock" : "lock.open")
        .font(.system(size: 46, weight: .regular))
        .foregroundStyle(isOn ? Theme.onMint : Theme.secondary)
        // The shackle moves open or shut; a plain fade with Reduce Motion.
        .contentTransition(reduceMotion ? .opacity : .symbolEffect(.replace))
    }
    .animation(.easeInOut(duration: 0.4), value: isOn)
    .accessibilityHidden(true)
    .onAppear { updatePulse() }
    .onChange(of: pulses) { _, _ in updatePulse() }
    .onChange(of: reduceMotion) { _, _ in updatePulse() }
  }

  private func updatePulse() {
    if pulses && !reduceMotion {
      withAnimation(.easeInOut(duration: 1.8).repeatForever(autoreverses: true)) { pulse = true }
    } else {
      withAnimation(.easeOut(duration: 0.2)) { pulse = false }
    }
  }
}
