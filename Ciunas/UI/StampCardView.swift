import SwiftUI
import UIKit

/// Paper colours for the stamp card (from the V3 mockup).
enum Paper {
  static let card = Color(hex: 0xEEE6D6)
  static let ink = Color(hex: 0x1A1A17)
  static let faint = Color(hex: 0x8F8778)
  static let slotLine = Color(hex: 0xC9BFAB)
  static let green = Color(hex: 0x2D5A3D)
  static let readyFill = Color(hex: 0xD3EBDC)
}

// MARK: - Won back

/// "Won back this month", the big number, and a comparison to make it feel real.
struct WonBackHeader: View {
  let monthTotal: TimeInterval
  let now: Date

  /// The last number shown, so it can roll up from there next time.
  @State private var shown = UserDefaults.standard.double(forKey: Self.shownKey)
  @State private var isVisible = false
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  private static let shownKey = "wonBackShown"

  var body: some View {
    VStack(alignment: .leading, spacing: 4) {
      Text("Won back this month")
        .font(.title3)
        .foregroundStyle(Theme.secondary)

      HStack(alignment: .firstTextBaseline, spacing: 4) {
        Text(Self.bigNumber(shown))
          .font(.system(size: 96, weight: .bold, design: .rounded))
          .contentTransition(reduceMotion ? .opacity : .numericText(value: shown))
        Text(Self.unit(shown))
          .font(.system(size: 48, weight: .bold, design: .rounded))
      }
      .foregroundStyle(Theme.mint)
      .minimumScaleFactor(0.5)
      .lineLimit(1)
      .accessibilityElement(children: .ignore)
      .accessibilityLabel(SpacedDuration.spoken(monthTotal))

      if let line = Comparison.line(for: monthTotal, now: now) {
        Text(line)
          .font(.title3.weight(.medium))
          .foregroundStyle(Theme.text)
      }
    }
    .frame(maxWidth: .infinity, alignment: .leading)
    .onAppear {
      isVisible = true
      // A moment later, so the old number is on screen first.
      DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { rollUp() }
    }
    .onDisappear { isVisible = false }
    .onChange(of: monthTotal) { _, _ in if isVisible { rollUp() } }
  }

  private func rollUp() {
    withAnimation(.easeOut(duration: 0.5)) { shown = monthTotal }
    UserDefaults.standard.set(monthTotal, forKey: Self.shownKey)
  }

  /// Hours, or minutes under 1 hour.
  static func bigNumber(_ seconds: TimeInterval) -> String {
    seconds < 3_600 ? "\(Int(seconds / 60))" : "\(Int(seconds / 3_600))"
  }

  static func unit(_ seconds: TimeInterval) -> String {
    seconds < 3_600 ? "m" : "h"
  }
}

/// "That's 7 films, or 2 books." Turns blocked time into everyday things.
/// The pair shown changes each day. Rounds down and skips anything that would be 0.
enum Comparison {
  private struct Thing {
    let one: String
    let many: String
    let hours: Double
  }

  private static let things: [Thing] = [
    Thing(one: "film", many: "films", hours: 2),
    Thing(one: "book", many: "books", hours: 7),
    Thing(one: "walk round Lough Gill", many: "walks round Lough Gill", hours: 3),
    Thing(one: "coffee with a friend", many: "coffees with a friend", hours: 1),
    Thing(one: "trad session", many: "trad sessions", hours: 3),
    Thing(one: "swim at Strandhill", many: "swims at Strandhill", hours: 1.5),
  ]

  static func line(for seconds: TimeInterval, now: Date) -> String? {
    let hours = seconds / 3_600
    let day = Calendar.current.ordinality(of: .day, in: .era, for: now) ?? 0
    let rotated = (0..<things.count).map { things[(day + $0) % things.count] }
    let shown = rotated.compactMap { thing -> String? in
      let count = Int(hours / thing.hours)
      guard count > 0 else { return nil }
      return "\(count) \(count == 1 ? thing.one : thing.many)"
    }
    switch shown.count {
    case 0: return nil
    case 1: return "That's \(shown[0])."
    default: return "That's \(shown[0]), or \(shown[1])."
    }
  }
}

/// "40 m", "1 h", "1 h 10 m"
enum SpacedDuration {
  static func text(_ seconds: TimeInterval) -> String {
    let minutes = max(0, Int(seconds / 60))
    let hours = minutes / 60
    let rest = minutes % 60
    if hours == 0 { return "\(rest) m" }
    if rest == 0 { return "\(hours) h" }
    return "\(hours) h \(rest) m"
  }

  static func spoken(_ seconds: TimeInterval) -> String {
    let minutes = max(0, Int(seconds / 60))
    let hours = minutes / 60
    let rest = minutes % 60
    var parts: [String] = []
    if hours > 0 { parts.append(hours == 1 ? "1 hour" : "\(hours) hours") }
    if rest > 0 || hours == 0 { parts.append(rest == 1 ? "1 minute" : "\(rest) minutes") }
    return parts.joined(separator: " ")
  }
}

// MARK: - Today bar

/// Progress to today's stamp.
struct TodayBar: View {
  let blockedToday: TimeInterval
  let stampedToday: Bool

  private var progress: Double { min(1, blockedToday / StampBook.dailyGoal) }

  var body: some View {
    VStack(spacing: 10) {
      HStack {
        Text("Today")
          .foregroundStyle(Theme.secondary)
        Spacer()
        Text(status)
          .foregroundStyle(reached ? Theme.mint : Theme.secondary)
          .fontWeight(reached ? .semibold : .regular)
      }
      .font(.callout)

      GeometryReader { proxy in
        ZStack(alignment: .leading) {
          Capsule().fill(Theme.tile)
          Capsule().fill(Theme.mint).frame(width: proxy.size.width * progress)
        }
      }
      .frame(height: 8)
      .accessibilityHidden(true)
    }
    .accessibilityElement(children: .combine)
  }

  private var reached: Bool { blockedToday >= StampBook.dailyGoal }

  private var status: String {
    if stampedToday { return "Stamped. See you tomorrow." }
    if reached { return "Stamp ready" }
    return "\(SpacedDuration.text(blockedToday)) of \(SpacedDuration.text(StampBook.dailyGoal))"
  }
}

// MARK: - The card

/// The cream paper card with 20 stamp slots, 5 across.
struct StampCardView: View {
  let card: StampCard
  let accent: Color
  let percent: Int
  let blockedToday: TimeInterval
  let canStamp: Bool
  /// nil when the card is only shown (past cards, share image).
  var onStamp: (() -> Void)?
  var newestAnimated = false
  /// The county the month's stamps come from.
  var county: String?
  /// Tapping a placed stamp. nil when the card is only shown.
  var onTapStamp: ((PlacedStamp) -> Void)?

  private var title: String {
    let month = StampBook.monthName(card.month)
    return county.map { "\(month) in \($0)" } ?? "\(month) card"
  }

  var body: some View {
    VStack(alignment: .leading, spacing: 14) {
      HStack(alignment: .firstTextBaseline) {
        Text(title)
          .font(.title2.weight(.bold))
          .foregroundStyle(Paper.ink)
        Spacer()
        Text("\(min(card.stamps.count, StampBook.slots)) of \(StampBook.slots)")
          .font(.title3.weight(.bold))
          .foregroundStyle(Paper.green)
      }

      (Text("Fill the card to get \(percent)% off at ")
        // Opens the shop. On a shared picture it is just the address.
        + Text("[forme-official.com](https://forme-official.com)").underline().bold())
        .tint(Paper.green)
        .font(.subheadline)
        .foregroundStyle(Paper.ink.opacity(0.7))
        .padding(.top, -8)

      // A plain Grid rather than a lazy one, so the share picture renders every slot.
      Grid(horizontalSpacing: 10, verticalSpacing: 10) {
        ForEach(0..<(StampBook.slots / 5), id: \.self) { row in
          GridRow {
            ForEach(0..<5, id: \.self) { column in
              slot(row * 5 + column)
            }
          }
        }
      }
    }
    .padding(20)
    .background(Paper.card)
    .clipShape(RoundedRectangle(cornerRadius: 28, style: .continuous))
  }

  @ViewBuilder
  private func slot(_ index: Int) -> some View {
    if index < card.stamps.count {
      StampView(stamp: card.stamps[index], accent: accent)
        .contentShape(Rectangle())
        .onTapGesture { onTapStamp?(card.stamps[index]) }
        .accessibilityAddTraits(onTapStamp == nil ? [] : .isButton)
        .transition(
          newestAnimated && index == card.stamps.count - 1 ? StampView.drop : .identity
        )
    } else if index == card.stamps.count, let onStamp, canStamp {
      ReadySlot(onStamp: onStamp)
    } else if index == card.stamps.count, onStamp != nil, !card.isFull {
      EmptySlot(number: index + 1, note: toGo, badge: badge(index))
    } else {
      EmptySlot(number: index + 1, note: nil, badge: badge(index))
    }
  }

  /// "40 m to go", only while today's stamp is still to earn.
  private var toGo: String? {
    let left = StampBook.dailyGoal - blockedToday
    return left > 0 ? "\(SpacedDuration.text(left)) to go" : nil
  }

  private func badge(_ index: Int) -> String? {
    index == StampBook.slots - 1 ? "\(percent)%" : nil
  }
}

/// A placed stamp, slightly tilted, sometimes with a dated postmark.
struct StampView: View {
  let stamp: PlacedStamp
  let accent: Color

  /// The stamper drop: lands from above, a little bigger, then settles.
  static var drop: AnyTransition {
    .asymmetric(
      insertion: .scale(scale: 1.6).combined(with: .opacity).combined(with: .offset(y: -36)),
      removal: .identity
    )
  }

  var body: some View {
    Image("stamp-\(stamp.art)")
      .resizable()
      .aspectRatio(160.0 / 196.0, contentMode: .fit)
      .rotationEffect(.degrees(stamp.tilt))
      .overlay(alignment: .topTrailing) {
        if stamp.postmark {
          Postmark(day: stamp.day, color: accent)
            .offset(x: 6, y: 6)
        }
      }
      .accessibilityLabel("Stamp, \(stamp.day.formatted(.dateTime.day().month(.wide)))")
  }
}

/// Green round postmark: "17 DEC".
struct Postmark: View {
  let day: Date
  let color: Color

  var body: some View {
    ZStack {
      Circle().strokeBorder(color.opacity(0.75), lineWidth: 1.5)
      Circle().inset(by: 3).strokeBorder(color.opacity(0.5), lineWidth: 0.75)
      Text(day.formatted(.dateTime.day().month(.abbreviated)).uppercased())
        .font(.system(size: 7, weight: .bold, design: .rounded))
        .foregroundStyle(color.opacity(0.85))
        .minimumScaleFactor(0.5)
        .padding(4)
    }
    .frame(width: 30, height: 30)
    .rotationEffect(.degrees(-12))
    .accessibilityHidden(true)
  }
}

/// Today's slot once an hour is blocked: glows, and is stamped by holding it.
private struct ReadySlot: View {
  let onStamp: () -> Void

  @State private var pressing = false

  var body: some View {
    let shape = Rectangle()
    VStack(spacing: 4) {
      StamperIcon()
        .frame(width: 26, height: 30)
      Text("Hold to stamp")
        .font(.system(size: 11, weight: .semibold))
        .multilineTextAlignment(.center)
        .minimumScaleFactor(0.7)
    }
    .foregroundStyle(Paper.green)
    .frame(maxWidth: .infinity)
    .aspectRatio(160.0 / 196.0, contentMode: .fit)
    .background(Paper.readyFill)
    .overlay(shape.strokeBorder(Paper.green, style: StrokeStyle(lineWidth: 1.5, dash: [4, 3])))
    .scaleEffect(pressing ? 0.92 : 1)
    .animation(.easeOut(duration: 0.2), value: pressing)
    // A light tap as the hold starts; the heavy thud comes when the stamp lands.
    .sensoryFeedback(trigger: pressing) { _, isPressing in
      isPressing ? .impact(weight: .light) : nil
    }
    .contentShape(Rectangle())
    .onLongPressGesture(minimumDuration: 0.6) {
      onStamp()
    } onPressingChanged: { isPressing in
      pressing = isPressing
    }
    .accessibilityElement(children: .ignore)
    .accessibilityLabel("Today's stamp is ready")
    .accessibilityAddTraits(.isButton)
    .accessibilityAction(named: "Stamp") { onStamp() }
  }
}

/// An empty slot: perforated edge, its number, and maybe "40 m to go" or the reward badge.
private struct EmptySlot: View {
  let number: Int
  let note: String?
  let badge: String?

  var body: some View {
    VStack(spacing: 4) {
      Text("\(number)")
        .font(.title3)
        .foregroundStyle(Paper.faint)
      if let note {
        Text(note)
          .font(.system(size: 10, weight: .medium))
          .foregroundStyle(Paper.faint)
          .multilineTextAlignment(.center)
          .minimumScaleFactor(0.7)
      }
    }
    .frame(maxWidth: .infinity)
    .aspectRatio(160.0 / 196.0, contentMode: .fit)
    .overlay(Rectangle().strokeBorder(Paper.slotLine, style: StrokeStyle(lineWidth: 1, dash: [2, 3])))
    .overlay(alignment: .topTrailing) {
      if let badge {
        Text(badge)
          .font(.system(size: 10, weight: .bold))
          .foregroundStyle(.white)
          .frame(width: 32, height: 32)
          .background(Circle().fill(Paper.green))
          .offset(x: 8, y: -8)
      }
    }
    .accessibilityElement(children: .ignore)
    .accessibilityLabel(note.map { "Slot \(number), \($0)" } ?? "Empty slot \(number)")
  }
}

/// A simple rubber stamper, drawn rather than an image.
private struct StamperIcon: View {
  var body: some View {
    Canvas { context, size in
      let w = size.width
      let h = size.height
      let line = StrokeStyle(lineWidth: 1.6, lineCap: .round, lineJoin: .round)
      let knob = Path(ellipseIn: CGRect(x: w * 0.32, y: 0, width: w * 0.36, height: h * 0.3))
      var neck = Path()
      neck.addRect(CGRect(x: w * 0.4, y: h * 0.3, width: w * 0.2, height: h * 0.28))
      let base = Path(
        roundedRect: CGRect(x: w * 0.08, y: h * 0.58, width: w * 0.84, height: h * 0.2), cornerRadius: 2)
      var foot = Path()
      foot.move(to: CGPoint(x: w * 0.12, y: h * 0.92))
      foot.addLine(to: CGPoint(x: w * 0.88, y: h * 0.92))
      for path in [knob, neck, base, foot] {
        context.stroke(path, with: .foreground, style: line)
      }
    }
  }
}

// MARK: - Full card

/// Shown when the card is full: the card, the code, Shop FORME and Share.
struct CardCompleteSheet: View {
  let card: StampCard
  let accent: Color
  let percent: Int
  let shopURL: URL?
  let county: String?

  @Environment(\.dismiss) private var dismiss
  @State private var copied = false
  @State private var shareImage: Image?

  var body: some View {
    NavigationStack {
      ScrollView {
        VStack(spacing: 18) {
          Text("Card complete!")
            .font(.largeTitle.weight(.bold))
            .foregroundStyle(Theme.text)
          Text("Here's \(percent)% off a Ciúnas for someone who needs one, or anything else from FORME for you.")
            .font(.callout)
            .foregroundStyle(Theme.secondary)
            .multilineTextAlignment(.center)

          StampCardView(card: card, accent: accent, percent: percent, blockedToday: 0, canStamp: false,
            county: county)

          codeBox

          if let shopURL {
            Link(destination: shopURL) {
              Text("Shop FORME")
            }
            .buttonStyle(PrimaryButtonStyle())
          }

          if let shareImage {
            ShareLink(
              item: shareImage,
              preview: SharePreview("My \(StampBook.monthName(card.month)) card", image: shareImage)
            ) {
              Text("Share my card")
            }
            .buttonStyle(OutlineButtonStyle())
          }

          Text("Code not working? Email us at \(AppInfo.supportEmail) with a screenshot of this page.")
            .font(.footnote)
            .foregroundStyle(Theme.secondary)
            .multilineTextAlignment(.center)
        }
        .padding(20)
      }
      .background(Theme.background.ignoresSafeArea())
      .toolbar {
        ToolbarItem(placement: .topBarTrailing) {
          Button("Done") { dismiss() }
            .foregroundStyle(Theme.mint)
        }
      }
    }
    .preferredColorScheme(.dark)
    .onAppear { renderShareImage() }
  }

  @ViewBuilder
  private var codeBox: some View {
    VStack(spacing: 10) {
      Text("Your code")
        .font(.footnote)
        .foregroundStyle(Theme.muted)
      if let code = card.code {
        Text(code)
          .font(.system(.title2, design: .monospaced).weight(.bold))
          .foregroundStyle(Theme.text)
          .textSelection(.enabled)
        Button(copied ? "Copied" : "Copy") {
          UIPasteboard.general.string = code
          copied = true
        }
        .buttonStyle(LinkButtonStyle())
        .sensoryFeedback(.success, trigger: copied)
      } else {
        // No codes were added to this version of the app for this month.
        Text("Your code isn't in this version of the app yet. Email us a screenshot of this page and we'll send it.")
          .font(.callout)
          .foregroundStyle(Theme.secondary)
          .multilineTextAlignment(.center)
      }
    }
    .padding(18)
    .frame(maxWidth: .infinity)
    .cardStyle()
  }

  /// A 1080×1920 picture of the finished card, for Instagram Stories.
  @MainActor
  private func renderShareImage() {
    let renderer = ImageRenderer(content: ShareCardImage(
        card: card, accent: accent, percent: percent, county: county))
    renderer.proposedSize = ProposedViewSize(width: 1080, height: 1920)
    renderer.scale = 1
    if let image = renderer.uiImage {
      shareImage = Image(uiImage: image)
    }
  }
}

/// The picture shared to Stories.
private struct ShareCardImage: View {
  let card: StampCard
  let accent: Color
  let percent: Int
  let county: String?

  var body: some View {
    VStack(spacing: 48) {
      Text("I won back 20 days\nwith Ciúnas")
        .font(.system(size: 76, weight: .bold, design: .rounded))
        .multilineTextAlignment(.center)
        .foregroundStyle(Theme.text)

      StampCardView(card: card, accent: accent, percent: percent, blockedToday: 0, canStamp: false,
        county: county)
        .frame(width: 900)

      HStack(spacing: 16) {
        Text("Ciúnas by")
          .font(.system(size: 40, weight: .medium))
          .foregroundStyle(Theme.secondary)
        Image("FormeLogo")
          .resizable()
          .scaledToFit()
          .frame(height: 44)
          .padding(.horizontal, 22)
          .padding(.vertical, 14)
          .background(Theme.logoBadge)
          .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
      }
    }
    .frame(width: 1080, height: 1920)
    .background(Theme.background)
  }
}
