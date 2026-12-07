package com.sgsk.wealth.mobile

import com.sgsk.wealth.mobile.data.model.PortfolioPosition
import com.sgsk.wealth.mobile.domain.Calculators
import com.sgsk.wealth.mobile.domain.CompoundingFrequency
import com.sgsk.wealth.mobile.domain.PositionSnapshot
import com.sgsk.wealth.mobile.domain.RebalanceMode
import com.sgsk.wealth.mobile.domain.SimulatedStep
import com.sgsk.wealth.mobile.domain.TradeAction
import com.sgsk.wealth.mobile.domain.TvmSolveMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorsTest {

    @Test
    fun avgCostSimulationComputesBuyAndSellWithFees() {
        val initial = PositionSnapshot(
            totalShares = 100.0,
            totalCost = 10_000.0,
            averageCost = 100.0,
            currentPrice = 90.0,
        )
        val sim = Calculators.simulateAvgCost(
            initial = initial,
            steps = listOf(
                SimulatedStep(action = TradeAction.BUY, shares = 100.0, price = 80.0, feePercent = 0.0),
            ),
        )
        assertEquals(200.0, sim.totalShares, 1e-6)
        assertEquals(90.0, sim.averageCost, 1e-6)
        assertEquals(18_000.0, sim.totalCost, 1e-6)
        assertEquals(0.0, sim.unrealizedPL, 1e-6)
    }

    @Test
    fun avgCostTargetGoalSolvesRequiredShares() {
        val goal = Calculators.solveTargetAvgCostGoal(
            currentShares = 100.0,
            currentAvgCost = 100.0,
            targetAvgCost = 90.0,
            purchasePrice = 80.0,
            feePercent = 0.0,
        )
        assertTrue(goal.isValid)
        assertEquals(100.0, goal.requiredShares, 1e-6)
        assertEquals(90.0, goal.achievedAvgCost, 1e-6)

        val impossible = Calculators.solveTargetAvgCostGoal(
            currentShares = 100.0,
            currentAvgCost = 100.0,
            targetAvgCost = 90.0,
            purchasePrice = 95.0,
            feePercent = 0.0,
        )
        assertFalse(impossible.isValid)
    }

    @Test
    fun tvmFutureValueAndPaymentRoundTrip() {
        val fvRes = Calculators.calculateTVM(
            mode = TvmSolveMode.FV,
            presentValue = 100_000.0,
            payment = 10_000.0,
            annualRatePct = 8.0,
            years = 10.0,
            compounding = CompoundingFrequency.MONTHLY,
        )
        assertTrue(fvRes.isValid)
        assertTrue(fvRes.futureValue > fvRes.totalInvested)
        assertEquals(10, fvRes.schedule.size)

        val pmtRes = Calculators.calculateTVM(
            mode = TvmSolveMode.PMT,
            presentValue = 100_000.0,
            annualRatePct = 8.0,
            years = 10.0,
            targetFutureValue = fvRes.futureValue,
            compounding = CompoundingFrequency.MONTHLY,
        )
        assertTrue(pmtRes.isValid)
        assertEquals(10_000.0, pmtRes.payment, 1.0)
    }

    @Test
    fun rebalanceStandardAndNoSellMinInflowWorkCorrectly() {
        val positions = listOf(
            PortfolioPosition(
                symbol = "AAPL",
                displaySymbol = "AAPL",
                name = "Apple",
                assetType = "us-stock",
                assetTypeLabel = "U.S. Stock",
                totalShares = 10.0,
                totalCost = 1000.0,
                averageCost = 100.0,
                currentPrice = 150.0,
                holdingValue = 1500.0,
                unrealizedPL = 500.0,
                unrealizedPLPercent = 50.0,
                currency = "USD",
                originalCurrency = "USD",
            ),
            PortfolioPosition(
                symbol = "MSFT",
                displaySymbol = "MSFT",
                name = "Microsoft",
                assetType = "us-stock",
                assetTypeLabel = "U.S. Stock",
                totalShares = 5.0,
                totalCost = 500.0,
                averageCost = 100.0,
                currentPrice = 100.0,
                holdingValue = 500.0,
                unrealizedPL = 0.0,
                unrealizedPLPercent = 0.0,
                currency = "USD",
                originalCurrency = "USD",
            ),
        )
        val targets = mapOf("AAPL" to 50.0, "MSFT" to 50.0)

        val std = Calculators.calculateRebalance(positions, targets, RebalanceMode.STANDARD)
        assertTrue(std.isValid)
        assertEquals(500.0, std.totalBuyAmount, 1e-6)
        assertEquals(500.0, std.totalSellAmount, 1e-6)

        val noSell = Calculators.calculateRebalance(positions, targets, RebalanceMode.NO_SELL_MIN_INFLOW)
        assertTrue(noSell.isValid)
        assertEquals(0.0, noSell.totalSellAmount, 1e-6)
        // AAPL is 1500 = 50% -> target total = 3000 -> need 1000 cash for MSFT
        assertEquals(1000.0, noSell.cashRequired, 1e-6)
        assertEquals(3000.0, noSell.totalTargetValue, 1e-6)
    }
}
