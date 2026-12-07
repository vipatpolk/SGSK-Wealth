import Charts
import SwiftUI

enum AnalyticsTab: String, CaseIterable {
    case overview = "Overview"
    case allocation = "Allocation"
    case performance = "Performance"
}

struct AnalyticsView: View {
    @Environment(\.sgskTheme) private var theme
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let localStore: LocalPortfolioStore
    let settingsStore: SettingsStore
    let onOpenSettings: () -> Void

    @State private var selectedTab: AnalyticsTab = .overview
    private let timeframes = ["1M", "3M", "6M", "YTD", "1Y", "ALL"]

    private var holdings: PortfolioHoldingsResponse {
        portfolioStore.activeHoldings(
            auth: authStore,
            local: localStore,
            currency: settingsStore.currency,
            lang: settingsStore.language
        )
    }

    private var computedAllocation: [(assetType: String, label: String, value: Double, pct: Double, target: Double)] {
        if let recs = portfolioStore.cloudAllocation?.recommendations, !recs.isEmpty {
            return recs.map { ($0.assetType, $0.label, $0.currentValue, $0.actualPercent, $0.targetPercent) }
        }
        var byType: [String: Double] = [:]
        for pos in holdings.openPositions {
            byType[pos.assetType, default: 0] += pos.holdingValue
        }
        let total = byType.values.reduce(0, +)
        let defaultTargets: [String: Double] = [
            "us-stock": 40,
            "thai-stock": 20,
            "mutual-fund": 20,
            "provident-fund": 10,
            "crypto": 5,
            "bond": 5,
        ]
        return byType.map { (k, v) in
            (k, SgskFormatters.assetTypeLabel(k, lang: settingsStore.language), v, total > 0 ? (v / total) * 100 : 0, defaultTargets[k] ?? 0)
        }.sorted { $0.value > $1.value }
    }

    private var currencyExposure: CurrencyExposure {
        if let cloud = portfolioStore.cloudAllocation?.currencyExposure {
            return cloud
        }
        var usd: Double = 0
        var thb: Double = 0
        for pos in holdings.openPositions {
            if pos.originalCurrency.uppercased() == "THB" {
                thb += pos.holdingValue
            } else {
                usd += pos.holdingValue
            }
        }
        let total = usd + thb
        return CurrencyExposure(
            usd: usd,
            thb: thb,
            usdPercent: total > 0 ? (usd / total) * 100 : 0,
            thbPercent: total > 0 ? (thb / total) * 100 : 0
        )
    }

    var body: some View {
        NavigationStack {
            ZStack {
                theme.surface.ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 14) {
                        Picker("Analytics Section", selection: $selectedTab) {
                            ForEach(AnalyticsTab.allCases, id: \.self) { tab in
                                Text(tab.rawValue).tag(tab)
                            }
                        }
                        .pickerStyle(.segmented)

                        switch selectedTab {
                        case .overview:
                            overviewSection
                        case .allocation:
                            allocationSection
                        case .performance:
                            performanceSection
                        }
                    }
                    .padding(16)
                }
                .refreshable {
                    await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: settingsStore.currency)
                }
            }
            .navigationTitle("Analytics")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    TopBarActions(
                        settingsStore: settingsStore,
                        onCurrencyToggle: toggleCurrency,
                        onOpenSettings: onOpenSettings
                    )
                }
            }
        }
        .accessibilityIdentifier("analytics-view")
    }

    private var overviewSection: some View {
        let s = holdings.summary
        let curr = settingsStore.currency
        let priv = settingsStore.privacyMode
        return VStack(spacing: 12) {
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                KpiCardView(title: "Portfolio Value", value: SgskFormatters.formatMoney(s.totalValue, currency: curr, privacy: priv))
                KpiCardView(title: "Total Invested", value: SgskFormatters.formatMoney(s.totalInvested, currency: curr, privacy: priv))
                KpiCardView(
                    title: "Unrealized P&L",
                    value: SgskFormatters.formatSignedMoney(s.totalUnrealizedPL, currency: curr, privacy: priv),
                    subtitle: SgskFormatters.formatPercent(s.totalUnrealizedPLPercent),
                    valueColor: SgskFormatters.plColor(s.totalUnrealizedPL, theme: theme)
                )
                KpiCardView(
                    title: "Realized P&L",
                    value: SgskFormatters.formatSignedMoney(s.totalRealizedPL, currency: curr, privacy: priv),
                    subtitle: SgskFormatters.formatPercent(s.totalRealizedPLPercent),
                    valueColor: SgskFormatters.plColor(s.totalRealizedPL, theme: theme)
                )
            }

            VStack(alignment: .leading, spacing: 10) {
                Text("Currency Exposure")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.textPrimary)
                HStack(spacing: 12) {
                    exposurePill("USD", pct: currencyExposure.usdPercent, color: theme.assetUsStocks)
                    exposurePill("THB", pct: currencyExposure.thbPercent, color: theme.assetThaiStocks)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .sgskCard()
        }
    }

    private func exposurePill(_ label: String, pct: Double, color: Color) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label)
                .font(.caption.weight(.semibold))
                .foregroundStyle(color)
            Text(SgskFormatters.formatPercent(pct, signed: false, fractionDigits: 1))
                .font(.title3.bold().monospacedDigit())
                .foregroundStyle(theme.textPrimary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(10)
        .background(color.opacity(0.12))
        .clipShape(RoundedRectangle(cornerRadius: 10))
    }

    private var allocationSection: some View {
        let curr = settingsStore.currency
        let priv = settingsStore.privacyMode
        return VStack(spacing: 14) {
            VStack(alignment: .leading, spacing: 12) {
                Text("Allocation Breakdown")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.textPrimary)

                if computedAllocation.isEmpty {
                    Text("No open positions to analyze.")
                        .font(.caption)
                        .foregroundStyle(theme.textMuted)
                } else {
                    Chart(computedAllocation, id: \.assetType) { item in
                        SectorMark(
                            angle: .value("Value", item.value),
                            innerRadius: .ratio(0.6),
                            angularInset: 1.5
                        )
                        .cornerRadius(4)
                        .foregroundStyle(SgskFormatters.assetColor(item.assetType, theme: theme))
                    }
                    .frame(height: 200)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .sgskCard()

            VStack(alignment: .leading, spacing: 10) {
                Text("Target Allocation & Drift")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.textPrimary)

                ForEach(computedAllocation, id: \.assetType) { item in
                    let drift = item.pct - item.target
                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Circle()
                                .fill(SgskFormatters.assetColor(item.assetType, theme: theme))
                                .frame(width: 8, height: 8)
                            Text(item.label)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(theme.textPrimary)
                            Spacer()
                            Text(SgskFormatters.formatMoney(item.value, currency: curr, privacy: priv))
                                .font(.caption.weight(.semibold).monospacedDigit())
                                .foregroundStyle(theme.textPrimary)
                        }
                        HStack {
                            Text("Actual \(SgskFormatters.formatPercent(item.pct, signed: false, fractionDigits: 1)) · Target \(SgskFormatters.formatPercent(item.target, signed: false, fractionDigits: 0))")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(theme.textMuted)
                            Spacer()
                            Text("Drift \(SgskFormatters.formatPercent(drift, fractionDigits: 1))")
                                .font(.caption2.weight(.semibold).monospacedDigit())
                                .foregroundStyle(abs(drift) > 5 ? theme.financialWarning : theme.textSecondary)
                        }
                    }
                    if item.assetType != computedAllocation.last?.assetType {
                        Divider().overlay(theme.borderSubtle)
                    }
                }
            }
            .sgskCard()
        }
    }

    private var performanceSection: some View {
        let curr = settingsStore.currency
        let priv = settingsStore.privacyMode
        let sortedOpen = holdings.openPositions.sorted { $0.unrealizedPLPercent > $1.unrealizedPLPercent }
        let gainers = Array(sortedOpen.filter { $0.unrealizedPL >= 0 }.prefix(5))
        let losers = Array(sortedOpen.reversed().filter { $0.unrealizedPL < 0 }.prefix(5))

        return VStack(spacing: 14) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(timeframes, id: \.self) { tf in
                        let selected = portfolioStore.selectedTimeframe == tf
                        Button {
                            Task {
                                await portfolioStore.refreshPerformance(auth: authStore, currency: curr, timeframe: tf)
                            }
                        } label: {
                            Text(tf)
                                .font(.caption.weight(.semibold))
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .background(selected ? theme.primary : theme.surfaceRaised)
                                .foregroundStyle(selected ? Color.white : theme.textSecondary)
                                .clipShape(Capsule())
                                .overlay(Capsule().stroke(selected ? theme.primary : theme.border, lineWidth: 1))
                        }
                    }
                }
            }

            if portfolioStore.performanceLoading {
                ProgressView().tint(theme.accent)
            }

            if let assetPerf = portfolioStore.cloudPerformance?.assetTypePerformance, !assetPerf.isEmpty {
                VStack(alignment: .leading, spacing: 10) {
                    Text("Asset Class Performance")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(theme.textPrimary)
                    ForEach(assetPerf) { row in
                        HStack {
                            Text(row.label)
                                .font(.caption.weight(.medium))
                                .foregroundStyle(theme.textPrimary)
                            Spacer()
                            VStack(alignment: .trailing, spacing: 2) {
                                Text(SgskFormatters.formatSignedMoney(row.totalReturn, currency: curr, privacy: priv))
                                    .font(.caption.weight(.semibold).monospacedDigit())
                                    .foregroundStyle(SgskFormatters.plColor(row.totalReturn, theme: theme))
                                Text(SgskFormatters.formatPercent(row.totalReturnPercent))
                                    .font(.caption2.monospacedDigit())
                                    .foregroundStyle(theme.textMuted)
                            }
                        }
                        if row.id != assetPerf.last?.id { Divider().overlay(theme.borderSubtle) }
                    }
                }
                .sgskCard()
            }

            if !gainers.isEmpty {
                moversListCard(title: "Top Gainers", positions: gainers, curr: curr, priv: priv)
            }
            if !losers.isEmpty {
                moversListCard(title: "Top Losers", positions: losers, curr: curr, priv: priv)
            }
        }
    }

    private func moversListCard(title: String, positions: [PortfolioPosition], curr: AppCurrency, priv: Bool) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(theme.textPrimary)
            ForEach(positions) { pos in
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(pos.displaySymbol)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(theme.textPrimary)
                        Text(pos.name)
                            .font(.caption2)
                            .foregroundStyle(theme.textMuted)
                            .lineLimit(1)
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(SgskFormatters.formatPercent(pos.unrealizedPLPercent))
                            .font(.subheadline.weight(.bold).monospacedDigit())
                            .foregroundStyle(SgskFormatters.plColor(pos.unrealizedPL, theme: theme))
                        Text(SgskFormatters.formatSignedMoney(pos.unrealizedPL, currency: curr, privacy: priv))
                            .font(.caption2.monospacedDigit())
                            .foregroundStyle(theme.textSecondary)
                    }
                }
                if pos.id != positions.last?.id { Divider().overlay(theme.borderSubtle) }
            }
        }
        .sgskCard()
    }

    private func toggleCurrency() {
        settingsStore.currency = settingsStore.currency == .thb ? .usd : .thb
        Task {
            await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: settingsStore.currency)
        }
    }
}
