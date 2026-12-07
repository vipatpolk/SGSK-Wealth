import Foundation
import Observation
import SwiftUI

@MainActor
@Observable
public final class SettingsStore {
    public var themeMode: AppThemeMode {
        didSet { UserDefaults.standard.set(themeMode.rawValue, forKey: "sgsk_theme_mode") }
    }
    public var currency: AppCurrency {
        didSet { UserDefaults.standard.set(currency.rawValue, forKey: "sgsk_currency") }
    }
    public var language: AppLanguage {
        didSet { UserDefaults.standard.set(language.rawValue, forKey: "sgsk_language") }
    }
    public var privacyMode: Bool {
        didSet { UserDefaults.standard.set(privacyMode, forKey: "sgsk_privacy_mode") }
    }

    public var colorScheme: ColorScheme? {
        switch themeMode {
        case .dark: return .dark
        case .light: return .light
        case .system: return nil
        }
    }

    public init() {
        let defaults = UserDefaults.standard
        self.themeMode = AppThemeMode(rawValue: defaults.string(forKey: "sgsk_theme_mode") ?? "") ?? .dark
        self.currency = AppCurrency(rawValue: defaults.string(forKey: "sgsk_currency") ?? "") ?? .thb
        self.language = AppLanguage(rawValue: defaults.string(forKey: "sgsk_language") ?? "") ?? .en
        self.privacyMode = defaults.bool(forKey: "sgsk_privacy_mode")
    }
}
