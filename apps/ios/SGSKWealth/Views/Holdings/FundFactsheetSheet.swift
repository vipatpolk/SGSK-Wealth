import SwiftUI

struct FundFactsheetSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.sgskTheme) private var theme
    let position: PortfolioPosition
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let settingsStore: SettingsStore

    @State private var factsheet: FundFactsheetResponse?
    @State private var isLoading = true
    @State private var errorMessage: String?

    var body: some View {
        NavigationStack {
            ZStack {
                theme.surface.ignoresSafeArea()
                if isLoading {
                    VStack(spacing: 12) {
                        ProgressView().tint(theme.accent)
                        Text("Loading SEC Fund Factsheet…")
                            .font(.subheadline)
                            .foregroundStyle(theme.textSecondary)
                    }
                } else if let errorMessage {
                    ContentUnavailableView(
                        "Factsheet Unavailable",
                        systemImage: "doc.text.magnifyingglass",
                        description: Text(errorMessage)
                    )
                } else if let fs = factsheet {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 14) {
                            headerCard(fs)
                            if let desc = fs.investmentPolicyDesc ?? fs.policyDesc ?? fs.objective, !desc.isEmpty {
                                sectionCard("Investment Policy") {
                                    Text(desc)
                                        .font(.footnote)
                                        .foregroundStyle(theme.textSecondary)
                                }
                            }
                            if !fs.performance.isEmpty {
                                performanceCard(fs.performance)
                            }
                            if !fs.assetAllocation.isEmpty {
                                allocationCard(fs.assetAllocation)
                            }
                            if !fs.topHoldings.isEmpty {
                                topHoldingsCard(fs.topHoldings)
                            }
                            if !fs.fees.isEmpty {
                                feesCard(fs.fees)
                            }
                        }
                        .padding(16)
                    }
                }
            }
            .navigationTitle(position.displaySymbol)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Close") { dismiss() }
                }
            }
            .task {
                await loadFactsheet()
            }
        }
    }

    private func loadFactsheet() async {
        isLoading = true
        errorMessage = nil
        defer { isLoading = false }
        do {
            factsheet = try await portfolioStore.apiClient.getFactsheet(
                symbol: position.symbol,
                assetType: position.assetType,
                fundName: position.pvdFundName ?? position.name,
                bearerToken: authStore.accessToken,
                userId: authStore.userId
            )
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func headerCard(_ fs: FundFactsheetResponse) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(settingsStore.language == .th ? (fs.fundNameTh ?? fs.fundName ?? position.name) : (fs.fundName ?? position.name))
                .font(.headline.bold())
                .foregroundStyle(theme.textPrimary)

            if let amc = settingsStore.language == .th ? (fs.amcNameTh ?? fs.amcName) : fs.amcName {
                Text(amc)
                    .font(.caption)
                    .foregroundStyle(theme.textSecondary)
            }

            HStack(spacing: 8) {
                AssetBadgePill(assetType: fs.assetType, lang: settingsStore.language)
                if let risk = fs.riskLevel, !risk.isEmpty {
                    Text("Risk \(risk)")
                        .font(.caption2.weight(.semibold))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(theme.financialWarningSoft)
                        .foregroundStyle(theme.financialWarning)
                        .clipShape(Capsule())
                }
                if let aimc = fs.aimcType, !aimc.isEmpty {
                    Text(aimc)
                        .font(.caption2)
                        .foregroundStyle(theme.textMuted)
                }
            }

            if let asOf = fs.asOfDate {
                Text("As of \(SgskFormatters.formatDate(asOf))")
                    .font(.caption2)
                    .foregroundStyle(theme.textMuted)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .sgskCard()
    }

    private func performanceCard(_ items: [FactsheetPerformanceItem]) -> some View {
        sectionCard("Historical Performance") {
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                ForEach(items.prefix(9)) { item in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(item.period)
                            .font(.caption2)
                            .foregroundStyle(theme.textMuted)
                        if let val = item.value {
                            Text(SgskFormatters.formatPercent(val))
                                .font(.subheadline.weight(.semibold).monospacedDigit())
                                .foregroundStyle(SgskFormatters.plColor(val, theme: theme))
                        } else {
                            Text("—").font(.subheadline).foregroundStyle(theme.textMuted)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(8)
                    .background(theme.surfaceOverlay.opacity(0.5))
                    .clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }
        }
    }

    private func allocationCard(_ items: [FactsheetAllocationItem]) -> some View {
        sectionCard("Asset Allocation") {
            VStack(spacing: 8) {
                ForEach(items.prefix(8)) { item in
                    HStack {
                        Text(item.name)
                            .font(.caption)
                            .foregroundStyle(theme.textPrimary)
                        Spacer()
                        Text(SgskFormatters.formatPercent(item.ratio, signed: false))
                            .font(.caption.weight(.semibold).monospacedDigit())
                            .foregroundStyle(theme.textSecondary)
                    }
                }
            }
        }
    }

    private func topHoldingsCard(_ items: [FactsheetHoldingItem]) -> some View {
        sectionCard("Top Holdings") {
            VStack(spacing: 8) {
                ForEach(items.prefix(10)) { item in
                    HStack {
                        Text("\(item.seq). \(item.name)")
                            .font(.caption)
                            .foregroundStyle(theme.textPrimary)
                            .lineLimit(1)
                        Spacer()
                        Text(SgskFormatters.formatPercent(item.ratio, signed: false))
                            .font(.caption.weight(.semibold).monospacedDigit())
                            .foregroundStyle(theme.primary)
                    }
                }
            }
        }
    }

    private func feesCard(_ items: [FactsheetFeeItem]) -> some View {
        sectionCard("Fees & Expenses") {
            VStack(spacing: 8) {
                ForEach(items.prefix(8)) { item in
                    HStack(alignment: .top) {
                        Text(item.description)
                            .font(.caption)
                            .foregroundStyle(theme.textPrimary)
                        Spacer()
                        Text(item.actualRate ?? item.ceilingRate ?? "—")
                            .font(.caption.weight(.semibold).monospacedDigit())
                            .foregroundStyle(theme.textSecondary)
                    }
                }
            }
        }
    }

    private func sectionCard<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(theme.textPrimary)
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .sgskCard()
    }
}
