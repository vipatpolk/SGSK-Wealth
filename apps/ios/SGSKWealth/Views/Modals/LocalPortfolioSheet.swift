import SwiftUI
import UniformTypeIdentifiers

struct LocalPortfolioSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.sgskTheme) private var theme
    let localStore: LocalPortfolioStore
    let portfolioStore: PortfolioStore

    @State private var showAddForm = false
    @State private var showFileImporter = false
    @State private var importMessage: String?

    @State private var symbol = ""
    @State private var date = "2025-05-01"
    @State private var quantityText = "10"
    @State private var priceText = "100"
    @State private var feeText = "0"
    @State private var currency = "USD"
    @State private var assetType = "us-stock"
    @State private var txType = "BUY"
    @State private var note = ""

    var body: some View {
        NavigationStack {
            List {
                Section("Quick Actions") {
                    Button {
                        showAddForm = true
                    } label: {
                        Label("Add Transaction", systemImage: "plus.circle.fill")
                    }

                    Button {
                        localStore.loadSamplePortfolio()
                        importMessage = "Loaded \(localStore.transactions.count) sample transactions."
                    } label: {
                        Label("Load Sample Portfolio", systemImage: "sparkles")
                    }

                    Button {
                        showFileImporter = true
                    } label: {
                        Label("Import CSV File", systemImage: "square.and.arrow.down")
                    }

                    ShareLink(
                        item: localStore.exportJsonString(),
                        subject: Text("SGSK Wealth Local Portfolio JSON")
                    ) {
                        Label("Export JSON Backup", systemImage: "square.and.arrow.up")
                    }

                    Button {
                        Task {
                            if let rate = await localStore.refreshLiveQuotes(), rate > 0 {
                                portfolioStore.exchangeRate = rate
                                portfolioStore.hasRate = true
                            }
                        }
                    } label: {
                        HStack {
                            Label("Refresh Live Quotes", systemImage: "arrow.triangle.2.circlepath")
                            Spacer()
                            if localStore.isRefreshingQuotes {
                                ProgressView().controlSize(.small)
                            }
                        }
                    }
                    .disabled(localStore.transactions.isEmpty || localStore.isRefreshingQuotes)
                }

                if let importMessage {
                    Section {
                        Text(importMessage)
                            .font(.caption)
                            .foregroundStyle(theme.plPositive)
                    }
                }

                if let err = localStore.lastQuoteError {
                    Section {
                        Text(err)
                            .font(.caption)
                            .foregroundStyle(theme.plNegative)
                    }
                }

                Section("Local Transactions (\(localStore.transactions.count))") {
                    if localStore.transactions.isEmpty {
                        Text("No local transactions yet. Add one or load the sample portfolio.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(localStore.transactions) { tx in
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    HStack(spacing: 6) {
                                        Text(tx.txType ?? "BUY")
                                            .font(.caption2.bold())
                                            .foregroundStyle(theme.primary)
                                        Text(tx.symbol)
                                            .font(.subheadline.bold())
                                    }
                                    Text("\(tx.date) · \(SgskFormatters.formatShares(abs(tx.quantity), assetType: tx.assetType)) @ \(SgskFormatters.formatMoney(tx.price, currencyCode: tx.currency))")
                                        .font(.caption2.monospacedDigit())
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Text(tx.currency)
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        .onDelete { offsets in
                            localStore.deleteTransactions(at: offsets)
                        }
                    }
                }

                if !localStore.transactions.isEmpty {
                    Section {
                        Button(role: .destructive) {
                            localStore.clearAll()
                            importMessage = "Cleared all local transactions."
                        } label: {
                            Label("Clear All Local Data", systemImage: "trash")
                        }
                    }
                }
            }
            .navigationTitle("Local Portfolio Data")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
            .sheet(isPresented: $showAddForm) {
                addTransactionForm
            }
            .fileImporter(
                isPresented: $showFileImporter,
                allowedContentTypes: [.commaSeparatedText, .plainText],
                allowsMultipleSelection: false
            ) { result in
                handleCsvImport(result)
            }
        }
    }

    private var addTransactionForm: some View {
        NavigationStack {
            Form {
                Section("Trade Details") {
                    TextField("Symbol (e.g. AAPL, PTT.BK)", text: $symbol)
                        .textInputAutocapitalization(.characters)
                    TextField("Date (YYYY-MM-DD)", text: $date)
                    Picker("Type", selection: $txType) {
                        Text("BUY").tag("BUY")
                        Text("SELL").tag("SELL")
                        Text("DIVIDEND").tag("DIVIDEND")
                    }
                    .pickerStyle(.segmented)
                    TextField("Quantity", text: $quantityText)
                        .keyboardType(.decimalPad)
                    TextField("Price", text: $priceText)
                        .keyboardType(.decimalPad)
                    TextField("Fee", text: $feeText)
                        .keyboardType(.decimalPad)
                }

                Section("Classification") {
                    Picker("Currency", selection: $currency) {
                        Text("USD").tag("USD")
                        Text("THB").tag("THB")
                    }
                    .pickerStyle(.segmented)

                    Picker("Asset Class", selection: $assetType) {
                        ForEach(SgskFormatters.knownAssetTypes, id: \.self) { type in
                            Text(SgskFormatters.assetTypeLabel(type)).tag(type)
                        }
                    }

                    TextField("Note (optional)", text: $note)
                }
            }
            .navigationTitle("Add Transaction")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { showAddForm = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { saveNewTransaction() }
                        .disabled(symbol.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }

    private func saveNewTransaction() {
        let cleanSym = symbol.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard !cleanSym.isEmpty,
              let rawQty = Double(quantityText), rawQty != 0,
              let price = Double(priceText), price >= 0 else { return }
        let signedQty = txType == "SELL" ? -abs(rawQty) : abs(rawQty)
        let fee = Double(feeText) ?? 0

        let tx = LocalTransaction(
            symbol: cleanSym,
            date: date.trimmingCharacters(in: .whitespacesAndNewlines),
            quantity: signedQty,
            price: price,
            currency: currency,
            assetType: assetType,
            txType: txType,
            fee: fee > 0 ? fee : nil,
            note: note.isEmpty ? nil : note
        )
        localStore.addTransaction(tx)
        symbol = ""
        note = ""
        showAddForm = false
    }

    private func handleCsvImport(_ result: Result<[URL], Error>) {
        switch result {
        case let .success(urls):
            guard let url = urls.first else { return }
            let accessed = url.startAccessingSecurityScopedResource()
            defer { if accessed { url.stopAccessingSecurityScopedResource() } }
            if let text = try? String(contentsOf: url, encoding: .utf8) {
                let count = localStore.importCsv(text)
                importMessage = "Imported \(count) transactions from CSV."
            } else {
                importMessage = "Unable to read CSV file."
            }
        case let .failure(error):
            importMessage = error.localizedDescription
        }
    }
}
