import Charts
import SwiftUI

enum DividendSortKey: String, CaseIterable {
    case net = "Net"
    case yield = "Yield"
    case yoc = "YoC"
    case symbol = "Symbol"
}

struct DividendsView: View {
    @Environment(\.sgskTheme) private var theme
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let localStore: LocalPortfolioStore
    let settingsStore: SettingsStore
    let onOpenSettings: () -> Void

    @State private var selectedAssetFilter: String = "all"
    @State private var selectedYear: Int? = nil
    @State private var sortKey: DividendSortKey = .net
    @State private var showPayoutLedger = false

    private var dividendData: PortfolioDividendResponse? {
        portfolioStore.activeDividends(
            auth: authStore,
            local: localStore,
            currency: settingsStore.currency,
            lang: settingsStore.language
        )
    }

    private var availableYears: [Int] {
        let years = (dividendData?.annualDividends ?? []).map(\.year)
        return Array(Set(years)).sorted(by: >)
    }

    private var filteredRecords: [DividendRecord] {
        let all = dividendData?.records ?? []
        return all.filter { rec in
            if selectedAssetFilter != "all" && rec.assetType != selectedAssetFilter { return false }
            if let yr = selectedYear, !rec.date.hasPrefix("\(yr)") { return false }
            return true
        }
    }

    private var filteredMonthlyBars: [(yearMonth: String, assetType: String, amount: Double)] {
        let months = (dividendData?.monthlyDividends ?? []).filter { m in
            if let yr = selectedYear, m.year != yr { return false }
            return true
        }
        var bars: [(String, String, Double)] = []
        for m in months.suffix(12) {
            for (assetType, amount) in m.byAssetType where amount > 0 {
                if selectedAssetFilter != "all" && assetType != selectedAssetFilter { continue }
                bars.append((m.yearMonth, assetType, amount))
            }
        }
        return bars
    }

    private var sortedSymbols: [SymbolDividendSummary] {
        let base = (dividendData?.symbolSummaries ?? []).filter { sym in
            selectedAssetFilter == "all" || sym.assetType == selectedAssetFilter
        }
        return base.sorted { a, b in
            switch sortKey {
            case .net: return a.convertedNetDividends > b.convertedNetDividends
            case .yield: return a.currentYieldPercent > b.currentYieldPercent
            case .yoc: return a.yieldOnCostPercent > b.yieldOnCostPercent
            case .symbol: return a.displaySymbol < b.displaySymbol
            }
        }
    }

    var body: some View {
        NavigationStack {
            ZStack {
                theme.surface.ignoresSafeArea()
                if portfolioStore.isDividendsPending(auth: authStore) {
                    VStack(spacing: 12) {
                        ProgressView().tint(theme.financialDividend)
                        Text("Calculating dividend payouts & tax withholding…")
                            .font(.subheadline)
                            .foregroundStyle(theme.textSecondary)
                    }
                    .padding()
                } else {
                    ScrollView {
                        VStack(spacing: 14) {
                            filterBar
                            kpiCardsGrid
                            assetClassCards
                            monthlyChartCard
                            symbolBreakdownCard
                        }
                        .padding(16)
                    }
                    .refreshable {
                        await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: settingsStore.currency)
                    }
                }
            }
            .navigationTitle("Dividends")
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button {
                        showPayoutLedger = true
                    } label: {
                        Label("Ledger", systemImage: "list.bullet.rectangle")
                            .font(.caption.weight(.semibold))
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    TopBarActions(
                        settingsStore: settingsStore,
                        onCurrencyToggle: toggleCurrency,
                        onOpenSettings: onOpenSettings
                    )
                }
            }
            .sheet(isPresented: $showPayoutLedger) {
                payoutLedgerSheet
            }
        }
        .accessibilityIdentifier("dividends-view")
    }

    private var filterBar: some View {
        VStack(spacing: 8) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    filterPill(id: "all", label: "All Assets", active: selectedAssetFilter == "all") {
                        selectedAssetFilter = "all"
                    }
                    ForEach(["us-stock", "thai-stock", "mutual-fund", "bond"], id: \.self) { type in
                        filterPill(
                            id: type,
                            label: SgskFormatters.assetTypeLabel(type, lang: settingsStore.language),
                            active: selectedAssetFilter == type
                        ) {
                            selectedAssetFilter = type
                        }
                    }
                }
            }

            if !availableYears.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        filterPill(id: "yr-all", label: "All Years", active: selectedYear == nil) {
                            selectedYear = nil
                        }
                        ForEach(availableYears, id: \.self) { yr in
                            filterPill(id: "yr-\(yr)", label: "\(yr)", active: selectedYear == yr) {
                                selectedYear = yr
                            }
                        }
                    }
                }
            }
        }
    }

    private func filterPill(id: String, label: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.caption.weight(.semibold))
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(active ? theme.financialDividend : theme.surfaceRaised)
                .foregroundStyle(active ? Color.white : theme.textSecondary)
                .clipShape(Capsule())
                .overlay(Capsule().stroke(active ? theme.financialDividend : theme.border, lineWidth: 1))
        }
    }

    private var kpiCardsGrid: some View {
        let d = dividendData
        let curr = settingsStore.currency
        let priv = settingsStore.privacyMode
        return LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
            KpiCardView(
                title: "Net Dividends",
                value: SgskFormatters.formatMoney(d?.totalNetDividends ?? 0, currency: curr, privacy: priv),
                valueColor: theme.financialDividend
            )
            KpiCardView(
                title: "Gross Dividends",
                value: SgskFormatters.formatMoney(d?.totalGrossDividends ?? 0, currency: curr, privacy: priv)
            )
            KpiCardView(
                title: "Withholding Tax",
                value: SgskFormatters.formatMoney(d?.totalWithholdingTax ?? 0, currency: curr, privacy: priv),
                subtitle: "Eff. \(SgskFormatters.formatPercent(d?.effectiveTaxRate ?? 0, signed: false, fractionDigits: 1))",
                valueColor: theme.financialWarning
            )
            KpiCardView(
                title: "Portfolio Yield",
                value: SgskFormatters.formatPercent(d?.portfolioDividendYield ?? 0, signed: false),
                subtitle: "YoC \(SgskFormatters.formatPercent(d?.portfolioYieldOnCost ?? 0, signed: false))"
            )
            KpiCardView(
                title: "Projected Annual",
                value: SgskFormatters.formatMoney(d?.projectedAnnualDividends ?? 0, currency: curr, privacy: priv),
                valueColor: theme.primary
            )
        }
    }

    @ViewBuilder
    private var assetClassCards: some View {
        let summaries = dividendData?.assetTypeSummaries ?? []
        if !summaries.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(summaries) { item in
                        VStack(alignment: .leading, spacing: 6) {
                            AssetBadgePill(assetType: item.assetType, lang: settingsStore.language)
                            Text(SgskFormatters.formatMoney(item.totalNetDividends, currency: settingsStore.currency, privacy: settingsStore.privacyMode))
                                .font(.subheadline.bold().monospacedDigit())
                                .foregroundStyle(theme.textPrimary)
                            Text("\(SgskFormatters.formatPercent(item.percentageOfTotal, signed: false, fractionDigits: 1)) · \(item.recordCount) payouts")
                                .font(.caption2)
                                .foregroundStyle(theme.textMuted)
                        }
                        .frame(width: 150, alignment: .leading)
                        .sgskCard(cornerRadius: 12, padding: 12)
                    }
                }
            }
        }
    }

    private var monthlyChartCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Monthly Dividends")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(theme.textPrimary)

            if filteredMonthlyBars.isEmpty {
                Text("No dividend payouts recorded for this filter.")
                    .font(.caption)
                    .foregroundStyle(theme.textMuted)
                    .frame(maxWidth: .infinity, minHeight: 120)
            } else {
                Chart(Array(filteredMonthlyBars.enumerated()), id: \.offset) { _, entry in
                    BarMark(
                        x: .value("Month", String(entry.yearMonth.suffix(5))),
                        y: .value("Net", entry.amount)
                    )
                    .foregroundStyle(SgskFormatters.assetColor(entry.assetType, theme: theme))
                }
                .frame(height: 190)
            }
        }
        .sgskCard()
    }

    private var symbolBreakdownCard: some View {
        let curr = settingsStore.currency
        let priv = settingsStore.privacyMode
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("By Symbol")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(theme.textPrimary)
                Spacer()
                Picker("Sort", selection: $sortKey) {
                    ForEach(DividendSortKey.allCases, id: \.self) { k in
                        Text(k.rawValue).tag(k)
                    }
                }
                .pickerStyle(.menu)
            }

            if sortedSymbols.isEmpty {
                Text("No dividend-paying symbols yet.")
                    .font(.caption)
                    .foregroundStyle(theme.textMuted)
            } else {
                ForEach(sortedSymbols) { sym in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 6) {
                                Text(sym.displaySymbol)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(theme.textPrimary)
                                AssetBadgePill(assetType: sym.assetType, lang: settingsStore.language)
                            }
                            Text("\(sym.dividendCount) payouts · Yield \(SgskFormatters.formatPercent(sym.currentYieldPercent, signed: false))")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(theme.textMuted)
                        }
                        Spacer()
                        VStack(alignment: .trailing, spacing: 2) {
                            Text(SgskFormatters.formatMoney(sym.convertedNetDividends, currency: curr, privacy: priv))
                                .font(.subheadline.weight(.bold).monospacedDigit())
                                .foregroundStyle(theme.financialDividend)
                            Text("YoC \(SgskFormatters.formatPercent(sym.yieldOnCostPercent, signed: false))")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(theme.textSecondary)
                        }
                    }
                    if sym.id != sortedSymbols.last?.id { Divider().overlay(theme.borderSubtle) }
                }
            }
        }
        .sgskCard()
    }

    private var payoutLedgerSheet: some View {
        NavigationStack {
            List {
                if filteredRecords.isEmpty {
                    ContentUnavailableView("No Payout Records", systemImage: "banknote")
                } else {
                    ForEach(filteredRecords) { rec in
                        VStack(alignment: .leading, spacing: 4) {
                            HStack {
                                Text(rec.displaySymbol).font(.headline)
                                Spacer()
                                Text(SgskFormatters.formatMoney(rec.convertedNetAmount, currency: settingsStore.currency, privacy: settingsStore.privacyMode))
                                    .font(.subheadline.weight(.bold).monospacedDigit())
                                    .foregroundStyle(theme.financialDividend)
                            }
                            HStack {
                                Text(SgskFormatters.formatDate(rec.date))
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                Spacer()
                                Text("WHT \(String(format: "%.0f%%", rec.withholdingTaxRate))")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Payout Ledger (\(filteredRecords.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { showPayoutLedger = false }
                }
            }
        }
    }

    private func toggleCurrency() {
        settingsStore.currency = settingsStore.currency == .thb ? .usd : .thb
        Task {
            await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: settingsStore.currency)
        }
    }
}
