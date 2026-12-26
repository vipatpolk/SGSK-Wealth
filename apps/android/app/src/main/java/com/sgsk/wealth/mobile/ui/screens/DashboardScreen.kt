package com.sgsk.wealth.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.sgsk.wealth.mobile.ui.components.SectionHeader
import com.sgsk.wealth.mobile.ui.components.SgskCard
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    portfolioState: PortfolioUiState,
    prefs: UserPreferences,
    onRefresh: () -> Unit,
    onNavigateToHoldings: () -> Unit,
    onNavigateToAnalytics: () -> Unit,
    onNavigateToDividends: () -> Unit,
    onNavigateToTransactions: () -> Unit,
    onNavigateToTools: () -> Unit,
    onOpenLocalData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSgskColors.current
    val summary = portfolioState.holdings.summary
    val openPositions = portfolioState.holdings.openPositions
    val closedPositions = portfolioState.holdings.closedPositions
    val dividends = portfolioState.dividends
    val currency = prefs.currency
    val privacy = prefs.privacyMode

    val totalLots = remember(openPositions) { openPositions.sumOf { it.lots.size } }

    val donutSlices = remember(portfolioState.allocation.recommendations, openPositions, palette) {
        if (portfolioState.allocation.recommendations.isNotEmpty()) {
            portfolioState.allocation.recommendations.map { rec ->
                DonutSlice(
                    label = rec.label,
                    value = rec.currentValue,
                    percent = rec.actualPercent,
                    color = Formatters.assetColor(rec.assetType, palette),
                )
            }
        } else {
            val total = openPositions.sumOf { it.holdingValue }.coerceAtLeast(1.0)
            openPositions.groupBy { it.assetType }.map { (type, list) ->
                val sum = list.sumOf { it.holdingValue }
                DonutSlice(
                    label = list.first().assetTypeLabel,
                    value = sum,
                    percent = (sum / total) * 100.0,
                    color = Formatters.assetColor(type, palette),
                )
            }.sortedByDescending { it.value }
        }
    }

    val topGainers = remember(openPositions) {
        openPositions.filter { it.unrealizedPL > 0.0 }
            .sortedByDescending { it.unrealizedPLPercent }
            .take(3)
    }
    val topLosers = remember(openPositions) {
        openPositions.filter { it.unrealizedPL < 0.0 }
            .sortedBy { it.unrealizedPLPercent }
            .take(3)
    }

    val pvdPositions = remember(openPositions) {
        openPositions.filter { it.assetType == "provident-fund" }
    }

    val recentTrades = remember(portfolioState.holdings.transactionSummaries) {
        portfolioState.holdings.transactionSummaries
            .orEmpty()
            .flatMap { it.transactions }
            .sortedByDescending { Formatters.parseSortDate(it.date) }
            .take(5)
    }

    PullToRefreshBox(
        isRefreshing = portfolioState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard-view")
            .semantics { contentDescription = "dashboard-view" },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (portfolioState.isLocalMode && openPositions.isEmpty() && closedPositions.isEmpty()) {
                item {
                    SgskCard {
                        Text(
                            text = stringResource(R.string.dash_execDashboard),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Guest mode active. Load sample holdings or import CSV transactions to explore your portfolio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        androidx.compose.material3.Button(onClick = onOpenLocalData) {
                            Text(text = "Manage Local Data")
                        }
                    }
                }
            }

            // Hero Net Worth Card
            item {
                SgskCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.dash_totalNetValue),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textSecondary,
                        )
                        Text(
                            text = stringResource(
                                R.string.app_rateLabel,
                                String.format(java.util.Locale.US, "%.2f", portfolioState.exchangeRate),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = Formatters.formatMoney(summary.totalValue, currency, privacy),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${stringResource(R.string.dash_approx)} ${
                                Formatters.formatSecondaryCurrency(
                                    summary.totalValue,
                                    currency,
                                    portfolioState.exchangeRate,
                                    privacy,
                                )
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                        val returnColor = if (summary.totalReturn >= 0.0) palette.plPositive else palette.plNegative
                        Text(
                            text = "${Formatters.formatSignedMoney(summary.totalReturn, currency, privacy)} (${
                                Formatters.formatPercent(summary.totalReturnPercent)
                            })",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = returnColor,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.dash_activeLots, openPositions.size.toString(), totalLots.toString()),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
            }

            // 6 KPI Cards (2 + 2 + 2)
            item {
                val totalReturnWithDiv = summary.totalReturn + dividends.totalNetDividends
                val totalReturnWithDivPct = if (summary.totalInvested > 0.0) {
                    (totalReturnWithDiv / summary.totalInvested) * 100.0
                } else {
                    0.0
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KpiCard(
                            label = stringResource(R.string.dash_investedCapital),
                            value = Formatters.formatMoney(summary.openInvested, currency, privacy),
                            subtitle = stringResource(R.string.dash_openPosCount, openPositions.size.toString()),
                            modifier = Modifier.weight(1f),
                        )
                        val uColor = if (summary.totalUnrealizedPL >= 0.0) palette.plPositive else palette.plNegative
                        KpiCard(
                            label = stringResource(R.string.dash_unrealizedPL),
                            value = Formatters.formatSignedMoney(summary.totalUnrealizedPL, currency, privacy),
                            subtitle = Formatters.formatPercent(summary.totalUnrealizedPLPercent),
                            valueColor = uColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val rColor = if (summary.totalRealizedPL >= 0.0) palette.plPositive else palette.plNegative
                        KpiCard(
                            label = stringResource(R.string.dash_realizedGains),
                            value = Formatters.formatSignedMoney(summary.totalRealizedPL, currency, privacy),
                            subtitle = stringResource(R.string.dash_closedTradesCount, closedPositions.size.toString()),
                            valueColor = rColor,
                            modifier = Modifier.weight(1f),
                        )
                        val tColor = if (summary.totalReturn >= 0.0) palette.plPositive else palette.plNegative
                        KpiCard(
                            label = stringResource(R.string.common_totalReturn),
                            value = Formatters.formatSignedMoney(summary.totalReturn, currency, privacy),
                            subtitle = Formatters.formatPercent(summary.totalReturnPercent),
                            valueColor = tColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val divRetColor = if (totalReturnWithDiv >= 0.0) palette.plPositive else palette.plNegative
                        KpiCard(
                            label = stringResource(R.string.perf_totalReturnWithDividend),
                            value = if (portfolioState.isDividendsPending) {
                                "—"
                            } else {
                                Formatters.formatSignedMoney(totalReturnWithDiv, currency, privacy)
                            },
                            subtitle = if (portfolioState.isDividendsPending) {
                                stringResource(R.string.common_loadingDots)
                            } else {
                                Formatters.formatPercent(totalReturnWithDivPct)
                            },
                            valueColor = if (portfolioState.isDividendsPending) palette.textMuted else divRetColor,
                            modifier = Modifier.weight(1f),
                        )
                        // 6th KPI: Projected Dividends — strictly guarded with "—" while isDividendsPending
                        KpiCard(
                            label = stringResource(R.string.dash_projectedDividend),
                            value = if (portfolioState.isDividendsPending) {
                                "—"
                            } else {
                                Formatters.formatMoney(dividends.projectedAnnualDividends, currency, privacy)
                            },
                            subtitle = if (portfolioState.isDividendsPending) {
                                stringResource(R.string.common_loadingDots)
                            } else {
                                "${stringResource(R.string.dash_currShort)} ${
                                    Formatters.formatPercent(dividends.portfolioDividendYield, signed = false)
                                } · ${stringResource(R.string.dash_yocShort)} ${
                                    Formatters.formatPercent(dividends.portfolioYieldOnCost, signed = false)
                                }"
                            },
                            valueColor = palette.financialDividend,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onNavigateToDividends() },
                        )
                    }
                }
            }

            // Asset Allocation Donut Card
            item {
                SgskCard {
                    SectionHeader(
                        title = stringResource(R.string.dash_assetAllocation),
                        subtitle = stringResource(R.string.dash_assetAllocationSub),
                        actionLabel = stringResource(R.string.dash_allocationBtn),
                        onActionClick = onNavigateToAnalytics,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        AllocationDonutChart(
                            slices = donutSlices,
                            centerTitle = "${donutSlices.size}",
                            centerSubtitle = stringResource(R.string.dash_classes),
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    DonutLegendList(
                        slices = donutSlices,
                        valueFormatter = { Formatters.formatMoney(it, currency, privacy) },
                    )
                }
            }

            // Top Movers Card
            item {
                SgskCard {
                    SectionHeader(
                        title = stringResource(R.string.dash_topMovers),
                        subtitle = "${stringResource(R.string.dash_profitable, topGainers.size.toString())} · ${
                            stringResource(R.string.dash_down, topLosers.size.toString())
                        }",
                        actionLabel = stringResource(R.string.dash_performanceBtn),
                        onActionClick = onNavigateToAnalytics,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.dash_topGainers),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.plPositive,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (topGainers.isEmpty()) {
                        Text(
                            text = stringResource(R.string.dash_noPositive),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    } else {
                        topGainers.forEach { pos ->
                            MoverRow(
                                symbol = pos.displaySymbol,
                                name = pos.name,
                                plText = Formatters.formatSignedMoney(pos.unrealizedPL, currency, privacy),
                                pctText = Formatters.formatPercent(pos.unrealizedPLPercent),
                                isPositive = true,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.dash_topLagging),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.plNegative,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (topLosers.isEmpty()) {
                        Text(
                            text = stringResource(R.string.dash_noLagging),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    } else {
                        topLosers.forEach { pos ->
                            MoverRow(
                                symbol = pos.displaySymbol,
                                name = pos.name,
                                plText = Formatters.formatSignedMoney(pos.unrealizedPL, currency, privacy),
                                pctText = Formatters.formatPercent(pos.unrealizedPLPercent),
                                isPositive = false,
                            )
                        }
                    }
                }
            }

            // PVD Snapshot (if any PVD holdings exist)
            if (pvdPositions.isNotEmpty()) {
                item {
                    val pvdTotal = pvdPositions.sumOf { it.holdingValue }
                    val pvdCost = pvdPositions.sumOf { it.totalCost }
                    val pvdGain = pvdTotal - pvdCost
                    val pvdGainPct = if (pvdCost > 0.0) (pvdGain / pvdCost) * 100.0 else 0.0
                    SgskCard {
                        SectionHeader(
                            title = stringResource(R.string.dash_pvdTitle),
                            subtitle = stringResource(R.string.dash_pvdMultiFunds, pvdPositions.size.toString()),
                            actionLabel = stringResource(R.string.dash_holdingsBtn),
                            onActionClick = onNavigateToHoldings,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = Formatters.formatMoney(pvdTotal, currency, privacy),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = palette.assetProvidentFund,
                        )
                        Text(
                            text = "${Formatters.formatSignedMoney(pvdGain, currency, privacy)} (${
                                Formatters.formatPercent(pvdGainPct)
                            })",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (pvdGain >= 0.0) palette.plPositive else palette.plNegative,
                        )
                    }
                }
            }

            // Recent Trades Card
            item {
                SgskCard {
                    SectionHeader(
                        title = stringResource(R.string.dash_recentActivity),
                        subtitle = stringResource(R.string.dash_recentActivitySub),
                        actionLabel = stringResource(R.string.dash_historyBtn),
                        onActionClick = onNavigateToTransactions,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (recentTrades.isEmpty()) {
                        Text(
                            text = stringResource(R.string.dash_noRecentTx),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recentTrades.forEach { tx ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${Formatters.displaySymbol(tx.symbol)} · ${tx.type}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.textPrimary,
                                        )
                                        Text(
                                            text = "${Formatters.formatDate(tx.date)} · ${Formatters.formatQuantity(tx.quantity)} @ ${
                                                Formatters.formatMoney(tx.price, tx.currency, privacy)
                                            }",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textMuted,
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatMoney(tx.totalAmount, tx.currency, privacy),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (tx.type == "BUY" || tx.type == "EXCHANGE_IN") {
                                            palette.accent
                                        } else {
                                            palette.plPositive
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Tools Launcher
            item {
                SgskCard {
                    SectionHeader(
                        title = stringResource(R.string.dash_toolsHub),
                        subtitle = stringResource(R.string.dash_toolsHubSub),
                        actionLabel = stringResource(R.string.dash_toolsBtn),
                        onActionClick = onNavigateToTools,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickToolChip(
                            badge = stringResource(R.string.dash_dcaBadge),
                            title = stringResource(R.string.dash_avgCostTitle),
                            onClick = onNavigateToTools,
                            modifier = Modifier.weight(1f),
                        )
                        QuickToolChip(
                            badge = stringResource(R.string.dash_growthBadge),
                            title = stringResource(R.string.dash_tvmTitle),
                            onClick = onNavigateToTools,
                            modifier = Modifier.weight(1f),
                        )
                        QuickToolChip(
                            badge = stringResource(R.string.dash_simBadge),
                            title = stringResource(R.string.dash_rebalanceTitle),
                            onClick = onNavigateToTools,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoverRow(
    symbol: String,
    name: String,
    plText: String,
    pctText: String,
    isPositive: Boolean,
) {
    val palette = LocalSgskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = pctText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (isPositive) palette.plPositive else palette.plNegative,
            )
            Text(
                text = plText,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
    }
}

@Composable
private fun QuickToolChip(
    badge: String,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSgskColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceOverlay)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            color = palette.accent,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
