import DeviceActivity
import Foundation
import WidgetKit

/// iOS wakes this when a schedule starts, and when a timer, a schedule or a break that Ciúnas set comes to an end,
/// even if the app is closed. It ends the block, or brings blocking back.
/// It also wakes it when a reminder's time on the chosen apps is reached.
class CiunasMonitorExtension: DeviceActivityMonitor {
  override func intervalDidStart(for activity: DeviceActivityName) {
    super.intervalDidStart(for: activity)
    if Schedule.isOurs(activity) {
      Schedule.startIfDue()
      WidgetCenter.shared.reloadAllTimelines()
    } else if BlockControl.isEndOfBreak(activity) {
      BlockControl.reconcile(early: 60)
      WidgetCenter.shared.reloadAllTimelines()
    }
  }

  override func intervalDidEnd(for activity: DeviceActivityName) {
    super.intervalDidEnd(for: activity)
    BlockControl.reconcile(early: 60)
    WidgetCenter.shared.reloadAllTimelines()
  }

  override func eventDidReachThreshold(
    _ event: DeviceActivityEvent.Name, activity: DeviceActivityName
  ) {
    super.eventDidReachThreshold(event, activity: activity)
    Reminders.reached(event, of: activity)
  }
}
