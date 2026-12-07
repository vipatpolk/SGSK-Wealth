package com.sgsk.wealth.mobile.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sgsk.wealth.mobile.R
import com.sgsk.wealth.mobile.data.model.DividendRecord
import com.sgsk.wealth.mobile.data.model.UserPreferences
import com.sgsk.wealth.mobile.data.portfolio.PortfolioUiState
import com.sgsk.wealth.mobile.domain.Formatters
import com.sgsk.wealth.mobile.ui.components.AssetBadge
import com.sgsk.wealth.mobile.ui.components.KpiCard
import com.sgsk.wealth.mobile.ui.components.SgskCard
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors

private enum class DividendSort(val label: String) {
    NET("Net Received"),
    YOC("YOC %"),
    YIELD("Yield %"),
    PROJECTED("Projected 12M"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DividendsScreen(
    portfolioState: PortfolioUiState,
    prefs: UserPreferences,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSgskColors.current
    val div = portfolioState.dividends
    val currency = prefs.currency
    val privacy = prefs.privacyMode

    var selectedAsset by remember { mutableStateOf("all") }
    var selectedYear by remember { mutableStateOf("all") }
    var selectedSort by remember { mutableStateOf(DividendSort.NET) }
    var ledgerSymbol by remember { mutableStateOf<String?>(null) }
    var showAllLedger by remember { mutableStateOf(false) }

    val availableYears = remember(div.monthlyDividends) {
        div.monthlyDividends.map { it.year.toString() }.distinct().sortedDescending()
    }
    val availableAssets = remember(div.assetTypeSummaries) {
        div.assetTypeSummaries.map { it.assetType to it.assetTypeLabel }
    }

    val filteredMonthly = remember(div.monthlyDividends, selectedYear) {
        div.monthlyDividends.filter { selectedYear == "all" || it.year.toString() == selectedYear }.takeLast(12)
    }

    val filteredSymbols = remember(div.symbolSummaries, selectedAsset, selectedSort) {
        div.symbolSummaries
            .filter { selectedAsset == "all" || it.assetType == selectedAsset }
            .let { list ->
                when (selectedSort) {
                    DividendSort.NET -> list.sortedByDescending { it.convertedNetDividends }
                    DividendSort.YOC -> list.sortedByDescending { it.yieldOnCostPercent }
                    DividendSort.YIELD -> list.sortedByDescending { it.currentYieldPercent }
                    DividendSort.PROJECTED -> list.sortedByDescending { it.projectedAnnualIncome }
                }
            }
    }

    val filteredLedgerRecords = remember(div.records, ledgerSymbol, selectedAsset, selectedYear) {
        div.records.filter { rec ->
            (ledgerSymbol == null || rec.symbol == ledgerSymbol) &&
                (selectedAsset == "all" || rec.assetType == selectedAsset) &&
                (selectedYear == "all" || Formatters.parseSortDate(rec.date).startsWith(selectedYear))
        }
    }

    if (showAllLedger || ledgerSymbol != null) {
        DividendLedgerSheet(
            title = ledgerSymbol?.let { "${Formatters.displaySymbol(it)} ${stringResource(R.string.div_ledger)}" }
                ?: stringResource(R.string.div_distLedgerTitle),
            records = filteredLedgerRecords,
            prefs = prefs,
            onDismiss = {
                showAllLedger = false
                ledgerSymbol = null
            },
        )
    }

    PullToRefreshBox(
        isRefreshing = portfolioState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("dividends-view")
            .semantics { contentDescription = "dividends-view" },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (portfolioState.isDividendsPending) {
                item {
                    SgskCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = palette.financialDividend,
                                strokeWidth = 2.5.dp,
                            )
                            Text(
                                text = stringResource(R.string.div_loadingText),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                }
            }

            // Asset & Year Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedAsset == "all",
                            onClick = { selectedAsset = "all" },
                            label = { Text(text = stringResource(R.string.div_allAssets)) },
                        )
                        availableAssets.forEach { (id, label) ->
                            FilterChip(
                                selected = selectedAsset == id,
                                onClick = { selectedAsset = id },
                                label = { Text(text = label) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedYear == "all",
                            onClick = { selectedYear = "all" },
                            label = { Text(text = stringResource(R.string.div_allYears)) },
                        )
                        availableYears.forEach { yr ->
                            FilterChip(
                                selected = selectedYear == yr,
                                onClick = { selectedYear = yr },
                                label = { Text(text = yr) },
                            )
                        }
                    }
                }
            }

            // 5 KPI Cards (2 + 2 + 1)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KpiCard(
                            label = stringResource(R.string.div_totalNet),
                            value = Formatters.formatMoney(div.totalNetDividends, currency, privacy),
                            subtitle = stringResource(
                                R.string.div_grossSub,
                                Formatters.formatMoney(div.totalGrossDividends, currency, privacy),
                            ),
                            valueColor = palette.financialDividend,
                            modifier = Modifier.weight(1f),
                        )
                        KpiCard(
                            label = stringResource(R.string.div_annualProjected),
                            value = Formatters.formatMoney(div.projectedAnnualDividends, currency, privacy),
                            subtitle = stringResource(R.string.div_forwardEst),
                            valueColor = palette.accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KpiCard(
                            label = stringResource(R.string.div_yocTitle),
                            value = Formatters.formatPercent(div.portfolioYieldOnCost, signed = false),
                            subtitle = "${stringResource(R.string.div_yieldShort)}: ${
                                Formatters.formatPercent(div.portfolioDividendYield, signed = false)
                            }",
                            modifier = Modifier.weight(1f),
                        )
                        KpiCard(
                            label = stringResource(R.string.div_totalWht),
                            value = Formatters.formatMoney(div.totalWithholdingTax, currency, privacy),
                            subtitle = stringResource(
                                R.string.div_effectiveRateShort,
                                String.format(java.util.Locale.US, "%.1f", div.effectiveTaxRate),
                            ),
                            valueColor = palette.financialWarning,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    KpiCard(
                        label = stringResource(R.string.div_payingAssets),
                        value = "${div.symbolSummaries.size} symbols · ${div.records.size} payouts",
                        subtitle = stringResource(R.string.div_viewLedgerRecords, div.records.size.toString()),
                        modifier = Modifier.clickable { showAllLedger = true },
                    )
                }
            }

            // Asset Class Dividend Cards
            if (div.assetTypeSummaries.isNotEmpty()) {
                item {
                    SgskCard {
                        Text(
                            text = stringResource(R.string.div_assetClassSummary),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            div.assetTypeSummaries.forEach { summary ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AssetBadge(assetType = summary.assetType, label = summary.assetTypeLabel)
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = Formatters.formatMoney(summary.totalNetDividends, currency, privacy),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary,
                                        )
                                        Text(
                                            text = "${Formatters.formatPercent(summary.percentageOfTotal, signed = false, decimals = 1)} · ${summary.recordCount} payouts",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compose Stacked Monthly Bar Chart
            item {
                SgskCard {
                    Text(
                        text = stringResource(R.string.div_monthlyTrend),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (filteredMonthly.isEmpty()) {
                        Text(
                            text = stringResource(R.string.div_emptyMonthlyChart),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    } else {
                        val maxMonthVal = filteredMonthly.maxOf { it.netAmount }.coerceAtLeast(1.0)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                        ) {
                            val count = filteredMonthly.size
                            val slotW = size.width / count.coerceAtLeast(1)
                            val barW = (slotW * 0.62f).coerceAtMost(36.dp.toPx())
                            filteredMonthly.forEachIndexed { idx, month ->
                                val x = idx * slotW + (slotW - barW) / 2f
                                var currentBottom = size.height
                                val entries = if (month.byAssetType.isNotEmpty()) {
                                    month.byAssetType.entries.toList()
                                } else {
                                    listOf(java.util.AbstractMap.SimpleEntry("us-stock", month.netAmount))
                                }
                                entries.forEach { (assetType, amount) ->
                                    val segH = ((amount / maxMonthVal) * size.height).toFloat().coerceAtLeast(2f)
                                    val topY = (currentBottom - segH).coerceAtLeast(0f)
                                    drawRect(
                                        color = Formatters.assetColor(assetType, palette),
                                        topLeft = Offset(x, topY),
                                        size = Size(barW, currentBottom - topY),
                                    )
                                    currentBottom = topY
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = filteredMonthly.first().yearMonth,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted,
                            )
                            Text(
                                text = filteredMonthly.last().yearMonth,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted,
                            )
                        }
                    }
                }
            }

            // Sort chips + Symbol Breakdown
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DividendSort.entries.forEach { sortOpt ->
                        FilterChip(
                            selected = selectedSort == sortOpt,
                            onClick = { selectedSort = sortOpt },
                            label = { Text(text = sortOpt.label) },
                        )
                    }
                }
            }

            if (filteredSymbols.isEmpty()) {
                item {
                    SgskCard {
                        Text(
                            text = stringResource(R.string.div_emptySymbols),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    }
                }
            } else {
                items(filteredSymbols, key = { it.symbol }) { sym ->
                    SgskCard(modifier = Modifier.clickable { ledgerSymbol = sym.symbol }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = sym.displaySymbol,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary,
                                    )
                                    AssetBadge(assetType = sym.assetType, label = sym.assetTypeLabel)
                                }
                                Text(
                                    text = "YOC ${Formatters.formatPercent(sym.yieldOnCostPercent, signed = false)} · Yield ${
                                        Formatters.formatPercent(sym.currentYieldPercent, signed = false)
                                    }",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = Formatters.formatMoney(sym.convertedNetDividends, currency, privacy),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.financialDividend,
                                )
                                TextButton(onClick = { ledgerSymbol = sym.symbol }) {
                                    Text(text = stringResource(R.string.div_ledger), color = palette.accent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DividendLedgerSheet(
    title: String,
    records: List<DividendRecord>,
    prefs: UserPreferences,
    onDismiss: () -> Unit,
) {
    val palette = LocalSgskColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currency = prefs.currency
    val privacy = prefs.privacyMode

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surfaceRaised,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Text(
                text = stringResource(R.string.div_recordsCount, records.size.toString()),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (records.isEmpty()) {
                Text(
                    text = stringResource(R.string.div_emptyLedger),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textMuted,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(records, key = { it.id }) { rec ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${rec.displaySymbol} · ${Formatters.formatDate(rec.date)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = Formatters.formatMoney(rec.convertedNetAmount, currency, privacy),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.financialDividend,
                                )
                            }
                            Text(
                                text = "${Formatters.formatQuantity(rec.shares)} sh × ${
                                    Formatters.formatMoney(rec.dividendPerShare, rec.currency, privacy, decimals = 4)
                                } · WHT ${Formatters.formatPercent(rec.withholdingTaxRate, signed = false, decimals = 0)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textMuted,
                            )
                            HorizontalDivider(
                                color = palette.borderSubtle,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
