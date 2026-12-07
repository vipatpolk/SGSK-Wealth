package com.sgsk.wealth.mobile.domain

import androidx.compose.ui.graphics.Color
import com.sgsk.wealth.mobile.data.model.AppCurrency
import com.sgsk.wealth.mobile.ui.theme.SgskColorPalette
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Formatters {
    const val PRIVACY_MASK = "••••••"
    const val DEFAULT_FX_RATE = 34.5

    private val isoDateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val displayDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)

    fun currencySymbol(currency: String): String {
        return when (currency.uppercase(Locale.US)) {
            "THB" -> "฿"
            "USD", "USDT" -> "$"
            else -> currency.uppercase(Locale.US) + " "
        }
    }

    fun currencySymbol(currency: AppCurrency): String = currencySymbol(currency.name)

    fun convertCurrency(
        amount: Double,
        fromCurrency: String,
        toCurrency: String,
        exchangeRate: Double = DEFAULT_FX_RATE,
    ): Double {
        if (!amount.isFinite() || amount == 0.0) return 0.0
        val from = normalizeCurrency(fromCurrency)
        val to = normalizeCurrency(toCurrency)
        if (from == to) return amount
        val rate = if (exchangeRate > 0.0) exchangeRate else DEFAULT_FX_RATE
        return when {
            from == "USD" && to == "THB" -> amount * rate
            from == "THB" && to == "USD" -> amount / rate
            else -> amount
        }
    }

    fun normalizeCurrency(raw: String?): String {
        return when (raw?.trim()?.uppercase(Locale.US)) {
            "THB" -> "THB"
            "USD", "USDT" -> "USD"
            else -> "THB"
        }
    }

    fun formatMoney(
        amount: Double,
        currency: String = "THB",
        privacyMode: Boolean = false,
        decimals: Int = 2,
    ): String {
        if (privacyMode) return PRIVACY_MASK
        val safe = if (amount.isFinite()) amount else 0.0
        val prefix = if (safe < 0.0) "-" else ""
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        return "$prefix${currencySymbol(currency)}${nf.format(abs(safe))}"
    }

    fun formatMoney(
        amount: Double,
        currency: AppCurrency,
        privacyMode: Boolean = false,
        decimals: Int = 2,
    ): String = formatMoney(amount, currency.name, privacyMode, decimals)

    fun formatSignedMoney(
        amount: Double,
        currency: String = "THB",
        privacyMode: Boolean = false,
        decimals: Int = 2,
    ): String {
        if (privacyMode) return PRIVACY_MASK
        val safe = if (amount.isFinite()) amount else 0.0
        val sign = when {
            safe > 0.0 -> "+"
            safe < 0.0 -> "-"
            else -> ""
        }
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        return "$sign${currencySymbol(currency)}${nf.format(abs(safe))}"
    }

    fun formatSignedMoney(
        amount: Double,
        currency: AppCurrency,
        privacyMode: Boolean = false,
        decimals: Int = 2,
    ): String = formatSignedMoney(amount, currency.name, privacyMode, decimals)

    fun formatSecondaryCurrency(
        amount: Double,
        primaryCurrency: AppCurrency,
        exchangeRate: Double = DEFAULT_FX_RATE,
        privacyMode: Boolean = false,
    ): String {
        if (privacyMode) return PRIVACY_MASK
        val secondary = if (primaryCurrency == AppCurrency.THB) AppCurrency.USD else AppCurrency.THB
        val converted = convertCurrency(amount, primaryCurrency.name, secondary.name, exchangeRate)
        return formatMoney(converted, secondary, privacyMode = false)
    }

    fun formatPercent(
        percent: Double,
        signed: Boolean = true,
        decimals: Int = 2,
    ): String {
        val safe = if (percent.isFinite()) percent else 0.0
        val sign = when {
            signed && safe > 0.0 -> "+"
            safe < 0.0 -> "-"
            else -> ""
        }
        return String.format(Locale.US, "%s%.${decimals}f%%", sign, abs(safe))
    }

    fun formatQuantity(qty: Double): String {
        val safe = if (qty.isFinite()) qty else 0.0
        val absQty = abs(safe)
        val decimals = when {
            absQty == 0.0 -> 0
            absQty < 1.0 -> 6
            absQty == kotlin.math.floor(absQty) -> 0
            else -> 4
        }
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = decimals
        }
        return nf.format(safe)
    }

    fun formatDate(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return "—"
        val normalized = parseSortDate(trimmed)
        return runCatching {
            LocalDate.parse(normalized, isoDateFormatter).format(displayDateFormatter)
        }.getOrDefault(trimmed)
    }

    fun parseSortDate(dateStr: String): String {
        val s = dateStr.trim()
        if (s.isEmpty()) return ""

        val ymd = Regex("^(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})$").matchEntire(s)
        if (ymd != null) {
            parseCalendarDate(
                ymd.groupValues[1].toInt(),
                ymd.groupValues[2].toInt(),
                ymd.groupValues[3].toInt(),
            )?.let { return it }
        }

        val dmySlash = Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{4})$").matchEntire(s)
        if (dmySlash != null) {
            parseCalendarDate(
                dmySlash.groupValues[3].toInt(),
                dmySlash.groupValues[2].toInt(),
                dmySlash.groupValues[1].toInt(),
            )?.let { return it }
            parseCalendarDate(
                dmySlash.groupValues[3].toInt(),
                dmySlash.groupValues[1].toInt(),
                dmySlash.groupValues[2].toInt(),
            )?.let { return it }
        }

        val dmyDot = Regex("^(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})$").matchEntire(s)
        if (dmyDot != null) {
            parseCalendarDate(
                dmyDot.groupValues[3].toInt(),
                dmyDot.groupValues[2].toInt(),
                dmyDot.groupValues[1].toInt(),
            )?.let { return it }
        }

        return s
    }

    private fun parseCalendarDate(year: Int, month: Int, day: Int): String? {
        if (month !in 1..12 || day !in 1..31) return null
        return runCatching {
            LocalDate.of(year, month, day).format(isoDateFormatter)
        }.getOrNull()
    }

    fun displaySymbol(symbol: String): String {
        return symbol
            .removeSuffix(".BK")
            .removeSuffix(".CRYPTO")
            .removeSuffix(".FUND")
            .removeSuffix(".BOND")
            .removeSuffix(".PVD")
    }

    fun normalizeAssetType(raw: String?, symbol: String = ""): String {
        val lower = raw?.trim()?.lowercase(Locale.US).orEmpty()
        return when {
            lower in setOf("us-stock", "us_stock", "us stock", "us stocks", "us") -> "us-stock"
            lower in setOf("thai-stock", "thai_stock", "thai stock", "thai stocks", "set", "th") -> "thai-stock"
            lower in setOf("mutual-fund", "mutual_fund", "mutual fund", "mutual funds", "fund") -> "mutual-fund"
            lower in setOf("crypto", "cryptocurrency", "digital asset") -> "crypto"
            lower in setOf("bond", "bonds", "fixed-income", "fixed income", "cash") -> "bond"
            lower in setOf("provident-fund", "provident_fund", "provident fund", "pvd") -> "provident-fund"
            symbol.uppercase(Locale.US).endsWith(".BK") -> "thai-stock"
            symbol.uppercase(Locale.US).endsWith(".CRYPTO") -> "crypto"
            symbol.uppercase(Locale.US).endsWith(".FUND") -> "mutual-fund"
            symbol.uppercase(Locale.US).endsWith(".BOND") -> "bond"
            symbol.uppercase(Locale.US).endsWith(".PVD") -> "provident-fund"
            else -> "us-stock"
        }
    }

    fun assetTypeLabel(assetType: String, isThai: Boolean = false): String {
        return when (normalizeAssetType(assetType)) {
            "us-stock" -> if (isThai) "หุ้นสหรัฐฯ" else "U.S. Stock"
            "thai-stock" -> if (isThai) "หุ้นไทย" else "Thai Stock"
            "mutual-fund" -> if (isThai) "กองทุนรวม" else "Mutual Fund"
            "crypto" -> if (isThai) "คริปโตเคอร์เรนซี" else "Crypto"
            "bond" -> if (isThai) "ตราสารหนี้" else "Bond"
            "provident-fund" -> if (isThai) "กองทุนสำรองเลี้ยงชีพ" else "Provident Fund"
            else -> assetType
        }
    }

    fun assetColor(assetType: String, palette: SgskColorPalette): Color {
        return when (normalizeAssetType(assetType)) {
            "us-stock" -> palette.assetUsStocks
            "thai-stock" -> palette.assetThaiStocks
            "mutual-fund" -> palette.assetMutualFunds
            "provident-fund" -> palette.assetProvidentFund
            "crypto" -> palette.assetCrypto
            "bond" -> palette.assetCashFixedIncome
            else -> palette.primary
        }
    }

    fun assetSoftColor(assetType: String, palette: SgskColorPalette): Color {
        return when (normalizeAssetType(assetType)) {
            "us-stock" -> palette.assetUsStocksSoft
            "thai-stock" -> palette.assetThaiStocksSoft
            "mutual-fund" -> palette.assetMutualFundsSoft
            "provident-fund" -> palette.assetProvidentFundSoft
            "crypto" -> palette.assetCryptoSoft
            "bond" -> palette.assetCashFixedIncomeSoft
            else -> palette.primarySoft
        }
    }
}
