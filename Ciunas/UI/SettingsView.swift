import FamilyControls
import SwiftUI

/// Settings tab: apps, key, breaks, stop app deleting, and About.
/// The first three are locked while blocking is on, so they can't be used to get around it.
struct SettingsView: View {
  @EnvironmentObject private var state: AppState

  @State private var showPicker = false
  @State private var showAbout = false
  @State private var confirmFreeOff = false
  @State private var showTags = false
  @State private var chooseBreak = false
  @State private var chooseReminder = false

  @State private var scheduleSheet: ScheduleSheet.Step?
  @AppStorage("scheduleVideoSeen") private var scheduleVideoSeen = false

  private var locked: Bool { state.isBlocking }

  var body: some View {
    NavigationStack {
      settings
        .toolbar(.hidden, for: .navigationBar)
    }
  }

  private var settings: some View {
    ScrollView {
      VStack(alignment: .leading, spacing: 16) {
        Text("Settings")
          .screenTitle()
          .frame(minHeight: 44)
          .padding(.bottom, 4)

        if !state.screenTimeAllowed {
          screenTimeRow
        }

        VStack(spacing: 0) {
          SettingsRow(
            icon: "square.grid.2x2",
            title: "Apps to block",
            detail: locked ? "Locked while blocking" : appsDetail,
            help:
              "Choose the apps you want out of reach. You can pick single apps or whole groups, such as Social. They are blocked only while blocking is on.",
            onTap: { unlessLocked { if state.screenTimeAllowed { showPicker = true } } }
          ) {
            Button("Change") { showPicker = true }
              .disabled(locked || !state.screenTimeAllowed)
          }

          divider

          SettingsRow(
            icon: IconTile.ciunas,
            title: "Your Ciúnas",
            detail: locked ? "Locked while blocking" : pairedDetail,
            help:
              "Your Ciúnas is the only thing that stops blocking. Pair it once. Then keep it somewhere out of reach, such as in the car. You can pair more than one, and any of them works.",
            onTap: {
              unlessLocked {
                if state.hasPairedKey { showTags = true } else { state.pairKey() }
              }
            }
          ) {
            if state.hasPairedKey {
              NavigationLink("Manage") { PairedTagsView() }
                .foregroundStyle(Theme.mint)
                .disabled(locked)
            } else {
              Button("Pair") { state.pairKey() }
                .disabled(locked)
            }
          }

          divider

          SettingsRow(
            icon: "cup.and.saucer",
            title: "Breaks",
            detail: locked ? "Locked while blocking" : breakDetail,
            help:
              "Lets you take a short break while blocking is on. Your apps open for the time set here, then blocking comes back by itself, even if Ciúnas is closed. Choose Off to have no breaks.",
            onTap: { unlessLocked { chooseBreak = true } }
          ) {
            Menu {
              Picker("Break length", selection: $state.breakMinutes) {
                ForEach(Self.breakOptions, id: \.self) { minutes in
                  Text(minutes == 0 ? "Off" : "\(minutes) minutes").tag(minutes)
                }
              }
            } label: {
              Text("Change")
            }
            .disabled(locked)
          }
          .confirmationDialog("Break length", isPresented: $chooseBreak, titleVisibility: .visible) {
            ForEach(Self.breakOptions, id: \.self) { minutes in
              Button(minutes == 0 ? "Off" : "\(minutes) minutes") { state.breakMinutes = minutes }
            }
          }

          divider

          SettingsRow(
            icon: "checkmark.shield",
            title: "Stop app deleting",
            detail: "No app can be deleted while blocking is on",
            badge: true,
            help:
              "Without this, you could delete Ciúnas to get your apps back. With it on, your iPhone will not delete any app while blocking is on. Deleting works again as soon as blocking stops.",
            onTap: { unlessLocked { state.stopAppDeletion.toggle() } }
          ) {
            Toggle("Stop app deleting", isOn: $state.stopAppDeletion)
              .labelsHidden()
              .tint(Theme.mint)
              .disabled(locked)
          }

          divider

          SettingsRow(
            icon: "lifepreserver",
            title: "Free unblocks",
            detail: locked ? "Locked while blocking" : freeDetail,
            help:
              "Emergency unblock stops blocking without your Ciúnas, and you get \(EmergencyUnblocks.freePerMonth) free each month. Turn this off and you have to buy each one instead. We don't recommend turning it off.",
            onTap: { unlessLocked { freeSwitch.wrappedValue = !state.freeUnblocksOn } }
          ) {
            Toggle("Free unblocks", isOn: freeSwitch)
              .labelsHidden()
              .tint(Theme.mint)
              .disabled(locked)
          }
          .alert("Turn off free unblocks?", isPresented: $confirmFreeOff) {
            Button("Turn off anyway", role: .destructive) { state.freeUnblocksOn = false }
            Button("Keep on", role: .cancel) {}
          } message: {
            Text(
              "This is not recommended. If your Ciúnas is lost, broken or out of reach while blocking is on, you will have to buy an emergency unblock. You can't turn free ones back on until blocking stops."
            )
          }
        }
        .cardStyle()

        scheduleCard

        VStack(spacing: 0) {
          SettingsRow(
            icon: "bell",
            title: "Reminders",
            detail: state.remindersOn ? "On. Once a day" : "Off",
            help:
              "Sends one reminder a day when you've spent the set time on the apps you chose to block. Press and hold it to be reminded again later. Your iPhone does the counting, and Ciúnas never sees what you use.",
            onTap: {
              if state.screenTimeAllowed { reminderSwitch.wrappedValue = !state.remindersOn }
            }
          ) {
            Toggle("Reminders", isOn: reminderSwitch)
              .labelsHidden()
              .tint(Theme.mint)
              .disabled(!state.screenTimeAllowed)
          }

          if state.remindersOn {
            divider

            SettingsRow(
              icon: "clock",
              title: "Remind me after",
              detail: state.hasChosenApps
                ? "\(Reminders.label(state.reminderMinutes)) a day" : "Choose apps first",
              help: "How long you can spend on your chosen apps in a day before Ciúnas reminds you.",
              onTap: { chooseReminder = true }
            ) {
              Menu {
                Picker("Remind me after", selection: $state.reminderMinutes) {
                  ForEach(Reminders.choices, id: \.self) { minutes in
                    Text(Reminders.label(minutes)).tag(minutes)
                  }
                }
              } label: {
                Text("Change")
              }
            }
            .confirmationDialog(
              "Remind me after", isPresented: $chooseReminder, titleVisibility: .visible
            ) {
              ForEach(Reminders.choices, id: \.self) { minutes in
                Button(Reminders.label(minutes)) { state.reminderMinutes = minutes }
              }
            }
          }
        }
        .cardStyle()

        Button {
          showAbout = true
        } label: {
          HStack(spacing: 14) {
            IconTile(systemName: "info.circle")
            VStack(alignment: .leading, spacing: 2) {
              Text("About Ciúnas")
                .font(.body.weight(.semibold))
                .foregroundStyle(Theme.text)
              Text("Privacy, support and credits")
                .font(.subheadline)
                .foregroundStyle(Theme.muted)
            }
            Spacer()
            Image(systemName: "chevron.right")
              .foregroundStyle(Theme.muted)
          }
          .padding(.horizontal, 18)
          .padding(.vertical, 16)
          .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .cardStyle()

        Text("Nothing leaves your iPhone. No account. No tracking.")
          .font(.footnote)
          .foregroundStyle(Theme.secondary)
          .padding(.horizontal, 6)
      }
      .padding(.horizontal, 20)
      .padding(.top, 8)
      .padding(.bottom, 24)
    }
    .background(Theme.background.ignoresSafeArea())
    .familyActivityPicker(isPresented: $showPicker, selection: $state.selection)
    .navigationDestination(isPresented: $showTags) { PairedTagsView() }
    .sheet(item: $scheduleSheet) { step in
      ScheduleSheet(step: step, times: state.scheduleTimes)
    }
    .sheet(isPresented: $showAbout) {
      AboutView()
    }
  }

  private var scheduleCard: some View {
    VStack(spacing: 0) {
      SettingsRow(
        icon: "calendar",
        title: "Schedule",
        detail: scheduleDetail,
        help:
          "Schedule starts blocking for you at the times you choose, so you don't have to remember. It ends by itself at your end time, or sooner if you tap your Ciúnas.",
        helpExtraTitle: "Watch again",
        helpExtra: { scheduleSheet = .watch },
        onTap: { scheduleTapped() }
      ) {
        Toggle("Schedule", isOn: scheduleSwitch)
          .labelsHidden()
          .tint(Theme.mint)
          .disabled(state.scheduleRunning)
      }

      if state.scheduleOn {
        divider

        SettingsRow(
          icon: "clock",
          title: "Times and days",
          detail: state.scheduleRunning
            ? "Locked while a schedule is running" : "When blocking starts and ends",
          help: "Pick when blocking starts, when it ends, and on which days.",
          onTap: { scheduleTapped() }
        ) {
          Button("Change") { scheduleSheet = .edit }
            .disabled(state.scheduleRunning)
        }
      }
    }
    .cardStyle()
  }

  /// A tap on a locked box says why nothing happens.
  private func unlessLocked(_ action: () -> Void) {
    if locked {
      state.notice = Notice(title: "Settings", text: "Locked while blocking is on.")
    } else {
      action()
    }
  }

  private func scheduleTapped() {
    if state.scheduleRunning {
      state.notice = Notice(title: "Schedule", text: "Locked while a schedule is running.")
    } else if state.scheduleOn {
      scheduleSheet = .edit
    } else {
      // Off: the same as switching it on.
      scheduleSwitch.wrappedValue = true
    }
  }

  private var scheduleDetail: String {
    guard state.scheduleOn else { return "Off" }
    if !state.hasChosenApps { return "Choose apps first" }
    return ScheduleText.summary(state.scheduleTimes)
  }

  private var scheduleSwitch: Binding<Bool> {
    Binding(
      get: { state.scheduleOn },
      set: { isOn in
        if !isOn {
          state.turnOffSchedule()
        } else if !state.hasPairedKey {
          state.notice = Notice(title: "Schedule", text: "Pair your Ciúnas first.")
        } else if let missing = state.missingStep {
          state.notice = Notice(title: "Not ready yet", text: missing)
        } else {
          scheduleSheet = scheduleVideoSeen ? .edit : .intro
        }
      }
    )
  }

  private var screenTimeRow: some View {
    VStack(alignment: .leading, spacing: 12) {
      Text("Screen Time is not allowed. Ciúnas cannot block apps without it.")
        .font(.subheadline)
        .foregroundStyle(Theme.secondary)
      Button("Allow Screen Time") { state.askForScreenTime() }
        .buttonStyle(PrimaryButtonStyle())
    }
    .padding(18)
    .cardStyle()
  }

  private var divider: some View {
    Rectangle().fill(Theme.border).frame(height: 1)
  }

  private var reminderSwitch: Binding<Bool> {
    Binding(
      get: { state.remindersOn },
      set: { isOn in
        if isOn {
          state.turnOnReminders()
        } else {
          state.turnOffReminders()
        }
      }
    )
  }

  /// In minutes. 0 means off. 15 is the shortest iOS allows.
  private static let breakOptions = [0, 15, 30, 60]

  private var breakDetail: String {
    state.breakMinutes == 0 ? "Off" : "\(state.breakMinutes) minutes each"
  }

  private var freeDetail: String {
    state.freeUnblocksOn
      ? "On. Turning this off is not recommended"
      : "Off. You can still buy one"
  }

  /// Turning it off asks first. Turning it back on doesn't.
  private var freeSwitch: Binding<Bool> {
    Binding(
      get: { state.freeUnblocksOn },
      set: { isOn in
        if isOn {
          state.freeUnblocksOn = true
        } else {
          confirmFreeOff = true
        }
      }
    )
  }

  private var pairedDetail: String {
    switch state.pairedTags.count {
    case 0: return "Not paired yet"
    case 1: return "1 paired. Add more in Manage"
    default: return "\(state.pairedTags.count) paired"
    }
  }

  private var appsDetail: String {
    switch state.chosenCount {
    case 0: return "Nothing chosen yet"
    case 1: return "1 app or group chosen"
    default: return "\(state.chosenCount) apps or groups chosen"
    }
  }
}

/// One row: icon, title with ?, a line of detail, and a control on the right.
private struct SettingsRow<Control: View>: View {
  let icon: String
  let title: String
  let detail: String
  var badge = false
  let help: String
  var helpExtraTitle: String? = nil
  var helpExtra: () -> Void = {}
  /// Tapping anywhere else on the box. The control and ? still do their own job.
  let onTap: () -> Void
  @ViewBuilder var control: () -> Control

  var body: some View {
    HStack(spacing: 14) {
      IconTile(systemName: icon)

      VStack(alignment: .leading, spacing: 4) {
        HStack(spacing: 0) {
          Text(title)
            .font(.body.weight(.semibold))
            .foregroundStyle(Theme.text)
          HelpButton(title: title, text: help, extraTitle: helpExtraTitle, extra: helpExtra)
            .padding(.vertical, -10)
        }
        if badge {
          RecommendedBadge()
        }
        Text(detail)
          .font(.subheadline)
          .foregroundStyle(Theme.muted)
          .fixedSize(horizontal: false, vertical: true)
      }

      Spacer(minLength: 8)

      control()
        .font(.subheadline.weight(.semibold))
        .tint(Theme.mint)
        .frame(minHeight: 44)
    }
    .padding(.horizontal, 18)
    .padding(.vertical, 12)
    .contentShape(Rectangle())
    .onTapGesture(perform: onTap)
  }
}
