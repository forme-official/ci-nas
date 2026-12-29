import SwiftUI

/// Activity tab: time won back this month, today's progress, and the stamp card.
/// The older numbers (tiles, 4-week grid, recent sessions) are one tap away in Breakdown.
/// Built only from the start and stop times Ciúnas saves on this iPhone.
struct ActivityView: View {
  @EnvironmentObject private var state: AppState
  @EnvironmentObject private var stamps: StampBook

  @State private var showComplete = false
  @State private var openStamp: PlacedStamp?
  @State private var justStamped = false
  @State private var stampThuds = 0
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  var body: some View {
    NavigationStack {
      TimelineView(.periodic(from: .now, by: 60)) { context in
        let now = context.date
        let stats = ActivityStats(sessions: state.sessions, now: now)
        let card = stamps.currentCard(now: now)

        ScrollView {
          VStack(alignment: .leading, spacing: 18) {
            HStack(spacing: 2) {
              Text("Activity").screenTitle()
              HelpButton(
                title: "Activity",
                text:
                  "Block for an hour in a day to earn that day's stamp. Tap a stamp to turn it over and see what it is. Fill 20 in a month to get money off at FORME. Worked out from your block times, which stay on this iPhone."
              )
            }
            .frame(minHeight: 44)

            WonBackHeader(monthTotal: stats.timeThisMonth, now: now)

            TodayBar(blockedToday: stats.blockedToday, stampedToday: stamps.stampedToday(now: now))
              .padding(16)
              .cardStyle(radius: 18)

            StampCardView(
              card: card,
              accent: stamps.color(now: now),
              percent: stamps.catalog.reward.percent,
              blockedToday: stats.blockedToday,
              canStamp: stamps.canStamp(blockedToday: stats.blockedToday, now: now),
              onStamp: { stamp(blockedToday: stats.blockedToday, now: now) },
              newestAnimated: justStamped,
              county: stamps.catalog.county(month: card.month),
              onTapStamp: { openStamp = $0 }
            )

            if card.isFull {
              Button("See your discount code") { showComplete = true }
                .buttonStyle(PrimaryButtonStyle())
            }

            NavigationLink {
              BreakdownView()
            } label: {
              HStack {
                VStack(alignment: .leading, spacing: 2) {
                  Text("Breakdown")
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Theme.text)
                  Text("\(SpacedDuration.text(stats.timeLast7Days)) in the last 7 days")
                    .font(.subheadline)
                    .foregroundStyle(Theme.muted)
                }
                Spacer()
                Image(systemName: "chevron.right")
                  .foregroundStyle(Theme.muted)
              }
              .padding(18)
              .frame(minHeight: 56)
              .cardStyle()
            }
          }
          .padding(.horizontal, 20)
          .padding(.top, 8)
          .padding(.bottom, 24)
        }
        .background(Theme.background.ignoresSafeArea())
        .sheet(isPresented: $showComplete) {
          CardCompleteSheet(
            card: stamps.currentCard(now: now),
            accent: stamps.color(now: now),
            percent: stamps.catalog.reward.percent,
            shopURL: URL(string: stamps.catalog.reward.shopURL),
            county: stamps.catalog.county(month: card.month)
          )
        }
        .sheet(item: $openStamp) { stamp in
          StampFlipSheet(stamp: stamp, about: stamps.catalog.about[stamp.art])
        }
      }
      .toolbar(.hidden, for: .navigationBar)
      .sensoryFeedback(.impact(weight: .heavy), trigger: stampThuds)
    }
  }

  /// Hold-to-stamp finished: place today's stamp with a drop, or a fade with Reduce Motion.
  private func stamp(blockedToday: TimeInterval, now: Date) {
    justStamped = !reduceMotion
    let animation: Animation = reduceMotion ? .easeIn(duration: 0.25) : .spring(response: 0.35, dampingFraction: 0.55)
    var placed = false
    withAnimation(animation) {
      placed = stamps.stamp(blockedToday: blockedToday, now: now)
    }
    guard placed else { return }
    stampThuds += 1
    if stamps.currentCard(now: now).isFull {
      DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) { showComplete = true }
    }
  }
}

/// The older Activity numbers: this week's tiles, the 4-week grid, recent sessions and past cards.
struct BreakdownView: View {
  @EnvironmentObject private var state: AppState
  @EnvironmentObject private var stamps: StampBook

  var body: some View {
    TimelineView(.periodic(from: .now, by: 60)) { context in
      let stats = ActivityStats(sessions: state.sessions, now: context.date)

      ScrollView {
        VStack(alignment: .leading, spacing: 14) {
          Text("Last 7 days")
            .font(.body.weight(.semibold))
            .foregroundStyle(Theme.text)

          HStack(spacing: 10) {
            StatTile(value: "\(stats.sessionsLast7Days)", label: "Sessions")
            StatTile(value: DurationText.text(stats.timeLast7Days), label: "Time blocked")
            StatTile(value: DurationText.text(stats.longestLast7Days), label: "Longest session")
          }
          // All three as tall as the tallest.
          .fixedSize(horizontal: false, vertical: true)

          FourWeekGrid(days: stats.days)

          recentSessions(stats: stats, now: context.date)

          pastCards(now: context.date)
        }
        .padding(.horizontal, 20)
        .padding(.top, 8)
        .padding(.bottom, 24)
      }
      .background(Theme.background.ignoresSafeArea())
    }
    .navigationTitle("Breakdown")
    .navigationBarTitleDisplayMode(.inline)
    .toolbarBackground(Theme.background, for: .navigationBar)
    .toolbarColorScheme(.dark, for: .navigationBar)
  }

  @ViewBuilder
  private func pastCards(now: Date) -> some View {
    let cards = stamps.pastCards(now: now)
    if !cards.isEmpty {
      VStack(alignment: .leading, spacing: 0) {
        Text("Past cards")
          .font(.body.weight(.semibold))
          .foregroundStyle(Theme.text)
          .padding(.horizontal, 18)
          .padding(.top, 16)
          .padding(.bottom, 8)

        ForEach(Array(cards.enumerated()), id: \.element.id) { index, card in
          HStack {
            Text(StampBook.monthName(card.month))
              .font(.subheadline.weight(.semibold))
              .foregroundStyle(Theme.text)
            Spacer()
            Text(card.isFull ? "Card full" : "Card closed: \(card.stamps.count) of \(StampBook.slots)")
              .font(.subheadline)
              .foregroundStyle(card.isFull ? Theme.mint : Theme.muted)
          }
          .padding(.horizontal, 18)
          .padding(.vertical, 12)
          .overlay(alignment: .top) {
            if index > 0 {
              Rectangle().fill(Theme.border).frame(height: 1)
            }
          }
        }
      }
      .frame(maxWidth: .infinity, alignment: .leading)
      .cardStyle()
    }
  }

  private func recentSessions(stats: ActivityStats, now: Date) -> some View {
    VStack(alignment: .leading, spacing: 0) {
      Text("Recent sessions")
        .font(.body.weight(.semibold))
        .foregroundStyle(Theme.text)
        .padding(.horizontal, 18)
        .padding(.top, 16)
        .padding(.bottom, 8)

      if stats.recent.isEmpty {
        Text("No sessions yet. Your blocks will show here.")
          .font(.subheadline)
          .foregroundStyle(Theme.muted)
          .padding(.horizontal, 18)
          .padding(.bottom, 16)
      }

      ForEach(Array(stats.recent.enumerated()), id: \.element.id) { index, session in
        HStack(spacing: 12) {
          VStack(alignment: .leading, spacing: 2) {
            Text(ActivityStats.dayName(session.start, now: now))
              .font(.subheadline.weight(.semibold))
              .foregroundStyle(Theme.text)
            Text(timesText(session))
              .font(.footnote)
              .foregroundStyle(Theme.muted)
          }
          Spacer()
          if session.end == nil {
            Text("Blocking now")
              .font(.footnote.weight(.semibold))
              .foregroundStyle(Theme.onMint)
              .padding(.horizontal, 10)
              .padding(.vertical, 5)
              .background(Theme.mint)
              .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
          } else {
            Text(DurationText.text(session.length(now: now)))
              .font(.subheadline.weight(.semibold))
              .foregroundStyle(Theme.text)
          }
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 12)
        .overlay(alignment: .top) {
          if index > 0 {
            Rectangle().fill(Theme.border).frame(height: 1)
          }
        }
      }
    }
    .frame(maxWidth: .infinity, alignment: .leading)
    .cardStyle()
  }

  private func timesText(_ session: BlockSession) -> String {
    let start = session.start.formatted(date: .omitted, time: .shortened)
    guard let end = session.end else { return "\(start) to now" }
    return "\(start) to \(end.formatted(date: .omitted, time: .shortened))"
  }
}

// MARK: - Numbers

/// Works out the Activity numbers. Weeks start on Monday.
struct ActivityStats {
  struct Day: Identifiable {
    let id: Int
    let date: Date
    let blocked: TimeInterval
    let isToday: Bool
    let isFuture: Bool
  }

  /// Today and the six days before it, so the numbers don't empty every Monday.
  let sessionsLast7Days: Int
  let timeLast7Days: TimeInterval
  let longestLast7Days: TimeInterval
  /// Blocked since the 1st of this month.
  let timeThisMonth: TimeInterval
  /// Blocked since local midnight.
  let blockedToday: TimeInterval
  let days: [Day]
  let recent: [BlockSession]

  static var calendar: Calendar {
    var calendar = Calendar.current
    calendar.firstWeekday = 2  // Monday
    return calendar
  }

  init(sessions: [BlockSession], now: Date) {
    let calendar = Self.calendar
    let weekStart = calendar.dateInterval(of: .weekOfYear, for: now)?.start ?? now

    let sevenDaysStart =
      calendar.date(byAdding: .day, value: -6, to: calendar.startOfDay(for: now)) ?? weekStart
    let lastSeven = sessions.filter { ($0.end ?? now) > sevenDaysStart }
    sessionsLast7Days = lastSeven.count
    timeLast7Days = lastSeven.reduce(0) { $0 + $1.overlap(from: sevenDaysStart, to: now, now: now) }
    longestLast7Days = lastSeven.map { $0.length(now: now) }.max() ?? 0

    let monthStart = calendar.dateInterval(of: .month, for: now)?.start ?? now
    timeThisMonth = sessions.reduce(0) { $0 + $1.overlap(from: monthStart, to: now, now: now) }
    let dayStart = calendar.startOfDay(for: now)
    blockedToday = sessions.reduce(0) { $0 + $1.overlap(from: dayStart, to: now, now: now) }

    // Four full weeks, Monday to Sunday, ending with this week.
    let firstDay = calendar.date(byAdding: .day, value: -21, to: weekStart) ?? weekStart
    let today = calendar.startOfDay(for: now)
    days = (0..<28).map { offset in
      let day = calendar.date(byAdding: .day, value: offset, to: firstDay) ?? firstDay
      let next = calendar.date(byAdding: .day, value: 1, to: day) ?? day
      let blocked = sessions.reduce(0) { $0 + $1.overlap(from: day, to: next, now: now) }
      return Day(id: offset, date: day, blocked: blocked, isToday: day == today, isFuture: day > today)
    }

    recent = Array(sessions.sorted { $0.start > $1.start }.prefix(5))
  }

  static func dayName(_ date: Date, now: Date) -> String {
    let calendar = Self.calendar
    if calendar.isDate(date, inSameDayAs: now) { return "Today" }
    if let yesterday = calendar.date(byAdding: .day, value: -1, to: now),
      calendar.isDate(date, inSameDayAs: yesterday)
    {
      return "Yesterday"
    }
    if let weekAgo = calendar.date(byAdding: .day, value: -6, to: now), date > weekAgo {
      return date.formatted(.dateTime.weekday(.wide))
    }
    return date.formatted(.dateTime.day().month(.wide))
  }
}

// MARK: - Pieces

private struct StatTile: View {
  let value: String
  let label: String

  var body: some View {
    VStack(alignment: .leading, spacing: 4) {
      Text(value)
        .font(.system(size: 22, weight: .bold))
        .foregroundStyle(Theme.text)
        .minimumScaleFactor(0.7)
        .lineLimit(1)
      Text(label)
        .font(.caption)
        .foregroundStyle(Theme.muted)
        .fixedSize(horizontal: false, vertical: true)
    }
    .padding(14)
    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    .cardStyle(radius: 18)
  }
}

private struct FourWeekGrid: View {
  let days: [ActivityStats.Day]

  private let columns = Array(repeating: GridItem(.flexible(), spacing: 8), count: 7)

  var body: some View {
    VStack(alignment: .leading, spacing: 12) {
      HStack {
        Text("Last 4 weeks")
          .font(.body.weight(.semibold))
          .foregroundStyle(Theme.text)
        Spacer()
        HStack(spacing: 5) {
          Text("Less")
          ForEach(0..<4, id: \.self) { level in
            RoundedRectangle(cornerRadius: 3).fill(Theme.grid[level]).frame(width: 12, height: 12)
          }
          Text("More")
        }
        .font(.caption)
        .foregroundStyle(Theme.muted)
        .accessibilityHidden(true)
      }

      LazyVGrid(columns: columns, spacing: 8) {
        ForEach(["M", "T", "W", "T", "F", "S", "S"].indices, id: \.self) { index in
          Text(["M", "T", "W", "T", "F", "S", "S"][index])
            .font(.caption)
            .foregroundStyle(Theme.muted)
        }
        .accessibilityHidden(true)

        ForEach(days) { day in
          cell(day)
        }
      }
    }
    .padding(18)
    .cardStyle()
  }

  @ViewBuilder
  private func cell(_ day: ActivityStats.Day) -> some View {
    let shape = RoundedRectangle(cornerRadius: 8, style: .continuous)
    if day.isFuture {
      shape
        .strokeBorder(Theme.border, style: StrokeStyle(lineWidth: 1, dash: [3, 3]))
        .frame(height: 30)
        .accessibilityHidden(true)
    } else {
      shape
        .fill(Theme.grid[level(day.blocked)])
        .frame(height: 30)
        .overlay {
          if day.isToday {
            shape.inset(by: -4).strokeBorder(Theme.text, lineWidth: 2)
          }
        }
        .accessibilityLabel(
          "\(day.date.formatted(.dateTime.weekday(.wide).day().month(.wide))): \(DurationText.text(day.blocked)) blocked"
        )
    }
  }

  /// No time, under 1 hour, under 3 hours, 3 hours or more.
  private func level(_ blocked: TimeInterval) -> Int {
    switch blocked {
    case ..<60: return 0
    case ..<3_600: return 1
    case ..<10_800: return 2
    default: return 3
    }
  }
}
