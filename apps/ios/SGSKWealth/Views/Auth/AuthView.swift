import AuthenticationServices
import SwiftUI

struct AuthView: View {
    @Environment(\.sgskTheme) private var theme
    @Environment(\.webAuthenticationSession) private var webAuthenticationSession
    let authStore: AuthStore

    var body: some View {
        ZStack {
            theme.surface.ignoresSafeArea()
            VStack(alignment: .leading, spacing: 16) {
                Text("SGSK Wealth")
                    .font(.title2.bold())
                    .foregroundStyle(theme.textPrimary)
                Text("app.tagline")
                    .font(.footnote)
                    .foregroundStyle(theme.textMuted)

                Button {
                    Task { await startGoogleOAuth() }
                } label: {
                    Text("auth.googleBtn")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                }
                .buttonStyle(.borderedProminent)
                .tint(theme.accent)

                Button {
                    authStore.continueAsGuest()
                } label: {
                    Text("auth.guestBtn")
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                }
                .buttonStyle(.bordered)
                .foregroundStyle(theme.textPrimary)
            }
            .padding(24)
            .background(theme.surfaceRaised)
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(
                RoundedRectangle(cornerRadius: 16)
                    .stroke(theme.border, lineWidth: 1)
            )
            .padding(24)
        }
        .accessibilityIdentifier("auth-screen")
    }

    private func startGoogleOAuth() async {
        guard let url = URL(
            string: "https://jjdnxifgpbdvntfwhyzz.supabase.co/auth/v1/authorize?provider=google&redirect_to=com.sgsk.wealth.mobile://auth/callback"
        ) else { return }
        if let callbackUrl = try? await webAuthenticationSession.authenticate(
            using: url,
            callbackURLScheme: "com.sgsk.wealth.mobile"
        ) {
            await authStore.handleDeepLink(callbackUrl)
        }
    }
}
