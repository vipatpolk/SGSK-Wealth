package com.sgsk.wealth.mobile

import com.sgsk.wealth.mobile.data.model.LocalTransaction
import com.sgsk.wealth.mobile.data.model.PriceData
import com.sgsk.wealth.mobile.data.portfolio.LocalPortfolioRepository
import com.sgsk.wealth.mobile.domain.FifoEngine
import com.sgsk.wealth.mobile.domain.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FifoEngineTest {

    @Test
    fun fifoPartialSellMatchesOldestLotFirst() {
        val txs = listOf(
            LocalTransaction(
                id = "1",
                symbol = "AAPL",
                date = "2025-01-01",
                quantity = 10.0,
                price = 100.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "BUY",
                fee = 10.0, // cost basis = 101.0 / share
            ),
            LocalTransaction(
                id = "2",
                symbol = "AAPL",
                date = "2025-02-01",
                quantity = 10.0,
                price = 150.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "BUY",
                fee = 0.0, // cost basis = 150.0 / share
            ),
            LocalTransaction(
                id = "3",
                symbol = "AAPL",
                date = "2025-03-01",
                quantity = -12.0,
                price = 200.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "SELL",
                fee = 0.0,
            ),
        )

        val result = FifoEngine.processLocalTransactionsFifo(txs)
        assertEquals(1, result.openSummaries.size)
        assertEquals(1, result.closedSummaries.size)

        val open = result.openSummaries.first()
        assertEquals(8.0, open.totalShares, 1e-6)
        assertEquals(150.0, open.averageCost, 1e-6)
        assertEquals(1200.0, open.totalCost, 1e-6)
        assertEquals(1, open.lots.size)

        val closed = result.closedSummaries.first()
        assertEquals(12.0, closed.closedShares, 1e-6)
        // Lot 1 (10 @ 101 = 1010) + Lot 2 (2 @ 150 = 300) = 1310 total cost; proceeds = 12 * 200 = 2400
        assertEquals(1310.0, closed.totalCost, 1e-6)
        assertEquals(2400.0, closed.totalProceeds, 1e-6)
        assertEquals(1090.0, closed.realizedPL, 1e-6)
    }

    @Test
    fun fullSellClosesPositionAndComputesRealizedPL() {
        val txs = listOf(
            LocalTransaction(
                id = "1",
                symbol = "MSFT",
                date = "2024-09-01",
                quantity = 5.0,
                price = 410.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "BUY",
                fee = 2.0,
            ),
            LocalTransaction(
                id = "2",
                symbol = "MSFT",
                date = "2025-02-20",
                quantity = -5.0,
                price = 448.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "SELL",
                fee = 2.0,
            ),
        )

        val holdings = FifoEngine.buildLocalHoldingsResponse(
            transactions = txs,
            currency = "USD",
            exchangeRate = 34.5,
        )

        assertTrue(holdings.openPositions.isEmpty())
        assertEquals(1, holdings.closedPositions.size)
        val closed = holdings.closedPositions.first()
        // Cost = 5*410 + 2 = 2052, Proceeds = 5*448 - 2 = 2238, Realized = 186
        assertEquals(2052.0, closed.totalCost, 1e-6)
        assertEquals(2238.0, closed.totalProceeds, 1e-6)
        assertEquals(186.0, closed.realizedPL, 1e-6)
        assertEquals(186.0, holdings.summary.totalRealizedPL, 1e-6)
    }

    @Test
    fun samplePortfolioValuationAndDividendsWorkInThb() {
        val sample = LocalPortfolioRepository.sampleTransactions()
        val prices = mapOf(
            "AAPL" to PriceData(symbol = "AAPL", price = 210.0, currency = "USD", name = "Apple Inc."),
            "PTT.BK" to PriceData(symbol = "PTT.BK", price = 35.0, currency = "THB", name = "PTT PCL"),
        )
        val holdings = FifoEngine.buildLocalHoldingsResponse(
            transactions = sample,
            currency = "THB",
            pricesMap = prices,
            exchangeRate = 35.0,
        )

        assertEquals(4, holdings.openPositions.size)
        assertEquals(1, holdings.closedPositions.size)
        assertTrue(holdings.summary.totalValue > 0.0)

        val divs = FifoEngine.buildLocalDividendResponse(sample, holdings)
        assertEquals(2, divs.records.size)
        assertTrue(divs.totalNetDividends > 0.0)
        assertTrue(divs.totalWithholdingTax > 0.0)
    }

    @Test
    fun formattersMaskPrivacyAndConvertSecondaryCurrency() {
        assertEquals(Formatters.PRIVACY_MASK, Formatters.formatMoney(1234.56, "THB", privacyMode = true))
        assertEquals("฿1,234.56", Formatters.formatMoney(1234.56, "THB", privacyMode = false))
        assertEquals("+$50.00", Formatters.formatSignedMoney(50.0, "USD", privacyMode = false))
        assertEquals("-12.35%", Formatters.formatPercent(-12.346))
    }
}
