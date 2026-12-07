package com.sgsk.wealth.mobile.data.portfolio

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sgsk.wealth.mobile.data.model.LocalTransaction
import com.sgsk.wealth.mobile.data.model.SymbolTransaction
import com.sgsk.wealth.mobile.domain.Formatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.Locale
import java.util.UUID

private val Context.localPortfolioDataStore by preferencesDataStore(name = "sgsk_local_portfolio")

class LocalPortfolioRepository(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private object Keys {
        val TRANSACTIONS_JSON = stringPreferencesKey("local_transactions_json")
    }

    val transactionsFlow: Flow<List<LocalTransaction>> = context.localPortfolioDataStore.data.map { prefs ->
        val raw = prefs[Keys.TRANSACTIONS_JSON] ?: return@map emptyList()
        runCatching { json.decodeFromString<List<LocalTransaction>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun getTransactions(): List<LocalTransaction> = transactionsFlow.first()

    suspend fun saveTransactions(transactions: List<LocalTransaction>) {
        val encoded = json.encodeToString(transactions)
        context.localPortfolioDataStore.edit { it[Keys.TRANSACTIONS_JSON] = encoded }
    }

    suspend fun addTransaction(tx: LocalTransaction) {
        val now = Instant.now().toString()
        val withMeta = tx.copy(
            id = tx.id.ifBlank { UUID.randomUUID().toString() },
            symbol = tx.symbol.trim().uppercase(Locale.US),
            createdAt = tx.createdAt.ifBlank { now },
            updatedAt = now,
        )
        val current = getTransactions().toMutableList()
        current.add(withMeta)
        saveTransactions(current)
    }

    suspend fun updateTransaction(tx: LocalTransaction) {
        val now = Instant.now().toString()
        val current = getTransactions().map { existing ->
            if (existing.id == tx.id) {
                tx.copy(
                    symbol = tx.symbol.trim().uppercase(Locale.US),
                    updatedAt = now,
                )
            } else {
                existing
            }
        }
        saveTransactions(current)
    }

    suspend fun deleteTransaction(id: String) {
        val current = getTransactions().filterNot { it.id == id }
        saveTransactions(current)
    }

    suspend fun clearAll() {
        saveTransactions(emptyList())
    }

    suspend fun loadSamplePortfolio() {
        val now = Instant.now().toString()
        val samples = sampleTransactions().map { it.copy(id = UUID.randomUUID().toString(), createdAt = now, updatedAt = now) }
        saveTransactions(samples)
    }

    suspend fun importCsv(csvText: String): Int {
        val parsed = parseLocalTransactionsCsv(csvText)
        if (parsed.isEmpty()) return 0
        val now = Instant.now().toString()
        val current = getTransactions().toMutableList()
        val additions = parsed.map {
            it.copy(
                id = UUID.randomUUID().toString(),
                createdAt = now,
                updatedAt = now,
            )
        }
        current.addAll(additions)
        saveTransactions(current)
        return additions.size
    }

    suspend fun exportJson(): String {
        return json.encodeToString(getTransactions())
    }

    companion object {
        fun sampleTransactions(): List<LocalTransaction> = listOf(
            LocalTransaction(
                id = "sample-1",
                symbol = "AAPL",
                date = "2025-01-15",
                quantity = 10.0,
                price = 185.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "BUY",
                fee = 2.5,
                note = "Core US tech allocation",
            ),
            LocalTransaction(
                id = "sample-2",
                symbol = "NVDA",
                date = "2025-03-10",
                quantity = 8.0,
                price = 118.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "BUY",
                fee = 2.0,
            ),
            LocalTransaction(
                id = "sample-3",
                symbol = "PTT.BK",
                date = "2025-02-05",
                quantity = 500.0,
                price = 32.5,
                currency = "THB",
                assetType = "thai-stock",
                txType = "BUY",
                fee = 26.0,
            ),
            LocalTransaction(
                id = "sample-4",
                symbol = "BTC.CRYPTO",
                date = "2025-04-01",
                quantity = 0.025,
                price = 2_950_000.0,
                currency = "THB",
                assetType = "crypto",
                txType = "BUY",
                fee = 185.0,
            ),
            LocalTransaction(
                id = "sample-5",
                symbol = "MSFT",
                date = "2024-09-01",
                quantity = 5.0,
                price = 410.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "BUY",
                fee = 2.0,
            ),
            LocalTransaction(
                id = "sample-6",
                symbol = "MSFT",
                date = "2025-02-20",
                quantity = -5.0,
                price = 448.0,
                currency = "USD",
                assetType = "us-stock",
                txType = "SELL",
                fee = 2.0,
            ),
            LocalTransaction(
                id = "sample-7",
                symbol = "PTT.BK",
                date = "2025-04-25",
                quantity = 500.0,
                price = 1.3,
                currency = "THB",
                assetType = "thai-stock",
                txType = "DIVIDEND",
            ),
            LocalTransaction(
                id = "sample-8",
                symbol = "AAPL",
                date = "2025-05-15",
                quantity = 10.0,
                price = 0.26,
                currency = "USD",
                assetType = "us-stock",
                txType = "DIVIDEND",
            ),
        )

        fun parseCsvRows(csvText: String): List<List<String>> {
            val clean = csvText.removePrefix("\uFEFF")
            val rows = mutableListOf<List<String>>()
            var row = mutableListOf<String>()
            val field = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < clean.length) {
                val ch = clean[i]
                if (inQuotes) {
                    if (ch == '"') {
                        if (i + 1 < clean.length && clean[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                } else {
                    when (ch) {
                        '"' -> inQuotes = true
                        ',' -> {
                            row.add(field.toString().trim())
                            field.clear()
                        }
                        '\r' -> {
                            if (i + 1 < clean.length && clean[i + 1] == '\n') i++
                            row.add(field.toString().trim())
                            if (row.any { it.isNotEmpty() }) rows.add(row)
                            row = mutableListOf()
                            field.clear()
                        }
                        '\n' -> {
                            row.add(field.toString().trim())
                            if (row.any { it.isNotEmpty() }) rows.add(row)
                            row = mutableListOf()
                            field.clear()
                        }
                        else -> field.append(ch)
                    }
                }
                i++
            }
            if (field.isNotEmpty() || row.isNotEmpty()) {
                row.add(field.toString().trim())
                if (row.any { it.isNotEmpty() }) rows.add(row)
            }
            return rows
        }

        fun parseLocalTransactionsCsv(
            csvText: String,
            defaultAssetType: String = "us-stock",
        ): List<LocalTransaction> {
            val rows = parseCsvRows(csvText)
            if (rows.size < 2) return emptyList()
            val header = rows.first().map { it.trim().lowercase(Locale.US) }
            fun findIdx(vararg names: String): Int {
                val exact = header.indexOfFirst { h -> names.any { h == it } }
                if (exact != -1) return exact
                return header.indexOfFirst { h -> names.any { h.contains(it) } }
            }

            val symIdx = findIdx("symbol", "ticker").coerceAtLeast(0)
            val dateIdx = findIdx("date").coerceAtLeast(1)
            val qtyIdx = findIdx("quantity", "qty", "shares", "units").coerceAtLeast(2)
            val priceIdx = findIdx("price").coerceAtLeast(3)
            val currIdx = findIdx("currency", "curr").coerceAtLeast(4)
            val feeIdx = findIdx("fee", "commission", "comm", "brokerage")
            val assetIdx = findIdx("assettype", "asset type", "asset")
            val txTypeIdx = findIdx("transaction type", "tx_type", "txtype", "action", "type")
            val noteIdx = findIdx("note", "memo", "remark")

            val out = mutableListOf<LocalTransaction>()
            for (r in 1 until rows.size) {
                val cols = rows[r]
                if (cols.size < 5) continue
                val symbol = cols.getOrNull(symIdx)?.trim()?.uppercase(Locale.US).orEmpty()
                val date = cols.getOrNull(dateIdx)?.trim().orEmpty()
                val qty = cols.getOrNull(qtyIdx)?.replace(",", "")?.toDoubleOrNull() ?: continue
                val price = cols.getOrNull(priceIdx)?.replace(",", "")?.toDoubleOrNull() ?: continue
                if (symbol.isEmpty() || date.isEmpty() || qty == 0.0) continue

                val currency = Formatters.normalizeCurrency(cols.getOrNull(currIdx))
                val fee = if (feeIdx != -1) cols.getOrNull(feeIdx)?.replace(",", "")?.toDoubleOrNull() else null
                val rawAsset = if (assetIdx != -1) cols.getOrNull(assetIdx) else null
                val assetType = Formatters.normalizeAssetType(rawAsset?.ifBlank { defaultAssetType }, symbol)
                val rawTxType = if (txTypeIdx != -1) cols.getOrNull(txTypeIdx)?.trim()?.uppercase(Locale.US) else null
                val txType = rawTxType?.ifBlank { null } ?: if (qty < 0.0) "SELL" else "BUY"
                val note = if (noteIdx != -1) cols.getOrNull(noteIdx)?.trim()?.ifBlank { null } else null

                out.add(
                    LocalTransaction(
                        id = "",
                        symbol = symbol,
                        date = date,
                        quantity = qty,
                        price = price,
                        currency = currency,
                        assetType = assetType,
                        txType = txType,
                        fee = fee,
                        note = note,
                    ),
                )
            }
            return out
        }

        fun exportTransactionsCsv(transactions: List<SymbolTransaction>): String {
            val sb = StringBuilder()
            sb.appendLine("Date,Symbol,Asset Type,Type,Quantity,Price,Total Amount,Currency,Running Shares,Realized P/L")
            for (tx in transactions) {
                fun esc(s: String): String = if (s.contains(",") || s.contains("\"")) "\"${s.replace("\"", "\"\"")}\"" else s
                sb.appendLine(
                    listOf(
                        esc(tx.date),
                        esc(tx.symbol),
                        esc(tx.assetType),
                        esc(tx.type),
                        tx.quantity.toString(),
                        tx.price.toString(),
                        tx.totalAmount.toString(),
                        esc(tx.currency),
                        tx.runningShares.toString(),
                        tx.realizedPL?.toString().orEmpty(),
                    ).joinToString(","),
                )
            }
            return sb.toString()
        }
    }
}
