package com.sgsk.wealth.mobile.domain

import com.sgsk.wealth.mobile.data.model.AssetClassPerformance
import com.sgsk.wealth.mobile.data.model.AssetTypeDividendSummary
import com.sgsk.wealth.mobile.data.model.ClosedPortfolioPosition
import com.sgsk.wealth.mobile.data.model.ClosedShareLot
import com.sgsk.wealth.mobile.data.model.CurrencyExposure
import com.sgsk.wealth.mobile.data.model.DividendRecord
import com.sgsk.wealth.mobile.data.model.HoldingConcentration
import com.sgsk.wealth.mobile.data.model.LocalTransaction
import com.sgsk.wealth.mobile.data.model.MonthlyDividendSummary
import com.sgsk.wealth.mobile.data.model.PortfolioAllocationResponse
import com.sgsk.wealth.mobile.data.model.PortfolioDividendResponse
import com.sgsk.wealth.mobile.data.model.PortfolioHoldingLot
import com.sgsk.wealth.mobile.data.model.PortfolioHoldingsResponse
import com.sgsk.wealth.mobile.data.model.PortfolioPerformanceResponse
import com.sgsk.wealth.mobile.data.model.PortfolioPosition
import com.sgsk.wealth.mobile.data.model.PortfolioSummary
import com.sgsk.wealth.mobile.data.model.PriceData
import com.sgsk.wealth.mobile.data.model.RebalanceRecommendation
import com.sgsk.wealth.mobile.data.model.SymbolDividendSummary
import com.sgsk.wealth.mobile.data.model.SymbolPerformance
import com.sgsk.wealth.mobile.data.model.SymbolTransaction
import com.sgsk.wealth.mobile.data.model.SymbolTransactionSummary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object FifoEngine {
    private const val EPSILON = 1e-7
    private const val DEFAULT_FX_RATE = 34.5

    private val WHT_RATES = mapOf(
        "thai-stock" to 0.10,
        "mutual-fund" to 0.10,
        "us-stock" to 0.15,
        "bond" to 0.15,
    )

    private data class MutableShareLot(
        val symbol: String,
        val purchaseDate: String,
        var quantity: Double,
        val costBasis: Double,
        var totalCost: Double,
        val assetType: String,
        val note: String? = null,
    )

    data class InternalOpenSummary(
        val symbol: String,
        val assetType: String,
        val currency: String,
        val totalShares: Double,
        val totalCost: Double,
        val averageCost: Double,
        val lots: List<OpenLot>,
    )

    data class OpenLot(
        val symbol: String,
        val purchaseDate: String,
        val quantity: Double,
        val costBasis: Double,
        val totalCost: Double,
        val assetType: String,
        val note: String? = null,
    )

    data class InternalClosedSummary(
        val symbol: String,
        val assetType: String,
        val currency: String,
        val closedShares: Double,
        val totalCost: Double,
        val totalProceeds: Double,
        val realizedPL: Double,
        val realizedPLPercent: Double,
        val averageBuyPrice: Double,
        val averageSellPrice: Double,
        val lots: List<ClosedShareLot>,
    )

    data class FifoProcessResult(
        val openSummaries: List<InternalOpenSummary>,
        val closedSummaries: List<InternalClosedSummary>,
        val transactionSummaries: List<SymbolTransactionSummary>,
    )

    private fun isInflowTx(tx: LocalTransaction): Boolean {
        val tt = tx.txType?.uppercase(Locale.US).orEmpty()
        if (tt.contains("DIVIDEND") || tt == "DIV") return false
        if (!tx.exchangeTo.isNullOrBlank() ||
            tt.contains("SELL") ||
            tt.contains("OUT") ||
            tt.contains("EX-OUT") ||
            tt.contains("SW-OUT")
        ) {
            return false
        }
        if (!tx.exchangeFrom.isNullOrBlank() ||
            tt.contains("BUY") ||
            tt.contains("IN") ||
            tt.contains("EX-IN") ||
            tt.contains("SW-IN")
        ) {
            return true
        }
        return tx.quantity >= 0.0
    }

    private fun classifyTx(tx: LocalTransaction): Pair<String, Boolean> {
        val tt = tx.txType?.uppercase(Locale.US).orEmpty()
        if (tt.contains("DIVIDEND") || tt == "DIV" || tt.contains("INCOME") || tt.contains("DISTRIBUTION")) {
            return "DIVIDEND" to false
        }
        val outKeywords = listOf("EXCHANGE_OUT", "EXCHANGE OUT", "SWITCH_OUT", "SWITCH OUT", "EX-OUT", "SW-OUT")
        if (!tx.exchangeTo.isNullOrBlank() || outKeywords.any { tt.contains(it) }) {
            return "EXCHANGE_OUT" to true
        }
        val inKeywords = listOf("EXCHANGE_IN", "EXCHANGE IN", "SWITCH_IN", "SWITCH IN", "EX-IN", "SW-IN")
        if (!tx.exchangeFrom.isNullOrBlank() || inKeywords.any { tt.contains(it) }) {
            return "EXCHANGE_IN" to true
        }
        if (tt.contains("SELL") || tx.quantity < 0.0) {
            return "SELL" to false
        }
        return "BUY" to false
    }

    fun processLocalTransactionsFifo(transactions: List<LocalTransaction>): FifoProcessResult {
        val bySymbol = linkedMapOf<String, MutableList<LocalTransaction>>()
        for (tx in transactions) {
            val key = tx.symbol.trim().uppercase(Locale.US)
            if (key.isEmpty()) continue
            bySymbol.getOrPut(key) { mutableListOf() }.add(tx.copy(symbol = key))
        }

        val openSummaries = mutableListOf<InternalOpenSummary>()
        val closedSummaries = mutableListOf<InternalClosedSummary>()
        val transactionSummaries = mutableListOf<SymbolTransactionSummary>()

        for ((symbol, list) in bySymbol) {
            val sorted = list.sortedWith(
                compareBy<LocalTransaction> { Formatters.parseSortDate(it.date) }
                    .thenBy { if (isInflowTx(it)) 0 else 1 },
            )

            val currency = Formatters.normalizeCurrency(sorted.first().currency)
            val assetType = Formatters.normalizeAssetType(sorted.first().assetType, symbol)

            val openLots = mutableListOf<MutableShareLot>()
            val closedLots = mutableListOf<ClosedShareLot>()
            val processedTx = mutableListOf<SymbolTransaction>()

            var runningShares = 0.0
            var runningTotalCost = 0.0
            var buyCount = 0
            var sellCount = 0
            var totalRealizedPL = 0.0
            var totalRealizedCostBasis = 0.0

            sorted.forEachIndexed { idx, tx ->
                val qty = abs(tx.quantity)
                val price = tx.price
                val fee = tx.fee ?: 0.0
                val txId = tx.id.ifBlank { "$symbol-${tx.date}-${idx + 1}" }
                val (txType, isExchange) = classifyTx(tx)

                if (txType == "DIVIDEND") {
                    val runningAvg = if (runningShares > 0.0) runningTotalCost / runningShares else 0.0
                    processedTx.add(
                        SymbolTransaction(
                            id = txId,
                            symbol = symbol,
                            date = tx.date,
                            type = "DIVIDEND",
                            quantity = qty,
                            rawQuantity = tx.quantity,
                            price = price,
                            totalAmount = qty * price,
                            currency = tx.currency,
                            assetType = assetType,
                            runningShares = runningShares,
                            runningTotalCost = runningTotalCost,
                            runningAverageCost = runningAvg,
                            exchangeFrom = tx.exchangeFrom,
                            exchangeTo = tx.exchangeTo,
                        ),
                    )
                    return@forEachIndexed
                }

                if (txType == "BUY" || txType == "EXCHANGE_IN") {
                    if (!isExchange) buyCount++
                    val totalAmount = qty * price + fee
                    val lotCostBasis = if (qty > 0.0) totalAmount / qty else price
                    runningShares += qty
                    runningTotalCost += totalAmount
                    val runningAvg = if (runningShares > 0.0) runningTotalCost / runningShares else 0.0

                    openLots.add(
                        MutableShareLot(
                            symbol = symbol,
                            purchaseDate = tx.date,
                            quantity = qty,
                            costBasis = lotCostBasis,
                            totalCost = totalAmount,
                            assetType = assetType,
                            note = tx.note,
                        ),
                    )

                    processedTx.add(
                        SymbolTransaction(
                            id = txId,
                            symbol = symbol,
                            date = tx.date,
                            type = txType,
                            quantity = qty,
                            rawQuantity = tx.quantity,
                            price = price,
                            totalAmount = totalAmount,
                            currency = tx.currency,
                            assetType = assetType,
                            runningShares = runningShares,
                            runningTotalCost = runningTotalCost,
                            runningAverageCost = runningAvg,
                            exchangeFrom = tx.exchangeFrom,
                            exchangeTo = tx.exchangeTo,
                        ),
                    )
                } else {
                    if (!isExchange) sellCount++
                    val grossProceeds = qty * price
                    val netProceeds = max(0.0, grossProceeds - fee)
                    val effectiveSellPrice = if (qty > 0.0) netProceeds / qty else price

                    var remainingToSell = qty
                    var matchedCost = 0.0
                    var matchedProceeds = 0.0
                    var matchedQtyTotal = 0.0

                    for (lot in openLots) {
                        if (remainingToSell <= EPSILON) break
                        if (lot.quantity <= EPSILON) continue

                        val matchedQty = min(lot.quantity, remainingToSell)
                        val buyCost = matchedQty * lot.costBasis
                        val sellProceeds = matchedQty * effectiveSellPrice
                        val lotRealizedPL = sellProceeds - buyCost
                        val lotRealizedPLPct = if (buyCost > 0.0) (lotRealizedPL / buyCost) * 100.0 else 0.0

                        closedLots.add(
                            ClosedShareLot(
                                symbol = symbol,
                                purchaseDate = lot.purchaseDate,
                                closeDate = tx.date,
                                quantity = matchedQty,
                                costBasis = lot.costBasis,
                                sellPrice = effectiveSellPrice,
                                totalCost = buyCost,
                                totalProceeds = sellProceeds,
                                realizedPL = lotRealizedPL,
                                realizedPLPercent = lotRealizedPLPct,
                                currency = tx.currency,
                                assetType = assetType,
                            ),
                        )

                        lot.quantity -= matchedQty
                        lot.totalCost = lot.quantity * lot.costBasis
                        remainingToSell -= matchedQty
                        matchedCost += buyCost
                        matchedProceeds += sellProceeds
                        matchedQtyTotal += matchedQty
                    }

                    var txRealizedPL: Double? = null
                    var txRealizedPLPct: Double? = null
                    if (matchedQtyTotal > EPSILON) {
                        txRealizedPL = matchedProceeds - matchedCost
                        txRealizedPLPct = if (matchedCost > 0.0) (txRealizedPL / matchedCost) * 100.0 else 0.0
                        totalRealizedPL += txRealizedPL
                        totalRealizedCostBasis += matchedCost
                    }

                    runningShares = max(0.0, runningShares - qty)
                    runningTotalCost = max(0.0, runningTotalCost - matchedCost)
                    if (runningShares <= EPSILON) {
                        runningShares = 0.0
                        runningTotalCost = 0.0
                    }
                    val runningAvg = if (runningShares > 0.0) runningTotalCost / runningShares else 0.0

                    processedTx.add(
                        SymbolTransaction(
                            id = txId,
                            symbol = symbol,
                            date = tx.date,
                            type = txType,
                            quantity = qty,
                            rawQuantity = tx.quantity,
                            price = price,
                            totalAmount = netProceeds,
                            currency = tx.currency,
                            assetType = assetType,
                            runningShares = runningShares,
                            runningTotalCost = runningTotalCost,
                            runningAverageCost = runningAvg,
                            realizedPL = txRealizedPL,
                            realizedPLPercent = txRealizedPLPct,
                            exchangeFrom = tx.exchangeFrom,
                            exchangeTo = tx.exchangeTo,
                        ),
                    )
                }
            }

            val remainingLots = openLots.filter { it.quantity > EPSILON }.map {
                OpenLot(
                    symbol = it.symbol,
                    purchaseDate = it.purchaseDate,
                    quantity = it.quantity,
                    costBasis = it.costBasis,
                    totalCost = it.totalCost,
                    assetType = it.assetType,
                    note = it.note,
                )
            }

            if (remainingLots.isNotEmpty()) {
                val totalShares = remainingLots.sumOf { it.quantity }
                val totalCost = remainingLots.sumOf { it.totalCost }
                val avgCost = if (totalShares > 0.0) totalCost / totalShares else 0.0
                openSummaries.add(
                    InternalOpenSummary(
                        symbol = symbol,
                        assetType = assetType,
                        currency = currency,
                        totalShares = totalShares,
                        totalCost = totalCost,
                        averageCost = avgCost,
                        lots = remainingLots,
                    ),
                )
            }

            if (closedLots.isNotEmpty()) {
                val closedShares = closedLots.sumOf { it.quantity }
                val totalCost = closedLots.sumOf { it.totalCost }
                val totalProceeds = closedLots.sumOf { it.totalProceeds }
                val realizedPL = totalProceeds - totalCost
                val realizedPLPercent = if (totalCost > 0.0) (realizedPL / totalCost) * 100.0 else 0.0
                closedSummaries.add(
                    InternalClosedSummary(
                        symbol = symbol,
                        assetType = assetType,
                        currency = currency,
                        closedShares = closedShares,
                        totalCost = totalCost,
                        totalProceeds = totalProceeds,
                        realizedPL = realizedPL,
                        realizedPLPercent = realizedPLPercent,
                        averageBuyPrice = if (closedShares > 0.0) totalCost / closedShares else 0.0,
                        averageSellPrice = if (closedShares > 0.0) totalProceeds / closedShares else 0.0,
                        lots = closedLots,
                    ),
                )
            }

            if (assetType != "provident-fund") {
                val overallRealizedPct =
                    if (totalRealizedCostBasis > 0.0) (totalRealizedPL / totalRealizedCostBasis) * 100.0 else 0.0
                transactionSummaries.add(
                    SymbolTransactionSummary(
                        symbol = symbol,
                        assetType = assetType,
                        currency = currency,
                        totalTransactions = sorted.size,
                        buyCount = buyCount,
                        sellCount = sellCount,
                        netShares = runningShares,
                        netInvested = runningTotalCost,
                        currentStatus = if (runningShares > EPSILON) "OPEN" else "CLOSED",
                        realizedPL = totalRealizedPL,
                        realizedPLPercent = overallRealizedPct,
                        firstTradeDate = sorted.first().date,
                        lastTradeDate = sorted.last().date,
                        transactions = processedTx,
                    ),
                )
            }
        }

        openSummaries.sortByDescending { it.totalCost }
        closedSummaries.sortByDescending { it.realizedPL }
        transactionSummaries.sortWith(
            compareByDescending<SymbolTransactionSummary> { it.totalTransactions }
                .thenBy { it.symbol },
        )

        return FifoProcessResult(openSummaries, closedSummaries, transactionSummaries)
    }

    fun buildLocalHoldingsResponse(
        transactions: List<LocalTransaction>,
        tabId: String = "all",
        currency: String = "THB",
        pricesMap: Map<String, PriceData> = emptyMap(),
        exchangeRate: Double = DEFAULT_FX_RATE,
        isThai: Boolean = false,
    ): PortfolioHoldingsResponse {
        val rate = if (exchangeRate > 0.0) exchangeRate else DEFAULT_FX_RATE
        val fifo = processLocalTransactionsFifo(transactions)

        val isClosedTab = tabId == "closed-position"
        val isAllTab = tabId == "all"

        val filteredOpen = when {
            isClosedTab -> emptyList()
            isAllTab -> fifo.openSummaries
            else -> fifo.openSummaries.filter { it.assetType == tabId }
        }
        val filteredClosed = when {
            isAllTab || isClosedTab -> fifo.closedSummaries
            else -> fifo.closedSummaries.filter { it.assetType == tabId }
        }

        var openInvested = 0.0
        var totalValue = 0.0

        val openPositions = filteredOpen.map { s ->
            val pd = pricesMap[s.symbol]
            val hasPrice = pd != null && pd.price > 0.0
            val liveNativePrice = if (hasPrice) pd!!.price else s.averageCost
            val priceOrigCurrency = if (hasPrice && pd!!.currency.isNotBlank()) pd.currency else s.currency

            val currentPrice = Formatters.convertCurrency(liveNativePrice, priceOrigCurrency, currency, rate)
            val totalCost = Formatters.convertCurrency(s.totalCost, s.currency, currency, rate)
            val averageCost = if (s.totalShares > 0.0) totalCost / s.totalShares else 0.0
            val holdingValue = s.totalShares * currentPrice
            val unrealizedPL = holdingValue - totalCost
            val unrealizedPLPercent = if (totalCost > 0.0) (unrealizedPL / totalCost) * 100.0 else 0.0

            openInvested += totalCost
            totalValue += holdingValue

            val lots = s.lots.map { lot ->
                val lotCost = Formatters.convertCurrency(lot.totalCost, s.currency, currency, rate)
                val lotCostBasis = if (lot.quantity > 0.0) lotCost / lot.quantity else 0.0
                val lotVal = lot.quantity * currentPrice
                val lotPL = lotVal - lotCost
                val lotPLPct = if (lotCost > 0.0) (lotPL / lotCost) * 100.0 else 0.0
                PortfolioHoldingLot(
                    purchaseDate = lot.purchaseDate,
                    quantity = lot.quantity,
                    costBasis = lotCostBasis,
                    totalCost = lotCost,
                    currentPrice = currentPrice,
                    holdingValue = lotVal,
                    unrealizedPL = lotPL,
                    unrealizedPLPercent = lotPLPct,
                    assetType = s.assetType,
                    currency = currency,
                    originalCostBasis = lot.costBasis,
                    originalCurrency = s.currency,
                    note = lot.note,
                )
            }

            PortfolioPosition(
                symbol = s.symbol,
                displaySymbol = Formatters.displaySymbol(s.symbol),
                name = pd?.name?.ifBlank { null } ?: Formatters.displaySymbol(s.symbol),
                nameTh = pd?.nameTh,
                assetType = s.assetType,
                assetTypeLabel = Formatters.assetTypeLabel(s.assetType, isThai),
                totalShares = s.totalShares,
                totalCost = totalCost,
                averageCost = averageCost,
                currentPrice = currentPrice,
                holdingValue = holdingValue,
                unrealizedPL = unrealizedPL,
                unrealizedPLPercent = unrealizedPLPercent,
                currency = currency,
                originalCurrency = s.currency,
                hasPrice = hasPrice,
                lots = lots,
            )
        }

        var closedInvested = 0.0
        var totalRealizedPL = 0.0

        val closedPositions = filteredClosed.map { c ->
            val pd = pricesMap[c.symbol]
            val totalCost = Formatters.convertCurrency(c.totalCost, c.currency, currency, rate)
            val totalProceeds = Formatters.convertCurrency(c.totalProceeds, c.currency, currency, rate)
            val realizedPL = totalProceeds - totalCost
            val realizedPLPercent = if (totalCost > 0.0) (realizedPL / totalCost) * 100.0 else 0.0

            closedInvested += totalCost
            totalRealizedPL += realizedPL

            ClosedPortfolioPosition(
                symbol = c.symbol,
                displaySymbol = Formatters.displaySymbol(c.symbol),
                name = pd?.name?.ifBlank { null } ?: Formatters.displaySymbol(c.symbol),
                nameTh = pd?.nameTh,
                assetType = c.assetType,
                assetTypeLabel = Formatters.assetTypeLabel(c.assetType, isThai),
                totalShares = 0.0,
                closedShares = c.closedShares,
                totalCost = totalCost,
                totalProceeds = totalProceeds,
                realizedPL = realizedPL,
                realizedPLPercent = realizedPLPercent,
                averageBuyPrice = if (c.closedShares > 0.0) totalCost / c.closedShares else 0.0,
                averageSellPrice = if (c.closedShares > 0.0) totalProceeds / c.closedShares else 0.0,
                currency = currency,
                originalCurrency = c.currency,
                lots = c.lots.map { l ->
                    l.copy(
                        costBasis = Formatters.convertCurrency(l.costBasis, l.currency, currency, rate),
                        sellPrice = Formatters.convertCurrency(l.sellPrice, l.currency, currency, rate),
                        totalCost = Formatters.convertCurrency(l.totalCost, l.currency, currency, rate),
                        totalProceeds = Formatters.convertCurrency(l.totalProceeds, l.currency, currency, rate),
                        realizedPL = Formatters.convertCurrency(l.realizedPL, l.currency, currency, rate),
                        currency = currency,
                    )
                },
            )
        }

        val totalInvested = openInvested + closedInvested
        val totalUnrealizedPL = totalValue - openInvested
        val totalUnrealizedPLPercent = if (openInvested > 0.0) (totalUnrealizedPL / openInvested) * 100.0 else 0.0
        val totalRealizedPLPercent = if (closedInvested > 0.0) (totalRealizedPL / closedInvested) * 100.0 else 0.0
        val totalReturn = totalUnrealizedPL + totalRealizedPL
        val totalReturnPercent = if (totalInvested > 0.0) (totalReturn / totalInvested) * 100.0 else 0.0

        return PortfolioHoldingsResponse(
            currency = currency,
            exchangeRate = rate,
            tabId = tabId,
            summary = PortfolioSummary(
                totalInvested = totalInvested,
                totalValue = totalValue,
                openInvested = openInvested,
                closedInvested = closedInvested,
                totalUnrealizedPL = totalUnrealizedPL,
                totalUnrealizedPLPercent = totalUnrealizedPLPercent,
                totalRealizedPL = totalRealizedPL,
                totalRealizedPLPercent = totalRealizedPLPercent,
                totalReturn = totalReturn,
                totalReturnPercent = totalReturnPercent,
            ),
            openPositions = openPositions,
            closedPositions = closedPositions,
            transactionSummaries = fifo.transactionSummaries,
        )
    }

    fun buildLocalAllocationResponse(
        holdings: PortfolioHoldingsResponse,
        isThai: Boolean = false,
    ): PortfolioAllocationResponse {
        val totalVal = holdings.summary.totalValue
        val byClass = holdings.openPositions.groupBy { it.assetType }
        val defaultTargets = mapOf(
            "us-stock" to 40.0,
            "thai-stock" to 25.0,
            "mutual-fund" to 15.0,
            "crypto" to 10.0,
            "bond" to 5.0,
            "provident-fund" to 5.0,
        )

        val recommendations = byClass.entries.map { (assetType, list) ->
            val value = list.sumOf { it.holdingValue }
            val actualPct = if (totalVal > 0.0) (value / totalVal) * 100.0 else 0.0
            val targetPct = defaultTargets[assetType] ?: 0.0
            val deviation = actualPct - targetPct
            val targetVal = (targetPct / 100.0) * totalVal
            val rebalAmt = targetVal - value
            val action = when {
                rebalAmt > 1.0 -> "BUY"
                rebalAmt < -1.0 -> "SELL"
                else -> "HOLD"
            }
            RebalanceRecommendation(
                assetType = assetType,
                label = Formatters.assetTypeLabel(assetType, isThai),
                currentValue = value,
                actualPercent = actualPct,
                targetPercent = targetPct,
                rebalanceAmount = rebalAmt,
                deviationPercent = deviation,
                action = action,
            )
        }.sortedByDescending { it.currentValue }

        var usdVal = 0.0
        var thbVal = 0.0
        for (pos in holdings.openPositions) {
            if (Formatters.normalizeCurrency(pos.originalCurrency) == "USD") {
                usdVal += pos.holdingValue
            } else {
                thbVal += pos.holdingValue
            }
        }

        val exposure = CurrencyExposure(
            usd = usdVal,
            thb = thbVal,
            usdPercent = if (totalVal > 0.0) (usdVal / totalVal) * 100.0 else 0.0,
            thbPercent = if (totalVal > 0.0) (thbVal / totalVal) * 100.0 else 0.0,
        )

        val concentration = holdings.openPositions.map { pos ->
            val classTotal = byClass[pos.assetType]?.sumOf { it.holdingValue } ?: 0.0
            HoldingConcentration(
                symbol = pos.symbol,
                displaySymbol = pos.displaySymbol,
                name = pos.name,
                nameTh = pos.nameTh,
                assetType = pos.assetType,
                value = pos.holdingValue,
                portfolioPercent = if (totalVal > 0.0) (pos.holdingValue / totalVal) * 100.0 else 0.0,
                classPercent = if (classTotal > 0.0) (pos.holdingValue / classTotal) * 100.0 else 0.0,
            )
        }.sortedByDescending { it.value }

        return PortfolioAllocationResponse(
            currency = holdings.currency,
            exchangeRate = holdings.exchangeRate,
            totalPortfolioValue = totalVal,
            recommendations = recommendations,
            currencyExposure = exposure,
            holdingsConcentration = concentration,
        )
    }

    fun buildLocalPerformanceResponse(
        holdings: PortfolioHoldingsResponse,
        timeframe: String = "ALL",
        isThai: Boolean = false,
    ): PortfolioPerformanceResponse {
        val openMap = holdings.openPositions.associateBy { it.symbol }
        val closedMap = holdings.closedPositions.associateBy { it.symbol }
        val allSymbols = (openMap.keys + closedMap.keys).distinct()

        val symbolPerf = allSymbols.map { sym ->
            val open = openMap[sym]
            val closed = closedMap[sym]
            val assetType = open?.assetType ?: closed?.assetType ?: "us-stock"
            val invested = (open?.totalCost ?: 0.0) + (closed?.totalCost ?: 0.0)
            val currentVal = open?.holdingValue ?: 0.0
            val unreal = open?.unrealizedPL ?: 0.0
            val real = closed?.realizedPL ?: 0.0
            val totalRet = unreal + real
            val totalRetPct = if (invested > 0.0) (totalRet / invested) * 100.0 else 0.0
            val status = when {
                open != null && closed != null -> "BOTH"
                open != null -> "OPEN"
                else -> "CLOSED"
            }
            SymbolPerformance(
                symbol = sym,
                displaySymbol = open?.displaySymbol ?: closed?.displaySymbol ?: Formatters.displaySymbol(sym),
                name = open?.name ?: closed?.name ?: sym,
                nameTh = open?.nameTh ?: closed?.nameTh,
                assetType = assetType,
                assetTypeLabel = Formatters.assetTypeLabel(assetType, isThai),
                status = status,
                investedCost = invested,
                currentValue = currentVal,
                unrealizedPL = unreal,
                realizedPL = real,
                totalReturnAmount = totalRet,
                totalReturn = totalRet,
                totalReturnPercent = totalRetPct,
                hasPrice = open?.hasPrice ?: true,
            )
        }.sortedByDescending { it.totalReturnPercent }

        val classPerf = symbolPerf.groupBy { it.assetType }.map { (type, items) ->
            val invested = items.sumOf { it.investedCost }
            val current = items.sumOf { it.currentValue }
            val unreal = items.sumOf { it.unrealizedPL }
            val real = items.sumOf { it.realizedPL }
            val totalRet = unreal + real
            val pct = if (invested > 0.0) (totalRet / invested) * 100.0 else 0.0
            AssetClassPerformance(
                assetType = type,
                label = Formatters.assetTypeLabel(type, isThai),
                investedCost = invested,
                currentValue = current,
                unrealizedPL = unreal,
                realizedPL = real,
                totalReturn = totalRet,
                totalReturnPercent = pct,
                openSymbolCount = items.count { it.status == "OPEN" || it.status == "BOTH" },
                closedSymbolCount = items.count { it.status == "CLOSED" || it.status == "BOTH" },
            )
        }.sortedByDescending { it.currentValue }

        val topGainers = symbolPerf.filter { it.totalReturnAmount > 0.0 }.take(5)
        val topLosers = symbolPerf.filter { it.totalReturnAmount < 0.0 }
            .sortedBy { it.totalReturnPercent }
            .take(5)

        return PortfolioPerformanceResponse(
            timeframe = timeframe,
            currency = holdings.currency,
            exchangeRate = holdings.exchangeRate,
            summary = holdings.summary,
            assetTypePerformance = classPerf,
            topGainers = topGainers,
            topLosers = topLosers,
            symbolPerformance = symbolPerf,
        )
    }

    fun buildLocalDividendResponse(
        transactions: List<LocalTransaction>,
        holdings: PortfolioHoldingsResponse,
        isThai: Boolean = false,
    ): PortfolioDividendResponse {
        val currency = holdings.currency
        val rate = holdings.exchangeRate
        val divTxs = transactions.filter { classifyTx(it).first == "DIVIDEND" }

        val records = divTxs.mapIndexed { idx, tx ->
            val symbol = tx.symbol.trim().uppercase(Locale.US)
            val assetType = Formatters.normalizeAssetType(tx.assetType, symbol)
            val shares = abs(tx.quantity)
            val dps = abs(tx.price)
            val gross = shares * dps
            val whtRate = WHT_RATES[assetType] ?: 0.0
            val wht = gross * whtRate
            val net = gross - wht
            val origCurr = Formatters.normalizeCurrency(tx.currency)

            DividendRecord(
                id = tx.id.ifBlank { "div-$symbol-${tx.date}-$idx" },
                symbol = symbol,
                displaySymbol = Formatters.displaySymbol(symbol),
                date = tx.date,
                assetType = assetType,
                assetTypeLabel = Formatters.assetTypeLabel(assetType, isThai),
                shares = shares,
                dividendPerShare = dps,
                grossAmount = gross,
                withholdingTax = wht,
                withholdingTaxRate = whtRate * 100.0,
                netAmount = net,
                currency = origCurr,
                convertedNetAmount = Formatters.convertCurrency(net, origCurr, currency, rate),
                convertedGrossAmount = Formatters.convertCurrency(gross, origCurr, currency, rate),
                convertedWithholdingTax = Formatters.convertCurrency(wht, origCurr, currency, rate),
            )
        }.sortedByDescending { Formatters.parseSortDate(it.date) }

        val totalGross = records.sumOf { it.convertedGrossAmount }
        val totalNet = records.sumOf { it.convertedNetAmount }
        val totalWht = records.sumOf { it.convertedWithholdingTax }
        val effectiveTax = if (totalGross > 0.0) (totalWht / totalGross) * 100.0 else 0.0

        val monthly = records.groupBy { rec ->
            val norm = Formatters.parseSortDate(rec.date)
            if (norm.length >= 7) norm.substring(0, 7) else "Unknown"
        }.map { (ym, recs) ->
            val parts = ym.split("-")
            val yr = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val mo = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val byType = recs.groupBy { it.assetType }.mapValues { (_, list) ->
                list.sumOf { it.convertedNetAmount }
            }
            MonthlyDividendSummary(
                yearMonth = ym,
                year = yr,
                month = mo,
                grossAmount = recs.sumOf { it.convertedGrossAmount },
                netAmount = recs.sumOf { it.convertedNetAmount },
                withholdingTax = recs.sumOf { it.convertedWithholdingTax },
                byAssetType = byType,
                recordCount = recs.size,
            )
        }.sortedBy { it.yearMonth }

        val assetSummaries = records.groupBy { it.assetType }.map { (type, recs) ->
            val net = recs.sumOf { it.convertedNetAmount }
            AssetTypeDividendSummary(
                assetType = type,
                assetTypeLabel = Formatters.assetTypeLabel(type, isThai),
                totalGrossDividends = recs.sumOf { it.convertedGrossAmount },
                totalNetDividends = net,
                totalWithholdingTax = recs.sumOf { it.convertedWithholdingTax },
                percentageOfTotal = if (totalNet > 0.0) (net / totalNet) * 100.0 else 0.0,
                symbolCount = recs.map { it.symbol }.distinct().size,
                recordCount = recs.size,
            )
        }.sortedByDescending { it.totalNetDividends }

        val openBySymbol = holdings.openPositions.associateBy { it.symbol }
        val symbolSummaries = records.groupBy { it.symbol }.map { (sym, recs) ->
            val pos = openBySymbol[sym]
            val net = recs.sumOf { it.convertedNetAmount }
            val trailingDps = recs.sumOf { it.dividendPerShare }
            val projected = if (pos != null && pos.totalShares > 0.0) net else 0.0
            val currentYield = if (pos != null && pos.holdingValue > 0.0) (projected / pos.holdingValue) * 100.0 else 0.0
            val yoc = if (pos != null && pos.totalCost > 0.0) (projected / pos.totalCost) * 100.0 else 0.0
            SymbolDividendSummary(
                symbol = sym,
                displaySymbol = Formatters.displaySymbol(sym),
                name = pos?.name ?: sym,
                nameTh = pos?.nameTh,
                assetType = recs.first().assetType,
                assetTypeLabel = recs.first().assetTypeLabel,
                currency = currency,
                convertedNetDividends = net,
                trailingAnnualDPS = trailingDps,
                currentYieldPercent = currentYield,
                yieldOnCostPercent = yoc,
                projectedAnnualIncome = projected,
            )
        }.sortedByDescending { it.convertedNetDividends }

        val projectedAnnual = symbolSummaries.sumOf { it.projectedAnnualIncome }
        val portYield = if (holdings.summary.totalValue > 0.0) (projectedAnnual / holdings.summary.totalValue) * 100.0 else 0.0
        val portYoc = if (holdings.summary.openInvested > 0.0) (projectedAnnual / holdings.summary.openInvested) * 100.0 else 0.0

        return PortfolioDividendResponse(
            currency = currency,
            exchangeRate = rate,
            totalGrossDividends = totalGross,
            totalNetDividends = totalNet,
            totalWithholdingTax = totalWht,
            effectiveTaxRate = effectiveTax,
            projectedAnnualDividends = projectedAnnual,
            portfolioDividendYield = portYield,
            portfolioYieldOnCost = portYoc,
            monthlyDividends = monthly,
            assetTypeSummaries = assetSummaries,
            symbolSummaries = symbolSummaries,
            records = records,
        )
    }
}
