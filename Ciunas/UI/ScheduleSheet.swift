import AVFoundation
import SwiftUI

/// The schedule's sheet: a short video the first time, then times and days.
struct ScheduleSheet: View {
  enum Step: String, Identifiable {
    /// First time: video, then the times.
    case intro
    /// "Watch again": video only.
    case watch
    case edit

    var id: String { rawValue }
  }

  @EnvironmentObject private var state: AppState
  @Environment(\.dismiss) private var dismiss
  @AppStorage("scheduleVideoSeen") private var videoSeen = false
  @State private var step: Step
  @State private var times: Schedule.Times

  init(step: Step, times: Schedule.Times) {
    _step = State(initialValue: step)
    _times = State(initialValue: times)
  }

  var body: some View {
    Group {
      if step == .edit {
        editor
      } else {
        explainer
      }
    }
    .padding(.horizontal, 20)
    .padding(.top, 24)
    .padding(.bottom, 16)
    .frame(maxWidth: .infinity, maxHeight: .infinity)
    .background(Theme.background.ignoresSafeArea())
    .presentationDragIndicator(.visible)
    .preferredColorScheme(.dark)
  }

  // MARK: - Video

  private var explainer: some View {
    VStack(spacing: 16) {
      ExplainerPictures()
      Button("Got it") {
        videoSeen = true
        if step == .intro {
          step = .edit
        } else {
          dismiss()
        }
      }
      .buttonStyle(PrimaryButtonStyle())
    }
  }

  // MARK: - Times and days

  private var editor: some View {
    VStack(alignment: .leading, spacing: 16) {
      Text("Schedule")
        .screenTitle()

      VStack(spacing: 0) {
        DatePicker("Start", selection: time(\.start), displayedComponents: .hourAndMinute)
          .padding(.horizontal, 18)
          .padding(.vertical, 12)
        Rectangle().fill(Theme.border).frame(height: 1)
        DatePicker("End", selection: time(\.end), displayedComponents: .hourAndMinute)
          .padding(.horizontal, 18)
          .padding(.vertical, 12)
      }
      .font(.body.weight(.semibold))
      .foregroundStyle(Theme.text)
      .tint(Theme.mint)
      .cardStyle()

      HStack(spacing: 6) {
        ForEach(ScheduleText.week, id: \.self) { day in
          dayButton(day)
        }
      }

      Text(note)
        .font(.footnote)
        .foregroundStyle(Theme.secondary)

      Spacer(minLength: 0)

      Button(state.scheduleOn ? "Save" : "Turn on schedule") {
        state.saveSchedule(times)
        dismiss()
      }
      .buttonStyle(PrimaryButtonStyle())
      .disabled(!times.isValid)

      Button("Cancel") { dismiss() }
        .buttonStyle(LinkButtonStyle())
    }
  }

  private var note: String {
    if times.days.isEmpty { return "Choose at least one day." }
    if times.length < 15 { return "Make the end at least 15 minutes after the start." }
    return "Starts by itself from the next \(ScheduleText.time(times.start)). Ends at \(ScheduleText.time(times.end)), or tap your Ciúnas."
  }

  private func dayButton(_ day: Int) -> some View {
    let isOn = times.days.contains(day)
    return Button {
      if isOn {
        times.days.remove(day)
      } else {
        times.days.insert(day)
      }
    } label: {
      Text(Calendar.current.veryShortWeekdaySymbols[day - 1])
        .font(.subheadline.weight(.semibold))
        .frame(maxWidth: .infinity, minHeight: 44)
        .foregroundStyle(isOn ? Theme.onMint : Theme.muted)
        .background(isOn ? Theme.mint : Theme.tile)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }
    .accessibilityLabel(Calendar.current.weekdaySymbols[day - 1])
    .accessibilityAddTraits(isOn ? .isSelected : [])
    .sensoryFeedback(.selection, trigger: isOn)
  }

  /// Minutes after midnight, as the Date a time picker needs.
  private func time(_ part: WritableKeyPath<Schedule.Times, Int>) -> Binding<Date> {
    Binding(
      get: { ScheduleText.date(times[keyPath: part]) },
      set: {
        let parts = Calendar.current.dateComponents([.hour, .minute], from: $0)
        times[keyPath: part] = (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
      }
    )
  }
}

/// How the schedule is written out.
enum ScheduleText {
  /// Monday first, as Calendar numbers the days.
  static let week = [2, 3, 4, 5, 6, 7, 1]

  static func date(_ minutes: Int) -> Date {
    Calendar.current.date(bySettingHour: minutes / 60, minute: minutes % 60, second: 0, of: Date())
      ?? Date()
  }

  static func time(_ minutes: Int) -> String {
    date(minutes).formatted(date: .omitted, time: .shortened)
  }

  static func summary(_ times: Schedule.Times) -> String {
    let days: String
    if times.days == Set(1...7) {
      days = "every day"
    } else if times.days == Set(2...6) {
      days = "weekdays"
    } else if times.days == Set([1, 7]) {
      days = "weekends"
    } else {
      days = week.filter(times.days.contains)
        .map { Calendar.current.shortWeekdaySymbols[$0 - 1] }
        .joined(separator: ", ")
    }
    return "\(time(times.start)) to \(time(times.end)), \(days)"
  }
}

/// The looping video, or three still pictures with Reduce Motion on.
private struct ExplainerPictures: View {
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  var body: some View {
    Group {
      if reduceMotion {
        ScrollView {
          VStack(spacing: 12) {
            ForEach(1...3, id: \.self) { number in
              still("schedule-step-\(number)")
            }
          }
        }
      } else {
        LoopingVideo(name: "schedule-explainer")
          .aspectRatio(9.0 / 16.0, contentMode: .fit)
          .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
      }
    }
    .frame(maxHeight: .infinity)
    .accessibilityElement(children: .ignore)
    .accessibilityLabel(
      "Pick a time. Your apps go quiet by themselves. Tap your Ciúnas to stop early.")
  }

  @ViewBuilder
  private func still(_ name: String) -> some View {
    if let url = Bundle.main.url(forResource: name, withExtension: "jpg"),
      let image = UIImage(contentsOfFile: url.path)
    {
      Image(uiImage: image)
        .resizable()
        .scaledToFit()
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
    }
  }
}

/// Plays a video from the app over and over, with no controls. The file has no
/// sound track, so music playing on the iPhone carries on.
private struct LoopingVideo: UIViewRepresentable {
  let name: String

  final class PlayerView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var looper: AVPlayerLooper?
  }

  func makeUIView(context: Context) -> PlayerView {
    let view = PlayerView()
    guard let url = Bundle.main.url(forResource: name, withExtension: "mp4"),
      let layer = view.layer as? AVPlayerLayer
    else { return view }
    let player = AVQueuePlayer()
    player.isMuted = true
    view.looper = AVPlayerLooper(player: player, templateItem: AVPlayerItem(url: url))
    layer.player = player
    layer.videoGravity = .resizeAspect
    player.play()
    return view
  }

  func updateUIView(_ view: PlayerView, context: Context) {}
}
