import SwiftUI

enum TxTypeFilter: String, CaseIterable {
    case all = "All"
    case buy = "BUY"
    case sell = "SELL"
    case exchange = "EXCHANGE"
}

struct TransactionsView: View {
    @Environment(\.sgskTheme) private var theme
    let authStore: AuthStore
    let portfolioStore: PortfolioStore
    let localStore: LocalPortfolioStore
    let settingsStore: SettingsStore

    @State private var selectedSymbol: String? = nil
    @State private var txFilter: TxTypeFilter = .all
    @State private var searchText: String = ""
    @State private var startDateFilter: String = ""
    @State private var showSymbolPicker = false

    private var holdings: PortfolioHoldingsResponse {
        portfolioStore.activeHoldings(
            auth: authStore,
            local: localStore,
            currency: settingsStore.currency,
            lang: settingsStore.language
        )
    }

    private var summaries: [SymbolTransactionSummary] {
        holdings.transactionSummaries ?? []
    }

    private var filteredTransactions: [SymbolTransaction] {
        let base: [SymbolTransaction]
        if let sym = selectedSymbol {
            base = summaries.first(where: { $0.symbol == sym })?.transactions ?? []
        } else {
            base = summaries.flatMap(\.transactions)
        }

        return base.filter { tx in
            switch txFilter {
            case .all: break
            case .buy: if tx.type != "BUY" { return false }
            case .sell: if tx.type != "SELL" { return false }
            case .exchange: if !tx.type.contains("EXCHANGE") { return false }
            }
            if !startDateFilter.isEmpty {
                if FifoEngine.parseSortDate(tx.date) < startDateFilter { return false }
            }
            if !searchText.isEmpty {
                let q = searchText.lowercased()
                return tx.symbol.lowercased().contains(q)
                    || tx.date.lowercased().contains(q)
                    || tx.type.lowercased().contains(q)
            }
            return true
        }
        .sorted { FifoEngine.parseSortDate($0.date) > FifoEngine.parseSortDate($1.date) }
    }

    private var csvExportString: String {
        var lines = ["Symbol,Date,Type,Quantity,Price,TotalAmount,Currency,RealizedPL"]
        for tx in filteredTransactions {
            let rpl = tx.realizedPL.map { String(format: "%.2f", $0) } ?? ""
            lines.append("\(tx.symbol),\(tx.date),\(tx.type),\(tx.quantity),\(tx.price),\(tx.totalAmount),\(tx.currency),\(rpl)")
        }
        return lines.joined(separator: "\n")
    }

    var body: some View {
        ZStack {
            theme.surface.ignoresSafeArea()
            ScrollView {
                VStack(spacing: 12) {
                    controlsBar
                    if filteredTransactions.isEmpty {
                        ContentUnavailableView(
                            "No Transactions",
                            systemImage: "arrow.left.arrow.right",
                            description: Text("Transactions matching your filters will appear here.")
                        )
                        .padding(.top, 36)
                    } else {
                        LazyVStack(spacing: 10) {
                            ForEach(filteredTransactions) { tx in
                                transactionCard(tx)
                            }
                        }
                    }
                }
                .padding(16)
            }
        }
        .navigationTitle("Transactions")
        .searchable(text: $searchText, prompt: "Search symbol, date, type")
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                ShareLink(
                    item: csvExportString,
                    subject: Text("SGSK Wealth Transactions"),
                    message: Text("Exported \(filteredTransactions.count) transactions")
                ) {
                    Label("Export CSV", systemImage: "square.and.arrow.up")
                }
            }
        }
        .sheet(isPresented: $showSymbolPicker) {
            symbolPickerSheet
        }
        .accessibilityIdentifier("tx-history-container")
    }

    private var controlsBar: some View {
        VStack(spacing: 10) {
            HStack(spacing: 8) {
                Button {
                    showSymbolPicker = true
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "line.3.horizontal.decrease.circle")
                        Text(selectedSymbol.map { SgskFormatters.displaySymbol($0) } ?? "All Symbols (\(summaries.count))")
                            .font(.caption.weight(.semibold))
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(theme.surfaceRaised)
                    .foregroundStyle(theme.textPrimary)
                    .clipShape(Capsule())
                    .overlay(Capsule().stroke(theme.border, lineWidth: 1))
                }

                Spacer()

                Menu {
                    Button("Any Date") { startDateFilter = "" }
                    Button("2025+") { startDateFilter = "2025-01-01" }
                    Button("2024+") { startDateFilter = "2024-01-01" }
                    Button("2023+") { startDateFilter = "2023-01-01" }
                } label: {
                    Label(startDateFilter.isEmpty ? "Date" : "From \(startDateFilter.prefix(4))", systemImage: "calendar")
                        .font(.caption.weight(.semibold))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 8)
                        .background(theme.surfaceRaised)
                        .foregroundStyle(theme.textSecondary)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(theme.border, lineWidth: 1))
                }
            }

            Picker("Type", selection: $txFilter) {
                ForEach(TxTypeFilter.allCases, id: \.self) { f in
                    Text(f.rawValue).tag(f)
                }
            }
            .pickerStyle(.segmented)
        }
    }

    private func transactionCard(_ tx: SymbolTransaction) -> some View {
        let isBuy = tx.type == "BUY" || tx.type == "EXCHANGE_IN"
        let priv = settingsStore.privacyMode
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                HStack(spacing: 6) {
                    Text(tx.type)
                        .font(.caption2.weight(.bold))
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(isBuy ? theme.plPositiveSoft : theme.plNegativeSoft)
                        .foregroundStyle(isBuy ? theme.plPositive : theme.plNegative)
                        .clipShape(Capsule())
                    Text(SgskFormatters.displaySymbol(tx.symbol))
                        .font(.headline.bold())
                        .foregroundStyle(theme.textPrimary)
                }
                Spacer()
                Text(SgskFormatters.formatDate(tx.date))
                    .font(.caption)
                    .foregroundStyle(theme.textMuted)
            }

            HStack {
                Text("\(SgskFormatters.formatShares(tx.quantity, assetType: tx.assetType, symbol: tx.symbol)) @ \(SgskFormatters.formatMoney(tx.price, currencyCode: tx.currency, privacy: priv))")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(theme.textSecondary)
                Spacer()
                Text(SgskFormatters.formatMoney(tx.totalAmount, currencyCode: tx.currency, privacy: priv))
                    .font(.subheadline.weight(.bold).monospacedDigit())
                    .foregroundStyle(theme.textPrimary)
            }

            HStack {
                Text("Bal: \(SgskFormatters.formatShares(tx.runningShares, assetType: tx.assetType)) · Avg: \(SgskFormatters.formatMoney(tx.runningAverageCost, currencyCode: tx.currency, privacy: priv))")
                    .font(.caption2.monospacedDigit())
                    .foregroundStyle(theme.textMuted)
                Spacer()
                if let rpl = tx.realizedPL {
                    Text("Realized: \(SgskFormatters.formatMoney(rpl, currencyCode: tx.currency, privacy: priv))")
                        .font(.caption2.weight(.semibold).monospacedDigit())
                        .foregroundStyle(SgskFormatters.plColor(rpl, theme: theme))
                }
            }
        }
        .sgskCard()
    }

    private var symbolPickerSheet: some View {
        NavigationStack {
            List {
                Button {
                    selectedSymbol = nil
                    showSymbolPicker = false
                } label: {
                    HStack {
                        Text("All Symbols")
                        Spacer()
                        if selectedSymbol == nil { Image(systemName: "checkmark").foregroundStyle(theme.primary) }
                    }
                }
                ForEach(summaries) { sum in
                    Button {
                        selectedSymbol = sum.symbol
                        showSymbolPicker = false
                    } label: {
                        HStack {
                            VStack(alignment: .leading) {
                                Text(SgskFormatters.displaySymbol(sum.symbol)).font(.headline)
                                Text("\(sum.totalTransactions) trades · \(sum.currentStatus)")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            if selectedSymbol == sum.symbol {
                                Image(systemName: "checkmark").foregroundStyle(theme.primary)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Filter by Symbol")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Close") { showSymbolPicker = false }
                }
            }
        }
    }
}
