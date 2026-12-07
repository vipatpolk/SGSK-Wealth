import SwiftUI

struct UserSettingsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.sgskTheme) private var theme
    @Bindable var settingsStore: SettingsStore
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let localStore: LocalPortfolioStore

    var body: some View {
        NavigationStack {
            Form {
                Section("Appearance") {
                    Picker("Theme", selection: $settingsStore.themeMode) {
                        Text("Dark").tag(AppThemeMode.dark)
                        Text("Light").tag(AppThemeMode.light)
                        Text("System").tag(AppThemeMode.system)
                    }
                    .pickerStyle(.segmented)
                }

                Section("Display & Regional") {
                    Picker("Currency", selection: $settingsStore.currency) {
                        Text("THB (฿)").tag(AppCurrency.thb)
                        Text("USD ($)").tag(AppCurrency.usd)
                    }
                    .pickerStyle(.segmented)
                    .onChange(of: settingsStore.currency) { _, newValue in
                        Task {
                            await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: newValue)
                        }
                    }

                    Picker("Language", selection: $settingsStore.language) {
                        Text("English").tag(AppLanguage.en)
                        Text("ภาษาไทย").tag(AppLanguage.th)
                    }
                    .pickerStyle(.segmented)

                    Toggle("Privacy Mode (Mask Amounts)", isOn: $settingsStore.privacyMode)
                }

                Section("Account") {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(authStore.displayName)
                                .font(.subheadline.weight(.semibold))
                            Text(authStore.email ?? (authStore.authenticated ? "Signed in" : "Guest (Local Portfolio)"))
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Text(authStore.portfolioSource == "google_sheets" ? "Cloud" : "Local")
                            .font(.caption.weight(.semibold))
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(theme.primarySoft)
                            .foregroundStyle(theme.primary)
                            .clipShape(Capsule())
                    }

                    if authStore.authenticated {
                        Button(role: .destructive) {
                            authStore.signOut()
                            dismiss()
                        } label: {
                            Label("Sign Out", systemImage: "rectangle.portrait.and.arrow.right")
                        }
                    } else {
                        Button {
                            authStore.showAuthScreen = true
                            dismiss()
                        } label: {
                            Label("Sign In with Google", systemImage: "person.badge.key")
                        }
                    }
                }
            }
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }
}
