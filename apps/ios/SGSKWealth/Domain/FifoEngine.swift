import Foundation

public enum FifoEngine {
    private static let epsilon: Double = 1e-7
    private static let defaultFxRate: Double = 34.5

    private static let whtRates: [String: Double] = [
        "thai-stock": 0.10,
        "mutual-fund": 0.10,
        "us-stock": 0.15,
        "bond": 0.15,
    ]

    public static let sampleTransactions: [LocalTransaction] = [
        LocalTransaction(
            id: "sample-aapl-1",
            symbol: "AAPL",
            date: "2025-01-15",
            quantity: 10,
            price: 185,
            currency: "USD",
            assetType: "us-stock",
            txType: "BUY",
            fee: 2.5,
            note: "Core US tech allocation"
        ),
        LocalTransaction(
            id: "sample-nvda-1",
            symbol: "NVDA",
            date: "2025-03-10",
            quantity: 8,
            price: 118,
            currency: "USD",
            assetType: "us-stock",
            txType: "BUY",
            fee: 2.0
        ),
        LocalTransaction(
            id: "sample-ptt-1",
            symbol: "PTT.BK",
            date: "2025-02-05",
            quantity: 500,
            price: 32.5,
            currency: "THB",
            assetType: "thai-stock",
            txType: "BUY",
            fee: 26
        ),
        LocalTransaction(
            id: "sample-btc-1",
            symbol: "BTC.CRYPTO",
            date: "2025-04-01",
            quantity: 0.025,
            price: 2_950_000,
            currency: "THB",
            assetType: "crypto",
            txType: "BUY",
            fee: 185
        ),
        LocalTransaction(
            id: "sample-msft-1",
            symbol: "MSFT",
            date: "2024-09-01",
            quantity: 5,
            price: 410,
            currency: "USD",
            assetType: "us-stock",
            txType: "BUY",
            fee: 2
        ),
        LocalTransaction(
            id: "sample-msft-2",
            symbol: "MSFT",
            date: "2025-02-20",
            quantity: -5,
            price: 448,
            currency: "USD",
            assetType: "us-stock",
            txType: "SELL",
            fee: 2
        ),
        LocalTransaction(
            id: "sample-ptt-div",
            symbol: "PTT.BK",
            date: "2025-04-25",
            quantity: 500,
            price: 1.3,
            currency: "THB",
            assetType: "thai-stock",
            txType: "DIVIDEND"
        ),
        LocalTransaction(
            id: "sample-aapl-div",
            symbol: "AAPL",
            date: "2025-05-15",
            quantity: 10,
            price: 0.26,
            currency: "USD",
            assetType: "us-stock",
            txType: "DIVIDEND"
        ),
    ]

    public struct InternalShareLot: Sendable {
        public let symbol: String
        public let purchaseDate: String
        public var quantity: Double
        public let costBasis: Double
        public var totalCost: Double
        public let assetType: String
        public let note: String?
    }

    public struct InternalOpenSummary: Sendable {
        public let symbol: String
        public let assetType: String
        public let currency: String
        public let totalShares: Double
        public let totalCost: Double
        public let averageCost: Double
        public let lots: [InternalShareLot]
        public let employeeContribution: Double?
        public let employeeEarnings: Double?
        public let employerMatching: Double?
        public let employerEarnings: Double?
        public let pvdFundName: String?
    }

    public struct InternalClosedSummary: Sendable {
        public let symbol: String
        public let assetType: String
        public let currency: String
        public let closedShares: Double
        public let totalCost: Double
        public let totalProceeds: Double
        public let realizedPL: Double
        public let realizedPLPercent: Double
        public let averageBuyPrice: Double
        public let averageSellPrice: Double
        public let lots: [ClosedShareLot]
    }

    public struct FifoResult: Sendable {
        public let openSummaries: [InternalOpenSummary]
        public let closedSummaries: [InternalClosedSummary]
        public let transactionSummaries: [SymbolTransactionSummary]
    }

    public static func parseSortDate(_ dateStr: String) -> String {
        let s = dateStr.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !s.isEmpty else { return "" }

        let formats = ["yyyy-MM-dd", "yyyy/MM/dd", "dd/MM/yyyy", "dd.MM.yyyy", "MM/dd/yyyy"]
        let parser = DateFormatter()
        parser.locale = Locale(identifier: "en_US_POSIX")
        parser.timeZone = TimeZone(secondsFromGMT: 0)

        let out = DateFormatter()
        out.locale = Locale(identifier: "en_US_POSIX")
        out.timeZone = TimeZone(secondsFromGMT: 0)
        out.dateFormat = "yyyy-MM-dd"

        for fmt in formats {
            parser.dateFormat = fmt
            if let d = parser.date(from: s) {
                return out.string(from: d)
            }
        }
        return s
    }

    private static func isInflowTx(_ tx: LocalTransaction) -> Bool {
        let tt = (tx.txType ?? "").uppercased()
        if tt.contains("DIVIDEND") || tt == "DIV" { return false }
        if (tx.exchangeTo != nil && !(tx.exchangeTo?.isEmpty ?? true))
            || tt.contains("SELL") || tt.contains("OUT") || tt.contains("EX-OUT") || tt.contains("SW-OUT") {
            return false
        }
        if (tx.exchangeFrom != nil && !(tx.exchangeFrom?.isEmpty ?? true))
            || tt.contains("BUY") || tt.contains("IN") || tt.contains("EX-IN") || tt.contains("SW-IN") {
            return true
        }
        return tx.quantity >= 0
    }

    private static func classifyTx(_ tx: LocalTransaction) -> (type: String, isExchange: Bool) {
        let tt = (tx.txType ?? "").uppercased()
        if tt.contains("DIVIDEND") || tt == "DIV" || tt.contains("INCOME") || tt.contains("DISTRIBUTION") {
            return ("DIVIDEND", false)
        }
        let outKeywords = ["EXCHANGE_OUT", "EXCHANGE OUT", "EXCHNAGE OUT", "SWITCH_OUT", "SWITCH OUT", "EX-OUT", "SW-OUT"]
        if (tx.exchangeTo != nil && !(tx.exchangeTo?.isEmpty ?? true)) || outKeywords.contains(where: { tt.contains($0) }) {
            return ("EXCHANGE_OUT", true)
        }
        let inKeywords = ["EXCHANGE_IN", "EXCHANGE IN", "EXCHNAGE IN", "SWITCH_IN", "SWITCH IN", "EX-IN", "SW-IN"]
        if (tx.exchangeFrom != nil && !(tx.exchangeFrom?.isEmpty ?? true)) || inKeywords.contains(where: { tt.contains($0) }) {
            return ("EXCHANGE_IN", true)
        }
        if tt.contains("SELL") || tx.quantity < 0 {
            return ("SELL", false)
        }
        return ("BUY", false)
    }

    public static func processTransactions(_ transactions: [LocalTransaction]) -> FifoResult {
        var bySymbol: [String: [LocalTransaction]] = [:]
        for tx in transactions {
            let key = tx.symbol.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            guard !key.isEmpty else { continue }
            var copy = tx
            copy.symbol = key
            bySymbol[key, default: []].append(copy)
        }

        var openSummaries: [InternalOpenSummary] = []
        var closedSummaries: [InternalClosedSummary] = []
        var transactionSummaries: [SymbolTransactionSummary] = []

        for (symbol, list) in bySymbol {
            let sorted = list.sorted { a, b in
                let d1 = parseSortDate(a.date)
                let d2 = parseSortDate(b.date)
                if d1 != d2 { return d1 < d2 }
                return (isInflowTx(a) ? 0 : 1) < (isInflowTx(b) ? 0 : 1)
            }
            guard let first = sorted.first else { continue }

            let currency = first.currency.isEmpty ? "USD" : first.currency
            let assetType = SgskFormatters.inferAssetType(first.assetType, symbol: symbol)

            var openLots: [InternalShareLot] = []
            var closedLots: [ClosedShareLot] = []
            var processedTx: [SymbolTransaction] = []

            var runningShares: Double = 0
            var runningTotalCost: Double = 0
            var totalBuyShares: Double = 0
            var totalSellShares: Double = 0
            var totalBuyAmount: Double = 0
            var totalSellAmount: Double = 0
            var buyCount = 0
            var sellCount = 0
            var exchangeCount = 0
            var totalRealizedPL: Double = 0
            var totalRealizedCostBasis: Double = 0

            for (idx, tx) in sorted.enumerated() {
                let qty = abs(tx.quantity)
                let price = tx.price
                let fee = tx.fee ?? 0
                let txId = tx.id.isEmpty ? "\(symbol)-\(tx.date)-\(idx + 1)" : tx.id
                let classified = classifyTx(tx)
                if classified.isExchange { exchangeCount += 1 }

                if classified.type == "DIVIDEND" {
                    let runningAvg = runningShares > 0 ? runningTotalCost / runningShares : 0
                    processedTx.append(
                        SymbolTransaction(
                            id: txId,
                            symbol: symbol,
                            date: tx.date,
                            type: "DIVIDEND",
                            quantity: qty,
                            rawQuantity: tx.quantity,
                            price: price,
                            totalAmount: qty * price,
                            currency: tx.currency,
                            assetType: tx.assetType,
                            runningShares: runningShares,
                            runningTotalCost: runningTotalCost,
                            runningAverageCost: runningAvg,
                            realizedPL: nil,
                            realizedPLPercent: nil,
                            exchangeFrom: tx.exchangeFrom,
                            exchangeTo: tx.exchangeTo
                        )
                    )
                    continue
                }

                if classified.type == "BUY" || classified.type == "EXCHANGE_IN" {
                    if !classified.isExchange { buyCount += 1 }
                    let totalAmount = qty * price + fee
                    let lotCostBasis = qty > 0 ? totalAmount / qty : price
                    totalBuyShares += qty
                    totalBuyAmount += totalAmount
                    runningShares += qty
                    runningTotalCost += totalAmount
                    let runningAvg = runningShares > 0 ? runningTotalCost / runningShares : 0

                    openLots.append(
                        InternalShareLot(
                            symbol: symbol,
                            purchaseDate: tx.date,
                            quantity: qty,
                            costBasis: lotCostBasis,
                            totalCost: totalAmount,
                            assetType: assetType,
                            note: tx.note
                        )
                    )

                    processedTx.append(
                        SymbolTransaction(
                            id: txId,
                            symbol: symbol,
                            date: tx.date,
                            type: classified.type,
                            quantity: qty,
                            rawQuantity: tx.quantity,
                            price: price,
                            totalAmount: totalAmount,
                            currency: tx.currency,
                            assetType: assetType,
                            runningShares: runningShares,
                            runningTotalCost: runningTotalCost,
                            runningAverageCost: runningAvg,
                            realizedPL: nil,
                            realizedPLPercent: nil,
                            exchangeFrom: tx.exchangeFrom,
                            exchangeTo: tx.exchangeTo
                        )
                    )
                } else {
                    if !classified.isExchange { sellCount += 1 }
                    let grossProceeds = qty * price
                    let netProceeds = max(0, grossProceeds - fee)
                    let effectiveSellPrice = qty > 0 ? netProceeds / qty : price
                    totalSellShares += qty
                    totalSellAmount += netProceeds

                    var remainingToSell = qty
                    var matchedCost: Double = 0
                    var matchedProceeds: Double = 0
                    var matchedQtyTotal: Double = 0

                    for lotIndex in openLots.indices {
                        if remainingToSell <= epsilon { break }
                        if openLots[lotIndex].quantity <= epsilon { continue }

                        let matchedQty = min(openLots[lotIndex].quantity, remainingToSell)
                        let buyCost = matchedQty * openLots[lotIndex].costBasis
                        let sellProceeds = matchedQty * effectiveSellPrice
                        let lotRealizedPL = sellProceeds - buyCost
                        let lotRealizedPLPct = buyCost > 0 ? (lotRealizedPL / buyCost) * 100 : 0

                        closedLots.append(
                            ClosedShareLot(
                                symbol: symbol,
                                purchaseDate: openLots[lotIndex].purchaseDate,
                                closeDate: tx.date,
                                quantity: matchedQty,
                                costBasis: openLots[lotIndex].costBasis,
                                sellPrice: effectiveSellPrice,
                                totalCost: buyCost,
                                totalProceeds: sellProceeds,
                                realizedPL: lotRealizedPL,
                                realizedPLPercent: lotRealizedPLPct,
                                currency: tx.currency,
                                assetType: assetType
                            )
                        )

                        openLots[lotIndex].quantity -= matchedQty
                        openLots[lotIndex].totalCost = openLots[lotIndex].quantity * openLots[lotIndex].costBasis
                        remainingToSell -= matchedQty
                        matchedCost += buyCost
                        matchedProceeds += sellProceeds
                        matchedQtyTotal += matchedQty
                    }

                    var txRealizedPL: Double?
                    var txRealizedPLPct: Double?
                    if matchedQtyTotal > epsilon {
                        let pl = matchedProceeds - matchedCost
                        txRealizedPL = pl
                        txRealizedPLPct = matchedCost > 0 ? (pl / matchedCost) * 100 : 0
                        totalRealizedPL += pl
                        totalRealizedCostBasis += matchedCost
                    }

                    runningShares = max(0, runningShares - qty)
                    runningTotalCost = max(0, runningTotalCost - matchedCost)
                    if runningShares <= epsilon {
                        runningShares = 0
                        runningTotalCost = 0
                    }
                    let runningAvg = runningShares > 0 ? runningTotalCost / runningShares : 0

                    processedTx.append(
                        SymbolTransaction(
                            id: txId,
                            symbol: symbol,
                            date: tx.date,
                            type: classified.type,
                            quantity: qty,
                            rawQuantity: tx.quantity,
                            price: price,
                            totalAmount: netProceeds,
                            currency: tx.currency,
                            assetType: assetType,
                            runningShares: runningShares,
                            runningTotalCost: runningTotalCost,
                            runningAverageCost: runningAvg,
                            realizedPL: txRealizedPL,
                            realizedPLPercent: txRealizedPLPct,
                            exchangeFrom: tx.exchangeFrom,
                            exchangeTo: tx.exchangeTo
                        )
                    )
                }
            }

            let remainingLots = openLots.filter { $0.quantity > epsilon }
            if !remainingLots.isEmpty {
                let totalShares = remainingLots.reduce(0) { $0 + $1.quantity }
                let totalCost = remainingLots.reduce(0) { $0 + $1.totalCost }
                let avgCost = totalShares > 0 ? totalCost / totalShares : 0

                let empContrib = sorted.reduce(0) { $0 + ($1.employeeContribution ?? 0) }
                let empEarnings = sorted.reduce(0) { $0 + ($1.employeeEarnings ?? 0) }
                let emprMatch = sorted.reduce(0) { $0 + ($1.employerMatching ?? 0) }
                let emprEarnings = sorted.reduce(0) { $0 + ($1.employerEarnings ?? 0) }
                let pvdFundName = sorted.first(where: { $0.pvdFundName != nil })?.pvdFundName

                openSummaries.append(
                    InternalOpenSummary(
                        symbol: symbol,
                        assetType: assetType,
                        currency: currency,
                        totalShares: totalShares,
                        totalCost: totalCost,
                        averageCost: avgCost,
                        lots: remainingLots,
                        employeeContribution: empContrib > 0 ? empContrib : nil,
                        employeeEarnings: empEarnings != 0 ? empEarnings : nil,
                        employerMatching: emprMatch > 0 ? emprMatch : nil,
                        employerEarnings: emprEarnings != 0 ? emprEarnings : nil,
                        pvdFundName: pvdFundName
                    )
                )
            }

            if !closedLots.isEmpty {
                let closedShares = closedLots.reduce(0) { $0 + $1.quantity }
                let totalCost = closedLots.reduce(0) { $0 + $1.totalCost }
                let totalProceeds = closedLots.reduce(0) { $0 + $1.totalProceeds }
                let realizedPL = totalProceeds - totalCost
                let realizedPLPercent = totalCost > 0 ? (realizedPL / totalCost) * 100 : 0

                closedSummaries.append(
                    InternalClosedSummary(
                        symbol: symbol,
                        assetType: assetType,
                        currency: currency,
                        closedShares: closedShares,
                        totalCost: totalCost,
                        totalProceeds: totalProceeds,
                        realizedPL: realizedPL,
                        realizedPLPercent: realizedPLPercent,
                        averageBuyPrice: closedShares > 0 ? totalCost / closedShares : 0,
                        averageSellPrice: closedShares > 0 ? totalProceeds / closedShares : 0,
                        lots: closedLots
                    )
                )
            }

            if assetType != "provident-fund" {
                let avgBuy = totalBuyShares > 0 ? totalBuyAmount / totalBuyShares : 0
                let avgSell = totalSellShares > 0 ? totalSellAmount / totalSellShares : 0
                let overallRealizedPct = totalRealizedCostBasis > 0 ? (totalRealizedPL / totalRealizedCostBasis) * 100 : 0

                transactionSummaries.append(
                    SymbolTransactionSummary(
                        symbol: symbol,
                        assetType: assetType,
                        currency: currency,
                        totalTransactions: sorted.count,
                        buyCount: buyCount,
                        sellCount: sellCount,
                        exchangeCount: exchangeCount,
                        totalBuyShares: totalBuyShares,
                        totalSellShares: totalSellShares,
                        totalBuyAmount: totalBuyAmount,
                        totalSellAmount: totalSellAmount,
                        averageBuyPrice: avgBuy,
                        averageSellPrice: avgSell,
                        netShares: runningShares,
                        netInvested: runningTotalCost,
                        currentStatus: runningShares > epsilon ? "OPEN" : "CLOSED",
                        realizedPL: totalRealizedPL,
                        realizedPLPercent: overallRealizedPct,
                        firstTradeDate: sorted.first?.date ?? "",
                        lastTradeDate: sorted.last?.date ?? "",
                        transactions: processedTx
                    )
                )
            }
        }

        openSummaries.sort { $0.totalCost > $1.totalCost }
        closedSummaries.sort { $0.realizedPL > $1.realizedPL }
        transactionSummaries.sort {
            if $0.totalTransactions != $1.totalTransactions {
                return $0.totalTransactions > $1.totalTransactions
            }
            return $0.symbol < $1.symbol
        }

        return FifoResult(
            openSummaries: openSummaries,
            closedSummaries: closedSummaries,
            transactionSummaries: transactionSummaries
        )
    }

    public static func buildHoldingsResponse(
        transactions: [LocalTransaction],
        currency: AppCurrency = .thb,
        pricesMap: [String: PriceData] = [:],
        exchangeRate: Double = 34.5,
        lang: AppLanguage = .en
    ) -> PortfolioHoldingsResponse {
        let rate = exchangeRate > 0 ? exchangeRate : defaultFxRate
        let fifo = processTransactions(transactions)
        let targetCurr = currency.rawValue

        var openInvested: Double = 0
        var totalValue: Double = 0

        let openPositions: [PortfolioPosition] = fifo.openSummaries.map { s in
            let pd = pricesMap[s.symbol]
            let hasPrice = (pd?.price ?? 0) > 0
            let liveNativePrice = hasPrice ? (pd?.price ?? s.averageCost) : s.averageCost
            let priceOrigCurrency = hasPrice ? (pd?.currency ?? s.currency) : s.currency

            let currentPrice = SgskFormatters.convertCurrency(liveNativePrice, from: priceOrigCurrency, to: targetCurr, exchangeRate: rate)
            let totalCost = SgskFormatters.convertCurrency(s.totalCost, from: s.currency, to: targetCurr, exchangeRate: rate)
            let averageCost = s.totalShares > 0 ? totalCost / s.totalShares : 0
            let holdingValue = s.totalShares * currentPrice
            let unrealizedPL = holdingValue - totalCost
            let unrealizedPLPercent = totalCost > 0 ? (unrealizedPL / totalCost) * 100 : 0

            openInvested += totalCost
            totalValue += holdingValue

            let lots: [PortfolioHoldingLot] = s.lots.map { lot in
                let lotCost = SgskFormatters.convertCurrency(lot.totalCost, from: s.currency, to: targetCurr, exchangeRate: rate)
                let lotCostBasis = lot.quantity > 0 ? lotCost / lot.quantity : 0
                let lotVal = lot.quantity * currentPrice
                let lotPL = lotVal - lotCost
                let lotPLPct = lotCost > 0 ? (lotPL / lotCost) * 100 : 0
                return PortfolioHoldingLot(
                    purchaseDate: lot.purchaseDate,
                    quantity: lot.quantity,
                    costBasis: lotCostBasis,
                    totalCost: lotCost,
                    currentPrice: currentPrice,
                    holdingValue: lotVal,
                    unrealizedPL: lotPL,
                    unrealizedPLPercent: lotPLPct,
                    assetType: s.assetType,
                    currency: targetCurr,
                    originalCostBasis: lot.costBasis,
                    originalCurrency: s.currency,
                    note: lot.note
                )
            }

            return PortfolioPosition(
                symbol: s.symbol,
                displaySymbol: SgskFormatters.displaySymbol(s.symbol),
                name: (pd?.name.flatMap { $0.isEmpty ? nil : $0 }) ?? SgskFormatters.displaySymbol(s.symbol),
                nameTh: pd?.nameTh,
                assetType: s.assetType,
                assetTypeLabel: SgskFormatters.assetTypeLabel(s.assetType, lang: lang),
                totalShares: s.totalShares,
                totalCost: totalCost,
                averageCost: averageCost,
                currentPrice: currentPrice,
                holdingValue: holdingValue,
                unrealizedPL: unrealizedPL,
                unrealizedPLPercent: unrealizedPLPercent,
                currency: targetCurr,
                originalCurrency: s.currency,
                hasPrice: hasPrice,
                lots: lots,
                employeeContribution: s.employeeContribution,
                employeeEarnings: s.employeeEarnings,
                employerMatching: s.employerMatching,
                employerEarnings: s.employerEarnings,
                pvdFundName: s.pvdFundName
            )
        }

        var closedInvested: Double = 0
        var totalRealizedPL: Double = 0

        let closedPositions: [ClosedPortfolioPosition] = fifo.closedSummaries.map { c in
            let pd = pricesMap[c.symbol]
            let totalCost = SgskFormatters.convertCurrency(c.totalCost, from: c.currency, to: targetCurr, exchangeRate: rate)
            let totalProceeds = SgskFormatters.convertCurrency(c.totalProceeds, from: c.currency, to: targetCurr, exchangeRate: rate)
            let realizedPL = totalProceeds - totalCost
            let realizedPLPercent = totalCost > 0 ? (realizedPL / totalCost) * 100 : 0

            closedInvested += totalCost
            totalRealizedPL += realizedPL

            let convertedLots = c.lots.map { l in
                ClosedShareLot(
                    symbol: l.symbol,
                    purchaseDate: l.purchaseDate,
                    closeDate: l.closeDate,
                    quantity: l.quantity,
                    costBasis: SgskFormatters.convertCurrency(l.costBasis, from: l.currency, to: targetCurr, exchangeRate: rate),
                    sellPrice: SgskFormatters.convertCurrency(l.sellPrice, from: l.currency, to: targetCurr, exchangeRate: rate),
                    totalCost: SgskFormatters.convertCurrency(l.totalCost, from: l.currency, to: targetCurr, exchangeRate: rate),
                    totalProceeds: SgskFormatters.convertCurrency(l.totalProceeds, from: l.currency, to: targetCurr, exchangeRate: rate),
                    realizedPL: SgskFormatters.convertCurrency(l.realizedPL, from: l.currency, to: targetCurr, exchangeRate: rate),
                    realizedPLPercent: l.realizedPLPercent,
                    currency: targetCurr,
                    assetType: l.assetType
                )
            }

            return ClosedPortfolioPosition(
                symbol: c.symbol,
                displaySymbol: SgskFormatters.displaySymbol(c.symbol),
                name: (pd?.name.flatMap { $0.isEmpty ? nil : $0 }) ?? SgskFormatters.displaySymbol(c.symbol),
                nameTh: pd?.nameTh,
                assetType: c.assetType,
                assetTypeLabel: SgskFormatters.assetTypeLabel(c.assetType, lang: lang),
                totalShares: 0,
                closedShares: c.closedShares,
                totalCost: totalCost,
                totalProceeds: totalProceeds,
                realizedPL: realizedPL,
                realizedPLPercent: realizedPLPercent,
                averageBuyPrice: c.closedShares > 0 ? totalCost / c.closedShares : 0,
                averageSellPrice: c.closedShares > 0 ? totalProceeds / c.closedShares : 0,
                currency: targetCurr,
                originalCurrency: c.currency,
                lots: convertedLots
            )
        }

        let totalInvested = openInvested + closedInvested
        let totalUnrealizedPL = totalValue - openInvested
        let totalUnrealizedPLPercent = openInvested > 0 ? (totalUnrealizedPL / openInvested) * 100 : 0
        let totalRealizedPLPercent = closedInvested > 0 ? (totalRealizedPL / closedInvested) * 100 : 0
        let totalReturn = totalUnrealizedPL + totalRealizedPL
        let totalReturnPercent = totalInvested > 0 ? (totalReturn / totalInvested) * 100 : 0

        let summary = PortfolioSummary(
            totalInvested: totalInvested,
            totalValue: totalValue,
            openInvested: openInvested,
            closedInvested: closedInvested,
            totalUnrealizedPL: totalUnrealizedPL,
            totalUnrealizedPLPercent: totalUnrealizedPLPercent,
            totalRealizedPL: totalRealizedPL,
            totalRealizedPLPercent: totalRealizedPLPercent,
            totalReturn: totalReturn,
            totalReturnPercent: totalReturnPercent
        )

        return PortfolioHoldingsResponse(
            currency: targetCurr,
            exchangeRate: rate,
            tabId: "all",
            summary: summary,
            openPositions: openPositions,
            closedPositions: closedPositions,
            transactionSummaries: fifo.transactionSummaries,
            error: nil
        )
    }

    public static func buildDividendsResponse(
        transactions: [LocalTransaction],
        holdings: PortfolioHoldingsResponse,
        currency: AppCurrency = .thb,
        exchangeRate: Double = 34.5,
        lang: AppLanguage = .en
    ) -> PortfolioDividendResponse {
        let rate = exchangeRate > 0 ? exchangeRate : defaultFxRate
        let targetCurr = currency.rawValue
        let divTxs = transactions.filter { classifyTx($0).type == "DIVIDEND" }

        var records: [DividendRecord] = []
        var totalGross: Double = 0
        var totalNet: Double = 0
        var totalWht: Double = 0

        var monthlyMap: [String: (year: Int, month: Int, gross: Double, net: Double, wht: Double, byAsset: [String: Double], count: Int)] = [:]
        var assetMap: [String: (gross: Double, net: Double, wht: Double, symbols: Set<String>, count: Int)] = [:]
        var symbolMap: [String: (gross: Double, net: Double, wht: Double, convGross: Double, convNet: Double, convWht: Double, count: Int, firstDate: String, lastDate: String, assetType: String, currency: String)] = [:]

        for (idx, tx) in divTxs.enumerated() {
            let symbol = tx.symbol.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            let assetType = SgskFormatters.inferAssetType(tx.assetType, symbol: symbol)
            let shares = abs(tx.quantity)
            let dps = tx.price
            let gross = shares * dps
            let whtRate = whtRates[assetType] ?? 0.10
            let wht = gross * whtRate
            let net = gross - wht

            let convGross = SgskFormatters.convertCurrency(gross, from: tx.currency, to: targetCurr, exchangeRate: rate)
            let convWht = SgskFormatters.convertCurrency(wht, from: tx.currency, to: targetCurr, exchangeRate: rate)
            let convNet = SgskFormatters.convertCurrency(net, from: tx.currency, to: targetCurr, exchangeRate: rate)

            totalGross += convGross
            totalWht += convWht
            totalNet += convNet

            let normDate = parseSortDate(tx.date)
            let parts = normDate.split(separator: "-")
            let year = Int(parts.first ?? "2025") ?? 2025
            let month = parts.count > 1 ? (Int(parts[1]) ?? 1) : 1
            let ym = String(format: "%04d-%02d", year, month)

            records.append(
                DividendRecord(
                    id: tx.id.isEmpty ? "div-\(symbol)-\(idx)" : tx.id,
                    symbol: symbol,
                    displaySymbol: SgskFormatters.displaySymbol(symbol),
                    date: normDate,
                    recordDate: nil,
                    assetType: assetType,
                    assetTypeLabel: SgskFormatters.assetTypeLabel(assetType, lang: lang),
                    shares: shares,
                    dividendPerShare: dps,
                    grossAmount: gross,
                    withholdingTax: wht,
                    withholdingTaxRate: whtRate * 100,
                    netAmount: net,
                    currency: tx.currency,
                    convertedNetAmount: convNet,
                    convertedGrossAmount: convGross,
                    convertedWithholdingTax: convWht
                )
            )

            var mEntry = monthlyMap[ym] ?? (year, month, 0, 0, 0, [:], 0)
            mEntry.gross += convGross
            mEntry.net += convNet
            mEntry.wht += convWht
            mEntry.byAsset[assetType, default: 0] += convNet
            mEntry.count += 1
            monthlyMap[ym] = mEntry

            var aEntry = assetMap[assetType] ?? (0, 0, 0, [], 0)
            aEntry.gross += convGross
            aEntry.net += convNet
            aEntry.wht += convWht
            aEntry.symbols.insert(symbol)
            aEntry.count += 1
            assetMap[assetType] = aEntry

            var sEntry = symbolMap[symbol] ?? (0, 0, 0, 0, 0, 0, 0, normDate, normDate, assetType, tx.currency)
            sEntry.gross += gross
            sEntry.net += net
            sEntry.wht += wht
            sEntry.convGross += convGross
            sEntry.convNet += convNet
            sEntry.convWht += convWht
            sEntry.count += 1
            if normDate < sEntry.firstDate { sEntry.firstDate = normDate }
            if normDate > sEntry.lastDate { sEntry.lastDate = normDate }
            symbolMap[symbol] = sEntry
        }

        let monthlySummaries = monthlyMap.map { (ym, v) in
            MonthlyDividendSummary(
                yearMonth: ym,
                year: v.year,
                month: v.month,
                grossAmount: v.gross,
                netAmount: v.net,
                withholdingTax: v.wht,
                byAssetType: v.byAsset,
                recordCount: v.count
            )
        }.sorted { $0.yearMonth < $1.yearMonth }

        let years = Set(monthlySummaries.map(\.year)).sorted()
        let annualSummaries = years.map { yr -> AnnualDividendSummary in
            let months = monthlySummaries.filter { $0.year == yr }
            var byAsset: [String: Double] = [:]
            for m in months {
                for (k, v) in m.byAssetType { byAsset[k, default: 0] += v }
            }
            return AnnualDividendSummary(
                year: yr,
                grossAmount: months.reduce(0) { $0 + $1.grossAmount },
                netAmount: months.reduce(0) { $0 + $1.netAmount },
                withholdingTax: months.reduce(0) { $0 + $1.withholdingTax },
                byAssetType: byAsset,
                recordCount: months.reduce(0) { $0 + $1.recordCount },
                monthlyBreakdown: months
            )
        }

        let assetTypeSummaries = assetMap.map { (assetType, v) in
            AssetTypeDividendSummary(
                assetType: assetType,
                assetTypeLabel: SgskFormatters.assetTypeLabel(assetType, lang: lang),
                totalGrossDividends: v.gross,
                totalNetDividends: v.net,
                totalWithholdingTax: v.wht,
                percentageOfTotal: totalNet > 0 ? (v.net / totalNet) * 100 : 0,
                symbolCount: v.symbols.count,
                recordCount: v.count,
                totalCostBasis: nil,
                currentValue: nil,
                projectedAnnualDividends: nil,
                yieldOnCostPercent: nil,
                currentYieldPercent: nil
            )
        }.sorted { $0.totalNetDividends > $1.totalNetDividends }

        let openBySymbol = Dictionary(uniqueKeysWithValues: holdings.openPositions.map { ($0.symbol, $0) })
        let symbolSummaries = symbolMap.map { (sym, v) -> SymbolDividendSummary in
            let pos = openBySymbol[sym]
            let currentVal = pos?.holdingValue ?? 0
            let currentCost = pos?.totalCost ?? 0
            let currentShares = pos?.totalShares ?? 0
            let yieldPct = currentVal > 0 ? (v.convNet / currentVal) * 100 : 0
            let yocPct = currentCost > 0 ? (v.convNet / currentCost) * 100 : 0
            return SymbolDividendSummary(
                symbol: sym,
                displaySymbol: SgskFormatters.displaySymbol(sym),
                name: pos?.name ?? sym,
                nameTh: pos?.nameTh,
                assetType: v.assetType,
                assetTypeLabel: SgskFormatters.assetTypeLabel(v.assetType, lang: lang),
                currency: v.currency,
                totalGrossDividends: v.gross,
                totalNetDividends: v.net,
                totalWithholdingTax: v.wht,
                convertedNetDividends: v.convNet,
                convertedGrossDividends: v.convGross,
                convertedWithholdingTax: v.convWht,
                dividendCount: v.count,
                firstDividendDate: v.firstDate,
                lastDividendDate: v.lastDate,
                currentShares: currentShares,
                currentCostBasis: currentCost,
                currentValue: currentVal,
                trailingAnnualDPS: currentShares > 0 ? v.net / currentShares : 0,
                currentYieldPercent: yieldPct,
                yieldOnCostPercent: yocPct,
                projectedAnnualIncome: v.convNet,
                recentDistributions: nil
            )
        }.sorted { $0.convertedNetDividends > $1.convertedNetDividends }

        let effTax = totalGross > 0 ? (totalWht / totalGross) * 100 : 0
        let portYield = holdings.summary.totalValue > 0 ? (totalNet / holdings.summary.totalValue) * 100 : 0
        let portYoc = holdings.summary.openInvested > 0 ? (totalNet / holdings.summary.openInvested) * 100 : 0

        return PortfolioDividendResponse(
            currency: targetCurr,
            exchangeRate: rate,
            totalGrossDividends: totalGross,
            totalNetDividends: totalNet,
            totalWithholdingTax: totalWht,
            effectiveTaxRate: effTax,
            projectedAnnualDividends: totalNet,
            portfolioDividendYield: portYield,
            portfolioYieldOnCost: portYoc,
            annualDividends: annualSummaries,
            monthlyDividends: monthlySummaries,
            assetTypeSummaries: assetTypeSummaries,
            symbolSummaries: symbolSummaries,
            records: records.sorted { $0.date > $1.date },
            error: nil
        )
    }

    public static func parseLocalCsv(_ csvText: String, defaultAssetType: String = "us-stock") -> [LocalTransaction] {
        let clean = csvText.replacingOccurrences(of: "\u{FEFF}", with: "")
        let lines = clean.components(separatedBy: .newlines).filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
        guard lines.count >= 2 else { return [] }

        let header = parseCsvLine(lines[0]).map { $0.trimmingCharacters(in: .whitespaces).lowercased() }
        func findIdx(_ names: [String]) -> Int? {
            if let exact = header.firstIndex(where: { h in names.contains(h) }) { return exact }
            return header.firstIndex(where: { h in names.contains(where: { h.contains($0) }) })
        }

        let symIdx = findIdx(["symbol", "ticker"]) ?? 0
        let dateIdx = findIdx(["date"]) ?? 1
        let qtyIdx = findIdx(["quantity", "qty", "shares", "units"]) ?? 2
        let priceIdx = findIdx(["price"]) ?? 3
        let currIdx = findIdx(["currency", "curr"]) ?? 4
        let feeIdx = findIdx(["fee", "commission", "comm", "brokerage"])
        let assetIdx = findIdx(["assettype", "asset type", "asset"])
        let txTypeIdx = findIdx(["transaction type", "tx_type", "txtype", "action", "type"])
        let noteIdx = findIdx(["note", "memo", "remark"])

        var result: [LocalTransaction] = []
        for i in 1..<lines.count {
            let cols = parseCsvLine(lines[i])
            guard cols.count >= 5 else { continue }
            let symbol = cols[symIdx].trimmingCharacters(in: .whitespaces).uppercased()
            let date = cols[dateIdx].trimmingCharacters(in: .whitespaces)
            let qtyStr = cols[qtyIdx].replacingOccurrences(of: ",", with: "")
            let priceStr = cols[priceIdx].replacingOccurrences(of: ",", with: "")
            guard !symbol.isEmpty, !date.isEmpty,
                  let qty = Double(qtyStr), qty != 0,
                  let price = Double(priceStr) else { continue }

            let currRaw = cols[currIdx].trimmingCharacters(in: .whitespaces).uppercased()
            let currency = currRaw == "THB" ? "THB" : "USD"
            let feeVal: Double? = feeIdx.flatMap { idx in idx < cols.count ? Double(cols[idx].replacingOccurrences(of: ",", with: "")) : nil }
            let rawAsset = assetIdx.flatMap { idx in idx < cols.count ? cols[idx] : nil }
            let assetType = SgskFormatters.normalizeAssetType(rawAsset) ?? SgskFormatters.inferAssetType(defaultAssetType, symbol: symbol)
            let rawTxType = txTypeIdx.flatMap { idx in idx < cols.count ? cols[idx].trimmingCharacters(in: .whitespaces).uppercased() : nil }
            let txType = (rawTxType?.isEmpty == false) ? rawTxType : (qty < 0 ? "SELL" : "BUY")
            let note = noteIdx.flatMap { idx in idx < cols.count && !cols[idx].isEmpty ? cols[idx] : nil }

            result.append(
                LocalTransaction(
                    symbol: symbol,
                    date: date,
                    quantity: qty,
                    price: price,
                    currency: currency,
                    assetType: assetType,
                    txType: txType,
                    fee: feeVal,
                    note: note
                )
            )
        }
        return result
    }

    private static func parseCsvLine(_ line: String) -> [String] {
        var fields: [String] = []
        var current = ""
        var inQuotes = false
        let chars = Array(line)
        var i = 0
        while i < chars.count {
            let ch = chars[i]
            if inQuotes {
                if ch == "\"" {
                    if i + 1 < chars.count && chars[i + 1] == "\"" {
                        current.append("\"")
                        i += 1
                    } else {
                        inQuotes = false
                    }
                } else {
                    current.append(ch)
                }
            } else {
                if ch == "\"" {
                    inQuotes = true
                } else if ch == "," {
                    fields.append(current.trimmingCharacters(in: .whitespaces))
                    current = ""
                } else {
                    current.append(ch)
                }
            }
            i += 1
        }
        fields.append(current.trimmingCharacters(in: .whitespaces))
        return fields
    }
}
