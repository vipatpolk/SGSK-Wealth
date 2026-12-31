package com.sgsk.wealth.mobile.data.model

import kotlinx.serialization.Serializable

enum class AppThemeMode { DARK, LIGHT, SYSTEM }
enum class AppCurrency { THB, USD }
enum class AppLanguage { EN, TH }

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val currency: AppCurrency = AppCurrency.THB,
    val language: AppLanguage = AppLanguage.EN,
    val privacyMode: Boolean = false,
)

@Serializable
data class AuthMeResponse(
    val authenticated: Boolean,
    val userId: String? = null,
    val email: String? = null,
    val role: String = "guest",
    val providers: List<String> = emptyList(),
    val canViewCloudPortfolio: Boolean = false,
    val portfolioSource: String = "local",
)

@Serializable
data class PortfolioSummary(
    val totalInvested: Double = 0.0,
    val totalValue: Double = 0.0,
    val openInvested: Double = 0.0,
    val closedInvested: Double = 0.0,
    val totalUnrealizedPL: Double = 0.0,
    val totalUnrealizedPLPercent: Double = 0.0,
    val totalRealizedPL: Double = 0.0,
    val totalRealizedPLPercent: Double = 0.0,
    val totalReturn: Double = 0.0,
    val totalReturnPercent: Double = 0.0,
)

@Serializable
data class PortfolioHoldingLot(
    val purchaseDate: String,
    val quantity: Double,
    val costBasis: Double,
    val totalCost: Double,
    val currentPrice: Double,
    val holdingValue: Double,
    val unrealizedPL: Double,
    val unrealizedPLPercent: Double,
    val assetType: String,
    val currency: String,
    val originalCostBasis: Double = 0.0,
    val originalCurrency: String = "THB",
    val note: String? = null,
)

@Serializable
data class PortfolioPosition(
    val symbol: String,
    val displaySymbol: String,
    val name: String,
    val nameTh: String? = null,
    val assetType: String,
    val assetTypeLabel: String,
    val totalShares: Double,
    val totalCost: Double,
    val averageCost: Double,
    val currentPrice: Double,
    val holdingValue: Double,
    val unrealizedPL: Double,
    val unrealizedPLPercent: Double,
    val currency: String,
    val originalCurrency: String,
    val hasPrice: Boolean = true,
    val lots: List<PortfolioHoldingLot> = emptyList(),
    val employeeShares: Double? = null,
    val employerShares: Double? = null,
    val employeeContribution: Double? = null,
    val employeeEarnings: Double? = null,
    val employerMatching: Double? = null,
    val employerEarnings: Double? = null,
    val pvdFundName: String? = null,
    val pvdAmcId: String? = null,
    val pvdAmcName: String? = null,
    val pvdAmcNameTh: String? = null,
    val pvdAmcAbbr: String? = null,
    val policyName: String? = null,
    val aimcType: String? = null,
    val aimcDescription: String? = null,
    val riskLevel: String? = null,
    val objective: String? = null,
)

@Serializable
data class ClosedShareLot(
    val symbol: String,
    val purchaseDate: String,
    val closeDate: String,
    val quantity: Double,
    val costBasis: Double,
    val sellPrice: Double,
    val totalCost: Double,
    val totalProceeds: Double,
    val realizedPL: Double,
    val realizedPLPercent: Double,
    val currency: String,
    val assetType: String,
)

@Serializable
data class ClosedPortfolioPosition(
    val symbol: String,
    val displaySymbol: String,
    val name: String,
    val nameTh: String? = null,
    val assetType: String,
    val assetTypeLabel: String,
    val totalShares: Double,
    val closedShares: Double,
    val totalCost: Double,
    val totalProceeds: Double,
    val realizedPL: Double,
    val realizedPLPercent: Double,
    val averageBuyPrice: Double,
    val averageSellPrice: Double,
    val currency: String,
    val originalCurrency: String,
    val lots: List<ClosedShareLot> = emptyList(),
)

@Serializable
data class SymbolTransaction(
    val id: String,
    val symbol: String,
    val date: String,
    val type: String,
    val quantity: Double,
    val rawQuantity: Double,
    val price: Double,
    val totalAmount: Double,
    val currency: String,
    val assetType: String,
    val runningShares: Double,
    val runningTotalCost: Double,
    val runningAverageCost: Double,
    val realizedPL: Double? = null,
    val realizedPLPercent: Double? = null,
    val exchangeFrom: String? = null,
    val exchangeTo: String? = null,
)

@Serializable
data class SymbolTransactionSummary(
    val symbol: String,
    val assetType: String,
    val currency: String,
    val totalTransactions: Int,
    val buyCount: Int,
    val sellCount: Int,
    val netShares: Double,
    val netInvested: Double,
    val currentStatus: String,
    val realizedPL: Double,
    val realizedPLPercent: Double,
    val firstTradeDate: String,
    val lastTradeDate: String,
    val transactions: List<SymbolTransaction> = emptyList(),
)

@Serializable
data class PortfolioHoldingsResponse(
    val currency: String = "THB",
    val exchangeRate: Double = 34.5,
    val tabId: String = "all",
    val summary: PortfolioSummary = PortfolioSummary(),
    val openPositions: List<PortfolioPosition> = emptyList(),
    val closedPositions: List<ClosedPortfolioPosition> = emptyList(),
    val transactionSummaries: List<SymbolTransactionSummary>? = null,
    val error: String? = null,
)

@Serializable
data class RebalanceRecommendation(
    val assetType: String,
    val label: String,
    val currentValue: Double,
    val actualPercent: Double,
    val targetPercent: Double,
    val rebalanceAmount: Double,
    val deviationPercent: Double,
    val action: String,
)

@Serializable
data class CurrencyExposure(
    val usd: Double = 0.0,
    val thb: Double = 0.0,
    val usdPercent: Double = 0.0,
    val thbPercent: Double = 0.0,
)

@Serializable
data class HoldingConcentration(
    val symbol: String,
    val displaySymbol: String,
    val name: String,
    val nameTh: String? = null,
    val assetType: String,
    val value: Double,
    val portfolioPercent: Double,
    val classPercent: Double,
)

@Serializable
data class PortfolioAllocationResponse(
    val currency: String = "THB",
    val exchangeRate: Double = 34.5,
    val totalPortfolioValue: Double = 0.0,
    val recommendations: List<RebalanceRecommendation> = emptyList(),
    val currencyExposure: CurrencyExposure = CurrencyExposure(),
    val holdingsConcentration: List<HoldingConcentration> = emptyList(),
    val error: String? = null,
)

@Serializable
data class AssetClassPerformance(
    val assetType: String,
    val label: String,
    val investedCost: Double,
    val currentValue: Double,
    val unrealizedPL: Double,
    val realizedPL: Double,
    val totalReturn: Double,
    val totalReturnPercent: Double,
    val openSymbolCount: Int,
    val closedSymbolCount: Int,
)

@Serializable
data class SymbolPerformance(
    val symbol: String,
    val displaySymbol: String,
    val name: String,
    val nameTh: String? = null,
    val assetType: String,
    val assetTypeLabel: String,
    val status: String,
    val investedCost: Double,
    val currentValue: Double,
    val unrealizedPL: Double,
    val realizedPL: Double,
    val totalReturnAmount: Double,
    val totalReturn: Double,
    val totalReturnPercent: Double,
    val hasPrice: Boolean = true,
)

@Serializable
data class PortfolioPerformanceResponse(
    val timeframe: String = "ALL",
    val startDate: String = "",
    val endDate: String = "",
    val currency: String = "THB",
    val exchangeRate: Double = 34.5,
    val summary: PortfolioSummary = PortfolioSummary(),
    val assetTypePerformance: List<AssetClassPerformance> = emptyList(),
    val topGainers: List<SymbolPerformance> = emptyList(),
    val topLosers: List<SymbolPerformance> = emptyList(),
    val symbolPerformance: List<SymbolPerformance> = emptyList(),
    val error: String? = null,
)

@Serializable
data class DividendRecord(
    val id: String,
    val symbol: String,
    val displaySymbol: String,
    val date: String,
    val assetType: String,
    val assetTypeLabel: String,
    val shares: Double,
    val dividendPerShare: Double,
    val grossAmount: Double,
    val withholdingTax: Double,
    val withholdingTaxRate: Double,
    val netAmount: Double,
    val currency: String,
    val convertedNetAmount: Double,
    val convertedGrossAmount: Double,
    val convertedWithholdingTax: Double,
)

@Serializable
data class MonthlyDividendSummary(
    val yearMonth: String,
    val year: Int,
    val month: Int,
    val grossAmount: Double,
    val netAmount: Double,
    val withholdingTax: Double,
    val byAssetType: Map<String, Double> = emptyMap(),
    val recordCount: Int = 0,
)

@Serializable
data class AssetTypeDividendSummary(
    val assetType: String,
    val assetTypeLabel: String,
    val totalGrossDividends: Double,
    val totalNetDividends: Double,
    val totalWithholdingTax: Double,
    val percentageOfTotal: Double,
    val symbolCount: Int,
    val recordCount: Int,
    val yieldOnCostPercent: Double? = null,
)

@Serializable
data class SymbolDividendSummary(
    val symbol: String,
    val displaySymbol: String,
    val name: String,
    val nameTh: String? = null,
    val assetType: String,
    val assetTypeLabel: String,
    val currency: String,
    val convertedNetDividends: Double,
    val trailingAnnualDPS: Double,
    val currentYieldPercent: Double,
    val yieldOnCostPercent: Double,
    val projectedAnnualIncome: Double,
)

@Serializable
data class PortfolioDividendResponse(
    val currency: String = "THB",
    val exchangeRate: Double = 34.5,
    val totalGrossDividends: Double = 0.0,
    val totalNetDividends: Double = 0.0,
    val totalWithholdingTax: Double = 0.0,
    val effectiveTaxRate: Double = 0.0,
    val projectedAnnualDividends: Double = 0.0,
    val portfolioDividendYield: Double = 0.0,
    val portfolioYieldOnCost: Double = 0.0,
    val monthlyDividends: List<MonthlyDividendSummary> = emptyList(),
    val assetTypeSummaries: List<AssetTypeDividendSummary> = emptyList(),
    val symbolSummaries: List<SymbolDividendSummary> = emptyList(),
    val records: List<DividendRecord> = emptyList(),
    val error: String? = null,
)

@Serializable
data class ExchangeRateResponse(
    val rate: Double,
)

@Serializable
data class LocalTransaction(
    val id: String,
    val symbol: String,
    val date: String,
    val quantity: Double,
    val price: Double,
    val currency: String,
    val assetType: String,
    val txType: String? = null,
    val fee: Double? = null,
    val note: String? = null,
    val exchangeFrom: String? = null,
    val exchangeTo: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class PriceData(
    val symbol: String = "",
    val price: Double = 0.0,
    val currency: String = "USD",
    val name: String? = null,
    val nameTh: String? = null,
    val changePercent: Double? = null,
)

@Serializable
data class FetchPricesSummaryItem(
    val symbol: String,
    val assetType: String,
    val currency: String = "USD",
)

@Serializable
data class FetchPricesRequest(
    val summaries: List<FetchPricesSummaryItem>,
)

@Serializable
data class FetchPricesResponse(
    val prices: Map<String, PriceData> = emptyMap(),
    val rate: Double? = null,
)

@Serializable
data class FactsheetFeeItem(
    val description: String = "",
    val ceilingRate: String? = null,
    val actualRate: String? = null,
    val note: String? = null,
)

@Serializable
data class FactsheetPerformanceItem(
    val category: String = "",
    val period: String = "",
    val value: Double? = null,
)

@Serializable
data class FactsheetAllocationItem(
    val seq: Int = 0,
    val name: String = "",
    val ratio: Double = 0.0,
)

@Serializable
data class FactsheetHoldingItem(
    val seq: Int = 0,
    val name: String = "",
    val ratio: Double = 0.0,
    val creditRating: String? = null,
    val isin: String? = null,
)

@Serializable
data class FactsheetStatistics(
    val maxDrawdown: Double? = null,
    val sharpeRatio: Double? = null,
    val trackingError: Double? = null,
    val fxHedging: String? = null,
    val turnoverRatio: Double? = null,
    val beta: Double? = null,
    val alpha: Double? = null,
    val yieldToMaturity: Double? = null,
    val portfolioDuration: String? = null,
    val recoveringPeriod: String? = null,
)

@Serializable
data class FactsheetTradeConditions(
    val minimumInitialSub: Double? = null,
    val minimumNextSub: Double? = null,
    val minimumRedempt: Double? = null,
    val currency: String? = null,
    val subscriptionPeriod: String? = null,
    val redemptionPeriod: String? = null,
    val settlementPeriod: String? = null,
)

@Serializable
data class FundFactsheetResponse(
    val symbol: String = "",
    val displaySymbol: String = "",
    val assetType: String = "mutual-fund",
    val projId: String? = null,
    val fundName: String? = null,
    val fundNameTh: String? = null,
    val amcName: String? = null,
    val amcNameTh: String? = null,
    val fundClassName: String? = null,
    val policyDesc: String? = null,
    val investmentPolicyDesc: String? = null,
    val managementStyle: String? = null,
    val objective: String? = null,
    val aimcType: String? = null,
    val aimcDescription: String? = null,
    val riskLevel: String? = null,
    val riskDescription: String? = null,
    val benchmark: String? = null,
    val benchmarkRemark: String? = null,
    val dividendPolicy: String? = null,
    val inceptionDate: String? = null,
    val pdfUrl: String? = null,
    val amcUrl: String? = null,
    val asOfDate: String? = null,
    val feederMasterFund: String? = null,
    val feederCountry: String? = null,
    val fxHedgingPolicy: String? = null,
    val taxIncentiveType: String? = null,
    val isinCode: String? = null,
    val fees: List<FactsheetFeeItem> = emptyList(),
    val performance: List<FactsheetPerformanceItem> = emptyList(),
    val statistics: FactsheetStatistics? = null,
    val assetAllocation: List<FactsheetAllocationItem> = emptyList(),
    val topHoldings: List<FactsheetHoldingItem> = emptyList(),
    val tradeConditions: FactsheetTradeConditions? = null,
)
