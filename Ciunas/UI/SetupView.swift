import FamilyControls
import SwiftUI

/// First-run setup, shown once: Welcome, then five one-setting pages.
/// The last one, reminders, can be skipped.
/// Each main button does the thing, then moves on.
struct SetupView: View {
  @EnvironmentObject private var state: AppState
  @Binding var isDone: Bool

  @State private var page = 0
  @State private var showPicker = false
  @State private var isWorking = false
  /// Chose "Set up later" on the pairing page: shows where to pair it instead.
  @State private var pairLater = false
  @State private var justPaired = false

  var body: some View {
    ScrollsIfNeeded {
      VStack(alignment: .leading, spacing: 0) {
        ProgressBar(filled: page)
          .padding(.top, 24)

        Spacer(minLength: 24)

        content

        Spacer(minLength: 24)

        footer
      }
    }
    .padding(.horizontal, 24)
    .padding(.bottom, 24)
    .background(Theme.background.ignoresSafeArea())
    .familyActivityPicker(isPresented: $showPicker, selection: $state.selection)
    // Felt as the pairing circle closes into a tick.
    .sensoryFeedback(trigger: justPaired) { _, paired in paired ? .success : nil }
    .onChange(of: showPicker) { _, isOpen in
      // Move on once the picker closes with something chosen.
      if !isOpen, page == 2, state.hasChosenApps {
        page = 3
      }
    }
  }

  // MARK: - Page content

  @ViewBuilder
  private var content: some View {
    switch page {
    case 0:
      welcome
    case 1:
      SetupPage(
        icon: "hourglass",
        step: 1,
        title: "Allow Screen Time",
        text: "This is how your iPhone blocks apps. Ciúnas cannot see which apps you use or for how long.",
        note: "Your iPhone will ask you to confirm. Tap Continue, then Allow."
      )
    case 2:
      SetupPage(
        icon: "square.grid.2x2",
        step: 2,
        title: "Choose apps to block",
        text: "Pick the apps or groups that pull you in the most. Everything else keeps working as normal.",
        note: "You can change your choice later in Settings."
      )
    case 3 where pairLater:
      SetupPage(
        icon: IconTile.ciunas,
        step: 3,
        title: "Pair it later",
        text: "When you have your Ciúnas, open Settings at the bottom right of the app. Next to Your Ciúnas, tap Pair.",
        note: "You can't start blocking until your Ciúnas is paired, because it is what switches your apps back on."
      )
    case 3:
      SetupPage(
        icon: IconTile.ciunas,
        step: 3,
        title: "Pair your Ciúnas",
        text: "Hold your Ciúnas to the top of your iPhone. Once it is paired, only your Ciúnas switches your apps back on.",
        note: "Your iPhone shows a Ready to Scan message. Nothing needs switching on in Settings.",
        pairing: pairingPhase
      )
    case 4:
      VStack(alignment: .leading, spacing: 20) {
        SetupPage(
          icon: "checkmark.shield",
          step: 4,
          title: "Stop app deleting",
          text: "While blocking is on, no app on this iPhone can be deleted. This stops you deleting Ciúnas to get around the block.",
          note: nil
        )
        deletionSwitch
      }
    default:
      VStack(alignment: .leading, spacing: 20) {
        SetupPage(
          icon: "bell",
          step: 5,
          title: "A gentle reminder",
          text: "Ciúnas can ask \"Ciúnas?\" once you've spent this long in a day on the apps you chose.",
          note: nil
        )
        reminderTimes
      }
    }
  }

  private var reminderTimes: some View {
    Picker("Remind me after", selection: $state.reminderMinutes) {
      ForEach(Reminders.choices, id: \.self) { minutes in
        Text(Reminders.label(minutes)).tag(minutes)
      }
    }
    .pickerStyle(.segmented)
  }

  private var welcome: some View {
    VStack(alignment: .leading, spacing: 20) {
      IconTile(systemName: "lock", size: 88)

      Text("Welcome to Ciúnas")
        .font(.system(size: 34, weight: .bold))
        .foregroundStyle(Theme.text)

      Text("Ciúnas blocks the apps you choose. Only your Ciúnas switches them back on.")
        .font(.body)
        .foregroundStyle(Theme.secondary)

      VStack(alignment: .leading, spacing: 14) {
        ForEach(Array(["Allow Screen Time", "Choose apps to block", "Pair your Ciúnas", "Stop app deleting", "Reminders (optional)"].enumerated()), id: \.offset) { index, name in
          HStack(spacing: 14) {
            Text("\(index + 1)")
              .font(.subheadline.weight(.semibold))
              .foregroundStyle(Theme.mint)
              .frame(width: 32, height: 32)
              .background(Circle().fill(Theme.card))
              .overlay(Circle().strokeBorder(Theme.border, lineWidth: 1))
            Text(name)
              .font(.body.weight(.medium))
              .foregroundStyle(Theme.text)
          }
        }
      }
      .padding(.top, 8)
    }
  }

  private var deletionSwitch: some View {
    HStack(spacing: 14) {
      VStack(alignment: .leading, spacing: 6) {
        Text("Stop apps being deleted")
          .font(.body.weight(.semibold))
          .foregroundStyle(Theme.text)
        RecommendedBadge()
      }
      Spacer()
      Toggle("Stop apps being deleted", isOn: $state.stopAppDeletion)
        .labelsHidden()
        .tint(Theme.mint)
    }
    .padding(.horizontal, 16)
    .padding(.vertical, 14)
    .cardStyle(radius: 18)
    .contentShape(Rectangle())
    .onTapGesture { state.stopAppDeletion.toggle() }
  }

  // MARK: - Button and small print

  private var pairingPhase: PairingMark.Phase {
    if justPaired { return .paired }
    return state.scanning ? .reading : .idle
  }

  private var footer: some View {
    VStack(spacing: 16) {
      Button(buttonTitle, action: mainAction)
        .buttonStyle(PrimaryButtonStyle())
        .disabled(isWorking)

      if page == 3 {
        Button(pairLater ? "Pair it now instead" : "I don't have it yet, set up later") {
          pairLater.toggle()
        }
        .buttonStyle(LinkButtonStyle())
        .padding(.vertical, -10)
      }

      if page == 5 {
        Button("Not now") {
          state.turnOffReminders()
          isDone = true
        }
        .buttonStyle(LinkButtonStyle())
        .padding(.vertical, -10)
      }

      Text(smallPrint)
        .font(.footnote)
        .foregroundStyle(Theme.secondary)
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)

      if page == 0 {
        HStack(spacing: 10) {
          Text("Made by")
            .font(.footnote)
            .foregroundStyle(Theme.secondary)
          Image("FormeLogo")
            .resizable()
            .scaledToFit()
            .frame(width: 94, height: 16)
            .padding(.horizontal, 12)
            .padding(.vertical, 7)
            .background(Theme.logoBadge)
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            .accessibilityLabel("FORME")
        }
        .frame(maxWidth: .infinity)
      }
    }
  }

  private var buttonTitle: String {
    switch page {
    case 0: return "Get started"
    case 1: return state.screenTimeAllowed ? "Next" : "Allow Screen Time"
    case 2: return "Choose apps"
    case 3: return pairLater ? "Continue" : "Pair Ciúnas"
    case 4: return "Next"
    default: return "Turn on reminders"
    }
  }

  private var smallPrint: String {
    switch page {
    case 0: return "Nothing leaves your iPhone. No account. No tracking."
    case 1: return "Ciúnas never asks for camera, location or contacts."
    case 2: return "Your choices stay on this iPhone."
    case 3: return "Keep your Ciúnas somewhere out of reach, so the apps stay out of reach too."
    case 4: return "You can change this, your apps and your Ciúnas later in Settings."
    default: return "Your iPhone will ask to allow notifications. Change this any time in Settings."
    }
  }

  private func mainAction() {
    switch page {
    case 0:
      page = 1
    case 1:
      if state.screenTimeAllowed {
        page = 2
      } else {
        isWorking = true
        state.askForScreenTime { allowed in
          isWorking = false
          if allowed { page = 2 }
        }
      }
    case 2:
      showPicker = true
    case 3 where pairLater:
      page = 4
    case 3:
      state.pairKey { paired in
        guard paired else { return }
        // Long enough to see the tick before moving on.
        justPaired = true
        isWorking = true
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) {
          page = 4
          justPaired = false
          isWorking = false
        }
      }
    case 4:
      page = 5
    default:
      isWorking = true
      state.turnOnReminders {
        isWorking = false
        isDone = true
      }
    }
  }
}

/// One setup page: icon, step label, heading, paragraph and an optional note card.
private struct SetupPage: View {
  let icon: String
  let step: Int
  let title: String
  let text: String
  let note: String?
  /// Only used on the pairing page.
  var pairing = PairingMark.Phase.idle

  var body: some View {
    VStack(alignment: .leading, spacing: 20) {
      IconTile(systemName: icon, size: 88)
        .overlay { PairingMark(phase: pairing) }

      Text("Step \(step) of 5")
        .font(.footnote.weight(.semibold))
        .textCase(.uppercase)
        .kerning(0.8)
        .foregroundStyle(Theme.mint)

      Text(title)
        .font(.system(size: 34, weight: .bold))
        .foregroundStyle(Theme.text)

      Text(text)
        .font(.body)
        .foregroundStyle(Theme.secondary)

      if let note {
        HStack(alignment: .top, spacing: 12) {
          Image(systemName: "info.circle")
            .foregroundStyle(Theme.muted)
            .accessibilityHidden(true)
          Text(note)
            .font(.subheadline)
            .foregroundStyle(Theme.muted)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .cardStyle(radius: 16)
      }
    }
  }
}

/// Five thin bars across the top; `filled` of them are mint.
private struct ProgressBar: View {
  let filled: Int

  var body: some View {
    HStack(spacing: 6) {
      ForEach(0..<5, id: \.self) { index in
        Capsule()
          .fill(index < filled ? Theme.mint : Theme.border)
          .frame(height: 4)
      }
    }
    .accessibilityElement()
    .accessibilityLabel(filled == 0 ? "Five setup steps" : "Step \(filled) of 5")
  }
}

/// Sits over the pairing page's icon: a circle turns while the Ciúnas is read,
/// then closes and becomes a tick. With Reduce Motion the tick just fades in.
private struct PairingMark: View {
  enum Phase { case idle, reading, paired }
  let phase: Phase

  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var turning = false

  var body: some View {
    ZStack {
      RoundedRectangle(cornerRadius: 28, style: .continuous)
        .fill(Theme.card)
        .overlay(
          RoundedRectangle(cornerRadius: 28, style: .continuous)
            .strokeBorder(Theme.border, lineWidth: 1))

      Circle()
        .trim(from: 0, to: phase == .paired || reduceMotion ? 1 : 0.7)
        .stroke(Theme.mint, style: StrokeStyle(lineWidth: 5, lineCap: .round))
        .rotationEffect(.degrees(turning ? 270 : -90))
        .frame(width: 50, height: 50)

      Image(systemName: "checkmark")
        .font(.system(size: 24, weight: .bold))
        .foregroundStyle(Theme.mint)
        .opacity(phase == .paired ? 1 : 0)
        .scaleEffect(phase == .paired || reduceMotion ? 1 : 0.4)
        .animation(.easeOut(duration: 0.2).delay(reduceMotion ? 0 : 0.3), value: phase)
    }
    .opacity(phase == .idle ? 0 : 1)
    .animation(.easeInOut(duration: 0.3), value: phase)
    .onChange(of: phase) { _, new in
      if new == .reading && !reduceMotion {
        withAnimation(.linear(duration: 0.9).repeatForever(autoreverses: false)) { turning = true }
      } else {
        withAnimation(.easeOut(duration: 0.3)) { turning = false }
      }
    }
    .accessibilityHidden(true)
  }
}
