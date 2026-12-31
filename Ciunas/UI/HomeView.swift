import SwiftUI

/// Home tab. Shows "Blocking is off" with the start buttons,
/// or "Blocking is on" with only the "Tap Ciúnas to stop" button.
/// The big lock is a button too: it does the same as the main button.
struct HomeView: View {
  @EnvironmentObject private var state: AppState
  @State private var confirmEmergency = false
  @State private var confirmPhoneStart = false
  @State private var lockTaps = 0
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  /// Follows the real block, but only once the scan sheet has closed.
  private var blocking: Bool { state.shownBlocking }

  var body: some View {
    ScrollsIfNeeded {
      VStack(alignment: .leading, spacing: 0) {
        Text("Ciúnas")
          .screenTitle()
          .frame(minHeight: 44)

        // With Reduce Motion the whole screen cross-fades, so nothing moves.
        ZStack {
          content
            .id(reduceMotion && blocking)
            .transition(.opacity)
        }
        .animation(.easeInOut(duration: 0.45), value: blocking)
      }
    }
    .padding(.horizontal, 20)
    .padding(.top, 8)
    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
    .background(Theme.background.ignoresSafeArea())
    // Light tap on the lock; success when blocking starts or stops.
    .sensoryFeedback(.impact(weight: .light), trigger: lockTaps)
    .sensoryFeedback(.success, trigger: blocking)
    .sheet(isPresented: $confirmPhoneStart) {
      StartConfirmSheet(
        appsText: appsText,
        timerMinutes: state.timerMinutes,
        onStart: {
          confirmPhoneStart = false
          state.startFromPhone()
        },
        onCancel: { confirmPhoneStart = false }
      )
    }
  }

  // MARK: - The lock

  /// The lock and the hint under it. The whole width of this area is tappable,
  /// so a slight miss outside the ring still counts. The heading and its ?
  /// sit below, outside it, so the ? still opens its own popup.
  private var lockSection: some View {
    VStack(spacing: 16) {
      LockCircle(isOn: blocking && !state.isOnBreak, pulses: !blocking)
      Text(blocking ? "Tap your Ciúnas to stop" : "Tap to begin")
        .font(.subheadline.weight(.semibold))
        .foregroundStyle(blocking ? Theme.secondary : Theme.mint)
    }
    .frame(maxWidth: .infinity, minHeight: 240, maxHeight: 320)
    .contentShape(Rectangle())
    .onTapGesture { lockTapped() }
    .accessibilityElement(children: .ignore)
    .accessibilityAddTraits(.isButton)
    .accessibilityLabel(blocking ? "Blocking is on. Tap your Ciúnas to stop" : "Start blocking")
  }

  /// Same as the main button: start with the Ciúnas, or open the scan to stop.
  private func lockTapped() {
    lockTaps += 1
    if state.isBlocking {
      state.stopWithKey()
    } else if let missing = state.missingStep {
      state.notice = Notice(title: "Not ready yet", text: missing)
    } else {
      state.startWithKey()
    }
  }

  // MARK: - The screen

  /// One layout for on and off, so the lock and heading stay put and can animate.
  private var content: some View {
    VStack(spacing: 0) {
      Spacer()

      VStack(spacing: 14) {
        lockSection

        if !blocking {
          statusHeading("Blocking is off", help: offHelp)
          detail(state.missingStep ?? "\(appsText) ready to block")
        } else if state.isOnBreak {
          statusHeading("On a break", help: breakHelp)
          detail("Blocking comes back at \(timeText(state.breakEndsAt))")
        } else {
          statusHeading("Blocking is on", help: onHelp)
          detail("\(appsText) are blocked")
        }

        if blocking {
          TimelineView(.periodic(from: .now, by: 30)) { context in
            HStack(spacing: 12) {
              InfoTile(label: "Started", value: startedText)
              InfoTile(label: "Blocked for", value: blockedForText(now: context.date))
            }
          }
          .padding(.top, 8)
        }
      }

      Spacer()

      if blocking {
        onControls
      } else {
        offControls
      }
    }
  }

  private func detail(_ text: String) -> some View {
    Text(text)
      .font(.callout)
      .foregroundStyle(Theme.secondary)
      .multilineTextAlignment(.center)
  }

  private var offControls: some View {
    VStack(spacing: 0) {
      TimerChooser()
        .padding(.bottom, 16)

      VStack(spacing: 4) {
        Button {
          state.startWithKey()
        } label: {
          Label { Text("Tap Ciúnas to start") } icon: { CiunasMark(size: 24) }
        }
        .buttonStyle(PrimaryButtonStyle())

        // Asks first: starting from the phone has no Ciúnas tap to confirm it.
        Button("Start from phone instead") {
          confirmPhoneStart = true
        }
        .buttonStyle(LinkButtonStyle())
      }
      .disabled(!state.canStart)
      .padding(.bottom, 12)
    }
  }

  private var onControls: some View {
    VStack(spacing: 12) {
      Button {
        state.stopWithKey()
      } label: {
        Label { Text("Tap Ciúnas to stop") } icon: { CiunasMark(size: 24) }
      }
      .buttonStyle(OutlineButtonStyle())

      Text(stopNote)
        .font(.footnote)
        .foregroundStyle(Theme.secondary)
        .multilineTextAlignment(.center)

      // Not shown during a break: the apps are already open.
      if !state.isOnBreak {
        HStack(spacing: 8) {
          if state.canTakeBreak {
            Button("\(state.breakMinutes)-minute break") {
              state.takeBreak()
            }
            .buttonStyle(LinkButtonStyle())
          }

          Button(state.shopBusy ? "Please wait…" : "Emergency unblock") {
            emergencyTapped()
          }
          .buttonStyle(LinkButtonStyle())
          .disabled(state.shopBusy)
        }
      }
    }
    .padding(.bottom, 12)
    .alert(emergencyTitle, isPresented: $confirmEmergency) {
      if hasUnblock {
        Button("Unblock now", role: .destructive) { state.emergencyUnblock() }
        Button("Keep blocking", role: .cancel) {}
      } else if let price = state.unblockPrice {
        Button("Buy 1 for \(price)") { Task { await state.buyUnblock() } }
        Button("Keep blocking", role: .cancel) {}
      } else {
        Button("OK", role: .cancel) {}
      }
    } message: {
      Text(emergencyText)
    }
  }

  private var stopNote: String {
    var note =
      state.endsAt.map { "Ends by itself at \(timeText($0)), or tap your Ciúnas." }
      ?? "Only your Ciúnas stops it."
    if state.stopAppDeletion {
      note += " Apps cannot be deleted while blocking is on."
    }
    return note
  }

  private func timeText(_ date: Date?) -> String {
    guard let date else { return "–" }
    return date.formatted(date: .omitted, time: .shortened)
  }

  private var hasUnblock: Bool { state.freeLeft > 0 || state.boughtLeft > 0 }

  /// With none left, gets the price first so the popup can show it.
  private func emergencyTapped() {
    if hasUnblock {
      confirmEmergency = true
      return
    }
    Task { @MainActor in
      await state.loadUnblockPrice()
      // A timer may have ended the block while the App Store was answering.
      if state.isBlocking { confirmEmergency = true }
    }
  }

  private var emergencyTitle: String {
    hasUnblock ? "Unblock without your Ciúnas?" : "No emergency unblocks left"
  }

  private var emergencyText: String {
    let refill = EmergencyUnblocks.nextRefillText()
    if state.freeLeft > 1 {
      return "You have \(state.freeLeft) free ones left this month. They refill on \(refill)."
    }
    if state.freeLeft == 1 {
      return "This is your last free one this month. They refill on \(refill)."
    }
    let why = state.freeUnblocksOn
      ? "Your free ones are used up until \(refill)."
      : "Free unblocks are turned off."
    if state.boughtLeft > 0 {
      return "\(why) This uses one you bought. You have \(state.boughtLeft)."
    }
    let used = state.freeUnblocksOn
      ? "You have used your \(EmergencyUnblocks.freePerMonth) free ones this month. They refill on \(refill)."
      : why
    guard let price = state.unblockPrice else {
      return used
        + " Buying more is not available right now. Check your internet connection and try again."
    }
    return used
      + " You can buy one for \(price), which unblocks your apps straight away. Your Ciúnas still does it for free."
  }

  // MARK: - Pieces

  private func statusHeading(_ text: String, help: String) -> some View {
    HStack(spacing: 2) {
      ZStack {
        Text(text)
          .font(.system(size: 30, weight: .bold))
          .foregroundStyle(Theme.text)
          .id(text)
          .transition(headingTransition)
      }
      .animation(.easeInOut(duration: 0.4), value: text)
      HelpButton(title: text, text: help)
    }
    // Keep the heading centred; the ? sits to its right.
    .padding(.leading, 44)
  }

  private var headingTransition: AnyTransition {
    guard !reduceMotion else { return .opacity }
    return .asymmetric(
      insertion: .offset(y: 10).combined(with: .opacity),
      removal: .offset(y: -10).combined(with: .opacity))
  }

  private var appsText: String {
    state.chosenCount == 1 ? "1 app or group" : "\(state.chosenCount) apps or groups"
  }

  private var startedText: String {
    timeText(state.blockStarted)
  }

  private func blockedForText(now: Date) -> String {
    guard let start = state.blockStarted else { return "–" }
    return DurationText.text(now.timeIntervalSince(start))
  }

  private let offHelp =
    "Tap your Ciúnas to start, or start from the phone if it is not nearby. Either way, only your Ciúnas stops it."

  private var onHelp: String {
    let help =
      "Your chosen apps are blocked. Press Tap Ciúnas to stop, then hold the top of your iPhone near your Ciúnas. If you set a break length in Settings, you can take a short break and blocking comes back by itself."
    guard state.freeUnblocksOn else {
      return help
        + " For a real emergency, you can buy an Emergency unblock to stop it without your Ciúnas."
    }
    return help
      + " For a real emergency, Emergency unblock stops it without your Ciúnas, \(EmergencyUnblocks.freePerMonth) times a month for free. After that you can buy more."
  }

  private let breakHelp =
    "Your apps are open for now. Blocking comes back by itself at the time shown, even if Ciúnas is closed. To end the block completely, tap your Ciúnas."
}

/// "Ends by itself" box on Home: pick a timer before starting, or none.
private struct TimerChooser: View {
  @EnvironmentObject private var state: AppState

  @State private var choosing = false

  /// In minutes. 0 means no timer. All are at least 15 minutes, the shortest iOS allows.
  static let options = [0, 30, 60, 120, 240, 480]

  var body: some View {
    HStack(spacing: 14) {
      IconTile(systemName: "timer")

      VStack(alignment: .leading, spacing: 2) {
        HStack(spacing: 0) {
          Text("Ends by itself")
            .font(.body.weight(.semibold))
            .foregroundStyle(Theme.text)
          HelpButton(
            title: "Ends by itself",
            text:
              "Choose a time and blocking stops by itself when it runs out, even if Ciúnas is closed. Your Ciúnas can still stop it sooner. Choose Never and only your Ciúnas stops it."
          )
          .padding(.vertical, -10)
        }
        Text(Self.label(state.timerMinutes))
          .font(.subheadline)
          .foregroundStyle(Theme.muted)
      }

      Spacer(minLength: 8)

      Menu {
        Picker("Ends by itself", selection: $state.timerMinutes) {
          ForEach(Self.options, id: \.self) { minutes in
            Text(Self.label(minutes)).tag(minutes)
          }
        }
      } label: {
        Text("Change")
          .font(.subheadline.weight(.semibold))
          .foregroundStyle(Theme.mint)
          .frame(minHeight: 44)
      }
    }
    .padding(.horizontal, 18)
    .padding(.vertical, 10)
    .cardStyle()
    // The whole box can be tapped, not only "Change".
    .contentShape(Rectangle())
    .onTapGesture { choosing = true }
    .confirmationDialog("Ends by itself", isPresented: $choosing, titleVisibility: .visible) {
      ForEach(Self.options, id: \.self) { minutes in
        Button(Self.label(minutes)) { state.timerMinutes = minutes }
      }
    }
  }

  static func label(_ minutes: Int) -> String {
    switch minutes {
    case 0: return "Never, only your Ciúnas"
    case 60: return "After 1 hour"
    case let m where m % 60 == 0: return "After \(m / 60) hours"
    default: return "After \(minutes) minutes"
    }
  }
}

/// Small labelled value, such as "Started 09:12".
private struct InfoTile: View {
  let label: String
  let value: String

  var body: some View {
    VStack(alignment: .leading, spacing: 4) {
      Text(label)
        .font(.footnote)
        .foregroundStyle(Theme.muted)
      Text(value)
        .font(.title3.weight(.semibold))
        .foregroundStyle(Theme.text)
    }
    .padding(.horizontal, 16)
    .padding(.vertical, 14)
    .frame(maxWidth: .infinity, alignment: .leading)
    .cardStyle(radius: 18)
  }
}

/// Turns seconds into "1h 24m" or "35m".
enum DurationText {
  static func text(_ seconds: TimeInterval) -> String {
    let minutes = max(0, Int(seconds / 60))
    let hours = minutes / 60
    let rest = minutes % 60
    if hours == 0 { return "\(rest)m" }
    if rest == 0 { return "\(hours)h" }
    return "\(hours)h \(rest)m"
  }
}

/// "Start blocking now?" sheet, shown before starting from the phone.
/// Swiping it down or pressing Cancel starts nothing.
private struct StartConfirmSheet: View {
  let appsText: String
  let timerMinutes: Int
  let onStart: () -> Void
  let onCancel: () -> Void

  var body: some View {
    VStack(spacing: 12) {
      Text("Start blocking now?")
        .font(.title2.weight(.bold))
        .foregroundStyle(Theme.text)
        .padding(.top, 28)

      Text(message)
        .font(.callout)
        .foregroundStyle(Theme.secondary)
        .multilineTextAlignment(.center)
        .fixedSize(horizontal: false, vertical: true)
        .padding(.horizontal, 8)

      Spacer(minLength: 8)

      Button("Start blocking", action: onStart)
        .buttonStyle(PrimaryButtonStyle())

      Button("Cancel", action: onCancel)
        .buttonStyle(LinkButtonStyle())
    }
    .padding(.horizontal, 24)
    .padding(.bottom, 12)
    .presentationDetents([.height(300)])
    .presentationDragIndicator(.visible)
    .presentationBackground(Theme.card)
    .presentationCornerRadius(28)
  }

  private var message: String {
    let start = "Your \(appsText) will be blocked."
    guard timerMinutes > 0 else { return start + " Only your Ciúnas can stop it." }
    return start + " Ends by itself in \(Self.length(timerMinutes)), or tap your Ciúnas."
  }

  /// "30 min", "1 hr", "2 hrs"
  static func length(_ minutes: Int) -> String {
    if minutes < 60 { return "\(minutes) min" }
    let hours = minutes / 60
    let rest = minutes % 60
    let hoursText = hours == 1 ? "1 hr" : "\(hours) hrs"
    return rest == 0 ? hoursText : "\(hoursText) \(rest) min"
  }
}
