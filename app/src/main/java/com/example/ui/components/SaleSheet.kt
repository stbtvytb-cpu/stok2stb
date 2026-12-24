package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ExpenseRecord
import com.example.data.RAW_TO_FINISHED_RATIO
import com.example.data.SaleRecord
import com.example.data.StockItem
import com.example.data.calculateFinishedStockKgExact
import com.example.data.calculateFinishedStockKgLong
import com.example.data.calculateQuickSaleBreakdown
import com.example.data.extractSaleFinishedKg
import com.example.data.extractSaleManualNote
import com.example.data.roundKgValue
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleFormSheet(
    finishedItems: List<StockItem>,
    totalRawKg: Double,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onGoToProduction: () -> Unit,
    onConfirm: (item: StockItem, quantity: Long, unitPrice: Long, note: String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedItem by remember(finishedItems) {
        mutableStateOf(finishedItems.firstOrNull())
    }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var quantityText by remember { mutableStateOf("1") }
    var unitPriceText by remember(selectedItem?.id) {
        mutableStateOf(selectedItem?.price?.toString() ?: "0")
    }
    var note by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val calculatedFinishedKg = calculateFinishedStockKgExact(totalRawKg)
    val maxSellableKg = calculateFinishedStockKgLong(totalRawKg)
    val parsedQty = quantityText.toLongOrNull() ?: 0L
    val parsedUnitPrice = unitPriceText.toLongOrNull() ?: 0L
    val computedTotal = runCatching { Math.multiplyExact(parsedQty, parsedUnitPrice) }.getOrNull()
    val rawUsedPreviewKg = parsedQty * RAW_TO_FINISHED_RATIO

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Input Penjualan",
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Tutup input penjualan")
                }
            }

            if (finishedItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Belum ada bahan jadi yang tersedia untuk dijual. Tambahkan produk di menu Bahan Jadi terlebih dahulu.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = onGoToProduction,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sale_go_to_production_button"),
                        ) {
                            Icon(Icons.Filled.Factory, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Buka Menu Bahan Jadi")
                        }
                    }
                }
            } else {
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedItem?.let {
                            "${it.name} (${formatRupiah(it.price)})"
                        }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Bahan Jadi yang Dijual *") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                            .testTag("sale_item_dropdown"),
                    )

                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                    ) {
                        finishedItems.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = formatRupiah(item.price),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                },
                                onClick = {
                                    selectedItem = item
                                    unitPriceText = item.price.toString()
                                    dropdownExpanded = false
                                    validationError = null
                                },
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Stok Bahan Jadi (${formatKgValue(totalRawKg)} kg bahan baku)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatKgDecimal(calculatedFinishedKg),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (maxSellableKg > 0L) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { input ->
                            quantityText = input.filter { it.isDigit() }
                            validationError = null
                        },
                        label = { Text("Jumlah (kg) *") },
                        suffix = { Text("kg") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("sale_quantity_input"),
                    )

                    OutlinedTextField(
                        value = unitPriceText,
                        onValueChange = { input ->
                            unitPriceText = input.filter { it.isDigit() }
                            validationError = null
                        },
                        label = { Text("Harga / kg") },
                        prefix = { Text("Rp ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("sale_unit_price_input"),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Total Penjualan",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = if (computedTotal != null) formatRupiah(computedTotal) else "Melebihi batas",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        if (parsedQty > 0L) {
                            Text(
                                text = "Mengambil ${formatKgDecimal(rawUsedPreviewKg)} dari bahan baku",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.94f),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = {
                        if (it.length <= 250) note = it
                        validationError = null
                    },
                    label = { Text("Pembeli / Catatan (opsional)") },
                    placeholder = { Text("Contoh: Pak Budi / Tunai") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sale_note_input"),
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Button(
                    onClick = {
                        val target = selectedItem
                        val qty = quantityText.toLongOrNull()
                        val price = unitPriceText.ifBlank { "0" }.toLongOrNull()
                        val total = if (qty != null && price != null) {
                            runCatching { Math.multiplyExact(qty, price) }.getOrNull()
                        } else {
                            null
                        }

                        validationError = when {
                            target == null -> "Pilih bahan jadi yang dijual."
                            qty == null || qty !in 1L..10_000_000L -> "Jumlah terjual harus 1 – 10.000.000 kg."
                            maxSellableKg <= 0L -> "Stok bahan baku habis (0 kg bahan jadi tersedia)."
                            qty > maxSellableKg -> "Stok bahan jadi tidak mencukupi (tersedia ${formatKgDecimal(calculatedFinishedKg)})."
                            price == null || price !in 0L..100_000_000_000L -> "Harga satuan tidak valid."
                            total == null -> "Total penjualan melebihi batas maksimum."
                            else -> null
                        }

                        if (validationError == null && target != null && qty != null && price != null) {
                            onConfirm(target, qty, price, note.trim())
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_sale_button"),
                ) {
                    Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSaving) "Menyimpan..." else "Simpan Penjualan",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun QuickSalePriceDialog(
    item: StockItem,
    totalRawKg: Double,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (unitPrices: List<Long>) -> Unit,
) {
    var priceText by remember(item.id) {
        mutableStateOf(if (item.price > 0L) item.price.toString() else "")
    }
    var queuedPrices by remember(item.id) { mutableStateOf<List<Long>>(emptyList()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val queuedBreakdowns = remember(queuedPrices, item.price) {
        queuedPrices.map { calculateQuickSaleBreakdown(it, item.price) }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (queuedPrices.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_sale_queued_list"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            queuedPrices.forEachIndexed { idx, price ->
                                val breakdown = queuedBreakdowns.getOrNull(idx)
                                val labelText = if (item.price > 0L && breakdown != null) {
                                    "Transaksi ${idx + 1} (${formatKgDecimal(breakdown.finishedKg)})"
                                } else {
                                    "Transaksi ${idx + 1}"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = labelText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = formatRupiah(price),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        IconButton(
                                            onClick = {
                                                queuedPrices = queuedPrices.toMutableList().apply { removeAt(idx) }
                                                validationError = null
                                            },
                                            enabled = !isSaving,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Hapus transaksi ${idx + 1}",
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { input ->
                            priceText = input.filter { it.isDigit() }
                            validationError = null
                        },
                        label = { Text("Harga (Rp)") },
                        prefix = { Text("Rp ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_sale_price_input"),
                    )

                    FilledTonalIconButton(
                        onClick = {
                            val parsed = priceText.toLongOrNull()
                            val nextRawNeededKg = if (parsed != null && parsed in 1L..100_000_000_000L) {
                                roundKgValue(
                                    (queuedPrices + parsed).sumOf {
                                        calculateQuickSaleBreakdown(it, item.price).rawUsedKg
                                    }
                                )
                            } else {
                                0.0
                            }
                            when {
                                priceText.isBlank() -> {
                                    validationError = "Masukkan harga terlebih dahulu."
                                }
                                parsed == null || parsed !in 1L..100_000_000_000L -> {
                                    validationError = "Harga harus lebih dari Rp 0."
                                }
                                totalRawKg <= 1e-6 -> {
                                    validationError = "Stok bahan baku habis (0 kg tersedia)."
                                }
                                nextRawNeededKg > totalRawKg + 1e-6 -> {
                                    validationError =
                                        "Stok bahan baku tidak mencukupi (butuh ${formatKgValue(nextRawNeededKg)} kg, tersedia ${formatKgValue(totalRawKg)} kg)."
                                }
                                queuedPrices.size >= 100 -> {
                                    validationError = "Maksimal 100 transaksi sekaligus."
                                }
                                else -> {
                                    queuedPrices = queuedPrices + parsed
                                    priceText = ""
                                    validationError = null
                                }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("quick_sale_add_tx_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Tambah transaksi lagi",
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val currentPrice = if (priceText.isBlank()) null else priceText.toLongOrNull()
                    val error = when {
                        priceText.isNotBlank() && (currentPrice == null || currentPrice !in 1L..100_000_000_000L) ->
                            "Harga harus lebih dari Rp 0."
                        priceText.isBlank() && queuedPrices.isEmpty() ->
                            "Masukkan harga terlebih dahulu."
                        else -> null
                    }
                    if (error != null) {
                        validationError = error
                        return@Button
                    }
                    val finalPrices = if (currentPrice != null) queuedPrices + currentPrice else queuedPrices
                    val totalRawNeededKg = roundKgValue(
                        finalPrices.sumOf { calculateQuickSaleBreakdown(it, item.price).rawUsedKg }
                    )
                    when {
                        totalRawKg <= 1e-6 -> {
                            validationError = "Stok bahan baku habis (0 kg tersedia)."
                        }
                        totalRawNeededKg > totalRawKg + 1e-6 -> {
                            validationError =
                                "Stok bahan baku tidak mencukupi (butuh ${formatKgValue(totalRawNeededKg)} kg, tersedia ${formatKgValue(totalRawKg)} kg)."
                        }
                        finalPrices.size > 100 -> {
                            validationError = "Maksimal 100 transaksi sekaligus."
                        }
                        else -> onConfirm(finalPrices)
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("quick_sale_save_button"),
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text("Batal")
            }
        },
    )
}

private fun formatKgForEditField(kg: Double): String {
    val rounded = roundKgValue(kg).coerceAtLeast(0.0)
    val whole = rounded.roundToLong()
    return if (kotlin.math.abs(rounded - whole) < 1e-6) {
        whole.toString()
    } else {
        String.format(java.util.Locale.US, "%.2f", rounded)
            .trimEnd('0')
            .trimEnd('.')
            .replace('.', ',')
    }
}

@Composable
fun EditSaleDialog(
    sale: SaleRecord,
    linkedItemUnitPrice: Long,
    totalRawKg: Double,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (newQuantityKg: Double, newUnitPrice: Long, newTotalPrice: Long, newManualNote: String) -> Unit,
) {
    val initialFinishedKg = remember(sale.id) { extractSaleFinishedKg(sale) }
    val initialManualNote = remember(sale.id) { extractSaleManualNote(sale) }
    val initialUnitPrice = remember(sale.id, linkedItemUnitPrice) {
        val cleanNote = sale.note.trim()
        val hasKgTag = cleanNote.matches(Regex("""^\d+(?:[.,]\d+)?\s*kg(?:\s*•\s*.*)?$"""))
        if (hasKgTag) {
            when {
                linkedItemUnitPrice > 0L -> linkedItemUnitPrice
                initialFinishedKg > 0.0 -> (sale.totalPrice.toDouble() / initialFinishedKg).roundToLong()
                else -> sale.unitPrice
            }
        } else {
            sale.unitPrice
        }
    }

    var quantityText by remember(sale.id) {
        mutableStateOf(formatKgForEditField(initialFinishedKg))
    }
    var unitPriceText by remember(sale.id) { mutableStateOf(initialUnitPrice.toString()) }
    var totalPriceText by remember(sale.id) { mutableStateOf(sale.totalPrice.toString()) }
    var noteText by remember(sale.id) { mutableStateOf(initialManualNote) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedQtyKg = parseDecimalKgInput(quantityText)
    val neededRawKg = if (parsedQtyKg != null && parsedQtyKg > 0.0) {
        roundKgValue(parsedQtyKg * RAW_TO_FINISHED_RATIO)
    } else {
        0.0
    }
    val maxAvailableRawKg = roundKgValue(totalRawKg + initialFinishedKg * RAW_TO_FINISHED_RATIO)

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Text(
                text = "Edit ${sale.itemName}",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { input ->
                            val sanitized = sanitizeDecimalKgInput(input)
                            quantityText = sanitized
                            val newQty = parseDecimalKgInput(sanitized)
                            val currentPrice = unitPriceText.toLongOrNull()
                            if (newQty != null && newQty > 0.0 && currentPrice != null) {
                                totalPriceText = kotlin.math.round(newQty * currentPrice.toDouble())
                                    .toLong()
                                    .coerceAtLeast(0L)
                                    .toString()
                            }
                            validationError = null
                        },
                        label = { Text("Jumlah (kg)") },
                        suffix = { Text("kg") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("edit_sale_quantity_input"),
                    )

                    OutlinedTextField(
                        value = unitPriceText,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }
                            unitPriceText = digits
                            val newPrice = digits.toLongOrNull()
                            val currentQty = parseDecimalKgInput(quantityText)
                            if (currentQty != null && currentQty > 0.0 && newPrice != null) {
                                totalPriceText = kotlin.math.round(currentQty * newPrice.toDouble())
                                    .toLong()
                                    .coerceAtLeast(0L)
                                    .toString()
                            }
                            validationError = null
                        },
                        label = { Text("Harga (Rp)") },
                        prefix = { Text("Rp ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("edit_sale_price_input"),
                    )
                }

                OutlinedTextField(
                    value = totalPriceText,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }
                        totalPriceText = digits
                        val newTotal = digits.toLongOrNull()
                        val currentPrice = unitPriceText.toLongOrNull()
                        if (newTotal != null && newTotal > 0L && currentPrice != null && currentPrice > 0L) {
                            val calculatedQty = roundKgValue(newTotal.toDouble() / currentPrice.toDouble())
                                .coerceAtLeast(0.01)
                            quantityText = formatKgForEditField(calculatedQty)
                        }
                        validationError = null
                    },
                    label = { Text("Total (Rp)") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_sale_total_input"),
                )

                if (parsedQtyKg != null && parsedQtyKg > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Bahan baku ${formatKgDecimal(neededRawKg)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Tersedia ${formatKgDecimal(maxAvailableRawKg)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { input ->
                        if (input.length <= 200) noteText = input
                        validationError = null
                    },
                    label = { Text("Keterangan") },
                    placeholder = { Text("Isi keterangan manual...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_sale_note_input"),
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qtyKg = parseDecimalKgInput(quantityText)
                    val unitPrice = unitPriceText.toLongOrNull()
                    val total = totalPriceText.toLongOrNull()
                    val rawNeeded = if (qtyKg != null && qtyKg > 0.0) {
                        roundKgValue(qtyKg * RAW_TO_FINISHED_RATIO)
                    } else {
                        0.0
                    }

                    validationError = when {
                        qtyKg == null || qtyKg < 0.01 || qtyKg > 10_000_000.0 ->
                            "Jumlah harus antara 0,01 – 10.000.000 kg."
                        unitPrice == null || unitPrice !in 0L..100_000_000_000L ->
                            "Harga tidak valid."
                        total == null || total !in 1L..100_000_000_000L ->
                            "Total harus lebih dari Rp 0."
                        rawNeeded > maxAvailableRawKg + 1e-6 ->
                            "Stok bahan baku tidak mencukupi (butuh ${formatKgValue(rawNeeded)} kg, tersedia ${formatKgValue(maxAvailableRawKg)} kg)."
                        else -> null
                    }

                    if (validationError == null && qtyKg != null && unitPrice != null && total != null) {
                        onConfirm(qtyKg, unitPrice, total, noteText.trim())
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("edit_sale_save_button"),
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text("Batal")
            }
        },
    )
}

@Composable
fun ExpenseFormDialog(
    existingExpense: ExpenseRecord?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (title: String, amount: Long, note: String) -> Unit,
) {
    val isEdit = existingExpense != null
    var titleText by remember(existingExpense?.id) { mutableStateOf(existingExpense?.title.orEmpty()) }
    var amountText by remember(existingExpense?.id) {
        mutableStateOf(existingExpense?.amount?.takeIf { it > 0L }?.toString().orEmpty())
    }
    var noteText by remember(existingExpense?.id) { mutableStateOf(existingExpense?.note.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Text(
                text = if (isEdit) "Edit Pengeluaran" else "Tambah Pengeluaran",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { input ->
                        if (input.length <= 100) titleText = input
                        validationError = null
                    },
                    label = { Text("Nama Pengeluaran *") },
                    placeholder = { Text("Contoh: Plastik, Listrik, Ongkos") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_title_input"),
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        amountText = input.filter { it.isDigit() }
                        validationError = null
                    },
                    label = { Text("Nominal (Rp) *") },
                    prefix = { Text("Rp ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_amount_input"),
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { input ->
                        if (input.length <= 250) noteText = input
                        validationError = null
                    },
                    label = { Text("Keterangan") },
                    placeholder = { Text("Catatan tambahan (opsional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_note_input"),
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = titleText.trim()
                    val parsedAmount = amountText.toLongOrNull()
                    validationError = when {
                        cleanTitle.isEmpty() -> "Nama pengeluaran wajib diisi."
                        parsedAmount == null || parsedAmount !in 1L..100_000_000_000L ->
                            "Nominal pengeluaran harus lebih dari Rp 0."
                        else -> null
                    }
                    if (validationError == null && parsedAmount != null) {
                        onConfirm(cleanTitle, parsedAmount, noteText.trim())
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("expense_save_button"),
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
            ) {
                Text("Batal")
            }
        },
    )
}

