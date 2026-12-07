import Foundation

public enum SgskApiError: LocalizedError, Sendable {
    case invalidUrl
    case httpError(statusCode: Int, message: String)

    public var errorDescription: String? {
        switch self {
        case .invalidUrl:
            return "Invalid API URL"
        case let .httpError(statusCode, message):
            return "HTTP \(statusCode): \(message)"
        }
    }
}

public actor SgskApiClient {
    private let baseUrl: String
    private let session: URLSession
    private let decoder: JSONDecoder

    public init(baseUrl: String? = nil) {
        let configured = baseUrl
            ?? (Bundle.main.object(forInfoDictionaryKey: "SGSKApiBaseURL") as? String)
            ?? "https://sgsk-wealth.vercel.app/api/backend"
        self.baseUrl = configured.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 30
        config.timeoutIntervalForResource = 60
        self.session = URLSession(configuration: config)
        self.decoder = JSONDecoder()
    }

    public func getAuthMe(bearerToken: String?, userId: String?) async throws -> AuthMeResponse {
        try await request(path: "/auth/me", bearerToken: bearerToken, userId: userId)
    }

    public func getExchangeRate(from: String = "USD", to: String = "THB") async throws -> ExchangeRateResponse {
        try await request(
            path: "/price/exchange-rate",
            query: [URLQueryItem(name: "from_currency", value: from), URLQueryItem(name: "to_currency", value: to)]
        )
    }

    public func fetchPrices(symbols: [String]) async throws -> PriceFetchResponse {
        let payload = ["symbols": symbols]
        let body = try JSONSerialization.data(withJSONObject: payload)
        return try await request(
            path: "/price/fetch-prices",
            method: "POST",
            body: body,
            timeout: 30
        )
    }

    public func getHoldings(bearerToken: String, userId: String?, currency: String) async throws -> PortfolioHoldingsResponse {
        try await request(
            path: "/portfolio/holdings",
            query: [URLQueryItem(name: "tab_id", value: "all"), URLQueryItem(name: "currency", value: currency)],
            bearerToken: bearerToken,
            userId: userId
        )
    }

    public func getAllocation(bearerToken: String, userId: String?, currency: String) async throws -> PortfolioAllocationResponse {
        try await request(
            path: "/portfolio/allocation",
            method: "POST",
            query: [URLQueryItem(name: "currency", value: currency)],
            body: Data("{}".utf8),
            bearerToken: bearerToken,
            userId: userId
        )
    }

    public func getPerformance(bearerToken: String, userId: String?, currency: String, timeframe: String = "ALL") async throws -> PortfolioPerformanceResponse {
        try await request(
            path: "/portfolio/performance",
            query: [URLQueryItem(name: "timeframe", value: timeframe), URLQueryItem(name: "currency", value: currency)],
            bearerToken: bearerToken,
            userId: userId
        )
    }

    public func getDividends(bearerToken: String, userId: String?, currency: String) async throws -> PortfolioDividendResponse {
        try await request(
            path: "/portfolio/dividend",
            query: [URLQueryItem(name: "tab_id", value: "all"), URLQueryItem(name: "currency", value: currency)],
            bearerToken: bearerToken,
            userId: userId,
            timeout: 45
        )
    }

    public func getFactsheet(
        symbol: String,
        assetType: String,
        fundName: String? = nil,
        bearerToken: String? = nil,
        userId: String? = nil
    ) async throws -> FundFactsheetResponse {
        var items = [
            URLQueryItem(name: "symbol", value: symbol),
            URLQueryItem(name: "asset_type", value: assetType),
        ]
        if let fundName, !fundName.isEmpty {
            items.append(URLQueryItem(name: "fund_name", value: fundName))
        }
        return try await request(
            path: "/nav/factsheet",
            query: items,
            bearerToken: bearerToken,
            userId: userId,
            timeout: 30
        )
    }

    private func request<T: Decodable>(
        path: String,
        method: String = "GET",
        query: [URLQueryItem] = [],
        body: Data? = nil,
        bearerToken: String? = nil,
        userId: String? = nil,
        timeout: TimeInterval = 25
    ) async throws -> T {
        guard var components = URLComponents(string: "\(baseUrl)\(path)") else {
            throw SgskApiError.invalidUrl
        }
        if !query.isEmpty {
            components.queryItems = query
        }
        guard let url = components.url else {
            throw SgskApiError.invalidUrl
        }

        var req = URLRequest(url: url, timeoutInterval: timeout)
        req.httpMethod = method
        req.setValue("SGSK-Wealth-iOS", forHTTPHeaderField: "X-App-Source")
        if let bearerToken, !bearerToken.isEmpty {
            req.setValue("Bearer \(bearerToken)", forHTTPHeaderField: "Authorization")
        }
        if let userId, !userId.isEmpty {
            req.setValue(userId, forHTTPHeaderField: "x-user-id")
        }
        if let body {
            req.httpBody = body
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }

        let (data, response) = try await session.data(for: req)
        guard let http = response as? HTTPURLResponse else {
            throw SgskApiError.httpError(statusCode: 0, message: "Invalid HTTP response")
        }
        guard (200...299).contains(http.statusCode) else {
            let msg = String(data: data, encoding: .utf8) ?? "Request failed"
            throw SgskApiError.httpError(statusCode: http.statusCode, message: msg)
        }
        return try decoder.decode(T.self, from: data)
    }
}
