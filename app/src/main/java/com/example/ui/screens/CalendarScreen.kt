package com.example.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Today
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ExpenseRecord
import com.example.data.SaleRecord
import com.example.data.StockMovement
import com.example.ui.components.formatRupiah
import com.example.ui.theme.fluentCardBorder
import com.example.ui.theme.fluentHairlineDividerColor
import kotlinx.coroutines.delay

@Composable
internal fun rememberCurrentDayKey(): CalendarDayKey {
    var dayKey by remember { mutableStateOf(todayCalendarDayKey()) }
    var clockRevision by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current.applicationContext

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                clockRevision++
                val latest = todayCalendarDayKey()
                if (latest != dayKey) {
                    dayKey = latest
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                clockRevision++
                val latest = todayCalendarDayKey()
                if (latest != dayKey) {
                    dayKey = latest
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(dayKey, clockRevision) {
        val delayMillis = calculateMillisUntilNextMidnight() + 500L
        delay(delayMillis)
        dayKey = todayCalendarDayKey()
    }

    return dayKey
}

private val dayHeaders = listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")

@Composable
fun CalendarScreen(
    movements: List<StockMovement>,
    sales: List<SaleRecord>,
    expenses: List<ExpenseRecord>,
    useSackUnit: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val today = rememberCurrentDayKey()
    var lastObservedToday by remember { mutableStateOf(today) }
    var displayedYear by rememberSaveable { mutableIntStateOf(today.year) }
    var displayedMonth0 by rememberSaveable { mutableIntStateOf(today.month0) }
    var selectedYear by rememberSaveable { mutableIntStateOf(today.year) }
    var selectedMonth0 by rememberSaveable { mutableIntStateOf(today.month0) }
    var selectedDay by rememberSaveable { mutableIntStateOf(today.day) }
    var selectedFilterName by rememberSaveable { mutableStateOf(CalendarFilter.ALL.name) }
    var showMonthYearPicker by remember { mutableStateOf(false) }

    LaunchedEffect(today) {
        if (today != lastObservedToday) {
            displayedYear = today.year
            displayedMonth0 = today.month0
            selectedYear = today.year
            selectedMonth0 = today.month0
            selectedDay = today.day
            lastObservedToday = today
        }
    }

    val selectedDayKey = CalendarDayKey(selectedYear, selectedMonth0, selectedDay)
    val activeFilter = CalendarFilter.entries.firstOrNull { it.name == selectedFilterName } ?: CalendarFilter.ALL

    val dayBuckets = remember(sales, movements, expenses, useSackUnit) {
        aggregateCalendarBuckets(
            sales = sales,
            movements = movements,
            expenses = expenses,
            useSackUnit = useSackUnit,
        )
    }
    val monthCells = remember(displayedYear, displayedMonth0) {
        buildMonthGridCells(displayedYear, displayedMonth0)
    }
    val monthSummary = remember(dayBuckets, displayedYear, displayedMonth0) {
        summarizeMonthBuckets(dayBuckets, displayedYear, displayedMonth0)
    }
    val selectedBucket = dayBuckets[selectedDayKey] ?: CalendarDayBucket(selectedDayKey)
    val filteredActivities = remember(selectedBucket, activeFilter) {
        selectedBucket.activities.filter { activity ->
            when (activeFilter) {
                CalendarFilter.ALL -> true
                CalendarFilter.SALES -> activity.kind == CalendarActivityKind.SALE
                CalendarFilter.STOCK -> activity.kind == CalendarActivityKind.MOVEMENT_IN ||
                    activity.kind == CalendarActivityKind.MOVEMENT_OUT ||
                    activity.kind == CalendarActivityKind.MOVEMENT_ADJUST
                CalendarFilter.EXPENSES -> activity.kind == CalendarActivityKind.EXPENSE
            }
        }
    }

    fun selectDate(key: CalendarDayKey) {
        selectedYear = key.year
        selectedMonth0 = key.month0
        selectedDay = key.day
        displayedYear = key.year
        displayedMonth0 = key.month0
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("full_calendar_screen"),
    ) {
        CalendarFullTopBar(
            todayLabel = formatFullIndonesianDate(today),
            onBack = onBack,
            onJumpToday = { selectDate(today) },
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideLayout = maxWidth >= 720.dp

            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1.12f)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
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
                            )
                        }
                        item {
                            MonthSummaryStrip(summary = monthSummary)
                        }
                        item {
                            FullMonthGridCard(
                                cells = monthCells,
                                today = today,
                                selectedDay = selectedDayKey,
                                dayBuckets = dayBuckets,
                                onSelectDay = ::selectDate,
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(0.88f)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item {
                            SelectedDayHeaderCard(
                                dayKey = selectedDayKey,
                                isToday = selectedDayKey == today,
                                bucket = selectedBucket,
                                activeFilter = activeFilter,
                                onSelectFilter = { selectedFilterName = it.name },
                            )
                        }
                        if (filteredActivities.isEmpty()) {
                            item {
                                EmptyDayActivityCard(activeFilter = activeFilter)
                            }
                        } else {
                            items(filteredActivities, key = { it.id }) { item ->
                                CalendarActivityRowCard(item = item)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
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
                        )
                    }
                    item {
                        MonthSummaryStrip(summary = monthSummary)
                    }
                    item {
                        FullMonthGridCard(
                            cells = monthCells,
                            today = today,
                            selectedDay = selectedDayKey,
                            dayBuckets = dayBuckets,
                            onSelectDay = ::selectDate,
                        )
                    }
                    item {
                        SelectedDayHeaderCard(
                            dayKey = selectedDayKey,
                            isToday = selectedDayKey == today,
                            bucket = selectedBucket,
                            activeFilter = activeFilter,
                            onSelectFilter = { selectedFilterName = it.name },
                        )
                    }
                    if (filteredActivities.isEmpty()) {
                        item {
                            EmptyDayActivityCard(activeFilter = activeFilter)
                        }
                    } else {
                        items(filteredActivities, key = { it.id }) { item ->
                            CalendarActivityRowCard(item = item)
                        }
                    }
                    item {
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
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

@Composable
private fun CalendarFullTopBar(
    todayLabel: String,
    onBack: () -> Unit,
    onJumpToday: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("calendar_back_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Kalender Penuh",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = todayLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FilledTonalButton(
            onClick = onJumpToday,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("calendar_today_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.Today,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Hari Ini",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun MonthNavigationHeader(
    year: Int,
    month0: Int,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenPicker: () -> Unit,
    prevTestTag: String = "calendar_prev_month",
    pickerTestTag: String = "calendar_month_year_picker",
    nextTestTag: String = "calendar_next_month",
) {
    Card(
        shape = RoundedCornerShape(18.dp),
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
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPrevMonth,
                modifier = Modifier.testTag(prevTestTag),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Bulan sebelumnya",
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenPicker)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag(pickerTestTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_flat_calendar),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = formatMonthYearLabel(year, month0),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Pilih bulan dan tahun",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onNextMonth,
                modifier = Modifier.testTag(nextTestTag),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Bulan berikutnya",
                )
            }
        }
    }
}

@Composable
internal fun MonthSummaryStrip(summary: CalendarMonthSummary) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SummaryMetricTile(
            label = "Penjualan",
            value = formatRupiah(summary.salesRevenue),
            accent = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        SummaryMetricTile(
            label = "Mutasi Stok",
            value = "${summary.movementCount} aktv",
            accent = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.weight(1f),
        )
        SummaryMetricTile(
            label = "Pengeluaran",
            value = formatRupiah(summary.expenseTotal),
            accent = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = fluentCardBorder(),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun FullMonthGridCard(
    cells: List<CalendarGridCell>,
    today: CalendarDayKey,
    selectedDay: CalendarDayKey,
    dayBuckets: Map<CalendarDayKey, CalendarDayBucket>,
    onSelectDay: (CalendarDayKey) -> Unit,
    gridTestTag: String = "calendar_month_grid",
    dayTagPrefix: String = "calendar_day_",
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = fluentCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(gridTestTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                dayHeaders.forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = if (idx == 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider(
                color = fluentHairlineDividerColor(),
                modifier = Modifier.padding(vertical = 2.dp),
            )

            cells.chunked(7).forEach { weekCells ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    weekCells.forEach { cell ->
                        val isToday = cell.dayKey == today
                        val isSelected = cell.dayKey == selectedDay
                        val bucket = dayBuckets[cell.dayKey]
                        CalendarDayCell(
                            cell = cell,
                            isToday = isToday,
                            isSelected = isSelected,
                            hasSales = (bucket?.salesCount ?: 0) > 0,
                            hasMovements = (bucket?.movementCount ?: 0) > 0,
                            hasExpenses = (bucket?.expenseCount ?: 0) > 0,
                            onClick = { onSelectDay(cell.dayKey) },
                            tagPrefix = dayTagPrefix,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            HorizontalDivider(
                color = fluentHairlineDividerColor(),
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDotItem(color = MaterialTheme.colorScheme.primary, label = "Penjualan")
                LegendDotItem(color = MaterialTheme.colorScheme.tertiary, label = "Mutasi Stok")
                LegendDotItem(color = MaterialTheme.colorScheme.error, label = "Pengeluaran")
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    cell: CalendarGridCell,
    isToday: Boolean,
    isSelected: Boolean,
    hasSales: Boolean,
    hasMovements: Boolean,
    hasExpenses: Boolean,
    onClick: () -> Unit,
    tagPrefix: String = "calendar_day_",
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        isToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        cell.inCurrentMonth -> Color.Transparent
        else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.35f)
    }
    val borderModifier = when {
        isSelected -> Modifier.border(BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary), shape)
        isToday -> Modifier.border(BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)), shape)
        else -> Modifier
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        !cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        cell.isSunday -> MaterialTheme.colorScheme.error
        isToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(containerColor)
            .then(borderModifier)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag("$tagPrefix${cell.dayKey.year}_${cell.dayKey.month0 + 1}_${cell.dayKey.day}"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = cell.dayKey.day.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
            )
            Row(
                modifier = Modifier.height(6.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasSales) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                if (hasMovements) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiary),
                    )
                }
                if (hasExpenses) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error),
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDotItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SelectedDayHeaderCard(
    dayKey: CalendarDayKey,
    isToday: Boolean,
    bucket: CalendarDayBucket,
    activeFilter: CalendarFilter,
    onSelectFilter: (CalendarFilter) -> Unit,
) {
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
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatFullIndonesianDate(dayKey),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    val totalCount = bucket.activities.size
                    Text(
                        text = if (totalCount == 0) {
                            "Belum ada catatan aktivitas"
                        } else {
                            "$totalCount catatan transaksi"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isToday) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = "Hari Ini",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (bucket.salesRevenue > 0L || bucket.expenseTotal > 0L || bucket.movementCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (bucket.salesRevenue > 0L) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        ) {
                            Text(
                                text = "Omzet: ${formatRupiah(bucket.salesRevenue)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                    if (bucket.expenseTotal > 0L) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                        ) {
                            Text(
                                text = "Biaya: ${formatRupiah(bucket.expenseTotal)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                    if (bucket.movementCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                        ) {
                            Text(
                                text = "${bucket.movementCount} mutasi",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            val chipColors = FilterChipDefaults.filterChipColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                labelColor = MaterialTheme.colorScheme.onSurface,
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CalendarFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        colors = chipColors,
                        label = { Text(filter.label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun CalendarActivityRowCard(item: CalendarActivityItem) {
    val iconRes = when (item.kind) {
        CalendarActivityKind.SALE -> R.drawable.ic_flat_sales
        CalendarActivityKind.MOVEMENT_IN -> R.drawable.ic_flat_stock_in
        CalendarActivityKind.MOVEMENT_OUT -> R.drawable.ic_flat_stock_out
        CalendarActivityKind.MOVEMENT_ADJUST -> R.drawable.ic_flat_stock_adjust
        CalendarActivityKind.EXPENSE -> R.drawable.ic_flat_expense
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.amountText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (item.kind == CalendarActivityKind.EXPENSE) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = item.timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun EmptyDayActivityCard(activeFilter: CalendarFilter) {
    Card(
        shape = RoundedCornerShape(18.dp),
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_flat_empty_event),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.size(42.dp),
            )
            Text(
                text = if (activeFilter == CalendarFilter.ALL) {
                    "Tidak ada aktivitas pada tanggal ini"
                } else {
                    "Tidak ada ${activeFilter.label.lowercase()} pada tanggal ini"
                },
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Pilih tanggal lain bertanda titik berwarna pada kalender untuk melihat rinciannya.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun MonthYearPickerDialog(
    initialYear: Int,
    initialMonth0: Int,
    onDismiss: () -> Unit,
    onConfirm: (year: Int, month0: Int) -> Unit,
) {
    var year by remember { mutableIntStateOf(initialYear) }
    var month0 by remember { mutableIntStateOf(initialMonth0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih Bulan & Tahun") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { year = (year - 1).coerceAtLeast(2000) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Tahun sebelumnya",
                        )
                    }
                    Text(
                        text = year.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = { year = (year + 1).coerceAtMost(2100) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Tahun berikutnya",
                        )
                    }
                }

                for (rowIndex in 0 until 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (colIndex in 0 until 3) {
                            val mIndex = rowIndex * 3 + colIndex
                            val selected = mIndex == month0
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = if (selected) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { month0 = mIndex },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = formatMonthShortLabel(mIndex),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(year, month0) }) {
                Text("Terapkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}
