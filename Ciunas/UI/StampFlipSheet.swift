import SwiftUI

/// One stamp a day, so the day identifies it on its card.
extension PlacedStamp: Identifiable {
  var id: Date { day }
}

/// A tapped stamp, shown large. It turns over by itself to say what it is.
/// Tap it to turn it back.
struct StampFlipSheet: View {
  let stamp: PlacedStamp
  let about: StampCatalog.About?

  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var showsBack = false

  var body: some View {
    VStack(spacing: 20) {
      FlippingStamp(stamp: stamp, about: about, angle: showsBack ? 180 : 0)
        .frame(width: 220)
        .contentShape(Rectangle())
        .onTapGesture { flip() }
        .sensoryFeedback(.impact(weight: .light), trigger: showsBack)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(spoken)

      Text("Tap the stamp to turn it over")
        .font(.footnote)
        .foregroundStyle(Theme.secondary)
        .accessibilityHidden(true)
    }
    .padding(.top, 28)
    .padding(.bottom, 16)
    .frame(maxWidth: .infinity)
    .presentationDetents([.height(400)])
    .presentationDragIndicator(.visible)
    .presentationBackground(Theme.card)
    .presentationCornerRadius(28)
    .task {
      // A moment to see the picture first.
      try? await Task.sleep(for: .milliseconds(600))
      if !Task.isCancelled, !showsBack { flip() }
    }
  }

  private func flip() {
    if reduceMotion {
      showsBack.toggle()
    } else {
      withAnimation(.easeInOut(duration: 0.6)) { showsBack.toggle() }
    }
  }

  private var spoken: String {
    let day = stamp.day.formatted(.dateTime.day().month(.wide))
    guard let about else { return "Stamp from \(day)" }
    return "\(about.title), \(about.place). \(about.text) Stamped \(day)."
  }
}

/// The two sides of a stamp. Swaps from front to back at the halfway point,
/// when it is edge-on.
private struct FlippingStamp: View, Animatable {
  let stamp: PlacedStamp
  let about: StampCatalog.About?
  var angle: Double

  var animatableData: Double {
    get { angle }
    set { angle = newValue }
  }

  var body: some View {
    ZStack {
      Image("stamp-\(stamp.art)")
        .resizable()
        .aspectRatio(160.0 / 196.0, contentMode: .fit)
        .opacity(angle < 90 ? 1 : 0)

      StampBack(stamp: stamp, about: about)
        .opacity(angle < 90 ? 0 : 1)
        // Turned the other way, so it reads correctly once flipped.
        .rotation3DEffect(.degrees(180), axis: (x: 0, y: 1, z: 0))
    }
    .rotation3DEffect(.degrees(angle), axis: (x: 0, y: 1, z: 0), perspective: 0.5)
  }
}

private struct StampBack: View {
  let stamp: PlacedStamp
  let about: StampCatalog.About?

  /// Old Irish manuscript lettering.
  private func heading(_ size: CGFloat, _ style: Font.TextStyle) -> Font {
    .custom("UncialAntiqua-Regular", size: size, relativeTo: style)
  }

  /// A plain book face, so the line about the place stays easy to read.
  private func book(_ size: CGFloat, _ style: Font.TextStyle) -> Font {
    .custom("EBGaramond-Medium", size: size, relativeTo: style)
  }

  var body: some View {
    VStack(spacing: 8) {
      Text(about?.place ?? "Ireland")
        .font(heading(14, .footnote))
        .foregroundStyle(Paper.green)
      Text(about?.title ?? "Stamp")
        .font(heading(21, .title3))
        .foregroundStyle(Paper.ink)
      if let about {
        Text(about.text)
          .font(book(17, .subheadline))
          .foregroundStyle(Paper.ink.opacity(0.8))
      }
      Spacer(minLength: 4)
      Text("Stamped \(stamp.day.formatted(.dateTime.day().month(.wide)))")
        .font(book(13, .caption))
        .foregroundStyle(Paper.ink.opacity(0.65))
    }
    .multilineTextAlignment(.center)
    .minimumScaleFactor(0.6)
    .padding(20)
    .frame(maxWidth: .infinity, maxHeight: .infinity)
    .background(Color(hex: 0xF5F0E3))
    .overlay(Rectangle().inset(by: 9).strokeBorder(Paper.ink, lineWidth: 1.5))
    .aspectRatio(160.0 / 196.0, contentMode: .fit)
  }
}
