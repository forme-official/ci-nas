import SwiftUI

/// Privacy statement, Foqos licence credit and support email.
struct AboutView: View {
  @Environment(\.dismiss) private var dismiss

  var body: some View {
    NavigationStack {
      ScrollView {
        VStack(alignment: .leading, spacing: 16) {
          section("Privacy") {
            Text(
              "Ciúnas collects nothing. There is no account, no tracking and no advertising. Your choices and your block times stay on this iPhone. Ciúnas cannot see which apps you use or for how long."
            )
            .foregroundStyle(Theme.secondary)
          }

          section("Support") {
            if let url = URL(string: "mailto:\(AppInfo.supportEmail)") {
              Link(AppInfo.supportEmail, destination: url)
                .foregroundStyle(Theme.mint)
                .frame(minHeight: 44, alignment: .leading)
            }
          }

          section("Credits") {
            Text(
              "Ciúnas is built on Foqos, an open-source app by Ali Waseem, used under the MIT licence."
            )
            .foregroundStyle(Theme.secondary)
            Text(AppInfo.foqosLicence)
              .font(.footnote)
              .foregroundStyle(Theme.muted)
          }

          HStack {
            Text("Version").foregroundStyle(Theme.text)
            Spacer()
            Text(AppInfo.version).foregroundStyle(Theme.muted)
          }
          .padding(18)
          .cardStyle()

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
            Text("in Sligo, Ireland")
              .font(.footnote)
              .foregroundStyle(Theme.secondary)
          }
          .frame(maxWidth: .infinity)
          .padding(.top, 8)
        }
        .padding(20)
      }
      .background(Theme.background.ignoresSafeArea())
      .navigationTitle("About Ciúnas")
      .navigationBarTitleDisplayMode(.inline)
      .toolbarBackground(Theme.background, for: .navigationBar)
      .toolbar {
        ToolbarItem(placement: .topBarTrailing) {
          Button("Done") { dismiss() }
            .foregroundStyle(Theme.mint)
        }
      }
    }
    .preferredColorScheme(.dark)
  }

  private func section<Content: View>(
    _ title: String, @ViewBuilder content: () -> Content
  ) -> some View {
    VStack(alignment: .leading, spacing: 10) {
      Text(title)
        .font(.body.weight(.semibold))
        .foregroundStyle(Theme.text)
      content()
    }
    .padding(18)
    .frame(maxWidth: .infinity, alignment: .leading)
    .cardStyle()
  }
}
