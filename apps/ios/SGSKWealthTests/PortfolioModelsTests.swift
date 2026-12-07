import XCTest
@testable import SGSKWealth

final class PortfolioModelsTests: XCTestCase {
    func testDecodeAuthMeResponse() throws {
        let json = """
        {
          "authenticated": true,
          "userId": "u-1",
          "email": "owner@example.com",
          "role": "owner",
          "providers": ["google"],
          "canViewCloudPortfolio": true,
          "portfolioSource": "google_sheets"
        }
        """.data(using: .utf8)!

        let decoded = try JSONDecoder().decode(AuthMeResponse.self, from: json)
        XCTAssertTrue(decoded.authenticated)
        XCTAssertTrue(decoded.canViewCloudPortfolio)
        XCTAssertEqual(decoded.portfolioSource, "google_sheets")
    }

    func testDecodeHoldingsResponse() throws {
        let json = """
        {
          "currency": "THB",
          "exchangeRate": 34.5,
          "tabId": "all",
          "summary": {
            "totalInvested": 100000,
            "totalValue": 125000,
            "openInvested": 100000,
            "closedInvested": 0,
            "totalUnrealizedPL": 25000,
            "totalUnrealizedPLPercent": 25,
            "totalRealizedPL": 0,
            "totalRealizedPLPercent": 0,
            "totalReturn": 25000,
            "totalReturnPercent": 25
          },
          "openPositions": [],
          "closedPositions": [],
          "error": null
        }
        """.data(using: .utf8)!

        let decoded = try JSONDecoder().decode(PortfolioHoldingsResponse.self, from: json)
        XCTAssertEqual(decoded.currency, "THB")
        XCTAssertEqual(decoded.summary.totalValue, 125000)
    }
}
