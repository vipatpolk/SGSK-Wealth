package com.sgsk.wealth.mobile

import com.sgsk.wealth.mobile.data.model.AuthMeResponse
import com.sgsk.wealth.mobile.data.model.PortfolioHoldingsResponse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioModelsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `decodes auth me response`() {
        val payload = """
            {
              "authenticated": true,
              "userId": "u-1",
              "email": "owner@example.com",
              "role": "owner",
              "providers": ["google"],
              "canViewCloudPortfolio": true,
              "portfolioSource": "google_sheets"
            }
        """.trimIndent()
        val decoded = json.decodeFromString<AuthMeResponse>(payload)
        assertTrue(decoded.authenticated)
        assertTrue(decoded.canViewCloudPortfolio)
        assertEquals("google_sheets", decoded.portfolioSource)
    }

    @Test
    fun `decodes portfolio holdings summary`() {
        val payload = """
            {
              "currency": "THB",
              "exchangeRate": 34.5,
              "tabId": "all",
              "summary": {
                "totalInvested": 100000.0,
                "totalValue": 125000.0,
                "totalUnrealizedPL": 25000.0,
                "totalUnrealizedPLPercent": 25.0
              },
              "openPositions": [],
              "closedPositions": [],
              "error": null
            }
        """.trimIndent()
        val decoded = json.decodeFromString<PortfolioHoldingsResponse>(payload)
        assertEquals("THB", decoded.currency)
        assertEquals(125000.0, decoded.summary.totalValue, 0.001)
    }
}
