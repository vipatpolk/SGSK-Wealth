import Charts
import SwiftUI

struct DashboardView: View {
    @Environment(\.sgskTheme) private var theme
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let localStore: LocalPortfolioStore
    let settingsStore: SettingsStore
    let onOpenSettings: () -> Void
    let onNavigateTab: (SgskRootTab) -> Void
    let onOpenTools: () -> Void

    private var holdings: PortfolioHoldingsResponse {
        portfolioStore.activeHoldings(
            auth: authStore,
            local: localStore,
            currency: settingsStore.currency,
            lang: settingsStore.language
        )
    }

    private var dividends: PortfolioDividendResponse? {
        portfolioStore.activeDividends(
            auth: authStore,
            local: localStore,
            currency: settingsStore.currency,
            lang: settingsStore.language
        )
    }

    private var allocationSlices: [(assetType: String, label: String, value: Double)] {
        var totals: [String: Double] = [:]
        for pos in holdings.openPositions {
            totals[pos.assetType, default: 0] += pos.holdingValue
        }
        return totals.map { (k, v) in
            (assetType: k, label: SgskFormatters.assetTypeLabel(k, lang: settingsStore.language), value: v)
        }
        .filter { $0.value > 0 }
        .sorted { $0.value > $1.value }
    }

    private var topMovers: [PortfolioPosition] {
        holdings.openPositions
            .sorted { abs($0.unrealizedPLPercent) > abs($1.unrealizedPLPercent) }
            .prefix(5)
            .map { $0 }
    }

    private var pvdPositions: [PortfolioPosition] {
        holdings.openPositions.filter { $0.assetType == "provident-fund" }
    }

    private var recentTrades: [SymbolTransaction] {
        let all = (holdings.transactionSummaries ?? []).flatMap(\.transactions)
        return all.sorted { FifoEngine.parseSortDate($0.date) > FifoEngine.parseSortDate($1.date) }
            .prefix(5)
            .map { $0 }
    }

    var body: some View {
        NavigationStack {
            ZStack {
                theme.surface.ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 16) {
                        heroNetWorthCard
                        kpiGrid
                        allocationDonutCard
                        if !topMovers.isEmpty {
                            topMoversCard
                        }
                        if !pvdPositions.isEmpty {
                            pvdSnapshotCard
                        }
                        if !recentTrades.isEmpty {
                            recentTradesCard
                        }
                        quickToolsCard
                    }
                    .padding(16)
                }
                .refreshable {
                    await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: settingsStore.currency)
                }
            }
            .navigationTitle("Dashboard")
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
        .accessibilityIdentifier("dashboard-view")
    }

    private var heroNetWorthCard: some View {
        let summary = holdings.summary
        let curr = settingsStore.currency
        let priv = settingsStore.privacyMode
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("Total Portfolio Value")
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(theme.textMuted)
                Spacer()
                Text("1 USD = \(String(format: "%.2f", portfolioStore.exchangeRate)) THB")
                    .font(.caption2.monospacedDigit())
                    .foregroundStyle(theme.textMuted)
            }

            Text(SgskFormatters.formatMoney(summary.totalValue, currency: curr, privacy: priv))
                .font(.system(size: 32, weight: .bold, design: .rounded).monospacedDigit())
                .foregroundStyle(theme.textPrimary)
                .minimumScaleFactor(0.7)
                .lineLimit(1)

            if let secondary = SgskFormatters.formatSecondaryMoney(summary.totalValue, displayCurrency: curr, exchangeRate: portfolioStore.exchangeRate, privacy: priv) {
                Text(secondary)
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(theme.textSecondary)
            }

            HStack(spacing: 12) {
                Label(
                    "\(SgskFormatters.formatSignedMoney(summary.totalReturn, currency: curr, privacy: priv)) (\(SgskFormatters.formatPercent(summary.totalReturnPercent)))",
                    systemImage: summary.totalReturn >= 0 ? "arrow.up.right" : "arrow.down.right"
                )
                .font(.caption.weight(.semibold).monospacedDigit())
                .foregroundStyle(SgskFormatters.plColor(summary.totalReturn, theme: theme))
                .padding(.horizontal, 10)
                .padding(.vertical, 5)
                .background((summary.totalReturn >= 0 ? theme.plPositiveSoft : theme.plNegativeSoft))
                .clipShape(Capsule())

                Spacer()
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .sgskCard(cornerRadius: 16, padding: 16)
    }

    private var kpiGrid: some View {
        let s = holdings.summary
        let curr = settingsStore.currency
        let priv = settingsStore.privacyMode
        let isDivPending = portfolioStore.isDividendsPending(auth: authStore)
        let divValue: String = isDivPending
            ? "—"
            : SgskFormatters.formatMoney(dividends?.totalNetDividends ?? 0, currency: curr, privacy: priv)
        let divSubtitle: String? = isDivPending
            ? "Loading…"
            : (dividends != nil ? "Yield \(SgskFormatters.formatPercent(dividends?.portfolioDividendYield ?? 0, signed: false))" : nil)
        let netDiv = dividends?.totalNetDividends ?? 0
        let totalReturnWithDiv = s.totalReturn + netDiv
        let totalReturnWithDivPct = s.totalInvested > 0 ? (totalReturnWithDiv / s.totalInvested) * 100 : 0

        return LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
            KpiCardView(
                title: "Open Invested",
                value: SgskFormatters.formatMoney(s.openInvested, currency: curr, privacy: priv),
                subtitle: "\(holdings.openPositions.count) positions"
            )
            KpiCardView(
                title: "Unrealized P&L",
                value: SgskFormatters.formatSignedMoney(s.totalUnrealizedPL, currency: curr, privacy: priv),
                subtitle: SgskFormatters.formatPercent(s.totalUnrealizedPLPercent),
                valueColor: SgskFormatters.plColor(s.totalUnrealizedPL, theme: theme),
                subtitleColor: SgskFormatters.plColor(s.totalUnrealizedPL, theme: theme)
            )
            KpiCardView(
                title: "Realized P&L",
                value: SgskFormatters.formatSignedMoney(s.totalRealizedPL, currency: curr, privacy: priv),
                subtitle: SgskFormatters.formatPercent(s.totalRealizedPLPercent),
                valueColor: SgskFormatters.plColor(s.totalRealizedPL, theme: theme),
                subtitleColor: SgskFormatters.plColor(s.totalRealizedPL, theme: theme)
            )
            KpiCardView(
                title: "Net Dividends",
                value: divValue,
                subtitle: divSubtitle,
                valueColor: isDivPending ? theme.textMuted : theme.financialDividend,
                accessibilityId: "kpi-dividends"
            )
            KpiCardView(
                title: "Total Return",
                value: SgskFormatters.formatSignedMoney(s.totalReturn, currency: curr, privacy: priv),
                subtitle: SgskFormatters.formatPercent(s.totalReturnPercent),
                valueColor: SgskFormatters.plColor(s.totalReturn, theme: theme),
                subtitleColor: SgskFormatters.plColor(s.totalReturn, theme: theme)
            )
            KpiCardView(
                title: "Total Return (incl. Dividend)",
                value: isDivPending ? "—" : SgskFormatters.formatSignedMoney(totalReturnWithDiv, currency: curr, privacy: priv),
                subtitle: isDivPending ? "Loading…" : SgskFormatters.formatPercent(totalReturnWithDivPct),
                valueColor: isDivPending ? theme.textMuted : SgskFormatters.plColor(totalReturnWithDiv, theme: theme),
                subtitleColor: isDivPending ? theme.textMuted : SgskFormatters.plColor(totalReturnWithDiv, theme: theme),
                accessibilityId: "kpi-total-return-with-dividend"
            )
        }
    }

    private var allocationDonutCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("Asset Allocation")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.textPrimary)
                Spacer()
                Button("Analytics") { onNavigateTab(.analytics) }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(theme.primary)
            }

            if allocationSlices.isEmpty {
                Text("Add holdings to visualize allocation.")
                    .font(.caption)
                    .foregroundStyle(theme.textMuted)
                    .frame(maxWidth: .infinity, minHeight: 120)
            } else {
                let total = allocationSlices.reduce(0) { $0 + $1.value }
                HStack(spacing: 16) {
                    Chart(allocationSlices, id: \.assetType) { slice in
                        SectorMark(
                            angle: .value("Value", slice.value),
                            innerRadius: .ratio(0.62),
                            angularInset: 1.5
                        )
                        .cornerRadius(4)
                        .foregroundStyle(SgskFormatters.assetColor(slice.assetType, theme: theme))
                    }
                    .frame(width: 130, height: 130)

                    VStack(alignment: .leading, spacing: 6) {
                        ForEach(allocationSlices, id: \.assetType) { slice in
                            let pct = total > 0 ? (slice.value / total) * 100 : 0
                            HStack(spacing: 6) {
                                Circle()
                                    .fill(SgskFormatters.assetColor(slice.assetType, theme: theme))
                                    .frame(width: 8, height: 8)
                                Text(slice.label)
                                    .font(.caption2)
                                    .foregroundStyle(theme.textSecondary)
                                    .lineLimit(1)
                                Spacer()
                                Text(SgskFormatters.formatPercent(pct, signed: false, fractionDigits: 1))
                                    .font(.caption2.weight(.semibold).monospacedDigit())
                                    .foregroundStyle(theme.textPrimary)
                            }
                        }
                    }
                }
            }
        }
        .sgskCard()
    }

    private var topMoversCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Top Movers")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.textPrimary)
                Spacer()
                Button("All Holdings") { onNavigateTab(.holdings) }
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(theme.primary)
            }
            ForEach(topMovers) { pos in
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
                        Text(SgskFormatters.formatSignedMoney(pos.unrealizedPL, currency: settingsStore.currency, privacy: settingsStore.privacyMode))
                            .font(.caption2.monospacedDigit())
                            .foregroundStyle(theme.textSecondary)
                    }
                }
                if pos.id != topMovers.last?.id {
                    Divider().overlay(theme.borderSubtle)
                }
            }
        }
        .sgskCard()
    }

    private var pvdSnapshotCard: some View {
        let pvdTotal = pvdPositions.reduce(0) { $0 + $1.holdingValue }
        let pvdPL = pvdPositions.reduce(0) { $0 + $1.unrealizedPL }
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Label("PVD Snapshot", systemImage: "building.columns")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.assetProvidentFund)
                Spacer()
                Text(SgskFormatters.formatMoney(pvdTotal, currency: settingsStore.currency, privacy: settingsStore.privacyMode))
                    .font(.subheadline.weight(.bold).monospacedDigit())
                    .foregroundStyle(theme.textPrimary)
            }
            HStack {
                Text("\(pvdPositions.count) policy(ies)")
                    .font(.caption2)
                    .foregroundStyle(theme.textMuted)
                Spacer()
                Text(SgskFormatters.formatSignedMoney(pvdPL, currency: settingsStore.currency, privacy: settingsStore.privacyMode))
                    .font(.caption.weight(.semibold).monospacedDigit())
                    .foregroundStyle(SgskFormatters.plColor(pvdPL, theme: theme))
            }
        }
        .sgskCard()
    }

    private var recentTradesCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Recent Trades")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(theme.textPrimary)
            ForEach(recentTrades) { tx in
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            Text(tx.type)
                                .font(.caption2.weight(.bold))
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .background(tx.type == "BUY" ? theme.plPositiveSoft : theme.plNegativeSoft)
                                .foregroundStyle(tx.type == "BUY" ? theme.plPositive : theme.plNegative)
                                .clipShape(Capsule())
                            Text(SgskFormatters.displaySymbol(tx.symbol))
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(theme.textPrimary)
                        }
                        Text(SgskFormatters.formatDate(tx.date))
                            .font(.caption2)
                            .foregroundStyle(theme.textMuted)
                    }
                    Spacer()
                    Text(SgskFormatters.formatMoney(tx.totalAmount, currencyCode: tx.currency, privacy: settingsStore.privacyMode))
                        .font(.subheadline.weight(.semibold).monospacedDigit())
                        .foregroundStyle(theme.textPrimary)
                }
                if tx.id != recentTrades.last?.id {
                    Divider().overlay(theme.borderSubtle)
                }
            }
        }
        .sgskCard()
    }

    private var quickToolsCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Quick Financial Tools")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(theme.textPrimary)
            HStack(spacing: 10) {
                quickToolButton("Avg Cost", icon: "function")
                quickToolButton("TVM", icon: "chart.line.uptrend.xyaxis")
                quickToolButton("Rebalance", icon: "scale.3d")
            }
        }
        .sgskCard()
    }

    private func quickToolButton(_ title: String, icon: String) -> some View {
        Button(action: onOpenTools) {
            VStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.headline)
                    .foregroundStyle(theme.primary)
                Text(title)
                    .font(.caption.weight(.medium))
                    .foregroundStyle(theme.textPrimary)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 10)
            .background(theme.surfaceOverlay.opacity(0.6))
            .clipShape(RoundedRectangle(cornerRadius: 10))
        }
    }

    private func toggleCurrency() {
        settingsStore.currency = settingsStore.currency == .thb ? .usd : .thb
        Task {
            await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: settingsStore.currency)
        }
    }
}
