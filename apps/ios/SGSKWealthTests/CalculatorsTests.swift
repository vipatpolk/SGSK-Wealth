import XCTest
@testable import SGSKWealth

final class CalculatorsTests: XCTestCase {
    func testAvgCostSimulationBuyAndSell() {
        let initial = PositionSnapshot(totalShares: 100, totalCost: 15_000, averageCost: 150, currentPrice: 140)
        let steps = [
            SimulatedTradeStep(action: .buy, shares: 50, price: 120, feePercent: 0),
            SimulatedTradeStep(action: .sell, shares: 30, price: 160, feePercent: 0),
        ]

        let result = SgskCalculators.simulateAvgCost(initial: initial, steps: steps)
        // After buy: 150 shares, total cost 21000, avg = 140
        // After sell 30 @ 160: realized = 30 * (160 - 140) = 600; remaining 120 shares @ 140 = 16800
        XCTAssertEqual(result.totalShares, 120, accuracy: 1e-6)
        XCTAssertEqual(result.averageCost, 140, accuracy: 1e-6)
        XCTAssertEqual(result.realizedPL, 600, accuracy: 1e-6)
        XCTAssertEqual(result.holdingValue, 120 * 140, accuracy: 1e-6)
    }

    func testSolveTargetAvgCostGoal() {
        let goal = SgskCalculators.solveTargetAvgCostGoal(
            currentShares: 100,
            currentAvgCost: 100,
            targetAvgCost: 90,
            purchasePrice: 80,
            feePercent: 0
        )
        XCTAssertTrue(goal.isValid)
        // 100*(100-90)/(90-80) = 100 shares
        XCTAssertEqual(goal.requiredShares, 100, accuracy: 1e-6)
        XCTAssertEqual(goal.achievedAvgCost, 90, accuracy: 1e-6)
    }

    func testTvmFutureValueAndPayment() {
        let fvRes = SgskCalculators.calculateTVM(
            mode: .fv,
            presentValue: 100_000,
            payment: 0,
            annualRatePct: 10,
            years: 10,
            targetFutureValue: 0,
            compounding: .annually
        )
        XCTAssertTrue(fvRes.isValid)
        // 100000 * 1.1^10 = 259374.25
        XCTAssertEqual(fvRes.futureValue, 259_374.25, accuracy: 0.05)
        XCTAssertEqual(fvRes.schedule.count, 10)

        let pmtRes = SgskCalculators.calculateTVM(
            mode: .pmt,
            presentValue: 0,
            payment: 0,
            annualRatePct: 0,
            years: 10,
            targetFutureValue: 120_000,
            compounding: .monthly
        )
        XCTAssertTrue(pmtRes.isValid)
        XCTAssertEqual(pmtRes.payment, 1_000, accuracy: 0.01)
    }

    func testRebalanceStandardAndNoSellMinInflow() {
        let positions = [
            RebalanceInputPosition(symbol: "AAPL", currentValue: 60_000, currentPrice: 200, targetPercent: 50),
            RebalanceInputPosition(symbol: "NVDA", currentValue: 40_000, currentPrice: 100, targetPercent: 50),
        ]

        let stdPlan = SgskCalculators.calculateRebalance(positions: positions, mode: .standard)
        XCTAssertTrue(stdPlan.isValid)
        XCTAssertEqual(stdPlan.totalBuyAmount, 10_000, accuracy: 0.01)
        XCTAssertEqual(stdPlan.totalSellAmount, 10_000, accuracy: 0.01)

        let minInflow = SgskCalculators.calculateRebalance(positions: positions, mode: .noSellMinInflow)
        XCTAssertTrue(minInflow.isValid)
        // Anchor is AAPL: 60000 / 0.5 = 120000 -> requires 20000 inflow to NVDA, 0 sell
        XCTAssertEqual(minInflow.cashContribution, 20_000, accuracy: 0.01)
        XCTAssertEqual(minInflow.totalSellAmount, 0, accuracy: 0.01)
    }
}
