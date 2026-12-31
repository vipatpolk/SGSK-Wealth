package com.sgsk.wealth.mobile.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sgsk.wealth.mobile.data.model.FundFactsheetResponse
import com.sgsk.wealth.mobile.domain.Formatters
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FundFactsheetSheet(
    symbol: String,
    assetType: String,
    fundName: String? = null,
    onLoadFactsheet: suspend (String, String, String?) -> Result<FundFactsheetResponse>,
    onDismiss: () -> Unit,
) {
    val palette = LocalSgskColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isLoading by remember(symbol, fundName) { mutableStateOf(true) }
    var factsheet by remember(symbol, fundName) { mutableStateOf<FundFactsheetResponse?>(null) }
    var errorMsg by remember(symbol, fundName) { mutableStateOf<String?>(null) }

    LaunchedEffect(symbol, assetType, fundName) {
        isLoading = true
        errorMsg = null
        val res = onLoadFactsheet(symbol, assetType, fundName)
        factsheet = res.getOrNull()
        errorMsg = res.exceptionOrNull()?.message
        isLoading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surfaceRaised,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = Formatters.displaySymbol(symbol),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = palette.accent)
                    }
                }
                errorMsg != null || factsheet == null -> {
                    Text(
                        text = errorMsg ?: "SEC factsheet data is currently unavailable for this fund.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.plNegative,
                    )
                }
                else -> {
                    val fs = factsheet!!
                    if (!fs.fundName.isNullOrBlank()) {
                        Text(
                            text = fs.fundName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                    if (!fs.amcName.isNullOrBlank()) {
                        FactsheetRow("AMC", fs.amcName)
                    }
                    if (!fs.aimcType.isNullOrBlank()) {
                        FactsheetRow("AIMC Category", fs.aimcType)
                    }
                    if (!fs.riskLevel.isNullOrBlank()) {
                        FactsheetRow("Risk Level", "Level ${fs.riskLevel}${fs.riskDescription?.let { " · $it" }.orEmpty()}")
                    }
                    if (!fs.dividendPolicy.isNullOrBlank()) {
                        FactsheetRow("Dividend Policy", fs.dividendPolicy)
                    }
                    if (!fs.fxHedgingPolicy.isNullOrBlank()) {
                        FactsheetRow("FX Hedging", fs.fxHedgingPolicy)
                    }
                    if (!fs.benchmark.isNullOrBlank()) {
                        FactsheetRow("Benchmark", fs.benchmark)
                    }
                    if (!fs.asOfDate.isNullOrBlank()) {
                        FactsheetRow("As Of", Formatters.formatDate(fs.asOfDate))
                    }

                    if (!fs.objective.isNullOrBlank()) {
                        HorizontalDivider(color = palette.border)
                        Text(
                            text = "Investment Objective",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = fs.objective,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }

                    if (fs.fees.isNotEmpty()) {
                        HorizontalDivider(color = palette.border)
                        Text(
                            text = "Fees & Expenses",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        fs.fees.take(6).forEach { fee ->
                            FactsheetRow(
                                label = fee.description,
                                value = fee.actualRate ?: fee.ceilingRate ?: "—",
                            )
                        }
                    }

                    if (fs.topHoldings.isNotEmpty()) {
                        HorizontalDivider(color = palette.border)
                        Text(
                            text = "Top Holdings",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        fs.topHoldings.take(5).forEach { h ->
                            FactsheetRow(
                                label = h.name,
                                value = Formatters.formatPercent(h.ratio, signed = false),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun FactsheetRow(label: String, value: String) {
    val palette = LocalSgskColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
        )
    }
}
