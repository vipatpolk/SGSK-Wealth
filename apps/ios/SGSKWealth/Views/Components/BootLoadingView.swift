import SwiftUI

struct BootLoadingView: View {
    @Environment(\.sgskTheme) private var theme

    var body: some View {
        ZStack {
            theme.surface.ignoresSafeArea()
            VStack(spacing: 16) {
                ProgressView()
                    .controlSize(.large)
                    .tint(theme.accent)
                Text("loading.liveQuotes")
                    .font(.subheadline)
                    .foregroundStyle(theme.textSecondary)
            }
        }
        .accessibilityIdentifier("loading-state")
    }
}
