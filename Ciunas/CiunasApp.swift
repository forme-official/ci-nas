import SwiftUI
import UserNotifications
import WidgetKit

@main
struct CiunasApp: App {
  @UIApplicationDelegateAdaptor(ReminderButtons.self) private var reminderButtons
  @StateObject private var state = AppState()
  @StateObject private var stamps = StampBook()
  @AppStorage("walkthroughDone") private var setupDone = false
  @Environment(\.scenePhase) private var scenePhase

  var body: some Scene {
    WindowGroup {
      Group {
        // Setup is skipped if blocking is somehow already on.
        if setupDone || state.isBlocking {
          MainTabs()
        } else {
          SetupView(isDone: $setupDone)
        }
      }
      .environmentObject(state)
      .environmentObject(stamps)
      .tint(Theme.mint)
      .preferredColorScheme(.dark)
      .alert(
        state.notice?.title ?? "",
        isPresented: Binding(
          get: { state.notice != nil },
          set: { isShown in
            if !isShown { state.notice = nil }
          }
        )
      ) {
        Button("OK", role: .cancel) {}
      } message: {
        Text(state.notice?.text ?? "")
      }
      .onAppear { updateWidget() }
      .onChange(of: scenePhase) { _, phase in
        if phase == .active {
          state.refresh()
        }
        updateWidget()
      }
      .onChange(of: stamps.cards) { _, _ in updateWidget() }
      .onChange(of: state.isBlocking) { _, _ in updateWidget() }
    }
  }
}

extension CiunasApp {
  /// Gives the Home Screen widget the latest stamps and block times.
  private func updateWidget() {
    var data = WidgetData()
    let card = stamps.currentCard()
    data.month = card.month
    data.stamps = card.stamps.map { WidgetData.Stamp(art: $0.art, tilt: $0.tilt) }
    data.stampedDay = card.stamps.last?.day
    data.counties = stamps.catalog.months.compactMapValues(\.county)
    let recent = Date().addingTimeInterval(-2 * 86_400)
    data.finished = state.sessions.compactMap { session in
      guard let end = session.end, end > recent else { return nil }
      return WidgetData.Span(start: session.start, end: end)
    }
    data.save()
    WidgetCenter.shared.reloadAllTimelines()
  }
}

/// Handles the buttons on a reminder. It has to be set up as the app starts,
/// because a button can open Ciúnas in the background.
final class ReminderButtons: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
  func application(
    _ application: UIApplication,
    didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
  ) -> Bool {
    UNUserNotificationCenter.current().delegate = self
    Reminders.registerButtons()
    return true
  }

  func userNotificationCenter(
    _ center: UNUserNotificationCenter,
    didReceive response: UNNotificationResponse,
    withCompletionHandler completionHandler: @escaping () -> Void
  ) {
    if let minutes = Reminders.againMinutes(for: response.actionIdentifier) {
      Reminders.remindAgain(after: minutes)
    }
    completionHandler()
  }

  /// Shows the reminder even if Ciúnas happens to be open.
  func userNotificationCenter(
    _ center: UNUserNotificationCenter,
    willPresent notification: UNNotification,
    withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
  ) {
    completionHandler([.banner, .sound])
  }
}

/// Bottom tab bar: Home, Activity, Settings.
struct MainTabs: View {
  @EnvironmentObject private var state: AppState
  /// Goes up each time blocking starts, to play the glow once.
  @State private var starts = 0

  var body: some View {
    TabView {
      HomeView()
        .tabItem { Label("Home", systemImage: "house") }
        .darkTabBar()

      ActivityView()
        .tabItem { Label("Activity", systemImage: "chart.bar") }
        .darkTabBar()

      SettingsView()
        .tabItem { Label("Settings", systemImage: "slider.horizontal.3") }
        .darkTabBar()
    }
    .overlay { StartGlow(trigger: starts) }
    .onChange(of: state.shownBlocking) { _, isOn in
      if isOn { starts += 1 }
    }
  }
}

/// One soft mint glow round the screen edges, about 1.2 seconds. Never loops.
private struct StartGlow: View {
  let trigger: Int

  var body: some View {
    RoundedRectangle(cornerRadius: 50, style: .continuous)
      .strokeBorder(Theme.mint, lineWidth: 16)
      .blur(radius: 14)
      .phaseAnimator([false, true], trigger: trigger) { glow, lit in
        glow.opacity(lit ? 0.9 : 0)
      } animation: { lit in
        lit ? .easeIn(duration: 0.45) : .easeOut(duration: 0.75)
      }
      .ignoresSafeArea()
      .allowsHitTesting(false)
      .accessibilityHidden(true)
  }
}

extension View {
  /// The tab bar's colour has to be set on each tab's content, not on the TabView.
  fileprivate func darkTabBar() -> some View {
    toolbarBackground(Theme.tabBar, for: .tabBar)
      .toolbarBackground(.visible, for: .tabBar)
      .toolbarColorScheme(.dark, for: .tabBar)
  }
}
