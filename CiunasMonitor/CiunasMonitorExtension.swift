import DeviceActivity
import Foundation

/// iOS wakes this when a timer or a break that Ciúnas set comes to an end,
/// even if the app is closed. It ends the block, or brings blocking back.
class CiunasMonitorExtension: DeviceActivityMonitor {
  override func intervalDidEnd(for activity: DeviceActivityName) {
    super.intervalDidEnd(for: activity)
    BlockControl.reconcile(early: 60)
  }
}
