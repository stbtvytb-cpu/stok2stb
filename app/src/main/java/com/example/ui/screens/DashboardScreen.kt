package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import com.example.ui.theme.fluentCardBorder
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.util.Calendar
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
import com.example.data.ExpenseRecord
import com.example.data.MovementType
import com.example.data.RawMaterialUsageToday
import com.example.data.SaleRecord
import com.example.data.StockHealthStatus
import com.example.data.StockItem
import com.example.data.StockMovement
import com.example.data.UiState
import com.example.data.calculateFinishedStockKgExact
import com.example.data.calculateFinishedStockKgLong
import com.example.data.calculateRawMaterialUsageToday
import com.example.data.calculateRawTotalKg
import com.example.data.extractMovementUsedKg
import com.example.ui.InventorySummary
import com.example.ui.components.ManualRawRemainingStockDialog
import com.example.ui.components.StockStatusBadge
import com.example.ui.components.formatCompactNumber
import com.example.ui.components.formatKgDecimal
import com.example.ui.components.formatKgValue
import com.example.ui.components.formatRupiah
import com.example.ui.components.formatStockDisplay
import com.example.ui.components.formatStockHeaderTitle
import com.example.ui.components.formatTimestamp
import com.example.ui.components.formatTotalWeightKg

@Composable
fun DashboardScreen(
    userName: String,
    itemsState: UiState<List<StockItem>>,
    movementsState: UiState<List<StockMovement>>,
    summary: InventorySummary,
    onAddNewItem: () -> Unit,
    onOpenCatalogLowStock: () -> Unit,
    onOpenHistory: () -> Unit,
    onQuickRestock: (StockItem) -> Unit,
    onOpenItemDetail: (StockItem) -> Unit,
    showLowStockAlerts: Boolean = true,
    useSackUnit: Boolean = false,
    sackWeightKg: Int = 25,
    isSaving: Boolean = false,
    onUpdateRawRemainingStock: (rawItem: StockItem, remainingTotalKg: Double, note: String, onComplete: () -> Unit) -> Unit = { _, _, _, _ -> },
    onResetRawRemainingStock: (rawItem: StockItem, movement: StockMovement, onComplete: () -> Unit) -> Unit = { _, _, _ -> },
    onOpenCalendar: () -> Unit = {},
    salesState: UiState<List<SaleRecord>> = UiState.Success(emptyList()),
    expensesState: UiState<List<ExpenseRecord>> = UiState.Success(emptyList()),
    modifier: Modifier = Modifier,
) {
    when (itemsState) {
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
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        text = itemsState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }
        is UiState.Success -> {
            val allItems = itemsState.data
            val rawItems = allItems.filter { !it.isFinishedGood }
            val totalRawKg = calculateRawTotalKg(allItems, sackWeightKg)
            val calculatedFinishedKgExact = calculateFinishedStockKgExact(totalRawKg)
            val calculatedFinishedKgLong = calculateFinishedStockKgLong(totalRawKg)
            val lowStockItems = allItems
                .filter { it.effectiveStockStatus(calculatedFinishedKgLong) != StockHealthStatus.HEALTHY }
                .sortedBy { if (it.isFinishedGood) calculatedFinishedKgLong else it.quantity }
            val allMovements = (movementsState as? UiState.Success)?.data.orEmpty()
            val allSales = (salesState as? UiState.Success)?.data.orEmpty()
            val allExpenses = (expensesState as? UiState.Success)?.data.orEmpty()
            val todayKey = rememberCurrentDayKey()
            var lastObservedToday by remember { mutableStateOf(todayKey) }
            val todayRefCal = remember(todayKey) {
                Calendar.getInstance().apply {
                    clear()
                    set(todayKey.year, todayKey.month0, todayKey.day)
                }
            }
            val todayMovements = remember(allMovements, todayKey) {
                filterMovementsForDay(allMovements, todayKey)
            }
            val todayRawUsage = remember(allItems, todayMovements, sackWeightKg, todayKey) {
                calculateRawMaterialUsageToday(
                    items = allItems,
                    movements = todayMovements,
                    sackWeightKg = sackWeightKg,
                    referenceCalendar = todayRefCal,
                )
            }
            val recentMovements = todayMovements.take(3)
            var showRemainingStockDialog by remember { mutableStateOf(false) }

            var displayedYear by rememberSaveable { mutableIntStateOf(todayKey.year) }
            var displayedMonth0 by rememberSaveable { mutableIntStateOf(todayKey.month0) }
            var selectedYear by rememberSaveable { mutableIntStateOf(todayKey.year) }
            var selectedMonth0 by rememberSaveable { mutableIntStateOf(todayKey.month0) }
            var selectedDay by rememberSaveable { mutableIntStateOf(todayKey.day) }
            var selectedCalendarFilterName by rememberSaveable { mutableStateOf(CalendarFilter.ALL.name) }
            var showMonthYearPicker by remember { mutableStateOf(false) }

            LaunchedEffect(todayKey) {
                if (todayKey != lastObservedToday) {
                    displayedYear = todayKey.year
                    displayedMonth0 = todayKey.month0
                    selectedYear = todayKey.year
                    selectedMonth0 = todayKey.month0
                    selectedDay = todayKey.day
                    lastObservedToday = todayKey
                }
            }

            val selectedDayKey = CalendarDayKey(selectedYear, selectedMonth0, selectedDay)
            val activeCalendarFilter = CalendarFilter.entries.firstOrNull {
                it.name == selectedCalendarFilterName
            } ?: CalendarFilter.ALL

            val calendarBuckets = remember(allSales, allMovements, allExpenses, useSackUnit) {
                aggregateCalendarBuckets(
                    sales = allSales,
                    movements = allMovements,
                    expenses = allExpenses,
                    useSackUnit = useSackUnit,
                )
            }
            val calendarMonthCells = remember(displayedYear, displayedMonth0) {
                buildMonthGridCells(displayedYear, displayedMonth0)
            }
            val calendarMonthSummary = remember(calendarBuckets, displayedYear, displayedMonth0) {
                summarizeMonthBuckets(calendarBuckets, displayedYear, displayedMonth0)
            }
            val selectedDayBucket = calendarBuckets[selectedDayKey] ?: CalendarDayBucket(selectedDayKey)
            val filteredDayActivities = remember(selectedDayBucket, activeCalendarFilter) {
                selectedDayBucket.activities.filter { activity ->
                    when (activeCalendarFilter) {
                        CalendarFilter.ALL -> true
                        CalendarFilter.SALES -> activity.kind == CalendarActivityKind.SALE
                        CalendarFilter.STOCK -> activity.kind == CalendarActivityKind.MOVEMENT_IN ||
                            activity.kind == CalendarActivityKind.MOVEMENT_OUT ||
                            activity.kind == CalendarActivityKind.MOVEMENT_ADJUST
                        CalendarFilter.EXPENSES -> activity.kind == CalendarActivityKind.EXPENSE
                    }
                }
            }

            fun selectCalendarDay(key: CalendarDayKey) {
                selectedYear = key.year
                selectedMonth0 = key.month0
                selectedDay = key.day
                displayedYear = key.year
                displayedMonth0 = key.month0
            }

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    WelcomeSummaryBanner(
                        userName = userName,
                        items = if (rawItems.isNotEmpty()) rawItems else allItems,
                        summary = summary,
                        sackWeightKg = sackWeightKg,
                        todayDateText = formatTodayShortDate(todayKey),
                        onOpenCalendar = onOpenCalendar,
                    )
                }

                item {
                    QuickSummaryStrip(
                        summary = summary,
                        onLowStockClick = onOpenCatalogLowStock,
                    )
                }

                item {
                    TodayRawUsageCard(
                        usageList = todayRawUsage,
                        onOpenRemainingStockInput = if (rawItems.isNotEmpty()) {
                            { showRemainingStockDialog = true }
                        } else {
                            null
                        },
                    )
                }

                item {
                    SectionHeader(
                        title = "Tracking Kalender",
                        actionLabel = "Kalender Penuh",
                        onAction = onOpenCalendar,
                    )
                }

                item {
                    MonthNavigationHeader(
                        year = displayedYear,
                        month0 = displayedMonth0,
                        onPrevMonth = {
                            val (y, m) = shiftMonth(displayedYear, displayedMonth0, -1)
                            displayedYear = y
                            displayedMonth0 = m
                        },
                        onNextMonth = {
                            val (y, m) = shiftMonth(displayedYear, displayedMonth0, 1)
                            displayedYear = y
                            displayedMonth0 = m
                        },
                        onOpenPicker = { showMonthYearPicker = true },
                        prevTestTag = "dashboard_calendar_prev_month",
                        pickerTestTag = "dashboard_calendar_month_year_picker",
                        nextTestTag = "dashboard_calendar_next_month",
                    )
                }

                item {
                    MonthSummaryStrip(summary = calendarMonthSummary)
                }

                item {
                    FullMonthGridCard(
                        cells = calendarMonthCells,
                        today = todayKey,
                        selectedDay = selectedDayKey,
                        dayBuckets = calendarBuckets,
                        onSelectDay = ::selectCalendarDay,
                        gridTestTag = "dashboard_calendar_month_grid",
                        dayTagPrefix = "dashboard_calendar_day_",
                    )
                }

                item {
                    SelectedDayHeaderCard(
                        dayKey = selectedDayKey,
                        isToday = selectedDayKey == todayKey,
                        bucket = selectedDayBucket,
                        activeFilter = activeCalendarFilter,
                        onSelectFilter = { selectedCalendarFilterName = it.name },
                    )
                }

                if (filteredDayActivities.isEmpty()) {
                    item {
                        EmptyDayActivityCard(activeFilter = activeCalendarFilter)
                    }
                } else {
                    items(filteredDayActivities.take(3), key = { "dash_cal_${it.id}" }) { activity ->
                        CalendarActivityRowCard(item = activity)
                    }
                }

                if (
                    selectedDayKey != todayKey ||
                    displayedYear != todayKey.year ||
                    displayedMonth0 != todayKey.month0 ||
                    filteredDayActivities.size > 3
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (
                                selectedDayKey != todayKey ||
                                displayedYear != todayKey.year ||
                                displayedMonth0 != todayKey.month0
                            ) {
                                FilledTonalButton(
                                    onClick = { selectCalendarDay(todayKey) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dashboard_calendar_today_button"),
                                ) {
                                    Text("Hari Ini")
                                }
                            }
                            if (filteredDayActivities.size > 3) {
                                Button(
                                    onClick = onOpenCalendar,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dashboard_calendar_see_all_button"),
                                ) {
                                    Text("Lihat Semua (${filteredDayActivities.size})")
                                }
                            }
                        }
                    }
                }

                if (allItems.isEmpty()) {
                    item {
                        EmptyInventoryHeroCard(onAddNewItem = onAddNewItem)
                    }
                } else {
                    if (showLowStockAlerts && lowStockItems.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Perlu Segera Restok",
                                actionLabel = "Lihat Semua",
                                onAction = onOpenCatalogLowStock,
                            )
                        }

                        items(lowStockItems.take(3), key = { it.id }) { item ->
                            LowStockAlertCard(
                                item = item,
                                useSackUnit = useSackUnit,
                                sackWeightKg = sackWeightKg,
                                calculatedFinishedKg = calculatedFinishedKgExact,
                                calculatedFinishedKgLong = calculatedFinishedKgLong,
                                onRestockClick = { onQuickRestock(item) },
                                onCardClick = { onOpenItemDetail(item) },
                            )
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Aktivitas Stok Terkini",
                            actionLabel = if (recentMovements.isNotEmpty()) "Riwayat" else null,
                            onAction = onOpenHistory,
                        )
                    }

                    if (recentMovements.isEmpty()) {
                        item {
                            Text(
                                text = "Belum ada catatan masuk atau keluar stok.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    } else {
                        items(recentMovements, key = { it.id }) { movement ->
                            MovementRowCard(
                                movement = movement,
                                useSackUnit = useSackUnit,
                            )
                        }
                    }
                }
            }

            if (showRemainingStockDialog && rawItems.isNotEmpty()) {
                ManualRawRemainingStockDialog(
                    rawItems = rawItems,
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

            if (showMonthYearPicker) {
                MonthYearPickerDialog(
                    initialYear = displayedYear,
                    initialMonth0 = displayedMonth0,
                    onDismiss = { showMonthYearPicker = false },
                    onConfirm = { pickedYear, pickedMonth0 ->
                        displayedYear = pickedYear
                        displayedMonth0 = pickedMonth0
                        showMonthYearPicker = false
                    },
                )
            }
        }
    }
}

@Composable
private fun WelcomeSummaryBanner(
    userName: String,
    items: List<StockItem>,
    summary: InventorySummary,
    sackWeightKg: Int,
    todayDateText: String,
    onOpenCalendar: () -> Unit,
) {
    val firstName = userName.trim().substringBefore(" ").ifBlank { "Pemilik Toko" }
    val alertCount = summary.lowStockCount + summary.outOfStockCount
    val sakLabel = "${formatCompactNumber(summary.totalUnits)} sak"
    val extraKgLabel = if (summary.totalExtraKg > 1e-6) {
        " + ${formatKgDecimal(summary.totalExtraKg)}"
    } else {
        ""
    }
    val totalWeightText = formatTotalWeightKg(summary.totalUnits, sackWeightKg, summary.totalExtraKg)

    val cardShape = RoundedCornerShape(24.dp)
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(id = R.drawable.img_stock_card_bg)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .border(
                border = fluentCardBorder() ?: BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
                shape = cardShape,
            )
            .testTag("dashboard_stock_header_card"),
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
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Halo, $firstName",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.92f),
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
                        .testTag("dashboard_calendar_button"),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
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

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = formatStockHeaderTitle(items),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "$sakLabel$extraKgLabel",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                Text(
                    text = "Total Berat: $totalWeightText",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.28f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Nilai Aset: ${formatRupiah(summary.totalValue)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.94f),
                )
                Text(
                    text = if (alertCount > 0) {
                        "$alertCount perlu restok"
                    } else {
                        "${summary.totalProducts} jenis barang"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.94f),
                )
            }
        }
    }
}

@Composable
private fun QuickSummaryStrip(
    summary: InventorySummary,
    onLowStockClick: () -> Unit,
) {
    val alertTotal = summary.lowStockCount + summary.outOfStockCount
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_quick_summary"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactStatCell(
                label = "Jenis Barang",
                value = formatCompactNumber(summary.totalProducts.toLong()),
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                modifier = Modifier.height(28.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            CompactStatCell(
                label = "Menipis",
                value = alertTotal.toString(),
                valueColor = if (alertTotal > 0) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                onClick = onLowStockClick,
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                modifier = Modifier.height(28.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            CompactStatCell(
                label = "Habis",
                value = summary.outOfStockCount.toString(),
                valueColor = if (summary.outOfStockCount > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                onClick = onLowStockClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CompactStatCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TodayRawUsageCard(
    usageList: List<RawMaterialUsageToday>,
    onOpenRemainingStockInput: (() -> Unit)? = null,
) {
    val totalAllUsedKg = usageList.sumOf { it.totalUsedKg }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.84f),
                    )
                )
            )
            .padding(20.dp)
            .testTag("dashboard_today_usage_card"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Bahan Baku Terpakai Hari Ini",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onOpenRemainingStockInput != null) {
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = onOpenRemainingStockInput,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_input_remaining_stock_button"),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_flat_stock_adjust),
                            contentDescription = "Input sisa stok bahan baku",
                            tint = Color.Unspecified,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Sisa Stok")
                    }
                }
            }

            if (usageList.isEmpty()) {
                Text(
                    text = "Belum ada bahan baku yang tercatat hari ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.94f),
                )
            } else {
                usageList.forEachIndexed { index, usage ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.28f),
                        )
                    }
                    val kgDisplay = if (usage.usedSacks > 0L && usage.remainingKg > 1e-6) {
                        usage.remainingKg
                    } else {
                        usage.totalUsedKg
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = usage.itemName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.95f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (usage.totalUsedKg > 1e-6) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Total ${formatKgDecimal(usage.totalUsedKg)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.95f),
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = formatCompactNumber(usage.usedSacks),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.alignByBaseline(),
                                )
                                Text(
                                    text = "sak",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.96f),
                                    modifier = Modifier.alignByBaseline(),
                                )
                            }

                            Text(
                                text = "•",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                                modifier = Modifier.padding(bottom = 2.dp),
                            )

                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = formatKgValue(kgDisplay),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.alignByBaseline(),
                                )
                                Text(
                                    text = "kg",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.96f),
                                    modifier = Modifier.alignByBaseline(),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.28f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_today_total_weight_box"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Total Terpakai",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.96f),
                )
                Text(
                    text = formatKgDecimal(totalAllUsedKg),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun LowStockAlertCard(
    item: StockItem,
    useSackUnit: Boolean,
    sackWeightKg: Int,
    calculatedFinishedKg: Double,
    calculatedFinishedKgLong: Long,
    onRestockClick: () -> Unit,
    onCardClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = fluentCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCardClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StockStatusBadge(status = item.effectiveStockStatus(calculatedFinishedKgLong))
                    Text(
                        text = when {
                            item.isFinishedGood -> "${formatKgDecimal(calculatedFinishedKg)} / Min ${item.minStock} kg"
                            useSackUnit -> "${formatStockDisplay(item.quantity, item.extraKg, true)} (${formatTotalWeightKg(item.quantity, sackWeightKg, item.extraKg)}) / Min ${item.minStock}"
                            item.extraKg > 1e-6 -> "Stok ${item.quantity} + ${formatKgDecimal(item.extraKg)} / Min ${item.minStock}"
                            else -> "Stok ${item.quantity} / Min ${item.minStock}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!item.isFinishedGood) {
                FilledTonalButton(
                    onClick = onRestockClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Restok")
                }
            }
        }
    }
}

@Composable
fun MovementRowCard(
    movement: StockMovement,
    useSackUnit: Boolean = false,
) {
    val (iconRes, bgColor) = when (movement.typeEnum) {
        MovementType.IN -> Pair(
            R.drawable.ic_flat_stock_in,
            MaterialTheme.colorScheme.surfaceContainerHigh,
        )
        MovementType.OUT -> Pair(
            R.drawable.ic_flat_stock_out,
            MaterialTheme.colorScheme.surfaceContainerHigh,
        )
        MovementType.ADJUST -> Pair(
            R.drawable.ic_flat_stock_adjust,
            MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
    val usedKgFromNote = extractMovementUsedKg(movement)
    val deltaText = if (movement.delta > 0) "+${movement.delta}" else "${movement.delta}"
    val deltaDisplay = when {
        movement.delta == 0L && usedKgFromNote != null -> "-${formatKgDecimal(usedKgFromNote)}"
        useSackUnit -> "$deltaText sak"
        else -> deltaText
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = fluentCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = bgColor,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = movement.typeEnum.label,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = movement.itemName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = movement.note.ifBlank { movement.typeEnum.label },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatTimestamp(movement.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = deltaDisplay,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (movement.delta > 0) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                )
                Text(
                    text = "${movement.previousQty} → ${movement.newQty}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EmptyInventoryHeroCard(onAddNewItem: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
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
            Image(
                painter = painterResource(id = R.drawable.img_empty_stock),
                contentDescription = "Ilustrasi gudang kosong",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(160.dp)
                    .clip(RoundedCornerShape(20.dp)),
            )
            Text(
                text = stringResource(R.string.empty_items_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.empty_items_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onAddNewItem,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_add_item_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Tambah Barang Pertama")
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (actionLabel != null) {
            TextButton(
                onClick = onAction,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                Text(actionLabel)
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

