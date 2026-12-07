import XCTest
@testable import SGSKWealth

final class FifoEngineTests: XCTestCase {
    func testFifoPartialSellAndRemainingCostBasis() {
        let txs = [
            LocalTransaction(id: "b1", symbol: "AAPL", date: "2024-01-10", quantity: 10, price: 100, currency: "USD", assetType: "us-stock", txType: "BUY", fee: 10),
            LocalTransaction(id: "b2", symbol: "AAPL", date: "2024-02-10", quantity: 10, price: 150, currency: "USD", assetType: "us-stock", txType: "BUY", fee: 0),
            LocalTransaction(id: "s1", symbol: "AAPL", date: "2024-03-10", quantity: -15, price: 200, currency: "USD", assetType: "us-stock", txType: "SELL", fee: 15),
        ]

        let result = FifoEngine.processTransactions(txs)
        XCTAssertEqual(result.openSummaries.count, 1)
        XCTAssertEqual(result.closedSummaries.count, 1)

        // Lot 1: 10 @ 101 (incl $10 fee) = 1010 -> fully sold
        // Lot 2: 5 @ 150 = 750 sold, 5 @ 150 = 750 remaining
        let open = result.openSummaries[0]
        XCTAssertEqual(open.totalShares, 5, accuracy: 1e-6)
        XCTAssertEqual(open.averageCost, 150, accuracy: 1e-6)
        XCTAssertEqual(open.totalCost, 750, accuracy: 1e-6)

        // Proceeds: 15 * 200 - 15 = 2985; Matched cost: 1010 + 750 = 1760; Realized P&L = 1225
        let closed = result.closedSummaries[0]
        XCTAssertEqual(closed.closedShares, 15, accuracy: 1e-6)
        XCTAssertEqual(closed.totalCost, 1760, accuracy: 1e-6)
        XCTAssertEqual(closed.totalProceeds, 2985, accuracy: 1e-6)
        XCTAssertEqual(closed.realizedPL, 1225, accuracy: 1e-6)
    }

    func testFifoFullCloseAndHoldingsConversion() {
        let txs = [
            LocalTransaction(id: "b1", symbol: "MSFT", date: "2024-09-01", quantity: 5, price: 410, currency: "USD", assetType: "us-stock", txType: "BUY", fee: 2),
            LocalTransaction(id: "s1", symbol: "MSFT", date: "2025-02-20", quantity: -5, price: 448, currency: "USD", assetType: "us-stock", txType: "SELL", fee: 2),
        ]

        let holdings = FifoEngine.buildHoldingsResponse(
            transactions: txs,
            currency: .thb,
            pricesMap: [:],
            exchangeRate: 35.0
        )

        XCTAssertTrue(holdings.openPositions.isEmpty)
        XCTAssertEqual(holdings.closedPositions.count, 1)
        // Cost USD = 2052, Proceeds USD = 2238, Realized USD = 186 -> THB @ 35 = 6510
        XCTAssertEqual(holdings.summary.totalRealizedPL, 186 * 35.0, accuracy: 1e-4)
        XCTAssertEqual(holdings.summary.totalReturn, 186 * 35.0, accuracy: 1e-4)
    }

    func testParseLocalCsvAndDividendsWithholdingTax() {
        let csv = """
        Symbol,Date,Quantity,Price,Currency,AssetType,Type
        PTT.BK,2025-02-05,500,32.5,THB,thai-stock,BUY
        PTT.BK,2025-04-25,500,1.3,THB,thai-stock,DIVIDEND
        """
        let parsed = FifoEngine.parseLocalCsv(csv)
        XCTAssertEqual(parsed.count, 2)

        let holdings = FifoEngine.buildHoldingsResponse(transactions: parsed, currency: .thb, exchangeRate: 34.5)
        let div = FifoEngine.buildDividendsResponse(transactions: parsed, holdings: holdings, currency: .thb, exchangeRate: 34.5)

        // Gross = 500 * 1.3 = 650 THB; Thai WHT = 10% = 65 THB; Net = 585 THB
        XCTAssertEqual(div.totalGrossDividends, 650, accuracy: 1e-4)
        XCTAssertEqual(div.totalWithholdingTax, 65, accuracy: 1e-4)
        XCTAssertEqual(div.totalNetDividends, 585, accuracy: 1e-4)
    }

    func testPrivacyFormatting() {
        XCTAssertEqual(SgskFormatters.formatMoney(12345.67, currency: .thb, privacy: true), "••••••")
        XCTAssertEqual(SgskFormatters.formatMoney(12345.67, currency: .thb, privacy: false), "฿12,345.67")
        XCTAssertEqual(SgskFormatters.formatSignedMoney(-500, currency: .usd, privacy: false), "-$500.00")
    }
}
