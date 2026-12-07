import SwiftUI

enum SgskRootTab: Hashable {
    case dashboard, holdings, analytics, dividends, more
}

struct RootView: View {
    @Environment(\.colorScheme) private var systemColorScheme
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let localStore: LocalPortfolioStore
    let settingsStore: SettingsStore

    @State private var isAppReady = false
    @State private var selectedTab: SgskRootTab = .dashboard
    @State private var showSettingsSheet = false
    @State private var showLocalDataSheet = false
    @State private var morePath = NavigationPath()

    private var activeTheme: SgskThemePalette {
        switch settingsStore.themeMode {
        case .dark: return SgskTokens.dark
        case .light: return SgskTokens.light
        case .system: return systemColorScheme == .light ? SgskTokens.light : SgskTokens.dark
        }
    }

    var body: some View {
        Group {
            if !isAppReady {
                BootLoadingView()
            } else if authStore.showAuthScreen {
                AuthView(authStore: authStore)
            } else {
                TabView(selection: $selectedTab) {
                    DashboardView(
                        authStore: authStore,
                        portfolioStore: portfolioStore,
                        localStore: localStore,
                        settingsStore: settingsStore,
                        onOpenSettings: { showSettingsSheet = true },
                        onNavigateTab: { selectedTab = $0 },
                        onOpenTools: {
                            selectedTab = .more
                            morePath.append("tools")
                        }
                    )
                    .tabItem { Label("nav.dashboard", systemImage: "rectangle.grid.2x2") }
                    .tag(SgskRootTab.dashboard)

                    HoldingsView(
                        authStore: authStore,
                        portfolioStore: portfolioStore,
                        localStore: localStore,
                        settingsStore: settingsStore,
                        onOpenSettings: { showSettingsSheet = true }
                    )
                    .tabItem { Label("nav.holdings", systemImage: "briefcase") }
                    .tag(SgskRootTab.holdings)

                    AnalyticsView(
                        authStore: authStore,
                        portfolioStore: portfolioStore,
                        localStore: localStore,
                        settingsStore: settingsStore,
                        onOpenSettings: { showSettingsSheet = true }
                    )
                    .tabItem { Label("nav.analytics", systemImage: "chart.pie") }
                    .tag(SgskRootTab.analytics)

                    DividendsView(
                        authStore: authStore,
                        portfolioStore: portfolioStore,
                        localStore: localStore,
                        settingsStore: settingsStore,
                        onOpenSettings: { showSettingsSheet = true }
                    )
                    .tabItem { Label("nav.dividends", systemImage: "banknote") }
                    .tag(SgskRootTab.dividends)

                    NavigationStack(path: $morePath) {
                        List {
                            Section("Portfolio") {
                                NavigationLink(value: "transactions") {
                                    Label("nav.transactions", systemImage: "arrow.left.arrow.right")
                                }
                                NavigationLink(value: "tools") {
                                    Label("nav.tools", systemImage: "function")
                                }
                            }
                            Section("Preferences & Data") {
                                Button {
                                    showLocalDataSheet = true
                                } label: {
                                    Label("Local Data (\(localStore.transactions.count))", systemImage: "internaldrive")
                                }
                                Button {
                                    showSettingsSheet = true
                                } label: {
                                    Label("Settings", systemImage: "gearshape")
                                }
                            }
                        }
                        .navigationTitle("common.actions")
                        .navigationDestination(for: String.self) { dest in
                            if dest == "transactions" {
                                TransactionsView(
                                    authStore: authStore,
                                    portfolioStore: portfolioStore,
                                    localStore: localStore,
                                    settingsStore: settingsStore
                                )
                            } else if dest == "tools" {
                                ToolsView(
                                    authStore: authStore,
                                    portfolioStore: portfolioStore,
                                    localStore: localStore,
                                    settingsStore: settingsStore
                                )
                            }
                        }
                    }
                    .tabItem { Label("common.actions", systemImage: "ellipsis.circle") }
                    .tag(SgskRootTab.more)
                }
                .tint(activeTheme.accent)
                .sheet(isPresented: $showSettingsSheet) {
                    UserSettingsSheet(
                        settingsStore: settingsStore,
                        authStore: authStore,
                        portfolioStore: portfolioStore,
                        localStore: localStore
                    )
                }
                .sheet(isPresented: $showLocalDataSheet) {
                    LocalPortfolioSheet(
                        localStore: localStore,
                        portfolioStore: portfolioStore
                    )
                }
            }
        }
        .environment(\.sgskTheme, activeTheme)
        .task {
            await authStore.refreshSession()
            await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: settingsStore.currency)
            isAppReady = true
        }
    }
}
