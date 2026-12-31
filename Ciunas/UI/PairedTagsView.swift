import SwiftUI

/// Settings, Your Ciúnas, Manage: every paired Ciúnas, with add, rename and remove.
/// Locked while blocking is on, so it can't be used to get around the block.
struct PairedTagsView: View {
  @EnvironmentObject private var state: AppState

  @State private var renaming: PairedTag?
  @State private var newName = ""
  @State private var removing: PairedTag?

  private var locked: Bool { state.isBlocking }

  var body: some View {
    ScrollView {
      VStack(alignment: .leading, spacing: 16) {
        HStack(spacing: 2) {
          Text("Your Ciúnas").screenTitle()
          HelpButton(
            title: "Your Ciúnas",
            text:
              "You can pair more than one, such as one in the car and one at work. Any of them can start or stop blocking. The more you keep close by, the easier it is to give in."
          )
        }

        if !state.pairedTags.isEmpty {
          VStack(spacing: 0) {
            ForEach(Array(state.pairedTags.enumerated()), id: \.element.id) { index, tag in
              row(tag)
                .overlay(alignment: .top) {
                  if index > 0 {
                    Rectangle().fill(Theme.border).frame(height: 1)
                  }
                }
            }
          }
          .cardStyle()
        }

        Button(state.hasPairedKey ? "Add another Ciúnas" : "Pair Ciúnas") { state.pairKey() }
          .buttonStyle(PrimaryButtonStyle())
          .disabled(locked)

        Text(
          locked
            ? "Locked while blocking is on."
            : "Tap the button, then hold your Ciúnas to the top of your iPhone."
        )
        .font(.footnote)
        .foregroundStyle(Theme.secondary)
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
      }
      .padding(.horizontal, 20)
      .padding(.top, 8)
      .padding(.bottom, 24)
    }
    .background(Theme.background.ignoresSafeArea())
    .navigationBarTitleDisplayMode(.inline)
    .toolbarBackground(Theme.background, for: .navigationBar)
    .toolbarColorScheme(.dark, for: .navigationBar)
    .alert("Rename", isPresented: isShown($renaming), presenting: renaming) { tag in
      TextField("Name", text: $newName)
      Button("Save") { state.renameTag(tag, to: newName) }
      Button("Cancel", role: .cancel) {}
    } message: { _ in
      Text("A name helps you tell them apart, such as Car or Work.")
    }
    .alert("Remove this Ciúnas?", isPresented: isShown($removing), presenting: removing) { tag in
      Button("Remove", role: .destructive) { state.removeTag(tag) }
      Button("Cancel", role: .cancel) {}
    } message: { tag in
      Text(
        state.pairedTags.count == 1
          ? "\(tag.name) is the only one paired. You will need to pair one again before you can start blocking."
          : "\(tag.name) will no longer start or stop blocking. You can pair it again at any time."
      )
    }
  }

  private func row(_ tag: PairedTag) -> some View {
    HStack(spacing: 14) {
      IconTile(systemName: IconTile.ciunas)
      Text(tag.name)
        .font(.body.weight(.semibold))
        .foregroundStyle(Theme.text)
      Spacer(minLength: 8)
      Menu {
        Button("Rename") {
          newName = tag.name
          renaming = tag
        }
        Button("Remove", role: .destructive) { removing = tag }
      } label: {
        Image(systemName: "ellipsis")
          .foregroundStyle(Theme.mint)
          .frame(width: 44, height: 44)
          .contentShape(Rectangle())
      }
      .disabled(locked)
      .accessibilityLabel("Rename or remove \(tag.name)")
    }
    .padding(.horizontal, 18)
    .padding(.vertical, 12)
    // Tapping the box renames it. Removing stays in the menu.
    .contentShape(Rectangle())
    .onTapGesture {
      guard !locked else { return }
      newName = tag.name
      renaming = tag
    }
  }

  private func isShown(_ tag: Binding<PairedTag?>) -> Binding<Bool> {
    Binding(
      get: { tag.wrappedValue != nil },
      set: { if !$0 { tag.wrappedValue = nil } }
    )
  }
}
