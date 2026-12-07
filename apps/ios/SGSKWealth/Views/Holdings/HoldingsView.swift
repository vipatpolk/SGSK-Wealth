import SwiftUI

enum HoldingsSegment: String, CaseIterable {
    case market = "Market"
    case pvd = "PVD"
}

enum HoldingsSortKey: String, CaseIterable {
    case value = "Value"
    case pl = "P&L"
    case plPercent = "P&L %"
    case symbol = "Symbol"
}

struct HoldingsView: View {
    @Environment(\.sgskTheme) private var theme
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let localStore: LocalPortfolioStore
    let settingsStore: SettingsStore
    let onOpenSettings: () -> Void

    @State private var segment: HoldingsSegment = .market
    @State private var selectedFilter: String = "all"
    @State private var searchText: String = ""
    @State private var sortKey: HoldingsSortKey = .value
    @State private var expandedSymbols: Set<String> = []
    @State private var factsheetPosition: PortfolioPosition?

    private let filterOptions: [(id: String, label: String)] = [
        ("all", "All"),
        ("us-stock", "U.S."),
        ("thai-stock", "Thai"),
        ("mutual-fund", "Funds"),
        ("provident-fund", "PVD"),
        ("crypto", "Crypto"),
        ("bond", "Bond"),
        ("closed-position", "Closed"),
    ]

    private var holdings: PortfolioHoldingsResponse {
        portfolioStore.activeHoldings(
            auth: authStore,
            local: localStore,
            currency: settingsStore.currency,
            lang: settingsStore.language
        )
    }

    private var pvdPositions: [PortfolioPosition] {
        holdings.openPositions.filter { $0.assetType == "provident-fund" }
    }

    private var filteredOpenPositions: [PortfolioPosition] {
        guard selectedFilter != "closed-position" else { return [] }
        let base = holdings.openPositions.filter { pos in
            if selectedFilter != "all" && pos.assetType != selectedFilter { return false }
            if !searchText.isEmpty {
                let q = searchText.lowercased()
                return pos.symbol.lowercased().contains(q)
                    || pos.displaySymbol.lowercased().contains(q)
                    || pos.name.lowercased().contains(q)
            }
            return true
        }
        return base.sorted { a, b in
            switch sortKey {
            case .value: return a.holdingValue > b.holdingValue
            case .pl: return a.unrealizedPL > b.unrealizedPL
            case .plPercent: return a.unrealizedPLPercent > b.unrealizedPLPercent
            case .symbol: return a.displaySymbol < b.displaySymbol
            }
        }
    }

    private var filteredClosedPositions: [ClosedPortfolioPosition] {
        guard selectedFilter == "closed-position" else { return [] }
        return holdings.closedPositions.filter { pos in
            if !searchText.isEmpty {
                let q = searchText.lowercased()
                return pos.symbol.lowercased().contains(q) || pos.name.lowercased().contains(q)
            }
            return true
        }
    }

    var body: some View {
        NavigationStack {
            ZStack {
                theme.surface.ignoresSafeArea()
                ScrollView {
                    VStack(spacing: 12) {
                        Picker("Section", selection: $segment) {
                            ForEach(HoldingsSegment.allCases, id: \.self) { seg in
                                Text(seg.rawValue).tag(seg)
                            }
                        }
                        .pickerStyle(.segmented)
                        .padding(.horizontal, 16)

                        if segment == .pvd {
                            PvdHoldingsView(
                                positions: pvdPositions,
                                currency: settingsStore.currency,
                                privacy: settingsStore.privacyMode,
                                lang: settingsStore.language,
                                onSelectFactsheet: { factsheetPosition = $0 }
                            )
                        } else {
                            filterPillsBar
                            sortPillsBar
                            positionsList
                        }
                    }
                    .padding(.top, 8)
                }
                .refreshable {
                    await portfolioStore.refreshAll(auth: authStore, local: localStore, currency: settingsStore.currency)
                }
            }
            .navigationTitle("Holdings")
            .searchable(text: $searchText, prompt: "Search symbol or name")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    TopBarActions(
                        settingsStore: settingsStore,
                        onCurrencyToggle: toggleCurrency,
                        onOpenSettings: onOpenSettings
                    )
                }
            }
            .sheet(item: $factsheetPosition) { pos in
                FundFactsheetSheet(
                    position: pos,
                    authStore: authStore,
                    portfolioStore: portfolioStore,
                    settingsStore: settingsStore
                )
            }
        }
        .accessibilityIdentifier("holdings-view")
    }

    private var filterPillsBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(filterOptions, id: \.id) { opt in
                    let isSelected = selectedFilter == opt.id
                    Button {
                        selectedFilter = opt.id
                    } label: {
                        Text(opt.label)
                            .font(.caption.weight(.semibold))
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(isSelected ? theme.primary : theme.surfaceRaised)
                            .foregroundStyle(isSelected ? Color.white : theme.textSecondary)
                            .clipShape(Capsule())
                            .overlay(Capsule().stroke(isSelected ? theme.primary : theme.border, lineWidth: 1))
                    }
                }
            }
            .padding(.horizontal, 16)
        }
    }

    private var sortPillsBar: some View {
        HStack(spacing: 8) {
            Text("Sort:")
                .font(.caption)
                .foregroundStyle(theme.textMuted)
            ForEach(HoldingsSortKey.allCases, id: \.self) { key in
                Button {
                    sortKey = key
                } label: {
                    Text(key.rawValue)
                        .font(.caption2.weight(.semibold))
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(sortKey == key ? theme.primarySoft : Color.clear)
                        .foregroundStyle(sortKey == key ? theme.primary : theme.textMuted)
                        .clipShape(Capsule())
                }
            }
            Spacer()
        }
        .padding(.horizontal, 16)
    }

    @ViewBuilder
    private var positionsList: some View {
        if selectedFilter == "closed-position" {
            if filteredClosedPositions.isEmpty {
                ContentUnavailableView("No Closed Positions", systemImage: "checkmark.seal", description: Text("Realized sales will appear here."))
                    .padding(.top, 32)
            } else {
                LazyVStack(spacing: 10) {
                    ForEach(filteredClosedPositions) { pos in
                        closedPositionCard(pos)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 24)
            }
        } else if filteredOpenPositions.isEmpty {
            ContentUnavailableView("No Positions Found", systemImage: "briefcase", description: Text("Adjust your filter or add transactions in Local Data."))
                .padding(.top, 32)
        } else {
            LazyVStack(spacing: 10) {
                ForEach(filteredOpenPositions) { pos in
                    openPositionCard(pos)
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 24)
        }
    }

    private func openPositionCard(_ pos: PortfolioPosition) -> some View {
        let isExpanded = expandedSymbols.contains(pos.symbol)
        let currency = settingsStore.currency
        let privacy = settingsStore.privacyMode

        return VStack(alignment: .leading, spacing: 10) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) {
                    if isExpanded { expandedSymbols.remove(pos.symbol) }
                    else { expandedSymbols.insert(pos.symbol) }
                }
            } label: {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 6) {
                            Text(pos.displaySymbol)
                                .font(.headline.bold())
                                .foregroundStyle(theme.textPrimary)
                            AssetBadgePill(assetType: pos.assetType, lang: settingsStore.language)
                        }
                        Text(pos.name)
                            .font(.caption)
                            .foregroundStyle(theme.textSecondary)
                            .lineLimit(1)
                        Text("\(SgskFormatters.formatShares(pos.totalShares, assetType: pos.assetType, symbol: pos.symbol)) @ \(SgskFormatters.formatMoney(pos.averageCost, currency: currency, privacy: privacy))")
                            .font(.caption2.monospacedDigit())
                            .foregroundStyle(theme.textMuted)
                    }

                    Spacer()

                    VStack(alignment: .trailing, spacing: 3) {
                        Text(SgskFormatters.formatMoney(pos.holdingValue, currency: currency, privacy: privacy))
                            .font(.subheadline.weight(.bold).monospacedDigit())
                            .foregroundStyle(theme.textPrimary)
                        Text(SgskFormatters.formatSignedMoney(pos.unrealizedPL, currency: currency, privacy: privacy))
                            .font(.caption.weight(.semibold).monospacedDigit())
                            .foregroundStyle(SgskFormatters.plColor(pos.unrealizedPL, theme: theme))
                        Text(SgskFormatters.formatPercent(pos.unrealizedPLPercent))
                            .font(.caption2.weight(.semibold).monospacedDigit())
                            .foregroundStyle(SgskFormatters.plColor(pos.unrealizedPL, theme: theme))
                    }
                }
            }
            .buttonStyle(.plain)

            if isExpanded {
                Divider().overlay(theme.borderSubtle)
                HStack {
                    Text("FIFO Lots (\(pos.lots.count))")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(theme.textSecondary)
                    Spacer()
                    if pos.assetType == "mutual-fund" || pos.assetType == "provident-fund" {
                        Button {
                            factsheetPosition = pos
                        } label: {
                            Label("Factsheet", systemImage: "doc.text")
                                .font(.caption2.weight(.semibold))
                        }
                        .buttonStyle(.bordered)
                        .controlSize(.mini)
                    }
                }
                ForEach(pos.lots) { lot in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(SgskFormatters.formatDate(lot.purchaseDate))
                                .font(.caption2.weight(.medium))
                                .foregroundStyle(theme.textPrimary)
                            Text("\(SgskFormatters.formatShares(lot.quantity, assetType: lot.assetType)) × \(SgskFormatters.formatMoney(lot.costBasis, currency: currency, privacy: privacy))")
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(theme.textMuted)
                        }
                        Spacer()
                        VStack(alignment: .trailing, spacing: 2) {
                            Text(SgskFormatters.formatMoney(lot.holdingValue, currency: currency, privacy: privacy))
                                .font(.caption2.weight(.semibold).monospacedDigit())
                                .foregroundStyle(theme.textPrimary)
                            Text(SgskFormatters.formatPercent(lot.unrealizedPLPercent))
                                .font(.caption2.monospacedDigit())
                                .foregroundStyle(SgskFormatters.plColor(lot.unrealizedPL, theme: theme))
                        }
                    }
                    .padding(.vertical, 4)
                    .padding(.horizontal, 8)
                    .background(theme.surfaceOverlay.opacity(0.45))
                    .clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }
        }
        .sgskCard()
        .accessibilityIdentifier("symbol-lots-\(pos.symbol)")
    }

    private func closedPositionCard(_ pos: ClosedPortfolioPosition) -> some View {
        let currency = settingsStore.currency
        let privacy = settingsStore.privacyMode
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(pos.displaySymbol)
                            .font(.headline.bold())
                            .foregroundStyle(theme.textPrimary)
                        AssetBadgePill(assetType: pos.assetType, lang: settingsStore.language)
                    }
                    Text("\(SgskFormatters.formatShares(pos.closedShares, assetType: pos.assetType)) closed")
                        .font(.caption2)
                        .foregroundStyle(theme.textMuted)
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    Text(SgskFormatters.formatSignedMoney(pos.realizedPL, currency: currency, privacy: privacy))
                        .font(.subheadline.weight(.bold).monospacedDigit())
                        .foregroundStyle(SgskFormatters.plColor(pos.realizedPL, theme: theme))
                    Text(SgskFormatters.formatPercent(pos.realizedPLPercent))
                        .font(.caption2.weight(.semibold).monospacedDigit())
                        .foregroundStyle(SgskFormatters.plColor(pos.realizedPL, theme: theme))
                }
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
