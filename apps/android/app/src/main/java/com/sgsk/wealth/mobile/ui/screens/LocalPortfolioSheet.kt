package com.sgsk.wealth.mobile.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sgsk.wealth.mobile.data.model.LocalTransaction
import com.sgsk.wealth.mobile.data.portfolio.LocalPortfolioRepository
import com.sgsk.wealth.mobile.domain.Formatters
import com.sgsk.wealth.mobile.ui.theme.LocalSgskColors
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalPortfolioSheet(
    localPortfolioRepository: LocalPortfolioRepository,
    onPortfolioChanged: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSgskColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val transactions by localPortfolioRepository.transactionsFlow.collectAsState(initial = emptyList())

    var symbol by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var qtyText by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var feeText by remember { mutableStateOf("0") }
    var currency by remember { mutableStateOf("USD") }
    var txType by remember { mutableStateOf("BUY") }
    var assetType by remember { mutableStateOf("us-stock") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val csvPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) {
                    val count = localPortfolioRepository.importCsv(text)
                    statusMessage = "Imported $count transactions from CSV."
                    onPortfolioChanged()
                } else {
                    statusMessage = "Could not read selected CSV file."
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surfaceRaised,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    text = "Local Guest Portfolio",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Stored privately on-device with native FIFO lot valuation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted,
                )
            }

            // Quick Actions: Sample, CSV Import, JSON Export
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                localPortfolioRepository.loadSamplePortfolio()
                                statusMessage = "Loaded sample portfolio."
                                onPortfolioChanged()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "Sample", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { csvPicker.launch(arrayOf("text/*", "text/csv", "application/octet-stream")) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "Import CSV", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val json = localPortfolioRepository.exportJson()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, "sgsk-local-portfolio.json")
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                context.startActivity(Intent.createChooser(intent, "Export JSON"))
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = "Export JSON", maxLines = 1)
                    }
                }
            }

            statusMessage?.let { msg ->
                item {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.plPositive,
                    )
                }
            }

            item { HorizontalDivider(color = palette.border) }

            // Add Transaction Form
            item {
                Text(
                    text = "Add Transaction",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("BUY", "SELL", "DIVIDEND").forEach { t ->
                        FilterChip(
                            selected = txType == t,
                            onClick = { txType = t },
                            label = { Text(t) },
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = symbol,
                        onValueChange = { symbol = it },
                        label = { Text("Symbol") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Quantity") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Price") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = { feeText = it },
                        label = { Text("Fee") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.8f),
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("USD", "THB").forEach { c ->
                        FilterChip(
                            selected = currency == c,
                            onClick = { currency = c },
                            label = { Text(c) },
                        )
                    }
                    listOf("us-stock" to "US", "thai-stock" to "TH", "crypto" to "Crypto", "mutual-fund" to "Fund").forEach { (id, lbl) ->
                        FilterChip(
                            selected = assetType == id,
                            onClick = { assetType = id },
                            label = { Text(lbl) },
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        val sym = symbol.trim().uppercase()
                        val qty = qtyText.toDoubleOrNull()
                        val price = priceText.toDoubleOrNull()
                        val fee = feeText.toDoubleOrNull() ?: 0.0
                        if (sym.isNotEmpty() && qty != null && qty > 0.0 && price != null && price > 0.0) {
                            scope.launch {
                                val signedQty = if (txType == "SELL") -qty else qty
                                localPortfolioRepository.addTransaction(
                                    LocalTransaction(
                                        id = "",
                                        symbol = sym,
                                        date = date.ifBlank { LocalDate.now().toString() },
                                        quantity = signedQty,
                                        price = price,
                                        currency = currency,
                                        assetType = Formatters.normalizeAssetType(assetType, sym),
                                        txType = txType,
                                        fee = fee,
                                    ),
                                )
                                symbol = ""
                                qtyText = ""
                                priceText = ""
                                statusMessage = "Saved $txType $sym."
                                onPortfolioChanged()
                            }
                        } else {
                            statusMessage = "Enter valid symbol, quantity, and price."
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Add Transaction")
                }
            }

            item { HorizontalDivider(color = palette.border) }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Saved Transactions (${transactions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                    if (transactions.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    localPortfolioRepository.clearAll()
                                    statusMessage = "Cleared all local transactions."
                                    onPortfolioChanged()
                                }
                            },
                        ) {
                            Text(text = "Clear All", color = palette.plNegative)
                        }
                    }
                }
            }

            items(transactions, key = { it.id }) { tx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${tx.symbol} · ${tx.txType ?: "BUY"}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "${Formatters.formatDate(tx.date)} · ${Formatters.formatQuantity(tx.quantity)} @ ${
                                Formatters.formatMoney(tx.price, tx.currency)
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                localPortfolioRepository.deleteTransaction(tx.id)
                                onPortfolioChanged()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete transaction",
                            tint = palette.plNegative,
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}
