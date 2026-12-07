import Foundation
import Observation

@MainActor
@Observable
public final class AuthStore {
    public var initialized = false
    public var authenticated = false
    public var userId: String?
    public var email: String?
    public var displayName = "Guest"
    public var role = "guest"
    public var canViewCloudPortfolio = false
    public var portfolioSource = "local"
    public var accessToken: String?
    public var showAuthScreen = false
    public var errorMessage: String?

    private let apiClient: SgskApiClient
    private let guestModeKey = "sgsk_guest_mode"

    public init(apiClient: SgskApiClient = SgskApiClient()) {
        self.apiClient = apiClient
    }

    private var isGuestPreferred: Bool {
        UserDefaults.standard.bool(forKey: guestModeKey)
    }

    public func refreshSession() async {
        defer { initialized = true }
        do {
            let me = try await apiClient.getAuthMe(bearerToken: accessToken, userId: userId)
            authenticated = me.authenticated
            userId = me.userId ?? userId
            email = me.email
            displayName = me.authenticated ? (me.email?.components(separatedBy: "@").first ?? "Owner") : "Guest"
            role = me.role
            canViewCloudPortfolio = me.canViewCloudPortfolio
            portfolioSource = me.portfolioSource
            showAuthScreen = !me.authenticated && !isGuestPreferred
            errorMessage = nil
        } catch {
            authenticated = accessToken != nil
            portfolioSource = "local"
            showAuthScreen = accessToken == nil && !isGuestPreferred
            errorMessage = error.localizedDescription
        }
    }

    public func continueAsGuest() {
        UserDefaults.standard.set(true, forKey: guestModeKey)
        authenticated = false
        portfolioSource = "local"
        showAuthScreen = false
    }

    public func handleDeepLink(_ url: URL) async {
        guard url.scheme == "com.sgsk.wealth.mobile", url.host == "auth" else { return }
        await refreshSession()
    }

    public func signOut() {
        UserDefaults.standard.set(false, forKey: guestModeKey)
        authenticated = false
        userId = nil
        email = nil
        displayName = "Guest"
        role = "guest"
        canViewCloudPortfolio = false
        portfolioSource = "local"
        accessToken = nil
        showAuthScreen = true
    }
}
