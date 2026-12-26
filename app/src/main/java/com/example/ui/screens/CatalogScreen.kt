package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import com.example.ui.theme.fluentCardBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.StockItem
import com.example.data.StockMovement
import com.example.data.UiState
import com.example.data.calculateFinishedStockKgExact
import com.example.data.calculateFinishedStockKgLong
import com.example.data.calculateRawTotalKg
import com.example.ui.CatalogFilter
import com.example.ui.components.ManualRawRemainingStockDialog
import com.example.ui.components.StockStatusBadge
import com.example.ui.components.formatCompactNumber
import com.example.ui.components.formatKgDecimal
import com.example.ui.components.formatRupiah
import com.example.ui.components.formatStockDisplay
import com.example.ui.components.formatStockHeaderTitle
import com.example.ui.components.formatTotalWeightKg

@Composable
fun CatalogScreen(
    itemsState: UiState<List<StockItem>>,
    filteredItems: List<StockItem>,
    searchQuery: String,
    catalogFilter: CatalogFilter,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (CatalogFilter) -> Unit,
    onQuickDelta: (StockItem, Long) -> Unit,
    onOpenItemDetail: (StockItem) -> Unit,
    onAddNewItem: () -> Unit,
    onOpenProduction: () -> Unit = {},
    useSackUnit: Boolean = false,
    sackWeightKg: Int = 25,
    isSaving: Boolean = false,
    movementsState: UiState<List<StockMovement>> = UiState.Success(emptyList()),
    onUpdateRawRemainingStock: (rawItem: StockItem, remainingTotalKg: Double, note: String, onComplete: () -> Unit) -> Unit = { _, _, _, _ -> },
    onResetRawRemainingStock: (rawItem: StockItem, movement: StockMovement, onComplete: () -> Unit) -> Unit = { _, _, _ -> },
    onOpenCalendar: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val todayKey = rememberCurrentDayKey()
    val allItems = (itemsState as? UiState.Success)?.data.orEmpty()
    val allMovements = (movementsState as? UiState.Success)?.data.orEmpty()
    val todayMovements = remember(allMovements, todayKey) {
        filterMovementsForDay(allMovements, todayKey)
    }
    val allRawItems = allItems.filter { !it.isFinishedGood }
    val totalRawKg = calculateRawTotalKg(allItems, sackWeightKg)
    val calculatedFinishedKg = calculateFinishedStockKgExact(totalRawKg)
    val calculatedFinishedKgLong = calculateFinishedStockKgLong(totalRawKg)

    val rawFilteredItems = filteredItems.filter { !it.isFinishedGood }
    val totalSacks = rawFilteredItems.sumOf { it.quantity }
    val totalExtraKg = rawFilteredItems.sumOf { it.extraKg }
    var showRemainingStockDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        if (itemsState is UiState.Success) {
            CatalogStockHeaderCard(
                items = if (rawFilteredItems.isNotEmpty()) rawFilteredItems else filteredItems,
                totalSacks = totalSacks,
                totalExtraKg = totalExtraKg,
                sackWeightKg = sackWeightKg,
                todayDateText = formatTodayShortDate(todayKey),
                onOpenCalendar = onOpenCalendar,
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(stringResource(R.string.search_placeholder)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Hapus pencarian")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
                unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("search_items_input"),
        )

        val chipColors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            labelColor = MaterialTheme.colorScheme.onSurface,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = catalogFilter == CatalogFilter.ALL,
                onClick = { onSelectFilter(CatalogFilter.ALL) },
                colors = chipColors,
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = catalogFilter == CatalogFilter.ALL,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                label = { Text("Semua") },
            )
            FilterChip(
                selected = catalogFilter == CatalogFilter.LOW_STOCK,
                onClick = {
                    val next = if (catalogFilter == CatalogFilter.LOW_STOCK) {
                        CatalogFilter.ALL
                    } else {
                        CatalogFilter.LOW_STOCK
                    }
                    onSelectFilter(next)
                },
                colors = chipColors,
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = catalogFilter == CatalogFilter.LOW_STOCK,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                leadingIcon = {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_flat_warning),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(18.dp),
                    )
                },
                label = { Text("Stok Menipis") },
            )
            if (itemsState is UiState.Success && itemsState.data.isNotEmpty()) {
                if (allRawItems.isNotEmpty()) {
                    FilterChip(
                        selected = false,
                        onClick = { showRemainingStockDialog = true },
                        colors = chipColors,
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        leadingIcon = {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_flat_scale),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text("Sisa Bahan Baku") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("catalog_remaining_stock_button"),
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = onOpenProduction,
                    colors = chipColors,
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_flat_production),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    label = { Text("Input Bahan Jadi") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("catalog_production_button"),
                )
            }
        }

        when (itemsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = itemsState.message,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            is UiState.Success -> {
                if (filteredItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_stock),
                                contentDescription = "Daftar barang kosong",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(140.dp)
                                    .clip(RoundedCornerShape(20.dp)),
                            )
                            Text(
                                text = if (itemsState.data.isEmpty()) {
                                    stringResource(R.string.empty_items_title)
                                } else {
                                    "Barang Tidak Ditemukan"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = if (itemsState.data.isEmpty()) {
                                    stringResource(R.string.empty_items_desc)
                                } else {
                                    "Ubah kata kunci pencarian atau filter stok."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            if (itemsState.data.isEmpty()) {
                                Button(
                                    onClick = onAddNewItem,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.add_item))
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(filteredItems, key = { it.id }) { item ->
                            StockItemCard(
                                item = item,
                                useSackUnit = useSackUnit,
                                sackWeightKg = sackWeightKg,
                                calculatedFinishedKg = calculatedFinishedKg,
                                calculatedFinishedKgLong = calculatedFinishedKgLong,
                                onDecrement = { onQuickDelta(item, -1L) },
                                onIncrement = { onQuickDelta(item, 1L) },
                                onClick = { onOpenItemDetail(item) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRemainingStockDialog && allRawItems.isNotEmpty()) {
        ManualRawRemainingStockDialog(
            rawItems = allRawItems,
            movements = todayMovements,
            sackWeightKg = sackWeightKg,
            isSaving = isSaving,
            onDismiss = { showRemainingStockDialog = false },
            onConfirm = { rawItem, remainingTotalKg, note ->
                onUpdateRawRemainingStock(rawItem, remainingTotalKg, note) {
                    showRemainingStockDialog = false
                }
            },
            onResetLastInput = { rawItem, movement ->
                onResetRawRemainingStock(rawItem, movement) {}
            },
        )
    }
}

@Composable
private fun CatalogStockHeaderCard(
    items: List<StockItem>,
    totalSacks: Long,
    totalExtraKg: Double,
    sackWeightKg: Int,
    todayDateText: String,
    onOpenCalendar: () -> Unit,
) {
    val sakText = formatStockDisplay(totalSacks, totalExtraKg, useSackUnit = true)
    val totalWeightText = formatTotalWeightKg(totalSacks, sackWeightKg, totalExtraKg)

    val cardShape = RoundedCornerShape(20.dp)
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(id = R.drawable.img_stock_card_bg)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(cardShape)
            .border(
                border = fluentCardBorder() ?: BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
                shape = cardShape,
            )
            .testTag("catalog_stock_header_card"),
    ) {
        AsyncImage(
            model = R.drawable.img_stock_card_bg,
            contentDescription = null,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            alpha = 0.46f,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF081220).copy(alpha = 0.44f),
                            Color(0xFF081220).copy(alpha = 0.56f),
                        )
                    )
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${items.size} jenis • 1 sak = $sackWeightKg kg",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            onClick = onOpenCalendar,
                            role = Role.Button,
                            onClickLabel = "Buka kalender penuh",
                        )
                        .testTag("catalog_calendar_button"),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_flat_calendar),
                                contentDescription = "Buka kalender penuh",
                                tint = Color.Unspecified,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = todayDateText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier.size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_flat_scale),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Text(
                        text = formatStockHeaderTitle(items),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = sakText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = totalWeightText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StockItemCard(
    item: StockItem,
    useSackUnit: Boolean,
    sackWeightKg: Int,
    calculatedFinishedKg: Double,
    calculatedFinishedKgLong: Long,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onClick: () -> Unit,
) {
    val effectiveStatus = item.effectiveStockStatus(calculatedFinishedKgLong)
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = fluentCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("stock_item_card_${item.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(
                                    id = if (item.isFinishedGood) {
                                        R.drawable.ic_flat_production
                                    } else {
                                        R.drawable.ic_flat_catalog
                                    }
                                ),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.sku.isNotBlank()) {
                            Text(
                                text = item.sku,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (item.isFinishedGood) {
                            Text(
                                text = "Bahan jadi • Kalkulasi bahan baku",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                StockStatusBadge(status = effectiveStatus)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = formatRupiah(item.price),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = when {
                            item.isFinishedGood -> "Stok: ${formatKgDecimal(calculatedFinishedKg)} (rasio 0,8:1)"
                            useSackUnit -> "${formatStockDisplay(item.quantity, item.extraKg, true)} (${formatTotalWeightKg(item.quantity, sackWeightKg, item.extraKg)}) • Min. ${item.minStock} sak"
                            item.extraKg > 1e-6 -> "${formatCompactNumber(item.quantity)} + ${formatKgDecimal(item.extraKg)} • Min. stok ${item.minStock}"
                            else -> "Min. stok ${item.minStock}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (item.isFinishedGood) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = formatKgDecimal(calculatedFinishedKg),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = onDecrement,
                                enabled = item.quantity > 0L,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "Kurangi stok 1",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                text = formatCompactNumber(item.quantity),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                            IconButton(onClick = onIncrement) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Tambah stok 1",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
