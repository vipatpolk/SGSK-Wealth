package com.sgsk.wealth.mobile.data.network

import com.sgsk.wealth.mobile.BuildConfig
import com.sgsk.wealth.mobile.data.model.AuthMeResponse
import com.sgsk.wealth.mobile.data.model.ExchangeRateResponse
import com.sgsk.wealth.mobile.data.model.FetchPricesRequest
import com.sgsk.wealth.mobile.data.model.FetchPricesResponse
import com.sgsk.wealth.mobile.data.model.FetchPricesSummaryItem
import com.sgsk.wealth.mobile.data.model.FundFactsheetResponse
import com.sgsk.wealth.mobile.data.model.PortfolioAllocationResponse
import com.sgsk.wealth.mobile.data.model.PortfolioDividendResponse
import com.sgsk.wealth.mobile.data.model.PortfolioHoldingsResponse
import com.sgsk.wealth.mobile.data.model.PortfolioPerformanceResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject

class SgskApiClient(
    private val baseUrl: String = BuildConfig.API_BASE_URL.trimEnd('/'),
) {
    private val jsonConfig = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val client = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(jsonConfig)
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 30_000
        }
    }

    private fun HttpRequestBuilder.applyAuth(bearerToken: String?, userId: String?) {
        header("X-App-Source", "SGSK-Wealth-Android")
        if (!bearerToken.isNullOrBlank()) {
            header("Authorization", "Bearer $bearerToken")
        }
        if (!userId.isNullOrBlank()) {
            header("x-user-id", userId)
        }
    }

    suspend fun getAuthMe(bearerToken: String?, userId: String?): AuthMeResponse {
        return client.get("$baseUrl/auth/me") {
            applyAuth(bearerToken, userId)
        }.body()
    }

    suspend fun getExchangeRate(from: String = "USD", to: String = "THB"): ExchangeRateResponse {
        return client.get("$baseUrl/price/exchange-rate") {
            header("X-App-Source", "SGSK-Wealth-Android")
            parameter("from_currency", from)
            parameter("to_currency", to)
        }.body()
    }

    suspend fun getHoldings(
        bearerToken: String,
        userId: String?,
        currency: String,
        tabId: String = "all",
    ): PortfolioHoldingsResponse {
        return client.get("$baseUrl/portfolio/holdings") {
            applyAuth(bearerToken, userId)
            parameter("tab_id", tabId)
            parameter("currency", currency)
        }.body()
    }

    suspend fun getAllocation(
        bearerToken: String,
        userId: String?,
        currency: String,
    ): PortfolioAllocationResponse {
        return client.post("$baseUrl/portfolio/allocation") {
            applyAuth(bearerToken, userId)
            parameter("currency", currency)
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject {})
        }.body()
    }

    suspend fun getPerformance(
        bearerToken: String,
        userId: String?,
        currency: String,
        timeframe: String = "ALL",
    ): PortfolioPerformanceResponse {
        return client.get("$baseUrl/portfolio/performance") {
            applyAuth(bearerToken, userId)
            parameter("timeframe", timeframe)
            parameter("currency", currency)
        }.body()
    }

    suspend fun getDividends(
        bearerToken: String,
        userId: String?,
        currency: String,
        tabId: String = "all",
    ): PortfolioDividendResponse {
        return client.get("$baseUrl/portfolio/dividend") {
            applyAuth(bearerToken, userId)
            parameter("tab_id", tabId)
            parameter("currency", currency)
            timeout { requestTimeoutMillis = 45_000 }
        }.body()
    }

    suspend fun fetchPrices(
        summaries: List<FetchPricesSummaryItem>,
    ): FetchPricesResponse {
        return client.post("$baseUrl/price/fetch-prices") {
            header("X-App-Source", "SGSK-Wealth-Android")
            contentType(ContentType.Application.Json)
            setBody(FetchPricesRequest(summaries = summaries))
        }.body()
    }

    suspend fun getFundFactsheet(
        symbol: String,
        assetType: String = "mutual-fund",
        fundName: String? = null,
        bearerToken: String? = null,
        userId: String? = null,
    ): FundFactsheetResponse {
        return client.get("$baseUrl/nav/factsheet") {
            applyAuth(bearerToken, userId)
            parameter("symbol", symbol)
            parameter("asset_type", assetType)
            if (!fundName.isNullOrBlank()) {
                parameter("fund_name", fundName)
            }
        }.body()
    }
}
