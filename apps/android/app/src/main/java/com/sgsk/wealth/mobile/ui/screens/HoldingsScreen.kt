package com.sgsk.wealth.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.sgsk.wealth.mobile.data.model.ClosedPortfolioPosition
import com.sgsk.wealth.mobile.data.model.FundFactsheetResponse
import com.sgsk.wealth.mobile.data.model.PortfolioPosition
import com.sgsk.wealth.mobile.data.model.UserPreferences
import com.sgsk.wealth.mobile.data.portfolio.PortfolioUiState
import com.sgsk.wealth.mobile.domain.Formatters
import com.sgsk.wealth.mobile.ui.components.AssetBadge
import com.sgsk.wealth.mobile.ui.components.SgskCard
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors

private enum class HoldingsMode { MARKET, PVD }
private enum class HoldingsSort(val label: String) {
    VALUE("Value"),
    PL_PCT("Return %"),
    PL_AMT("P/L"),
    SYMBOL("A-Z"),
}

private val ASSET_FILTER_CHIPS = listOf(
    "all" to "All",
    "us-stock" to "U.S.",
    "thai-stock" to "Thai",
    "mutual-fund" to "Funds",
    "crypto" to "Crypto",
    "bond" to "Bonds",
    "provident-fund" to "PVD",
    "closed-position" to "Closed",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoldingsScreen(
    portfolioState: PortfolioUiState,
    prefs: UserPreferences,
    onRefresh: () -> Unit,
    onLoadFactsheet: suspend (String, String, String?) -> Result<FundFactsheetResponse>,
    onViewSymbolTransactions: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSgskColors.current
    var mode by remember { mutableStateOf(HoldingsMode.MARKET) }
    var selectedFilter by remember { mutableStateOf("all") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSort by remember { mutableStateOf(HoldingsSort.VALUE) }
    var expandedSymbols by remember { mutableStateOf(setOf<String>()) }
    var factsheetTarget by remember { mutableStateOf<Triple<String, String, String?>?>(null) }

    val openPositions = portfolioState.holdings.openPositions
    val closedPositions = portfolioState.holdings.closedPositions
    val pvdPositions = remember(openPositions) { openPositions.filter { it.assetType == "provident-fund" } }

    val isClosedFilter = selectedFilter == "closed-position"
    val filteredOpen = remember(openPositions, selectedFilter, searchQuery, selectedSort) {
        if (isClosedFilter) return@remember emptyList()
        val q = searchQuery.trim().lowercase()
        openPositions.filter { pos ->
            (selectedFilter == "all" || pos.assetType == selectedFilter) &&
                (q.isEmpty() || pos.symbol.lowercase().contains(q) || pos.name.lowercase().contains(q))
        }.let { list ->
            when (selectedSort) {
                HoldingsSort.VALUE -> list.sortedByDescending { it.holdingValue }
                HoldingsSort.PL_PCT -> list.sortedByDescending { it.unrealizedPLPercent }
                HoldingsSort.PL_AMT -> list.sortedByDescending { it.unrealizedPL }
                HoldingsSort.SYMBOL -> list.sortedBy { it.displaySymbol }
            }
        }
    }

    val filteredClosed = remember(closedPositions, selectedFilter, searchQuery, selectedSort) {
        if (!isClosedFilter && selectedFilter != "all") return@remember emptyList()
        val q = searchQuery.trim().lowercase()
        closedPositions.filter { pos ->
            q.isEmpty() || pos.symbol.lowercase().contains(q) || pos.name.lowercase().contains(q)
        }.let { list ->
            when (selectedSort) {
                HoldingsSort.VALUE -> list.sortedByDescending { it.totalProceeds }
                HoldingsSort.PL_PCT -> list.sortedByDescending { it.realizedPLPercent }
                HoldingsSort.PL_AMT -> list.sortedByDescending { it.realizedPL }
                HoldingsSort.SYMBOL -> list.sortedBy { it.displaySymbol }
            }
        }
    }

    factsheetTarget?.let { (sym, type, fundName) ->
        FundFactsheetSheet(
            symbol = sym,
            assetType = type,
            fundName = fundName,
            onLoadFactsheet = onLoadFactsheet,
            onDismiss = { factsheetTarget = null },
        )
    }

    PullToRefreshBox(
        isRefreshing = portfolioState.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("holdings-view")
            .semantics { contentDescription = "holdings-view" },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Market vs PVD Segmented Switcher
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == HoldingsMode.MARKET,
                        onClick = { mode = HoldingsMode.MARKET },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) {
                        Text(text = stringResource(R.string.holdings_subtabMarket), maxLines = 1)
                    }
                    SegmentedButton(
                        selected = mode == HoldingsMode.PVD,
                        onClick = { mode = HoldingsMode.PVD },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) {
                        Text(text = stringResource(R.string.holdings_subtabPvd), maxLines = 1)
                    }
                }
            }

            if (mode == HoldingsMode.PVD) {
                item {
                    PvdHoldingsSection(
                        pvdPositions = pvdPositions,
                        currency = prefs.currency,
                        privacyMode = prefs.privacyMode,
                        onOpenFactsheet = { pos -> factsheetTarget = Triple(pos.symbol, pos.assetType, pos.pvdFundName) },
                    )
                }
            } else {
                // 8 Asset-class filter chips
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ASSET_FILTER_CHIPS.forEach { (id, label) ->
                            FilterChip(
                                selected = selectedFilter == id,
                                onClick = { selectedFilter = id },
                                label = { Text(text = label) },
                            )
                        }
                    }
                }

                // Search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(text = stringResource(R.string.common_searchPlaceholder)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    )
                }

                // Sort chips
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.holdings_sortBy),
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textMuted,
                        )
                        HoldingsSort.entries.forEach { sortOpt ->
                            FilterChip(
                                selected = selectedSort == sortOpt,
                                onClick = { selectedSort = sortOpt },
                                label = { Text(text = sortOpt.label) },
                            )
                        }
                    }
                }

                // Open Positions
                if (!isClosedFilter) {
                    if (filteredOpen.isEmpty()) {
                        item {
                            SgskCard {
                                Text(
                                    text = stringResource(R.string.holdings_emptyOpenTitle),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.holdings_emptyHint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted,
                                )
                            }
                        }
                    } else {
                        items(filteredOpen, key = { "open-${it.symbol}" }) { pos ->
                            val isExpanded = pos.symbol in expandedSymbols
                            OpenPositionCard(
                                pos = pos,
                                isExpanded = isExpanded,
                                prefs = prefs,
                                onToggleExpand = {
                                    expandedSymbols = if (isExpanded) {
                                        expandedSymbols - pos.symbol
                                    } else {
                                        expandedSymbols + pos.symbol
                                    }
                                },
                                onOpenFactsheet = { factsheetTarget = Triple(pos.symbol, pos.assetType, pos.pvdFundName) },
                                onViewTrades = { onViewSymbolTransactions(pos.symbol) },
                            )
                        }
                    }
                }

                // Closed Positions
                if (filteredClosed.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.holdings_closedPositions),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(filteredClosed, key = { "closed-${it.symbol}" }) { closed ->
                        ClosedPositionCard(
                            pos = closed,
                            prefs = prefs,
                            onViewTrades = { onViewSymbolTransactions(closed.symbol) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenPositionCard(
    pos: PortfolioPosition,
    isExpanded: Boolean,
    prefs: UserPreferences,
    onToggleExpand: () -> Unit,
    onOpenFactsheet: () -> Unit,
    onViewTrades: () -> Unit,
) {
    val palette = LocalSgskColors.current
    val currency = prefs.currency
    val privacy = prefs.privacyMode
    val plColor = if (pos.unrealizedPL >= 0.0) palette.plPositive else palette.plNegative
    val isFund = pos.assetType == "mutual-fund" || pos.assetType == "provident-fund"

    SgskCard(modifier = Modifier.clickable { onToggleExpand() }) {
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
                        text = pos.displaySymbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    AssetBadge(assetType = pos.assetType, label = pos.assetTypeLabel)
                }
                Text(
                    text = pos.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = palette.textSecondary,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "${Formatters.formatQuantity(pos.totalShares)} · ${stringResource(R.string.holdings_lotsCount, pos.lots.size.toString())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
                Text(
                    text = "Avg ${Formatters.formatMoney(pos.averageCost, currency, privacy)} → ${
                        Formatters.formatMoney(pos.currentPrice, currency, privacy)
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatMoney(pos.holdingValue, currency, privacy),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "${Formatters.formatSignedMoney(pos.unrealizedPL, currency, privacy)} (${
                        Formatters.formatPercent(pos.unrealizedPLPercent)
                    })",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = plColor,
                )
            }
        }

        if (isExpanded) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = palette.border)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.summary_fifoLots),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textSecondary,
                )
                Row {
                    if (isFund) {
                        TextButton(onClick = onOpenFactsheet) {
                            Text(text = "Factsheet", color = palette.accent)
                        }
                    }
                    TextButton(onClick = onViewTrades) {
                        Text(text = stringResource(R.string.summary_viewTrades), color = palette.accent)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pos.lots.forEachIndexed { idx, lot ->
                    val lotPlColor = if (lot.unrealizedPL >= 0.0) palette.plPositive else palette.plNegative
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceOverlay)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lot #${idx + 1} · ${Formatters.formatDate(lot.purchaseDate)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${Formatters.formatQuantity(lot.quantity)} @ ${
                                    Formatters.formatMoney(lot.costBasis, currency, privacy)
                                }",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = Formatters.formatMoney(lot.holdingValue, currency, privacy),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${Formatters.formatSignedMoney(lot.unrealizedPL, currency, privacy)} (${
                                    Formatters.formatPercent(lot.unrealizedPLPercent)
                                })",
                                style = MaterialTheme.typography.labelSmall,
                                color = lotPlColor,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClosedPositionCard(
    pos: ClosedPortfolioPosition,
    prefs: UserPreferences,
    onViewTrades: () -> Unit,
) {
    val palette = LocalSgskColors.current
    val currency = prefs.currency
    val privacy = prefs.privacyMode
    val plColor = if (pos.realizedPL >= 0.0) palette.plPositive else palette.plNegative

    SgskCard(modifier = Modifier.clickable { onViewTrades() }) {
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
                        text = pos.displaySymbol,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    AssetBadge(assetType = pos.assetType, label = pos.assetTypeLabel)
                }
                Text(
                    text = "${Formatters.formatQuantity(pos.closedShares)} closed · Buy ${
                        Formatters.formatMoney(pos.averageBuyPrice, currency, privacy)
                    } → Sell ${Formatters.formatMoney(pos.averageSellPrice, currency, privacy)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatSignedMoney(pos.realizedPL, currency, privacy),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = plColor,
                )
                Text(
                    text = Formatters.formatPercent(pos.realizedPLPercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = plColor,
                )
            }
        }
    }
}
