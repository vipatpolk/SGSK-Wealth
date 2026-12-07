import SwiftUI

@main
struct SGSKWealthApp: App {
    @State private var authStore = AuthStore()
    @State private var portfolioStore = PortfolioStore()
    @State private var localStore = LocalPortfolioStore()
    @State private var settingsStore = SettingsStore()

    var body: some Scene {
        WindowGroup {
            RootView(
                authStore: authStore,
                portfolioStore: portfolioStore,
                localStore: localStore,
                settingsStore: settingsStore
            )
            .preferredColorScheme(settingsStore.colorScheme)
            .onOpenURL { url in
                Task { await authStore.handleDeepLink(url) }
            }
        }
    }
}
