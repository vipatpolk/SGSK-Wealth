package com.sgsk.wealth.mobile.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sgsk.wealth.mobile.data.model.AppCurrency
import com.sgsk.wealth.mobile.data.model.PortfolioPosition
import com.sgsk.wealth.mobile.data.model.UserPreferences
import com.sgsk.wealth.mobile.data.portfolio.PortfolioUiState
import com.sgsk.wealth.mobile.domain.Calculators
import com.sgsk.wealth.mobile.domain.CompoundingFrequency
import com.sgsk.wealth.mobile.domain.Formatters
import com.sgsk.wealth.mobile.domain.PositionSnapshot
import com.sgsk.wealth.mobile.domain.RebalanceMode
import com.sgsk.wealth.mobile.domain.SimulatedStep
import com.sgsk.wealth.mobile.domain.TradeAction
import com.sgsk.wealth.mobile.domain.TvmSolveMode
import com.sgsk.wealth.mobile.ui.components.KpiCard
import com.sgsk.wealth.mobile.ui.components.SgskCard
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors

private enum class ToolsSubTab(val label: String) {
    AVG_COST("Avg Cost"),
    TVM("TVM"),
    REBALANCE("Rebalance"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    portfolioState: PortfolioUiState,
    prefs: UserPreferences,
    modifier: Modifier = Modifier,
) {
    var selectedTool by remember { mutableStateOf(ToolsSubTab.AVG_COST) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("tools-view")
            .semantics { contentDescription = "tools-view" },
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ToolsSubTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = selectedTool == tab,
                        onClick = { selectedTool = tab },
                        shape = SegmentedButtonDefaults.itemShape(idx, ToolsSubTab.entries.size),
                    ) {
                        Text(text = tab.label, maxLines = 1)
                    }
                }
            }
        }

        when (selectedTool) {
            ToolsSubTab.AVG_COST -> item { AvgCostCalculatorCard(prefs.currency) }
            ToolsSubTab.TVM -> item { TvmCalculatorCard(prefs.currency) }
            ToolsSubTab.REBALANCE -> item {
                RebalancePlannerCard(
                    positions = portfolioState.holdings.openPositions,
                    currency = prefs.currency,
                )
            }
        }
    }
}

@Composable
private fun AvgCostCalculatorCard(currency: AppCurrency) {
    val palette = LocalSgskColors.current
    var curSharesText by remember { mutableStateOf("100") }
    var curAvgText by remember { mutableStateOf("150") }
    var mktPriceText by remember { mutableStateOf("120") }
    var addSharesText by remember { mutableStateOf("50") }
    var addPriceText by remember { mutableStateOf("115") }
    var feePctText by remember { mutableStateOf("0.15") }
    var targetAvgText by remember { mutableStateOf("135") }

    val curShares = curSharesText.toDoubleOrNull() ?: 0.0
    val curAvg = curAvgText.toDoubleOrNull() ?: 0.0
    val mktPrice = mktPriceText.toDoubleOrNull() ?: 0.0
    val addShares = addSharesText.toDoubleOrNull() ?: 0.0
    val addPrice = addPriceText.toDoubleOrNull() ?: 0.0
    val feePct = feePctText.toDoubleOrNull() ?: 0.0
    val targetAvg = targetAvgText.toDoubleOrNull() ?: 0.0

    val sim = remember(curShares, curAvg, mktPrice, addShares, addPrice, feePct) {
        Calculators.simulateAvgCost(
            initial = PositionSnapshot(
                totalShares = curShares,
                totalCost = curShares * curAvg,
                averageCost = curAvg,
                currentPrice = mktPrice,
            ),
            steps = listOf(SimulatedStep(TradeAction.BUY, addShares, addPrice, feePct)),
        )
    }

    val goal = remember(curShares, curAvg, targetAvg, addPrice, feePct) {
        Calculators.solveTargetAvgCostGoal(curShares, curAvg, targetAvg, addPrice, feePct)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SgskCard {
            Text(
                text = "Average Cost Simulator",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField("Current Shares", curSharesText, { curSharesText = it }, Modifier.weight(1f))
                DecimalField("Current Avg Cost", curAvgText, { curAvgText = it }, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField("Market Price", mktPriceText, { mktPriceText = it }, Modifier.weight(1f))
                DecimalField("Fee %", feePctText, { feePctText = it }, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField("Buy Shares", addSharesText, { addSharesText = it }, Modifier.weight(1f))
                DecimalField("Buy Price", addPriceText, { addPriceText = it }, Modifier.weight(1f))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KpiCard(
                label = "New Avg Cost",
                value = Formatters.formatMoney(sim.averageCost, currency),
                subtitle = "Δ ${Formatters.formatPercent(sim.deltaAvgCostPercent)}",
                valueColor = palette.accent,
                modifier = Modifier.weight(1f),
            )
            KpiCard(
                label = "New Total Shares",
                value = Formatters.formatQuantity(sim.totalShares),
                subtitle = "Outlay ${Formatters.formatMoney(sim.totalOutlay, currency)}",
                modifier = Modifier.weight(1f),
            )
        }

        SgskCard {
            Text(
                text = "Target Avg Cost Solver",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            DecimalField("Target Avg Cost", targetAvgText, { targetAvgText = it }, Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(10.dp))
            if (goal.isValid) {
                Text(
                    text = "Buy ${Formatters.formatQuantity(goal.requiredShares)} shares (${
                        Formatters.formatMoney(goal.totalOutlay, currency)
                    } incl. fees)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.plPositive,
                )
            } else {
                Text(
                    text = goal.errorMessage ?: "Invalid inputs",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.plNegative,
                )
            }
        }
    }
}

@Composable
private fun TvmCalculatorCard(currency: AppCurrency) {
    val palette = LocalSgskColors.current
    var solveMode by remember { mutableStateOf(TvmSolveMode.FV) }
    var freq by remember { mutableStateOf(CompoundingFrequency.MONTHLY) }
    var pvText by remember { mutableStateOf("100000") }
    var pmtText by remember { mutableStateOf("10000") }
    var rateText by remember { mutableStateOf("8") }
    var yearsText by remember { mutableStateOf("15") }
    var targetFvText by remember { mutableStateOf("5000000") }

    val res = remember(solveMode, freq, pvText, pmtText, rateText, yearsText, targetFvText) {
        Calculators.calculateTVM(
            mode = solveMode,
            presentValue = pvText.toDoubleOrNull() ?: 0.0,
            payment = pmtText.toDoubleOrNull() ?: 0.0,
            annualRatePct = rateText.toDoubleOrNull() ?: 0.0,
            years = yearsText.toDoubleOrNull() ?: 0.0,
            targetFutureValue = targetFvText.toDoubleOrNull() ?: 0.0,
            compounding = freq,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SgskCard {
            Text(
                text = "TVM Compounding Calculator",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TvmSolveMode.entries.forEach { m ->
                    FilterChip(
                        selected = solveMode == m,
                        onClick = { solveMode = m },
                        label = { Text("Solve ${m.name}") },
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CompoundingFrequency.entries.forEach { f ->
                    FilterChip(
                        selected = freq == f,
                        onClick = { freq = f },
                        label = { Text(f.label) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (solveMode != TvmSolveMode.PV) {
                    DecimalField("Present Value", pvText, { pvText = it }, Modifier.weight(1f))
                }
                if (solveMode != TvmSolveMode.PMT) {
                    DecimalField("Periodic Payment", pmtText, { pmtText = it }, Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (solveMode != TvmSolveMode.RATE) {
                    DecimalField("Annual Rate %", rateText, { rateText = it }, Modifier.weight(1f))
                }
                if (solveMode != TvmSolveMode.N) {
                    DecimalField("Years", yearsText, { yearsText = it }, Modifier.weight(1f))
                }
            }
            if (solveMode != TvmSolveMode.FV) {
                Spacer(modifier = Modifier.height(8.dp))
                DecimalField("Target Future Value", targetFvText, { targetFvText = it }, Modifier.fillMaxWidth())
            }
        }

        if (!res.isValid) {
            SgskCard {
                Text(
                    text = res.errorMessage ?: "Invalid TVM parameters",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.plNegative,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KpiCard(
                    label = "Future Value",
                    value = Formatters.formatMoney(res.futureValue, currency),
                    subtitle = "${res.multiplier}x · EAR ${Formatters.formatPercent(res.effectiveAnnualRatePct, signed = false)}",
                    valueColor = palette.plPositive,
                    modifier = Modifier.weight(1f),
                )
                KpiCard(
                    label = "Interest Earned",
                    value = Formatters.formatMoney(res.totalInterestEarned, currency),
                    subtitle = "Invested ${Formatters.formatMoney(res.totalInvested, currency)}",
                    valueColor = palette.accent,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun RebalancePlannerCard(
    positions: List<PortfolioPosition>,
    currency: AppCurrency,
) {
    val palette = LocalSgskColors.current
    var mode by remember { mutableStateOf(RebalanceMode.STANDARD) }
    var cashDepositText by remember { mutableStateOf("50000") }

    val activePositions = remember(positions) { positions.filter { it.holdingValue > 0.0 }.take(12) }
    val targets = remember(activePositions) {
        mutableStateMapOf<String, Double>().apply {
            putAll(Calculators.equalWeights(activePositions.map { it.symbol }))
        }
    }

    if (activePositions.isEmpty()) {
        SgskCard {
            Text(
                text = "Rebalance Planner",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Add open positions (or load sample local portfolio) to simulate target allocation rebalancing.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }
        return
    }

    val plan = Calculators.calculateRebalance(
        positions = activePositions,
        targetPercents = targets.toMap(),
        mode = mode,
        cashDeposit = cashDepositText.toDoubleOrNull() ?: 0.0,
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SgskCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Rebalance Planner",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                OutlinedButton(
                    onClick = {
                        targets.clear()
                        targets.putAll(Calculators.equalWeights(activePositions.map { it.symbol }))
                    },
                ) {
                    Text(text = "Equal Weight")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = mode == RebalanceMode.STANDARD,
                    onClick = { mode = RebalanceMode.STANDARD },
                    label = { Text("Buy/Sell") },
                )
                FilterChip(
                    selected = mode == RebalanceMode.NO_SELL_MIN_INFLOW,
                    onClick = { mode = RebalanceMode.NO_SELL_MIN_INFLOW },
                    label = { Text("No-Sell Min Cash") },
                )
                FilterChip(
                    selected = mode == RebalanceMode.NO_SELL_CASH_DEPOSIT,
                    onClick = { mode = RebalanceMode.NO_SELL_CASH_DEPOSIT },
                    label = { Text("Cash Deposit") },
                )
            }
            if (mode == RebalanceMode.NO_SELL_CASH_DEPOSIT) {
                Spacer(modifier = Modifier.height(8.dp))
                DecimalField("Cash Deposit", cashDepositText, { cashDepositText = it }, Modifier.fillMaxWidth())
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KpiCard(
                label = "Total Buy",
                value = Formatters.formatMoney(plan.totalBuyAmount, currency),
                valueColor = palette.plPositive,
                modifier = Modifier.weight(1f),
            )
            KpiCard(
                label = if (mode == RebalanceMode.STANDARD) "Total Sell" else "Cash Needed",
                value = Formatters.formatMoney(
                    if (mode == RebalanceMode.STANDARD) plan.totalSellAmount else plan.cashRequired,
                    currency,
                ),
                valueColor = palette.accent,
                modifier = Modifier.weight(1f),
            )
        }

        SgskCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plan.items.forEach { item ->
                    val actionColor = when (item.action) {
                        "BUY" -> palette.plPositive
                        "SELL" -> palette.plNegative
                        else -> palette.textMuted
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.displaySymbol} · ${
                                    Formatters.formatPercent(item.currentPercent, signed = false, decimals = 1)
                                } → ${Formatters.formatPercent(item.targetPercent, signed = false, decimals = 1)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "${item.action} ${Formatters.formatMoney(kotlin.math.abs(item.deltaValue), currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = actionColor,
                            )
                        }
                        DecimalField(
                            label = "Target %",
                            value = String.format(java.util.Locale.US, "%.1f", targets[item.symbol] ?: 0.0),
                            onValueChange = { str ->
                                str.toDoubleOrNull()?.let { targets[item.symbol] = it.coerceIn(0.0, 100.0) }
                            },
                            modifier = Modifier.weight(0.55f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DecimalField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
