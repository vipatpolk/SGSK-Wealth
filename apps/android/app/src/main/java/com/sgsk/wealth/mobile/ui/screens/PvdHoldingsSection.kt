package com.sgsk.wealth.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sgsk.wealth.mobile.R
import com.sgsk.wealth.mobile.data.model.AppCurrency
import com.sgsk.wealth.mobile.data.model.PortfolioPosition
import com.sgsk.wealth.mobile.domain.Formatters
import com.sgsk.wealth.mobile.ui.components.KpiCard
import com.sgsk.wealth.mobile.ui.components.SgskCard
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors

@Composable
fun PvdHoldingsSection(
    pvdPositions: List<PortfolioPosition>,
    currency: AppCurrency,
    privacyMode: Boolean,
    onOpenFactsheet: (PortfolioPosition) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSgskColors.current

    if (pvdPositions.isEmpty()) {
        SgskCard(modifier = modifier) {
            Text(
                text = stringResource(R.string.pvd_emptyTitle),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.pvd_emptyDesc),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )
        }
        return
    }

    val totalBalance = pvdPositions.sumOf { it.holdingValue }
    val totalPrincipal = pvdPositions.sumOf { it.totalCost }
    val totalEarnings = totalBalance - totalPrincipal
    val returnPct = if (totalPrincipal > 0.0) (totalEarnings / totalPrincipal) * 100.0 else 0.0

    val empContrib = pvdPositions.sumOf { it.employeeContribution ?: 0.0 }
    val empEarnings = pvdPositions.sumOf { it.employeeEarnings ?: 0.0 }
    val emprMatch = pvdPositions.sumOf { it.employerMatching ?: 0.0 }
    val emprEarnings = pvdPositions.sumOf { it.employerEarnings ?: 0.0 }
    val has4Part = (empContrib + emprMatch) > 0.0
    val empTotal = empContrib + empEarnings
    val emprTotal = emprMatch + emprEarnings
    val splitBase = (empTotal + emprTotal).coerceAtLeast(1.0)
    val empRatio = (empTotal / splitBase).toFloat().coerceIn(0f, 1f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KpiCard(
                label = stringResource(R.string.pvd_totalBalance),
                value = Formatters.formatMoney(totalBalance, currency, privacyMode),
                valueColor = palette.assetProvidentFund,
                modifier = Modifier.weight(1f),
            )
            KpiCard(
                label = stringResource(R.string.pvd_totalEarnings),
                value = Formatters.formatSignedMoney(totalEarnings, currency, privacyMode),
                subtitle = Formatters.formatPercent(returnPct),
                valueColor = if (totalEarnings >= 0.0) palette.plPositive else palette.plNegative,
                modifier = Modifier.weight(1f),
            )
        }

        if (has4Part) {
            SgskCard {
                Text(
                    text = stringResource(R.string.pvd_contributionSplit),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.surfaceOverlay),
                ) {
                    if (empRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(empRatio.coerceAtLeast(0.01f))
                                .height(10.dp)
                                .background(palette.primary),
                        )
                    }
                    if (1f - empRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .weight((1f - empRatio).coerceAtLeast(0.01f))
                                .height(10.dp)
                                .background(palette.assetProvidentFund),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.pvd_empContrib),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                        Text(
                            text = Formatters.formatMoney(empContrib, currency, privacyMode),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.primary,
                        )
                        Text(
                            text = "${stringResource(R.string.pvd_earningsShort)}: ${
                                Formatters.formatSignedMoney(empEarnings, currency, privacyMode)
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.pvd_emprContrib),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                        Text(
                            text = Formatters.formatMoney(emprMatch, currency, privacyMode),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.assetProvidentFund,
                        )
                        Text(
                            text = "${stringResource(R.string.pvd_earningsShort)}: ${
                                Formatters.formatSignedMoney(emprEarnings, currency, privacyMode)
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        pvdPositions.forEach { pos ->
            val weightPct = if (totalBalance > 0.0) (pos.holdingValue / totalBalance) * 100.0 else 0.0
            SgskCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pos.displaySymbol,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = pos.policyName ?: pos.pvdFundName ?: pos.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                        )
                    }
                    TextButton(onClick = { onOpenFactsheet(pos) }) {
                        Text(text = "Factsheet", color = palette.accent)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.pvd_units),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                        Text(
                            text = Formatters.formatQuantity(pos.totalShares),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.pvd_weight),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                        Text(
                            text = Formatters.formatPercent(weightPct, signed = false, decimals = 1),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = Formatters.formatMoney(pos.holdingValue, currency, privacyMode),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "${Formatters.formatSignedMoney(pos.unrealizedPL, currency, privacyMode)} (${
                                Formatters.formatPercent(pos.unrealizedPLPercent)
                            })",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pos.unrealizedPL >= 0.0) palette.plPositive else palette.plNegative,
                        )
                    }
                }
            }
        }
    }
}
