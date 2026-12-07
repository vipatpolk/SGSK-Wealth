package com.sgsk.wealth.mobile.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sgsk.wealth.mobile.R
import com.sgsk.wealth.mobile.data.model.UserPreferences
import com.sgsk.wealth.mobile.data.portfolio.LocalPortfolioRepository
import com.sgsk.wealth.mobile.data.portfolio.PortfolioUiState
import com.sgsk.wealth.mobile.domain.Formatters
import com.sgsk.wealth.mobile.ui.components.AssetBadge
import com.sgsk.wealth.mobile.ui.components.SgskCard
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors
import java.time.LocalDate

private enum class TxTypeFilter(val label: String) {
    ALL("All"),
    BUY("Buy"),
    SELL("Sell"),
    EXCHANGE("Exchange"),
}

private enum class DateRangeFilter(val label: String, val days: Long?) {
    ALL("All Dates", null),
    D30("30D", 30),
    D90("90D", 90),
    YTD("YTD", -1),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    portfolioState: PortfolioUiState,
    prefs: UserPreferences,
    initialSymbolFilter: String? = null,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSgskColors.current
    val context = LocalContext.current
    val summaries = portfolioState.holdings.transactionSummaries.orEmpty()

    var selectedSymbol by remember(initialSymbolFilter) { mutableStateOf(initialSymbolFilter) }
    var showSymbolPicker by remember { mutableStateOf(false) }
    var typeFilter by remember { mutableStateOf(TxTypeFilter.ALL) }
    var dateFilter by remember { mutableStateOf(DateRangeFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var newestFirst by remember { mutableStateOf(true) }

    val allTransactions = remember(summaries) {
        summaries.flatMap { it.transactions }
    }

    val filteredTransactions = remember(allTransactions, selectedSymbol, typeFilter, dateFilter, searchQuery, newestFirst) {
        val q = searchQuery.trim().lowercase()
        val today = LocalDate.now()
        val cutoffDate = when (dateFilter) {
            DateRangeFilter.ALL -> null
            DateRangeFilter.D30 -> today.minusDays(30).toString()
            DateRangeFilter.D90 -> today.minusDays(90).toString()
            DateRangeFilter.YTD -> LocalDate.of(today.year, 1, 1).toString()
        }

        allTransactions.filter { tx ->
            val matchSymbol = selectedSymbol == null || tx.symbol == selectedSymbol
            val matchType = when (typeFilter) {
                TxTypeFilter.ALL -> true
                TxTypeFilter.BUY -> tx.type == "BUY"
                TxTypeFilter.SELL -> tx.type == "SELL"
                TxTypeFilter.EXCHANGE -> tx.type == "EXCHANGE_IN" || tx.type == "EXCHANGE_OUT"
            }
            val normDate = Formatters.parseSortDate(tx.date)
            val matchDate = cutoffDate == null || normDate >= cutoffDate
            val matchQuery = q.isEmpty() ||
                tx.symbol.lowercase().contains(q) ||
                tx.type.lowercase().contains(q) ||
                tx.date.lowercase().contains(q)
            matchSymbol && matchType && matchDate && matchQuery
        }.let { list ->
            if (newestFirst) {
                list.sortedByDescending { Formatters.parseSortDate(it.date) }
            } else {
                list.sortedBy { Formatters.parseSortDate(it.date) }
            }
        }
    }

    if (showSymbolPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSymbolPicker = false },
            sheetState = sheetState,
            containerColor = palette.surfaceRaised,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.tx_selectSymbol),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSymbol = null
                                    showSymbolPicker = false
                                }
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.tx_allSymbols),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                            )
                            Text(
                                text = "${allTransactions.size} trades",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted,
                            )
                        }
                        HorizontalDivider(color = palette.borderSubtle)
                    }
                    items(summaries, key = { it.symbol }) { sum ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSymbol = sum.symbol
                                    showSymbolPicker = false
                                }
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = Formatters.displaySymbol(sum.symbol),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "${sum.totalTransactions} trades · ${sum.currentStatus}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textMuted,
                                )
                            }
                            AssetBadge(
                                assetType = sum.assetType,
                                label = Formatters.assetTypeLabel(sum.assetType),
                            )
                        }
                        HorizontalDivider(color = palette.borderSubtle)
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tx-history-container")
            .semantics { contentDescription = "tx-history-container" },
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Symbol Picker + CSV Share Export Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { showSymbolPicker = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = selectedSymbol?.let { Formatters.displaySymbol(it) }
                            ?: stringResource(R.string.tx_allSymbols),
                        color = palette.textPrimary,
                    )
                }
                IconButton(
                    onClick = {
                        val csv = LocalPortfolioRepository.exportTransactionsCsv(filteredTransactions)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "SGSK Wealth Transactions.csv")
                            putExtra(Intent.EXTRA_TEXT, csv)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Export CSV"))
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.tx_exportCsv),
                        tint = palette.accent,
                    )
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(text = stringResource(R.string.tx_searchSymbolsPlaceholder)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            )
        }

        // Type + Date Filter Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TxTypeFilter.entries.forEach { f ->
                        FilterChip(
                            selected = typeFilter == f,
                            onClick = { typeFilter = f },
                            label = { Text(text = f.label) },
                        )
                    }
                    FilterChip(
                        selected = !newestFirst,
                        onClick = { newestFirst = !newestFirst },
                        label = {
                            Text(
                                text = if (newestFirst) {
                                    stringResource(R.string.tx_newestFirst)
                                } else {
                                    stringResource(R.string.tx_oldestFirst)
                                },
                            )
                        },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DateRangeFilter.entries.forEach { df ->
                        FilterChip(
                            selected = dateFilter == df,
                            onClick = { dateFilter = df },
                            label = { Text(text = df.label) },
                        )
                    }
                }
            }
        }

        if (filteredTransactions.isEmpty()) {
            item {
                SgskCard {
                    Text(
                        text = stringResource(R.string.tx_emptyMobile),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textMuted,
                    )
                }
            }
        } else {
            items(filteredTransactions, key = { it.id }) { tx ->
                val isBuy = tx.type == "BUY" || tx.type == "EXCHANGE_IN"
                val privacy = prefs.privacyMode
                SgskCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = Formatters.displaySymbol(tx.symbol),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = tx.type,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isBuy) palette.accent else palette.plPositive,
                            )
                        }
                        Text(
                            text = Formatters.formatDate(tx.date),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${Formatters.formatQuantity(tx.quantity)} @ ${
                                Formatters.formatMoney(tx.price, tx.currency, privacy)
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = Formatters.formatMoney(tx.totalAmount, tx.currency, privacy),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                    }
                    if (tx.realizedPL != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Realized P/L: ${
                                Formatters.formatSignedMoney(tx.realizedPL, tx.currency, privacy)
                            } (${Formatters.formatPercent(tx.realizedPLPercent ?: 0.0)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (tx.realizedPL >= 0.0) palette.plPositive else palette.plNegative,
                        )
                    }
                }
            }
        }
    }
}
