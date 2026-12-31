import Foundation

public enum AppThemeMode: String, Codable, CaseIterable, Sendable {
    case dark, light, system
}

public enum AppCurrency: String, Codable, CaseIterable, Sendable {
    case thb = "THB"
    case usd = "USD"
}

public enum AppLanguage: String, Codable, CaseIterable, Sendable {
    case en, th
}

public struct AuthMeResponse: Codable, Sendable {
    public let authenticated: Bool
    public let userId: String?
    public let email: String?
    public let role: String
    public let providers: [String]
    public let canViewCloudPortfolio: Bool
    public let portfolioSource: String
}

public struct PortfolioSummary: Codable, Sendable {
    public let totalInvested: Double
    public let totalValue: Double
    public let openInvested: Double
    public let closedInvested: Double
    public let totalUnrealizedPL: Double
    public let totalUnrealizedPLPercent: Double
    public let totalRealizedPL: Double
    public let totalRealizedPLPercent: Double
    public let totalReturn: Double
    public let totalReturnPercent: Double

    public static let empty = PortfolioSummary(
        totalInvested: 0,
        totalValue: 0,
        openInvested: 0,
        closedInvested: 0,
        totalUnrealizedPL: 0,
        totalUnrealizedPLPercent: 0,
        totalRealizedPL: 0,
        totalRealizedPLPercent: 0,
        totalReturn: 0,
        totalReturnPercent: 0
    )
}

public struct PortfolioHoldingLot: Codable, Identifiable, Sendable {
    public var id: String { "\(purchaseDate)-\(quantity)-\(costBasis)" }
    public let purchaseDate: String
    public let quantity: Double
    public let costBasis: Double
    public let totalCost: Double
    public let currentPrice: Double
    public let holdingValue: Double
    public let unrealizedPL: Double
    public let unrealizedPLPercent: Double
    public let assetType: String
    public let currency: String
    public let originalCostBasis: Double
    public let originalCurrency: String
    public let note: String?
}

public struct PortfolioPosition: Codable, Identifiable, Sendable {
    public var id: String {
        if assetType == "provident-fund",
           let scope = (pvdAmcId ?? pvdAmcName ?? pvdFundName)?.trimmingCharacters(in: .whitespacesAndNewlines),
           !scope.isEmpty {
            return "\(scope)::\(symbol)"
        }
        return symbol
    }
    public let symbol: String
    public let displaySymbol: String
    public let name: String
    public let nameTh: String?
    public let assetType: String
    public let assetTypeLabel: String
    public let totalShares: Double
    public let totalCost: Double
    public let averageCost: Double
    public let currentPrice: Double
    public let holdingValue: Double
    public let unrealizedPL: Double
    public let unrealizedPLPercent: Double
    public let currency: String
    public let originalCurrency: String
    public let hasPrice: Bool
    public let lots: [PortfolioHoldingLot]
    public let employeeShares: Double?
    public let employerShares: Double?
    public let employeeContribution: Double?
    public let employeeEarnings: Double?
    public let employerMatching: Double?
    public let employerEarnings: Double?
    public let pvdFundName: String?
    public let pvdAmcId: String?
    public let pvdAmcName: String?
    public let pvdAmcNameTh: String?
    public let pvdAmcAbbr: String?
    public let policyName: String?
    public let aimcType: String?
    public let aimcDescription: String?
    public let riskLevel: String?
    public let objective: String?

    public init(
        symbol: String,
        displaySymbol: String,
        name: String,
        nameTh: String? = nil,
        assetType: String,
        assetTypeLabel: String,
        totalShares: Double,
        totalCost: Double,
        averageCost: Double,
        currentPrice: Double,
        holdingValue: Double,
        unrealizedPL: Double,
        unrealizedPLPercent: Double,
        currency: String,
        originalCurrency: String,
        hasPrice: Bool,
        lots: [PortfolioHoldingLot],
        employeeShares: Double? = nil,
        employerShares: Double? = nil,
        employeeContribution: Double? = nil,
        employeeEarnings: Double? = nil,
        employerMatching: Double? = nil,
        employerEarnings: Double? = nil,
        pvdFundName: String? = nil,
        pvdAmcId: String? = nil,
        pvdAmcName: String? = nil,
        pvdAmcNameTh: String? = nil,
        pvdAmcAbbr: String? = nil,
        policyName: String? = nil,
        aimcType: String? = nil,
        aimcDescription: String? = nil,
        riskLevel: String? = nil,
        objective: String? = nil
    ) {
        self.symbol = symbol
        self.displaySymbol = displaySymbol
        self.name = name
        self.nameTh = nameTh
        self.assetType = assetType
        self.assetTypeLabel = assetTypeLabel
        self.totalShares = totalShares
        self.totalCost = totalCost
        self.averageCost = averageCost
        self.currentPrice = currentPrice
        self.holdingValue = holdingValue
        self.unrealizedPL = unrealizedPL
        self.unrealizedPLPercent = unrealizedPLPercent
        self.currency = currency
        self.originalCurrency = originalCurrency
        self.hasPrice = hasPrice
        self.lots = lots
        self.employeeShares = employeeShares
        self.employerShares = employerShares
        self.employeeContribution = employeeContribution
        self.employeeEarnings = employeeEarnings
        self.employerMatching = employerMatching
        self.employerEarnings = employerEarnings
        self.pvdFundName = pvdFundName
        self.pvdAmcId = pvdAmcId
        self.pvdAmcName = pvdAmcName
        self.pvdAmcNameTh = pvdAmcNameTh
        self.pvdAmcAbbr = pvdAmcAbbr
        self.policyName = policyName
        self.aimcType = aimcType
        self.aimcDescription = aimcDescription
        self.riskLevel = riskLevel
        self.objective = objective
    }
}

public struct ClosedShareLot: Codable, Identifiable, Sendable {
    public var id: String { "\(symbol)-\(purchaseDate)-\(closeDate)-\(quantity)" }
    public let symbol: String
    public let purchaseDate: String
    public let closeDate: String
    public let quantity: Double
    public let costBasis: Double
    public let sellPrice: Double
    public let totalCost: Double
    public let totalProceeds: Double
    public let realizedPL: Double
    public let realizedPLPercent: Double
    public let currency: String
    public let assetType: String
}

public struct ClosedPortfolioPosition: Codable, Identifiable, Sendable {
    public var id: String {
        if assetType == "provident-fund",
           let scope = (pvdAmcId ?? pvdAmcName ?? pvdFundName)?.trimmingCharacters(in: .whitespacesAndNewlines),
           !scope.isEmpty {
            return "\(scope)::\(symbol)"
        }
        return symbol
    }
    public let symbol: String
    public let displaySymbol: String
    public let name: String
    public let nameTh: String?
    public let assetType: String
    public let assetTypeLabel: String
    public let totalShares: Double
    public let closedShares: Double
    public let totalCost: Double
    public let totalProceeds: Double
    public let realizedPL: Double
    public let realizedPLPercent: Double
    public let averageBuyPrice: Double
    public let averageSellPrice: Double
    public let currency: String
    public let originalCurrency: String
    public let lots: [ClosedShareLot]
}

public struct SymbolTransaction: Codable, Identifiable, Sendable {
    public let id: String
    public let symbol: String
    public let date: String
    public let type: String
    public let quantity: Double
    public let rawQuantity: Double
    public let price: Double
    public let totalAmount: Double
    public let currency: String
    public let assetType: String
    public let runningShares: Double
    public let runningTotalCost: Double
    public let runningAverageCost: Double
    public let realizedPL: Double?
    public let realizedPLPercent: Double?
    public let exchangeFrom: String?
    public let exchangeTo: String?
}

public struct SymbolTransactionSummary: Codable, Identifiable, Sendable {
    public var id: String {
        if assetType == "provident-fund",
           let scope = (pvdAmcId ?? pvdAmcName ?? pvdFundName)?.trimmingCharacters(in: .whitespacesAndNewlines),
           !scope.isEmpty {
            return "\(scope)::\(symbol)"
        }
        return symbol
    }
    public let symbol: String
    public let assetType: String
    public let currency: String
    public let totalTransactions: Int
    public let buyCount: Int
    public let sellCount: Int
    public let exchangeCount: Int?
    public let totalBuyShares: Double
    public let totalSellShares: Double
    public let totalBuyAmount: Double
    public let totalSellAmount: Double
    public let averageBuyPrice: Double
    public let averageSellPrice: Double
    public let netShares: Double
    public let netInvested: Double
    public let currentStatus: String
    public let realizedPL: Double
    public let realizedPLPercent: Double
    public let firstTradeDate: String
    public let lastTradeDate: String
    public let transactions: [SymbolTransaction]
}

public struct PortfolioHoldingsResponse: Codable, Sendable {
    public let currency: String
    public let exchangeRate: Double
    public let tabId: String
    public let summary: PortfolioSummary
    public let openPositions: [PortfolioPosition]
    public let closedPositions: [ClosedPortfolioPosition]
    public let transactionSummaries: [SymbolTransactionSummary]?
    public let error: String?

    public init(
        currency: String,
        exchangeRate: Double,
        tabId: String,
        summary: PortfolioSummary,
        openPositions: [PortfolioPosition],
        closedPositions: [ClosedPortfolioPosition],
        transactionSummaries: [SymbolTransactionSummary]? = nil,
        error: String? = nil
    ) {
        self.currency = currency
        self.exchangeRate = exchangeRate
        self.tabId = tabId
        self.summary = summary
        self.openPositions = openPositions
        self.closedPositions = closedPositions
        self.transactionSummaries = transactionSummaries
        self.error = error
    }
}

public struct RebalanceRecommendation: Codable, Identifiable, Sendable {
    public var id: String { assetType }
    public let assetType: String
    public let label: String
    public let currentValue: Double
    public let actualPercent: Double
    public let targetPercent: Double
    public let rebalanceAmount: Double
    public let deviationPercent: Double
    public let action: String
}

public struct CurrencyExposure: Codable, Sendable {
    public let usd: Double
    public let thb: Double
    public let usdPercent: Double
    public let thbPercent: Double
}

public struct HoldingConcentration: Codable, Identifiable, Sendable {
    public var id: String {
        if assetType == "provident-fund",
           let scope = (pvdAmcId ?? pvdAmcName ?? pvdFundName)?.trimmingCharacters(in: .whitespacesAndNewlines),
           !scope.isEmpty {
            return "\(scope)::\(symbol)"
        }
        return symbol
    }
    public let symbol: String
    public let displaySymbol: String
    public let name: String
    public let nameTh: String?
    public let assetType: String
    public let value: Double
    public let portfolioPercent: Double
    public let classPercent: Double
}

public struct PortfolioAllocationResponse: Codable, Sendable {
    public let currency: String
    public let exchangeRate: Double
    public let totalPortfolioValue: Double
    public let recommendations: [RebalanceRecommendation]
    public let currencyExposure: CurrencyExposure
    public let holdingsConcentration: [HoldingConcentration]?
    public let error: String?
}

public struct AssetClassPerformance: Codable, Identifiable, Sendable {
    public var id: String { assetType }
    public let assetType: String
    public let label: String
    public let investedCost: Double
    public let currentValue: Double
    public let unrealizedPL: Double
    public let realizedPL: Double
    public let totalReturn: Double
    public let totalReturnPercent: Double
    public let openSymbolCount: Int
    public let closedSymbolCount: Int
}

public struct SymbolPerformance: Codable, Identifiable, Sendable {
    public var id: String {
        if assetType == "provident-fund",
           let scope = (pvdAmcId ?? pvdAmcName ?? pvdFundName)?.trimmingCharacters(in: .whitespacesAndNewlines),
           !scope.isEmpty {
            return "\(scope)::\(symbol)"
        }
        return symbol
    }
    public let symbol: String
    public let displaySymbol: String
    public let name: String
    public let nameTh: String?
    public let assetType: String
    public let assetTypeLabel: String
    public let status: String
    public let investedCost: Double
    public let currentValue: Double
    public let unrealizedPL: Double
    public let realizedPL: Double
    public let totalReturnAmount: Double
    public let totalReturn: Double
    public let totalReturnPercent: Double
    public let hasPrice: Bool
}

public struct PortfolioPerformanceResponse: Codable, Sendable {
    public let timeframe: String
    public let startDate: String
    public let endDate: String
    public let currency: String
    public let exchangeRate: Double
    public let summary: PortfolioSummary
    public let assetTypePerformance: [AssetClassPerformance]?
    public let topGainers: [SymbolPerformance]?
    public let topLosers: [SymbolPerformance]?
    public let symbolPerformance: [SymbolPerformance]?
    public let error: String?
}

public struct FundDividendDistribution: Codable, Sendable {
    public let projId: String
    public let classAbbrName: String
    public let bookCloseDate: String
    public let dividendDate: String
    public let dividendValue: Double
    public let lastUpdDate: String
}

public struct DividendRecord: Codable, Identifiable, Sendable {
    public let id: String
    public let symbol: String
    public let displaySymbol: String
    public let date: String
    public let recordDate: String?
    public let assetType: String
    public let assetTypeLabel: String
    public let shares: Double
    public let dividendPerShare: Double
    public let grossAmount: Double
    public let withholdingTax: Double
    public let withholdingTaxRate: Double
    public let netAmount: Double
    public let currency: String
    public let convertedNetAmount: Double
    public let convertedGrossAmount: Double
    public let convertedWithholdingTax: Double
}

public struct MonthlyDividendSummary: Codable, Identifiable, Sendable {
    public var id: String { yearMonth }
    public let yearMonth: String
    public let year: Int
    public let month: Int
    public let grossAmount: Double
    public let netAmount: Double
    public let withholdingTax: Double
    public let byAssetType: [String: Double]
    public let recordCount: Int
}

public struct AnnualDividendSummary: Codable, Identifiable, Sendable {
    public var id: Int { year }
    public let year: Int
    public let grossAmount: Double
    public let netAmount: Double
    public let withholdingTax: Double
    public let byAssetType: [String: Double]
    public let recordCount: Int
    public let monthlyBreakdown: [MonthlyDividendSummary]
}

public struct AssetTypeDividendSummary: Codable, Identifiable, Sendable {
    public var id: String { assetType }
    public let assetType: String
    public let assetTypeLabel: String
    public let totalGrossDividends: Double
    public let totalNetDividends: Double
    public let totalWithholdingTax: Double
    public let percentageOfTotal: Double
    public let symbolCount: Int
    public let recordCount: Int
    public let totalCostBasis: Double?
    public let currentValue: Double?
    public let projectedAnnualDividends: Double?
    public let yieldOnCostPercent: Double?
    public let currentYieldPercent: Double?
}

public struct SymbolDividendSummary: Codable, Identifiable, Sendable {
    public var id: String {
        if assetType == "provident-fund",
           let scope = (pvdAmcId ?? pvdAmcName ?? pvdFundName)?.trimmingCharacters(in: .whitespacesAndNewlines),
           !scope.isEmpty {
            return "\(scope)::\(symbol)"
        }
        return symbol
    }
    public let symbol: String
    public let displaySymbol: String
    public let name: String
    public let nameTh: String?
    public let assetType: String
    public let assetTypeLabel: String
    public let currency: String
    public let totalGrossDividends: Double
    public let totalNetDividends: Double
    public let totalWithholdingTax: Double
    public let convertedNetDividends: Double
    public let convertedGrossDividends: Double
    public let convertedWithholdingTax: Double
    public let dividendCount: Int
    public let firstDividendDate: String
    public let lastDividendDate: String
    public let currentShares: Double
    public let currentCostBasis: Double
    public let currentValue: Double
    public let trailingAnnualDPS: Double
    public let currentYieldPercent: Double
    public let yieldOnCostPercent: Double
    public let projectedAnnualIncome: Double
    public let recentDistributions: [FundDividendDistribution]?
}

public struct PortfolioDividendResponse: Codable, Sendable {
    public let currency: String
    public let exchangeRate: Double
    public let totalGrossDividends: Double
    public let totalNetDividends: Double
    public let totalWithholdingTax: Double
    public let effectiveTaxRate: Double
    public let projectedAnnualDividends: Double
    public let portfolioDividendYield: Double
    public let portfolioYieldOnCost: Double
    public let annualDividends: [AnnualDividendSummary]?
    public let monthlyDividends: [MonthlyDividendSummary]?
    public let assetTypeSummaries: [AssetTypeDividendSummary]?
    public let symbolSummaries: [SymbolDividendSummary]?
    public let records: [DividendRecord]?
    public let error: String?
}

public struct ExchangeRateResponse: Codable, Sendable {
    public let rate: Double
}

public struct PriceData: Codable, Sendable {
    public let symbol: String?
    public let price: Double
    public let currency: String?
    public let name: String?
    public let nameTh: String?
    public let change: Double?
    public let changePercent: Double?

    public init(
        symbol: String? = nil,
        price: Double,
        currency: String? = nil,
        name: String? = nil,
        nameTh: String? = nil,
        change: Double? = nil,
        changePercent: Double? = nil
    ) {
        self.symbol = symbol
        self.price = price
        self.currency = currency
        self.name = name
        self.nameTh = nameTh
        self.change = change
        self.changePercent = changePercent
    }
}

public struct PriceFetchResponse: Codable, Sendable {
    public let prices: [String: PriceData]
    public let exchangeRate: Double?
}

public struct FactsheetFeeItem: Codable, Identifiable, Sendable {
    public var id: String { "\(description)-\(actualRate ?? "")" }
    public let description: String
    public let ceilingRate: String?
    public let actualRate: String?
    public let note: String?
}

public struct FactsheetPerformanceItem: Codable, Identifiable, Sendable {
    public var id: String { "\(category)-\(period)" }
    public let category: String
    public let period: String
    public let value: Double?
}

public struct FactsheetAllocationItem: Codable, Identifiable, Sendable {
    public var id: Int { seq }
    public let seq: Int
    public let name: String
    public let ratio: Double
}

public struct FactsheetHoldingItem: Codable, Identifiable, Sendable {
    public var id: Int { seq }
    public let seq: Int
    public let name: String
    public let ratio: Double
    public let creditRating: String?
    public let isin: String?
}

public struct FactsheetStatistics: Codable, Sendable {
    public let maxDrawdown: Double?
    public let sharpeRatio: Double?
    public let trackingError: Double?
    public let fxHedging: String?
    public let turnoverRatio: Double?
    public let beta: Double?
    public let alpha: Double?
    public let yieldToMaturity: Double?
    public let portfolioDuration: String?
    public let recoveringPeriod: String?
}

public struct FactsheetTradeConditions: Codable, Sendable {
    public let minimumInitialSub: Double?
    public let minimumNextSub: Double?
    public let minimumRedempt: Double?
    public let currency: String?
    public let subscriptionPeriod: String?
    public let redemptionPeriod: String?
    public let settlementPeriod: String?
}

public struct FundFactsheetResponse: Codable, Sendable {
    public let symbol: String
    public let displaySymbol: String
    public let assetType: String
    public let projId: String?
    public let fundName: String?
    public let fundNameTh: String?
    public let amcName: String?
    public let amcNameTh: String?
    public let fundClassName: String?
    public let policyDesc: String?
    public let investmentPolicyDesc: String?
    public let managementStyle: String?
    public let objective: String?
    public let aimcType: String?
    public let aimcDescription: String?
    public let riskLevel: String?
    public let riskDescription: String?
    public let benchmark: String?
    public let benchmarkRemark: String?
    public let dividendPolicy: String?
    public let inceptionDate: String?
    public let pdfUrl: String?
    public let amcUrl: String?
    public let asOfDate: String?
    public let feederMasterFund: String?
    public let feederCountry: String?
    public let fxHedgingPolicy: String?
    public let taxIncentiveType: String?
    public let isinCode: String?
    public let fees: [FactsheetFeeItem]
    public let performance: [FactsheetPerformanceItem]
    public let statistics: FactsheetStatistics?
    public let assetAllocation: [FactsheetAllocationItem]
    public let topHoldings: [FactsheetHoldingItem]
    public let tradeConditions: FactsheetTradeConditions?
}

public struct LocalTransaction: Codable, Identifiable, Sendable {
    public let id: String
    public var symbol: String
    public var date: String
    public var quantity: Double
    public var price: Double
    public var currency: String
    public var assetType: String
    public var txType: String?
    public var fee: Double?
    public var exchangeFrom: String?
    public var exchangeTo: String?
    public var note: String?
    public var pvdFundName: String?
    public var employeeContribution: Double?
    public var employeeEarnings: Double?
    public var employerMatching: Double?
    public var employerEarnings: Double?
    public var createdAt: String
    public var updatedAt: String

    public init(
        id: String = UUID().uuidString,
        symbol: String,
        date: String,
        quantity: Double,
        price: Double,
        currency: String,
        assetType: String,
        txType: String? = nil,
        fee: Double? = nil,
        exchangeFrom: String? = nil,
        exchangeTo: String? = nil,
        note: String? = nil,
        pvdFundName: String? = nil,
        employeeContribution: Double? = nil,
        employeeEarnings: Double? = nil,
        employerMatching: Double? = nil,
        employerEarnings: Double? = nil,
        createdAt: String = ISO8601DateFormatter().string(from: Date()),
        updatedAt: String = ISO8601DateFormatter().string(from: Date())
    ) {
        self.id = id
        self.symbol = symbol
        self.date = date
        self.quantity = quantity
        self.price = price
        self.currency = currency
        self.assetType = assetType
        self.txType = txType
        self.fee = fee
        self.exchangeFrom = exchangeFrom
        self.exchangeTo = exchangeTo
        self.note = note
        self.pvdFundName = pvdFundName
        self.employeeContribution = employeeContribution
        self.employeeEarnings = employeeEarnings
        self.employerMatching = employerMatching
        self.employerEarnings = employerEarnings
        self.createdAt = createdAt
        self.updatedAt = updatedAt
    }
}
