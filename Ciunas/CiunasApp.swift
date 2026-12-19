import SwiftUI

@main
struct CiunasApp: App {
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
      .onChange(of: scenePhase) { _, phase in
        if phase == .active {
          state.refresh()
        }
      }
    }
  }
}

/// Bottom tab bar: Home, Activity, Settings.
struct MainTabs: View {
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
