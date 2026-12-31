package com.sgsk.wealth.mobile.data.portfolio

import com.sgsk.wealth.mobile.data.auth.AuthUiState
import com.sgsk.wealth.mobile.data.model.AppCurrency
import com.sgsk.wealth.mobile.data.model.AppLanguage
import com.sgsk.wealth.mobile.data.model.FetchPricesSummaryItem
import com.sgsk.wealth.mobile.data.model.FundFactsheetResponse
import com.sgsk.wealth.mobile.data.model.PortfolioAllocationResponse
import com.sgsk.wealth.mobile.data.model.PortfolioDividendResponse
import com.sgsk.wealth.mobile.data.model.PortfolioHoldingsResponse
import com.sgsk.wealth.mobile.data.model.PortfolioPerformanceResponse
import com.sgsk.wealth.mobile.data.model.PriceData
import com.sgsk.wealth.mobile.data.network.SgskApiClient
import com.sgsk.wealth.mobile.domain.FifoEngine
import com.sgsk.wealth.mobile.domain.Formatters
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PortfolioUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isDividendsPending: Boolean = false,
    val isLocalMode: Boolean = true,
    val exchangeRate: Double = Formatters.DEFAULT_FX_RATE,
    val selectedTimeframe: String = "ALL",
    val holdings: PortfolioHoldingsResponse = PortfolioHoldingsResponse(),
    val allocation: PortfolioAllocationResponse = PortfolioAllocationResponse(),
    val performance: PortfolioPerformanceResponse = PortfolioPerformanceResponse(),
    val dividends: PortfolioDividendResponse = PortfolioDividendResponse(),
    val error: String? = null,
    val dividendsError: String? = null,
)

class PortfolioRepository(
    private val apiClient: SgskApiClient,
    private val localPortfolioRepository: LocalPortfolioRepository,
) {
    private val _state = MutableStateFlow(PortfolioUiState(isLoading = true))
    val state: StateFlow<PortfolioUiState> = _state.asStateFlow()

    suspend fun loadPortfolio(
        authState: AuthUiState,
        currency: AppCurrency,
        language: AppLanguage,
        timeframe: String = _state.value.selectedTimeframe,
        isRefresh: Boolean = false,
    ) {
        val useCloud = authState.authenticated &&
            authState.canViewCloudPortfolio &&
            !authState.accessToken.isNullOrBlank()

        _state.value = _state.value.copy(
            isLoading = !isRefresh && _state.value.holdings.openPositions.isEmpty(),
            isRefreshing = isRefresh,
            isLocalMode = !useCloud,
            selectedTimeframe = timeframe,
            error = null,
        )

        if (useCloud) {
            loadCloudPortfolio(
                bearerToken = authState.accessToken!!,
                userId = authState.userId,
                currency = currency.name,
                timeframe = timeframe,
            )
        } else {
            loadLocalPortfolio(
                currency = currency.name,
                isThai = language == AppLanguage.TH,
                timeframe = timeframe,
            )
        }
    }

    private suspend fun loadCloudPortfolio(
        bearerToken: String,
        userId: String?,
        currency: String,
        timeframe: String,
    ) = coroutineScope {
        _state.value = _state.value.copy(isDividendsPending = true, dividendsError = null)

        val holdingsDeferred = async {
            runCatching { apiClient.getHoldings(bearerToken, userId, currency, "all") }
        }
        val allocationDeferred = async {
            runCatching { apiClient.getAllocation(bearerToken, userId, currency) }
        }
        val performanceDeferred = async {
            runCatching { apiClient.getPerformance(bearerToken, userId, currency, timeframe) }
        }
        val dividendsDeferred = async {
            runCatching { apiClient.getDividends(bearerToken, userId, currency, "all") }
        }

        val holdingsRes = holdingsDeferred.await()
        val allocationRes = allocationDeferred.await()
        val performanceRes = performanceDeferred.await()

        val holdings = holdingsRes.getOrNull() ?: _state.value.holdings
        val allocation = allocationRes.getOrNull() ?: _state.value.allocation
        val performance = performanceRes.getOrNull() ?: _state.value.performance
        val rate = holdings.exchangeRate.takeIf { it > 0.0 } ?: _state.value.exchangeRate

        _state.value = _state.value.copy(
            isLoading = false,
            isRefreshing = false,
            exchangeRate = rate,
            holdings = holdings,
            allocation = allocation,
            performance = performance,
            error = holdingsRes.exceptionOrNull()?.message,
        )

        val divRes = dividendsDeferred.await()
        _state.value = _state.value.copy(
            isDividendsPending = false,
            dividends = divRes.getOrNull() ?: _state.value.dividends,
            dividendsError = divRes.exceptionOrNull()?.message,
        )
    }

    private suspend fun loadLocalPortfolio(
        currency: String,
        isThai: Boolean,
        timeframe: String,
    ) {
        val localTxs = localPortfolioRepository.getTransactions()
        val uniqueItems = localTxs
            .map {
                FetchPricesSummaryItem(
                    symbol = it.symbol.trim().uppercase(),
                    assetType = Formatters.normalizeAssetType(it.assetType, it.symbol),
                    currency = Formatters.normalizeCurrency(it.currency),
                )
            }
            .distinctBy { it.symbol }

        var pricesMap: Map<String, PriceData> = emptyMap()
        var fxRate = _state.value.exchangeRate

        if (uniqueItems.isNotEmpty()) {
            runCatching { apiClient.fetchPrices(uniqueItems) }.onSuccess { resp ->
                pricesMap = resp.prices
                if (resp.rate != null && resp.rate > 0.0) {
                    fxRate = resp.rate
                }
            }
        } else {
            runCatching { apiClient.getExchangeRate() }.onSuccess { resp ->
                if (resp.rate > 0.0) fxRate = resp.rate
            }
        }

        val holdings = FifoEngine.buildLocalHoldingsResponse(
            transactions = localTxs,
            tabId = "all",
            currency = currency,
            pricesMap = pricesMap,
            exchangeRate = fxRate,
            isThai = isThai,
        )
        val allocation = FifoEngine.buildLocalAllocationResponse(holdings, isThai)
        val performance = FifoEngine.buildLocalPerformanceResponse(holdings, timeframe, isThai)
        val dividends = FifoEngine.buildLocalDividendResponse(localTxs, holdings, isThai)

        _state.value = _state.value.copy(
            isLoading = false,
            isRefreshing = false,
            isDividendsPending = false,
            isLocalMode = true,
            exchangeRate = fxRate,
            holdings = holdings,
            allocation = allocation,
            performance = performance,
            dividends = dividends,
            error = null,
            dividendsError = null,
        )
    }

    suspend fun fetchFactsheet(
        symbol: String,
        assetType: String,
        fundName: String? = null,
        authState: AuthUiState,
    ): Result<FundFactsheetResponse> {
        return runCatching {
            apiClient.getFundFactsheet(
                symbol = symbol,
                assetType = assetType,
                fundName = fundName,
                bearerToken = authState.accessToken,
                userId = authState.userId,
            )
        }
    }
}
