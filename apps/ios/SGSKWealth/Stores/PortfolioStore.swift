import Foundation
import Observation

@MainActor
@Observable
public final class PortfolioStore {
    public var exchangeRate: Double = 34.5
    public var hasRate = false
    public var loading = false
    public var dividendsLoading = false
    public var performanceLoading = false
    public var errorMessage: String?
    public var dividendsError: String?

    public var cloudHoldings: PortfolioHoldingsResponse?
    public var cloudAllocation: PortfolioAllocationResponse?
    public var cloudPerformance: PortfolioPerformanceResponse?
    public var cloudDividends: PortfolioDividendResponse?

    public var selectedTimeframe: String = "ALL"

    public let apiClient: SgskApiClient

    public init(apiClient: SgskApiClient = SgskApiClient()) {
        self.apiClient = apiClient
    }

    public func isCloudDataPending(auth: AuthStore) -> Bool {
        auth.portfolioSource == "google_sheets"
            && auth.accessToken != nil
            && cloudHoldings == nil
            && errorMessage == nil
    }

    public func isDividendsPending(auth: AuthStore) -> Bool {
        auth.portfolioSource == "google_sheets"
            && dividendsLoading
            && cloudDividends == nil
            && dividendsError == nil
    }

    public func activeHoldings(auth: AuthStore, local: LocalPortfolioStore, currency: AppCurrency, lang: AppLanguage) -> PortfolioHoldingsResponse {
        if auth.portfolioSource == "google_sheets", let cloud = cloudHoldings {
            return cloud
        }
        return FifoEngine.buildHoldingsResponse(
            transactions: local.transactions,
            currency: currency,
            pricesMap: local.livePrices,
            exchangeRate: exchangeRate,
            lang: lang
        )
    }

    public func activeDividends(auth: AuthStore, local: LocalPortfolioStore, currency: AppCurrency, lang: AppLanguage) -> PortfolioDividendResponse? {
        if auth.portfolioSource == "google_sheets" {
            return cloudDividends
        }
        let holdings = activeHoldings(auth: auth, local: local, currency: currency, lang: lang)
        return FifoEngine.buildDividendsResponse(
            transactions: local.transactions,
            holdings: holdings,
            currency: currency,
            exchangeRate: exchangeRate,
            lang: lang
        )
    }

    public func refreshAll(auth: AuthStore, local: LocalPortfolioStore? = nil, currency: AppCurrency) async {
        loading = true
        errorMessage = nil
        defer { loading = false }

        do {
            if auth.portfolioSource == "google_sheets", let token = auth.accessToken {
                let h = try await apiClient.getHoldings(bearerToken: token, userId: auth.userId, currency: currency.rawValue)
                cloudHoldings = h
                if h.exchangeRate > 0 {
                    exchangeRate = h.exchangeRate
                    hasRate = true
                }
                async let allocTask = apiClient.getAllocation(bearerToken: token, userId: auth.userId, currency: currency.rawValue)
                async let perfTask = apiClient.getPerformance(bearerToken: token, userId: auth.userId, currency: currency.rawValue, timeframe: selectedTimeframe)
                async let divTask: Void = refreshDividends(auth: auth, currency: currency)
                cloudAllocation = try? await allocTask
                cloudPerformance = try? await perfTask
                _ = await divTask
            } else {
                if let fx = try? await apiClient.getExchangeRate(), fx.rate > 0 {
                    exchangeRate = fx.rate
                    hasRate = true
                }
                if let local, !local.transactions.isEmpty {
                    if let rate = await local.refreshLiveQuotes(), rate > 0 {
                        exchangeRate = rate
                        hasRate = true
                    }
                }
            }
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    public func refreshDividends(auth: AuthStore, currency: AppCurrency) async {
        guard auth.portfolioSource == "google_sheets", let token = auth.accessToken else { return }
        dividendsLoading = true
        dividendsError = nil
        defer { dividendsLoading = false }
        do {
            cloudDividends = try await apiClient.getDividends(bearerToken: token, userId: auth.userId, currency: currency.rawValue)
        } catch {
            dividendsError = error.localizedDescription
        }
    }

    public func refreshPerformance(auth: AuthStore, currency: AppCurrency, timeframe: String) async {
        selectedTimeframe = timeframe
        guard auth.portfolioSource == "google_sheets", let token = auth.accessToken else { return }
        performanceLoading = true
        defer { performanceLoading = false }
        cloudPerformance = try? await apiClient.getPerformance(
            bearerToken: token,
            userId: auth.userId,
            currency: currency.rawValue,
            timeframe: timeframe
        )
    }
}
