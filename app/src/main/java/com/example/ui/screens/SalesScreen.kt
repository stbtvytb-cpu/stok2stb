package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import com.example.ui.theme.fluentCardBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ExpenseRecord
import com.example.data.SaleRecord
import com.example.data.SalesFinancialSummary
import com.example.data.StockItem
import com.example.data.StockMovement
import com.example.data.UiState
import com.example.data.calculateRawTotalKg
import com.example.data.calculateSalesFinancialSummary
import com.example.data.extractSaleFinishedKg
import com.example.data.extractSaleManualNote
import com.example.data.sortExpensesOldestFirst
import com.example.data.sortSalesOldestFirst
import com.example.ui.components.EditSaleDialog
import com.example.ui.components.ExpenseFormDialog
import com.example.ui.components.QuickSalePriceDialog
import com.example.ui.components.formatKgDecimal
import com.example.ui.components.formatRupiah
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalesScreen(
    itemsState: UiState<List<StockItem>>,
    movementsState: UiState<List<StockMovement>>,
    salesState: UiState<List<SaleRecord>>,
    expensesState: UiState<List<ExpenseRecord>>,
    isSaving: Boolean,
    sackWeightKg: Int = 25,
    onRecordQuickSales: (item: StockItem, unitPrices: List<Long>, onComplete: () -> Unit) -> Unit,
    onUpdateSale: (
        oldSale: SaleRecord,
        newQuantityKg: Double,
        newUnitPrice: Long,
        newTotalPrice: Long,
        newManualNote: String,
        onComplete: () -> Unit,
    ) -> Unit,
    onDeleteSale: (SaleRecord) -> Unit,
    onAddExpense: (title: String, amount: Long, note: String, onComplete: () -> Unit) -> Unit,
    onUpdateExpense: (
        oldExpense: ExpenseRecord,
        title: String,
        amount: Long,
        note: String,
        onComplete: () -> Unit,
    ) -> Unit,
    onDeleteExpense: (ExpenseRecord) -> Unit,
    onGoToProduction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedQuickSaleItem by remember { mutableStateOf<StockItem?>(null) }
    var editingSale by remember { mutableStateOf<SaleRecord?>(null) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseRecord?>(null) }

    val todayKey = rememberCurrentDayKey()
    val allItems = (itemsState as? UiState.Success)?.data.orEmpty()
    val allMovements = (movementsState as? UiState.Success)?.data.orEmpty()
    val todayMovements = remember(allMovements, todayKey) {
        filterMovementsForDay(allMovements, todayKey)
    }
    val rawExpenses = (expensesState as? UiState.Success)?.data.orEmpty()
    val expenses = remember(rawExpenses, todayKey) {
        sortExpensesOldestFirst(filterExpensesForDay(rawExpenses, todayKey))
    }
    val itemsById = remember(allItems) {
        allItems.associateBy { it.id }
    }
    val finishedItems = remember(allItems) {
        allItems.filter { it.isFinishedGood }
    }
    val totalRawKg = remember(allItems, sackWeightKg) {
        calculateRawTotalKg(allItems, sackWeightKg)
    }

    when (salesState) {
        is UiState.Loading -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = salesState.message,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        is UiState.Success -> {
            val sales = remember(salesState.data, todayKey) {
                sortSalesOldestFirst(filterSalesForDay(salesState.data, todayKey))
            }
            val financialSummary = remember(sales, allItems, todayMovements, expenses, sackWeightKg) {
                calculateSalesFinancialSummary(
                    sales = sales,
                    items = allItems,
                    movements = todayMovements,
                    expenses = expenses,
                    sackWeightKg = sackWeightKg,
                )
            }
            val totalRevenue = financialSummary.totalRevenue
            val totalUnitsSold = financialSummary.totalSoldKg

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 28.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Penjualan",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.testTag("sales_header"),
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            val badgeLabel = if (sales.isNotEmpty()) {
                                "${formatTodayShortDate(todayKey)} • ${sales.size} transaksi"
                            } else {
                                formatTodayShortDate(todayKey)
                            }
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                if (finishedItems.isNotEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Bahan Jadi",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                finishedItems.forEach { item ->
                                    Button(
                                        onClick = { selectedQuickSaleItem = item },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("finished_good_sale_button_${item.id}"),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White.copy(alpha = 0.92f),
                                            modifier = Modifier.size(24.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_flat_sales),
                                                    contentDescription = null,
                                                    tint = Color.Unspecified,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = item.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (sales.isEmpty() && expenses.isEmpty() && financialSummary.rawMaterialUsages.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            border = fluentCardBorder(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.size(58.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_flat_sales),
                                            contentDescription = null,
                                            tint = Color.Unspecified,
                                            modifier = Modifier.size(34.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.empty_sales_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = if (finishedItems.isEmpty()) {
                                        "Belum ada bahan jadi yang tersedia. Tambahkan bahan jadi terlebih dahulu."
                                    } else {
                                        "Tekan salah satu tombol bahan jadi di atas untuk mencatat penjualan."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                if (finishedItems.isEmpty()) {
                                    Button(
                                        onClick = onGoToProduction,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("sale_go_to_production_button"),
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White.copy(alpha = 0.92f),
                                            modifier = Modifier.size(24.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_flat_production),
                                                    contentDescription = null,
                                                    tint = Color.Unspecified,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text("Buka Menu Bahan Jadi")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            editingExpense = null
                                            showExpenseDialog = true
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("add_expense_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Catat Pengeluaran")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (finishedItems.isEmpty()) {
                        item {
                            Button(
                                onClick = onGoToProduction,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("sale_go_to_production_button"),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_flat_production),
                                            contentDescription = null,
                                            tint = Color.Unspecified,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("Tambah Bahan Jadi")
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Tabel Penjualan",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            if (sales.isNotEmpty()) {
                                Text(
                                    text = "Geser kanan/kiri",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item {
                        SalesTableCard(
                            sales = sales,
                            itemsById = itemsById,
                            totalUnitsSold = totalUnitsSold,
                            totalRevenue = totalRevenue,
                            financialSummary = financialSummary,
                            expenses = expenses,
                            onEditSale = { sale -> editingSale = sale },
                            onDeleteSale = onDeleteSale,
                            onAddExpenseClick = {
                                editingExpense = null
                                showExpenseDialog = true
                            },
                            onEditExpense = { exp ->
                                editingExpense = exp
                                showExpenseDialog = true
                            },
                            onDeleteExpense = onDeleteExpense,
                        )
                    }
                }
            }
        }
    }

    val activeQuickItem = selectedQuickSaleItem
    if (activeQuickItem != null) {
        QuickSalePriceDialog(
            item = activeQuickItem,
            totalRawKg = totalRawKg,
            isSaving = isSaving,
            onDismiss = {
                if (!isSaving) selectedQuickSaleItem = null
            },
            onConfirm = { unitPrices ->
                onRecordQuickSales(activeQuickItem, unitPrices) {
                    selectedQuickSaleItem = null
                }
            },
        )
    }

    val activeEditSale = editingSale
    if (activeEditSale != null) {
        EditSaleDialog(
            sale = activeEditSale,
            linkedItemUnitPrice = itemsById[activeEditSale.itemId]?.price ?: 0L,
            totalRawKg = totalRawKg,
            isSaving = isSaving,
            onDismiss = {
                if (!isSaving) editingSale = null
            },
            onConfirm = { newQtyKg, newUnitPrice, newTotalPrice, newManualNote ->
                onUpdateSale(activeEditSale, newQtyKg, newUnitPrice, newTotalPrice, newManualNote) {
                    editingSale = null
                }
            },
        )
    }

    if (showExpenseDialog) {
        val activeExpense = editingExpense
        ExpenseFormDialog(
            existingExpense = activeExpense,
            isSaving = isSaving,
            onDismiss = {
                if (!isSaving) {
                    showExpenseDialog = false
                    editingExpense = null
                }
            },
            onConfirm = { title, amount, note ->
                if (activeExpense == null) {
                    onAddExpense(title, amount, note) {
                        showExpenseDialog = false
                        editingExpense = null
                    }
                } else {
                    onUpdateExpense(activeExpense, title, amount, note) {
                        showExpenseDialog = false
                        editingExpense = null
                    }
                }
            },
        )
    }
}

@Composable
private fun SalesTableCard(
    sales: List<SaleRecord>,
    itemsById: Map<String, StockItem>,
    totalUnitsSold: Double,
    totalRevenue: Long,
    financialSummary: SalesFinancialSummary,
    expenses: List<ExpenseRecord>,
    onEditSale: (SaleRecord) -> Unit,
    onDeleteSale: (SaleRecord) -> Unit,
    onAddExpenseClick: () -> Unit,
    onEditExpense: (ExpenseRecord) -> Unit,
    onDeleteExpense: (ExpenseRecord) -> Unit,
) {
    val horizontalScrollState = rememberScrollState()
    val minTableWidth = 745.dp

    val profitColor = if (financialSummary.profit >= 0L) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    val profitContainerColor = if (financialSummary.profit >= 0L) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = fluentCardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sales_table_card"),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tableWidth = maxOf(maxWidth, minTableWidth)
            val extraWidth = (tableWidth - minTableWidth).coerceAtLeast(0.dp)
            val nameWidth = 148.dp + (extraWidth * 0.25f)
            val priceWidth = 116.dp + (extraWidth * 0.17f)
            val qtyWidth = 92.dp + (extraWidth * 0.12f)
            val totalWidth = 124.dp + (extraWidth * 0.18f)
            val noteWidth = 148.dp + (extraWidth * 0.28f)
            val actionWidth = 96.dp
            val cellDividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

            Column(
                modifier = Modifier
                    .horizontalScroll(horizontalScrollState)
                    .width(tableWidth),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
                        .padding(start = 12.dp, end = 4.dp)
                        .testTag("sales_table_header"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TableHeaderCell(
                        text = "Nama",
                        modifier = Modifier.width(nameWidth).padding(end = 8.dp, top = 10.dp, bottom = 10.dp),
                        textAlign = TextAlign.Start,
                    )
                    VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                    TableHeaderCell(
                        text = "Harga",
                        modifier = Modifier.width(priceWidth).padding(horizontal = 8.dp, vertical = 10.dp),
                        textAlign = TextAlign.End,
                    )
                    VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                    TableHeaderCell(
                        text = "Jumlah",
                        modifier = Modifier.width(qtyWidth).padding(horizontal = 8.dp, vertical = 10.dp),
                        textAlign = TextAlign.End,
                    )
                    VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                    TableHeaderCell(
                        text = "Total",
                        modifier = Modifier.width(totalWidth).padding(horizontal = 8.dp, vertical = 10.dp),
                        textAlign = TextAlign.End,
                    )
                    VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                    TableHeaderCell(
                        text = "Keterangan",
                        modifier = Modifier.width(noteWidth).padding(horizontal = 8.dp, vertical = 10.dp),
                        textAlign = TextAlign.Start,
                    )
                    VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                    Spacer(Modifier.width(actionWidth))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

                if (sales.isEmpty()) {
                    SalesTableGridRow(
                        name = "Belum ada transaksi",
                        price = "",
                        quantity = "",
                        total = "",
                        note = "",
                        nameWidth = nameWidth,
                        priceWidth = priceWidth,
                        qtyWidth = qtyWidth,
                        totalWidth = totalWidth,
                        noteWidth = noteWidth,
                        actionWidth = actionWidth,
                        cellDividerColor = cellDividerColor,
                        nameColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                } else {
                    sales.forEachIndexed { index, sale ->
                        val finishedKg = extractSaleFinishedKg(sale)
                        val manualNote = extractSaleManualNote(sale)
                        val cleanNote = sale.note.trim()
                        val isQuickNoteKg = cleanNote.matches(Regex("""^\d+(?:[.,]\d+)?\s*kg(?:\s*•\s*.*)?$"""))
                        val displayUnitPrice = if (isQuickNoteKg) {
                            val linkedPrice = itemsById[sale.itemId]?.price ?: 0L
                            when {
                                linkedPrice > 0L -> linkedPrice
                                finishedKg > 0.0 -> (sale.totalPrice.toDouble() / finishedKg).roundToLong()
                                else -> sale.unitPrice
                            }
                        } else {
                            sale.unitPrice
                        }
                        val rowBackground = if (index % 2 == 1) {
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .background(rowBackground)
                                .padding(start = 12.dp, end = 4.dp)
                                .testTag("sales_table_row_${sale.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sale.itemName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(nameWidth).padding(end = 8.dp),
                            )
                            VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                            Text(
                                text = formatRupiah(displayUnitPrice),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(priceWidth).padding(horizontal = 8.dp),
                            )
                            VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                            Text(
                                text = formatKgDecimal(finishedKg),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(qtyWidth).padding(horizontal = 8.dp),
                            )
                            VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                            Text(
                                text = formatRupiah(sale.totalPrice),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(totalWidth).padding(horizontal = 8.dp),
                            )
                            VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                            Text(
                                text = manualNote,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(noteWidth).padding(horizontal = 8.dp),
                            )
                            VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
                            Row(
                                modifier = Modifier.width(actionWidth),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { onEditSale(sale) },
                                    modifier = Modifier.testTag("sales_table_edit_${sale.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit penjualan ${sale.itemName}",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteSale(sale) },
                                    modifier = Modifier.testTag("sales_table_delete_${sale.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Hapus penjualan ${sale.itemName}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }

                    SalesTableGridRow(
                        name = "Total (${sales.size})",
                        price = "",
                        quantity = formatKgDecimal(totalUnitsSold),
                        total = formatRupiah(totalRevenue),
                        note = "",
                        nameWidth = nameWidth,
                        priceWidth = priceWidth,
                        qtyWidth = qtyWidth,
                        totalWidth = totalWidth,
                        noteWidth = noteWidth,
                        actionWidth = actionWidth,
                        cellDividerColor = cellDividerColor,
                        backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                        nameFontWeight = FontWeight.Bold,
                        qtyFontWeight = FontWeight.Bold,
                        totalFontWeight = FontWeight.Bold,
                        totalColor = MaterialTheme.colorScheme.primary,
                    )
                }

                HorizontalDivider(
                    thickness = 1.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                )

                // Footer: Bahan Baku Terpakai (di dalam baris/kolom tabel)
                if (financialSummary.rawMaterialUsages.isEmpty()) {
                    SalesTableGridRow(
                        name = "Bahan Baku Terpakai",
                        price = "",
                        quantity = formatKgDecimal(0.0),
                        total = "",
                        note = "Belum ada",
                        nameWidth = nameWidth,
                        priceWidth = priceWidth,
                        qtyWidth = qtyWidth,
                        totalWidth = totalWidth,
                        noteWidth = noteWidth,
                        actionWidth = actionWidth,
                        cellDividerColor = cellDividerColor,
                        rowModifier = Modifier.testTag("sales_raw_usage_card"),
                        nameColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                } else {
                    financialSummary.rawMaterialUsages.forEachIndexed { idx, usage ->
                        val unitPerKg = if (usage.estimatedCostRupiah > 0L && usage.totalUsedKg > 0.0) {
                            formatRupiah((usage.estimatedCostRupiah.toDouble() / usage.totalUsedKg).roundToLong())
                        } else {
                            ""
                        }
                        SalesTableGridRow(
                            name = usage.itemName,
                            price = unitPerKg,
                            quantity = formatKgDecimal(usage.totalUsedKg),
                            total = if (usage.estimatedCostRupiah > 0L) formatRupiah(usage.estimatedCostRupiah) else "",
                            note = "Bahan baku terpakai",
                            nameWidth = nameWidth,
                            priceWidth = priceWidth,
                            qtyWidth = qtyWidth,
                            totalWidth = totalWidth,
                            noteWidth = noteWidth,
                            actionWidth = actionWidth,
                            cellDividerColor = cellDividerColor,
                            rowModifier = if (idx == 0 && financialSummary.rawMaterialUsages.size == 1) {
                                Modifier.testTag("sales_raw_usage_card")
                            } else {
                                Modifier
                            },
                            totalColor = MaterialTheme.colorScheme.onSurface,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }

                    if (financialSummary.rawMaterialUsages.size > 1) {
                        SalesTableGridRow(
                            name = "Total Bahan Baku",
                            price = "",
                            quantity = formatKgDecimal(financialSummary.totalRawUsedKg),
                            total = if (financialSummary.rawMaterialCostTotal > 0L) {
                                formatRupiah(financialSummary.rawMaterialCostTotal)
                            } else {
                                ""
                            },
                            note = "${financialSummary.rawMaterialUsages.size} jenis",
                            nameWidth = nameWidth,
                            priceWidth = priceWidth,
                            qtyWidth = qtyWidth,
                            totalWidth = totalWidth,
                            noteWidth = noteWidth,
                            actionWidth = actionWidth,
                            cellDividerColor = cellDividerColor,
                            rowModifier = Modifier.testTag("sales_raw_usage_card"),
                            backgroundColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.75f),
                            nameFontWeight = FontWeight.Bold,
                            qtyFontWeight = FontWeight.Bold,
                            totalFontWeight = FontWeight.Bold,
                            totalColor = MaterialTheme.colorScheme.onSurface,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                }

                // Footer: Pengeluaran manual (di dalam baris/kolom tabel)
                expenses.forEach { expense ->
                    SalesTableGridRow(
                        name = expense.title,
                        price = "",
                        quantity = "",
                        total = formatRupiah(expense.amount),
                        note = expense.note.ifBlank { "Pengeluaran" },
                        nameWidth = nameWidth,
                        priceWidth = priceWidth,
                        qtyWidth = qtyWidth,
                        totalWidth = totalWidth,
                        noteWidth = noteWidth,
                        actionWidth = actionWidth,
                        cellDividerColor = cellDividerColor,
                        rowModifier = Modifier.testTag("expense_row_${expense.id}"),
                        totalColor = MaterialTheme.colorScheme.secondary,
                        actionContent = {
                            Row(
                                modifier = Modifier.width(actionWidth),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { onEditExpense(expense) },
                                    modifier = Modifier.testTag("expense_edit_${expense.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit pengeluaran ${expense.title}",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteExpense(expense) },
                                    modifier = Modifier.testTag("expense_delete_${expense.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Hapus pengeluaran ${expense.title}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                }

                // Footer: Total Pengeluaran (di dalam baris/kolom tabel + tombol tambah di kolom Aksi)
                SalesTableGridRow(
                    name = "Pengeluaran",
                    price = "",
                    quantity = "",
                    total = formatRupiah(financialSummary.totalExpenses),
                    note = "",
                    nameWidth = nameWidth,
                    priceWidth = priceWidth,
                    qtyWidth = qtyWidth,
                    totalWidth = totalWidth,
                    noteWidth = noteWidth,
                    actionWidth = actionWidth,
                    cellDividerColor = cellDividerColor,
                    rowModifier = Modifier.testTag("sales_expenses_box"),
                    backgroundColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.75f),
                    nameFontWeight = FontWeight.Bold,
                    totalFontWeight = FontWeight.Bold,
                    totalColor = MaterialTheme.colorScheme.secondary,
                    actionContent = {
                        Box(
                            modifier = Modifier.width(actionWidth),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextButton(
                                onClick = onAddExpenseClick,
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("add_expense_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    text = "Tambah",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Footer: Laba (di dalam baris/kolom tabel)
                SalesTableGridRow(
                    name = if (financialSummary.profit >= 0L) "Laba" else "Rugi",
                    price = "",
                    quantity = "",
                    total = formatRupiah(financialSummary.profit),
                    note = "",
                    nameWidth = nameWidth,
                    priceWidth = priceWidth,
                    qtyWidth = qtyWidth,
                    totalWidth = totalWidth,
                    noteWidth = noteWidth,
                    actionWidth = actionWidth,
                    cellDividerColor = cellDividerColor,
                    rowModifier = Modifier.testTag("sales_profit_box"),
                    backgroundColor = profitContainerColor,
                    nameFontWeight = FontWeight.Bold,
                    totalFontWeight = FontWeight.Bold,
                    nameColor = profitColor,
                    totalColor = profitColor,
                )
            }
        }
    }
}

@Composable
private fun SalesTableGridRow(
    name: String,
    price: String,
    quantity: String,
    total: String,
    note: String,
    nameWidth: androidx.compose.ui.unit.Dp,
    priceWidth: androidx.compose.ui.unit.Dp,
    qtyWidth: androidx.compose.ui.unit.Dp,
    totalWidth: androidx.compose.ui.unit.Dp,
    noteWidth: androidx.compose.ui.unit.Dp,
    actionWidth: androidx.compose.ui.unit.Dp,
    cellDividerColor: androidx.compose.ui.graphics.Color,
    rowModifier: Modifier = Modifier,
    backgroundColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerLow,
    nameFontWeight: FontWeight = FontWeight.SemiBold,
    qtyFontWeight: FontWeight = FontWeight.Medium,
    totalFontWeight: FontWeight = FontWeight.Bold,
    nameColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    totalColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    actionContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = rowModifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(backgroundColor)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = nameFontWeight,
            color = nameColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(nameWidth).padding(end = 8.dp, top = 10.dp, bottom = 10.dp),
        )
        VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
        Text(
            text = price,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(priceWidth).padding(horizontal = 8.dp, vertical = 10.dp),
        )
        VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
        Text(
            text = quantity,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = qtyFontWeight,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(qtyWidth).padding(horizontal = 8.dp, vertical = 10.dp),
        )
        VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
        Text(
            text = total,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = totalFontWeight,
            color = totalColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(totalWidth).padding(horizontal = 8.dp, vertical = 10.dp),
        )
        VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
        Text(
            text = note,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(noteWidth).padding(horizontal = 8.dp, vertical = 10.dp),
        )
        VerticalDivider(color = cellDividerColor, modifier = Modifier.fillMaxHeight())
        if (actionContent != null) {
            actionContent()
        } else {
            Spacer(Modifier.width(actionWidth))
        }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    modifier: Modifier,
    textAlign: TextAlign,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
