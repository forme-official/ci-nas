import SwiftUI
import WidgetKit

/// The Home Screen widget: this month's stamp card. Tapping it opens Ciúnas.
@main
struct CiunasWidget: Widget {
  var body: some WidgetConfiguration {
    StaticConfiguration(kind: "stampCard", provider: Provider()) { entry in
      StampCardWidgetView(entry: entry)
    }
    .configurationDisplayName("Stamp card")
    .description("Your stamps for the month, and how close today's is.")
    .supportedFamilies([.systemMedium])
  }
}

struct Entry: TimelineEntry {
  var date: Date
  var county: String?
  var stamps: [WidgetData.Stamp]
  var note: String

  static let slots = 20
  static let dailyGoal: TimeInterval = 3_600

  static func make(at date: Date, from data: WidgetData) -> Entry {
    let calendar = Calendar.current
    let parts = calendar.dateComponents([.year, .month], from: date)
    let month = String(format: "%04d-%02d", parts.year ?? 0, parts.month ?? 0)
    // A new month starts with an empty card.
    let stamps = data.month == month ? data.stamps : []

    let note: String
    let left = dailyGoal - data.blockedToday(now: date)
    if stamps.count >= slots {
      note = "Card full. Open Ciúnas for your code"
    } else if data.stampedDay == calendar.startOfDay(for: date) {
      note = "Today's stamp is done"
    } else if left > 0 {
      note = "Today: \(Int((left / 60).rounded(.up))) min to your next stamp"
    } else {
      note = "Your stamp is ready. Tap to stamp it"
    }

    return Entry(date: date, county: data.counties[parts.month ?? 0], stamps: stamps, note: note)
  }
}

struct Provider: TimelineProvider {
  /// Shown in the widget gallery before there is anything real to show.
  private var sample: Entry {
    Entry(
      date: Date(), county: "Sligo",
      stamps: ["core-benbulben", "sligo-knocknarea", "sligo-innisfree"].map {
        WidgetData.Stamp(art: $0, tilt: 0)
      },
      note: "Today: 25 min to your next stamp")
  }

  func placeholder(in context: Context) -> Entry { sample }

  func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
    let data = WidgetData.load()
    completion(context.isPreview && data.stamps.isEmpty ? sample : Entry.make(at: Date(), from: data))
  }

  func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
    let data = WidgetData.load()
    let now = Date()
    let midnight =
      Calendar.current.date(byAdding: .day, value: 1, to: Calendar.current.startOfDay(for: now))
      ?? now.addingTimeInterval(86_400)

    // While blocking, the minutes count down every 5 minutes until the stamp is ready.
    var dates = [now]
    if WidgetData.running() != nil {
      dates += (1...12).map { now.addingTimeInterval(Double($0) * 300) }.filter { $0 < midnight }
    }
    dates.append(midnight)

    completion(Timeline(entries: dates.map { Entry.make(at: $0, from: data) }, policy: .atEnd))
  }
}

private struct StampCardWidgetView: View {
  let entry: Entry

  private let text = Color(red: 0.945, green: 0.957, blue: 0.945)
  private let secondary = Color(red: 0.773, green: 0.808, blue: 0.784)
  private let muted = Color(red: 0.639, green: 0.690, blue: 0.659)
  private let line = Color(red: 0.173, green: 0.220, blue: 0.196)
  private let background = Color(red: 0.059, green: 0.078, blue: 0.071)

  var body: some View {
    VStack(alignment: .leading, spacing: 0) {
      HStack {
        Text(entry.county.map { "\($0) stamps" } ?? "Stamps")
          .font(.system(size: 15, weight: .semibold))
          .foregroundStyle(text)
        Spacer()
        Text("\(min(entry.stamps.count, Entry.slots)) of \(Entry.slots)")
          .font(.system(size: 13))
          .foregroundStyle(muted)
      }

      Spacer(minLength: 4)

      Grid(horizontalSpacing: 3.5, verticalSpacing: 5) {
        ForEach(0..<2, id: \.self) { row in
          GridRow {
            ForEach(0..<10, id: \.self) { column in
              slot(row * 10 + column)
            }
          }
        }
      }

      Spacer(minLength: 4)

      Text(entry.note)
        .font(.system(size: 12))
        .foregroundStyle(secondary)
        .lineLimit(1)
        .minimumScaleFactor(0.8)
    }
    .containerBackground(for: .widget) { background }
  }

  @ViewBuilder
  private func slot(_ index: Int) -> some View {
    if index < entry.stamps.count {
      Image("stamp-\(entry.stamps[index].art)")
        .resizable()
        .aspectRatio(160.0 / 196.0, contentMode: .fit)
        .rotationEffect(.degrees(entry.stamps[index].tilt))
    } else {
      Rectangle()
        .strokeBorder(line, style: StrokeStyle(lineWidth: 1, dash: [2, 2]))
        .aspectRatio(160.0 / 196.0, contentMode: .fit)
        .overlay {
          Text("\(index + 1)")
            .font(.system(size: 9))
            .foregroundStyle(muted)
        }
    }
  }
}
