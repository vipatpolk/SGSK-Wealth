package com.sgsk.wealth.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sgsk.wealth.mobile.R
import com.sgsk.wealth.mobile.data.model.UserPreferences
import com.sgsk.wealth.mobile.data.portfolio.PortfolioUiState
import com.sgsk.wealth.mobile.domain.Formatters
import com.sgsk.wealth.mobile.ui.components.AllocationDonutChart
import com.sgsk.wealth.mobile.ui.components.DonutLegendList
import com.sgsk.wealth.mobile.ui.components.DonutSlice
import com.sgsk.wealth.mobile.ui.components.KpiCard
import com.sgsk.wealth.mobile.ui.components.SgskCard
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors

private enum class AnalyticsSubTab { OVERVIEW, ALLOCATION, PERFORMANCE }

private val TIMEFRAMES = listOf("1M", "3M", "6M", "YTD", "1Y", "ALL")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    portfolioState: PortfolioUiState,
    prefs: UserPreferences,
    onRefresh: () -> Unit,
    onSelectTimeframe: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSgskColors.current
    var subTab by remember { mutableStateOf(AnalyticsSubTab.OVERVIEW) }

    val allocation = portfolioState.allocation
    val performance = portfolioState.performance
    val currency = prefs.currency
    val privacy = prefs.privacyMode

    val slices = remember(allocation.recommendations, palette) {
        allocation.recommendations.map { rec ->
            DonutSlice(
                label = rec.label,
                value = rec.currentValue,
                percent = rec.actualPercent,
                color = Formatters.assetColor(rec.assetType, palette),
            )
        }
    }

    PullToRefreshBox(
        isRefreshing = portfolioState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("analytics-view")
            .semantics { contentDescription = "analytics-view" },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = subTab == AnalyticsSubTab.OVERVIEW,
                        onClick = { subTab = AnalyticsSubTab.OVERVIEW },
                        shape = SegmentedButtonDefaults.itemShape(0, 3),
                    ) {
                        Text(text = stringResource(R.string.analytics_overview), maxLines = 1)
                    }
                    SegmentedButton(
                        selected = subTab == AnalyticsSubTab.ALLOCATION,
                        onClick = { subTab = AnalyticsSubTab.ALLOCATION },
                        shape = SegmentedButtonDefaults.itemShape(1, 3),
                    ) {
                        Text(text = stringResource(R.string.alloc_allocation), maxLines = 1)
                    }
                    SegmentedButton(
                        selected = subTab == AnalyticsSubTab.PERFORMANCE,
                        onClick = { subTab = AnalyticsSubTab.PERFORMANCE },
                        shape = SegmentedButtonDefaults.itemShape(2, 3),
                    ) {
                        Text(text = stringResource(R.string.analytics_performance), maxLines = 1)
                    }
                }
            }

            when (subTab) {
                AnalyticsSubTab.OVERVIEW -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            KpiCard(
                                label = stringResource(R.string.common_totalValue),
                                value = Formatters.formatMoney(allocation.totalPortfolioValue, currency, privacy),
                                modifier = Modifier.weight(1f),
                            )
                            val retColor = if (performance.summary.totalReturn >= 0.0) palette.plPositive else palette.plNegative
                            KpiCard(
                                label = stringResource(R.string.common_totalReturn),
                                value = Formatters.formatSignedMoney(performance.summary.totalReturn, currency, privacy),
                                subtitle = Formatters.formatPercent(performance.summary.totalReturnPercent),
                                valueColor = retColor,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Currency Exposure Card
                    item {
                        SgskCard {
                            Text(
                                text = stringResource(R.string.analytics_currencyExposure),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val exp = allocation.currencyExposure
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(palette.surfaceOverlay),
                            ) {
                                val usdFrac = (exp.usdPercent / 100.0).toFloat().coerceIn(0f, 1f)
                                val thbFrac = (exp.thbPercent / 100.0).toFloat().coerceIn(0f, 1f)
                                if (usdFrac > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .weight(usdFrac)
                                            .height(10.dp)
                                            .background(palette.assetUsStocks),
                                    )
                                }
                                if (thbFrac > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .weight(thbFrac)
                                            .height(10.dp)
                                            .background(palette.assetThaiStocks),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "USD ${Formatters.formatPercent(exp.usdPercent, signed = false, decimals = 1)} (${
                                        Formatters.formatMoney(exp.usd, currency, privacy)
                                    })",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.assetUsStocks,
                                )
                                Text(
                                    text = "THB ${Formatters.formatPercent(exp.thbPercent, signed = false, decimals = 1)} (${
                                        Formatters.formatMoney(exp.thb, currency, privacy)
                                    })",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.assetThaiStocks,
                                )
                            }
                        }
                    }

                    // Top Holdings Concentration
                    item {
                        SgskCard {
                            Text(
                                text = stringResource(R.string.analytics_topConcentration),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                allocation.holdingsConcentration.take(6).forEach { hc ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = hc.displaySymbol,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.textPrimary,
                                            )
                                            Text(
                                                text = hc.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = Formatters.formatPercent(hc.portfolioPercent, signed = false, decimals = 1),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.accent,
                                            )
                                            Text(
                                                text = Formatters.formatMoney(hc.value, currency, privacy),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AnalyticsSubTab.ALLOCATION -> {
                    item {
                        SgskCard {
                            Text(
                                text = stringResource(R.string.alloc_assetDistribution),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                AllocationDonutChart(
                                    slices = slices,
                                    centerTitle = "${slices.size}",
                                    centerSubtitle = stringResource(R.string.dash_classes),
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            DonutLegendList(
                                slices = slices,
                                valueFormatter = { Formatters.formatMoney(it, currency, privacy) },
                            )
                        }
                    }

                    // Target Drift Bars
                    item {
                        SgskCard {
                            Text(
                                text = "Target Drift & Rebalance Guidance",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                allocation.recommendations.forEach { rec ->
                                    val barColor = Formatters.assetColor(rec.assetType, palette)
                                    val driftColor = if (rec.deviationPercent >= 0.0) palette.financialWarning else palette.accent
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = rec.label,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.textPrimary,
                                            )
                                            Text(
                                                text = "Actual ${Formatters.formatPercent(rec.actualPercent, signed = false, decimals = 1)} · Target ${
                                                    Formatters.formatPercent(rec.targetPercent, signed = false, decimals = 1)
                                                } (${Formatters.formatPercent(rec.deviationPercent, signed = true, decimals = 1)})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = driftColor,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(palette.surfaceOverlay),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth((rec.actualPercent / 100.0).toFloat().coerceIn(0f, 1f))
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(barColor),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AnalyticsSubTab.PERFORMANCE -> {
                    // Timeframe selector
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TIMEFRAMES.forEach { tf ->
                                FilterChip(
                                    selected = portfolioState.selectedTimeframe == tf,
                                    onClick = { onSelectTimeframe(tf) },
                                    label = { Text(text = tf) },
                                )
                            }
                        }
                    }

                    // Asset Class Returns
                    item {
                        SgskCard {
                            Text(
                                text = stringResource(R.string.perf_assetTypeReturn),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                performance.assetTypePerformance.forEach { cls ->
                                    val cColor = if (cls.totalReturn >= 0.0) palette.plPositive else palette.plNegative
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cls.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.textPrimary,
                                            )
                                            Text(
                                                text = "Invested ${Formatters.formatMoney(cls.investedCost, currency, privacy)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.textMuted,
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = Formatters.formatSignedMoney(cls.totalReturn, currency, privacy),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = cColor,
                                            )
                                            Text(
                                                text = Formatters.formatPercent(cls.totalReturnPercent),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cColor,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Top Gainers & Losers
                    item {
                        SgskCard {
                            Text(
                                text = stringResource(R.string.perf_topGainers),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.plPositive,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (performance.topGainers.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.analytics_noGainers),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted,
                                )
                            } else {
                                performance.topGainers.forEach { sym ->
                                    PerformanceSymbolRow(
                                        symbol = sym.displaySymbol,
                                        name = sym.name.ifBlank { sym.displaySymbol }.let { if (it.equals(sym.symbol, ignoreCase = true)) sym.displaySymbol else it },
                                        amountText = Formatters.formatSignedMoney(sym.totalReturnAmount, currency, privacy),
                                        pctText = Formatters.formatPercent(sym.totalReturnPercent),
                                        positive = true,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.perf_topLosers),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.plNegative,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (performance.topLosers.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.analytics_noLosers),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted,
                                )
                            } else {
                                performance.topLosers.forEach { sym ->
                                    PerformanceSymbolRow(
                                        symbol = sym.displaySymbol,
                                        name = sym.name.ifBlank { sym.displaySymbol }.let { if (it.equals(sym.symbol, ignoreCase = true)) sym.displaySymbol else it },
                                        amountText = Formatters.formatSignedMoney(sym.totalReturnAmount, currency, privacy),
                                        pctText = Formatters.formatPercent(sym.totalReturnPercent),
                                        positive = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PerformanceSymbolRow(
    symbol: String,
    name: String,
    amountText: String,
    pctText: String,
    positive: Boolean,
) {
    val palette = LocalSgskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
            )
            Text(
                text = name,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = pctText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (positive) palette.plPositive else palette.plNegative,
            )
            Text(
                text = amountText,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
        }
    }
}
