import Foundation
import Observation

@MainActor
@Observable
public final class LocalPortfolioStore {
    public var transactions: [LocalTransaction] = []
    public var livePrices: [String: PriceData] = [:]
    public var isRefreshingQuotes = false
    public var lastQuoteError: String?

    private let storageKey = "sgsk_local_transactions_v1"
    private let apiClient: SgskApiClient

    public init(apiClient: SgskApiClient = SgskApiClient()) {
        self.apiClient = apiClient
        load()
    }

    public func load() {
        guard let data = UserDefaults.standard.data(forKey: storageKey),
              let decoded = try? JSONDecoder().decode([LocalTransaction].self, from: data) else {
            return
        }
        transactions = decoded
    }

    private func persist() {
        if let data = try? JSONEncoder().encode(transactions) {
            UserDefaults.standard.set(data, forKey: storageKey)
        }
    }

    public func addTransaction(_ tx: LocalTransaction) {
        transactions.append(tx)
        persist()
    }

    public func updateTransaction(_ tx: LocalTransaction) {
        guard let idx = transactions.firstIndex(where: { $0.id == tx.id }) else { return }
        var updated = tx
        updated.updatedAt = ISO8601DateFormatter().string(from: Date())
        transactions[idx] = updated
        persist()
    }

    public func deleteTransaction(id: String) {
        transactions.removeAll { $0.id == id }
        persist()
    }

    public func deleteTransactions(at offsets: IndexSet) {
        for idx in offsets.sorted(by: >) {
            if transactions.indices.contains(idx) {
                transactions.remove(at: idx)
            }
        }
        persist()
    }

    public func loadSamplePortfolio() {
        transactions = FifoEngine.sampleTransactions
        persist()
    }

    public func clearAll() {
        transactions = []
        livePrices = [:]
        persist()
    }

    @discardableResult
    public func importCsv(_ csvText: String, defaultAssetType: String = "us-stock") -> Int {
        let parsed = FifoEngine.parseLocalCsv(csvText, defaultAssetType: defaultAssetType)
        guard !parsed.isEmpty else { return 0 }
        transactions.append(contentsOf: parsed)
        persist()
        return parsed.count
    }

    public func exportJsonString() -> String {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        guard let data = try? encoder.encode(transactions),
              let json = String(data: data, encoding: .utf8) else {
            return "[]"
        }
        return json
    }

    public func refreshLiveQuotes() async -> Double? {
        let symbols = Array(Set(transactions.map { $0.symbol.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() }.filter { !$0.isEmpty }))
        guard !symbols.isEmpty else { return nil }
        isRefreshingQuotes = true
        lastQuoteError = nil
        defer { isRefreshingQuotes = false }

        do {
            let response = try await apiClient.fetchPrices(symbols: symbols)
            for (sym, data) in response.prices {
                livePrices[sym.uppercased()] = data
            }
            return response.exchangeRate
        } catch {
            lastQuoteError = error.localizedDescription
            return nil
        }
    }
}
