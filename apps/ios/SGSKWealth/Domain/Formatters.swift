import Foundation
import SwiftUI

public enum SgskFormatters {
    public static let privacyMask = "••••••"

    public static func currencySymbol(for currency: AppCurrency) -> String {
        currency == .thb ? "฿" : "$"
    }

    public static func currencySymbol(forCode code: String) -> String {
        code.uppercased() == "THB" ? "฿" : "$"
    }

    public static func secondaryCurrency(for currency: AppCurrency) -> AppCurrency {
        currency == .thb ? .usd : .thb
    }

    public static func convertCurrency(
        _ amount: Double,
        from fromCurrency: String,
        to toCurrency: String,
        exchangeRate: Double
    ) -> Double {
        let normFrom = fromCurrency.uppercased() == "USDT" ? "USD" : fromCurrency.uppercased()
        let normTo = toCurrency.uppercased() == "USDT" ? "USD" : toCurrency.uppercased()
        if normFrom == normTo { return amount }
        guard exchangeRate > 0 else { return amount }
        if normFrom == "USD" && normTo == "THB" { return amount * exchangeRate }
        if normFrom == "THB" && normTo == "USD" { return amount / exchangeRate }
        return amount
    }

    public static func convertToSecondary(
        _ amount: Double,
        displayCurrency: AppCurrency,
        exchangeRate: Double
    ) -> Double? {
        guard amount.isFinite, exchangeRate.isFinite, exchangeRate > 0 else { return nil }
        return displayCurrency == .thb ? amount / exchangeRate : amount * exchangeRate
    }

    public static func formatMoney(
        _ amount: Double,
        currency: AppCurrency,
        privacy: Bool = false,
        fractionDigits: Int = 2
    ) -> String {
        if privacy { return privacyMask }
        return formatMoney(amount, currencyCode: currency.rawValue, privacy: false, fractionDigits: fractionDigits)
    }

    public static func formatMoney(
        _ amount: Double,
        currencyCode: String,
        privacy: Bool = false,
        fractionDigits: Int = 2
    ) -> String {
        if privacy { return privacyMask }
        let safeAmount = amount.isFinite ? amount : 0
        let sign = safeAmount < 0 ? "-" : ""
        let absVal = abs(safeAmount)
        let sym = currencySymbol(forCode: currencyCode)
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.minimumFractionDigits = fractionDigits
        formatter.maximumFractionDigits = fractionDigits
        formatter.groupingSeparator = ","
        formatter.locale = Locale(identifier: "en_US_POSIX")
        let formatted = formatter.string(from: NSNumber(value: absVal)) ?? String(format: "%.\(fractionDigits)f", absVal)
        return "\(sign)\(sym)\(formatted)"
    }

    public static func formatSignedMoney(
        _ amount: Double,
        currency: AppCurrency,
        privacy: Bool = false,
        fractionDigits: Int = 2
    ) -> String {
        if privacy { return privacyMask }
        let safeAmount = amount.isFinite ? amount : 0
        let prefix = safeAmount > 0 ? "+" : (safeAmount < 0 ? "-" : "")
        let sym = currencySymbol(for: currency)
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.minimumFractionDigits = fractionDigits
        formatter.maximumFractionDigits = fractionDigits
        formatter.groupingSeparator = ","
        formatter.locale = Locale(identifier: "en_US_POSIX")
        let formatted = formatter.string(from: NSNumber(value: abs(safeAmount))) ?? String(format: "%.\(fractionDigits)f", abs(safeAmount))
        return "\(prefix)\(sym)\(formatted)"
    }

    public static func formatSecondaryMoney(
        _ amount: Double,
        displayCurrency: AppCurrency,
        exchangeRate: Double,
        privacy: Bool = false
    ) -> String? {
        if privacy { return nil }
        guard let converted = convertToSecondary(amount, displayCurrency: displayCurrency, exchangeRate: exchangeRate) else {
            return nil
        }
        let sec = secondaryCurrency(for: displayCurrency)
        return "≈ \(formatMoney(converted, currency: sec, privacy: false))"
    }

    public static func formatPercent(
        _ value: Double,
        signed: Bool = true,
        fractionDigits: Int = 2
    ) -> String {
        let safe = value.isFinite ? value : 0
        let prefix = signed ? (safe > 0 ? "+" : (safe < 0 ? "-" : "")) : (safe < 0 ? "-" : "")
        return "\(prefix)\(String(format: "%.\(fractionDigits)f", abs(safe)))%"
    }

    public static func formatShares(
        _ quantity: Double,
        assetType: String = "us-stock",
        symbol: String = ""
    ) -> String {
        let isCrypto = assetType == "crypto" || symbol.uppercased().hasSuffix(".CRYPTO")
        let maxFrac = isCrypto ? 8 : 4
        let formatter = NumberFormatter()
        formatter.numberStyle = .decimal
        formatter.minimumFractionDigits = 0
        formatter.maximumFractionDigits = maxFrac
        formatter.groupingSeparator = ","
        formatter.locale = Locale(identifier: "en_US_POSIX")
        return formatter.string(from: NSNumber(value: quantity.isFinite ? quantity : 0)) ?? "\(quantity)"
    }

    public static func displaySymbol(_ symbol: String) -> String {
        let upper = symbol
        let suffixes = [".BKFUND", ".FUND", ".CRYPTO", ".BK"]
        for suffix in suffixes {
            if upper.uppercased().hasSuffix(suffix) {
                return String(upper.dropLast(suffix.count))
            }
        }
        return symbol
    }

    public static func normalizeAssetType(_ rawType: String?) -> String? {
        guard let raw = rawType?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(), !raw.isEmpty else {
            return nil
        }
        if raw == "provident-fund" || raw.contains("provident") || raw == "pvd" { return "provident-fund" }
        if raw == "thai-stock" || raw.contains("thai") || raw == "th" { return "thai-stock" }
        if raw == "us-stock" || raw.contains("u.s") || raw.contains("us stock") || raw.contains("united states") { return "us-stock" }
        if raw == "crypto" || raw.contains("crypto") { return "crypto" }
        if raw == "mutual-fund" || raw.contains("fund") || raw.contains("mutual") { return "mutual-fund" }
        if raw == "bond" || raw.contains("bond") { return "bond" }
        return nil
    }

    public static func inferAssetType(_ assetType: String?, symbol: String?) -> String {
        let ignored: Set<String> = ["closed-position", "all", "unknown"]
        if let raw = assetType, !ignored.contains(raw) {
            if let norm = normalizeAssetType(raw) { return norm }
            return raw
        }
        if let sym = symbol?.uppercased() {
            if sym.hasPrefix("PVD") || sym.hasSuffix(".PVD") { return "provident-fund" }
            if sym.hasSuffix(".FUND") || sym.hasSuffix(".BKFUND") { return "mutual-fund" }
            if sym.hasSuffix(".BK") { return "thai-stock" }
            if sym.hasSuffix(".CRYPTO") { return "crypto" }
        }
        return "us-stock"
    }

    public static func assetTypeLabel(_ assetType: String, lang: AppLanguage = .en) -> String {
        let type = inferAssetType(assetType, symbol: nil)
        switch (lang, type) {
        case (.th, "us-stock"): return "หุ้นสหรัฐฯ"
        case (.th, "thai-stock"): return "หุ้นไทย"
        case (.th, "mutual-fund"): return "กองทุนรวม"
        case (.th, "provident-fund"): return "กองทุนสำรองเลี้ยงชีพ"
        case (.th, "crypto"): return "คริปโตเคอร์เรนซี"
        case (.th, "bond"): return "พันธบัตร"
        case (_, "us-stock"): return "U.S. Stock"
        case (_, "thai-stock"): return "Thai Stock"
        case (_, "mutual-fund"): return "Mutual Fund"
        case (_, "provident-fund"): return "Provident Fund"
        case (_, "crypto"): return "Cryptocurrency"
        case (_, "bond"): return "Bond"
        default: return type.replacingOccurrences(of: "-", with: " ").capitalized
        }
    }

    public static func assetColor(_ assetType: String, theme: SgskThemePalette) -> Color {
        switch inferAssetType(assetType, symbol: nil) {
        case "us-stock": return theme.assetUsStocks
        case "thai-stock": return theme.assetThaiStocks
        case "mutual-fund": return theme.assetMutualFunds
        case "provident-fund": return theme.assetProvidentFund
        case "crypto": return theme.assetCrypto
        case "bond": return theme.assetCashFixedIncome
        default: return theme.financialNeutral
        }
    }

    public static func plColor(_ value: Double, theme: SgskThemePalette) -> Color {
        if value > 0.0001 { return theme.plPositive }
        if value < -0.0001 { return theme.plNegative }
        return theme.financialNeutral
    }

    public static func formatDate(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "—" }
        let iso = ISO8601DateFormatter()
        iso.formatOptions = [.withFullDate]
        if let date = iso.date(from: String(trimmed.prefix(10))) {
            let out = DateFormatter()
            out.dateStyle = .medium
            out.timeStyle = .none
            return out.string(from: date)
        }
        return trimmed
    }

    public static let knownAssetTypes: [String] = [
        "us-stock",
        "thai-stock",
        "mutual-fund",
        "provident-fund",
        "crypto",
        "bond",
    ]
}
