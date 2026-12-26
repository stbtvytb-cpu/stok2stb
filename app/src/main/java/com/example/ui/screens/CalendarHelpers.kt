package com.example.ui.screens

import com.example.data.ExpenseRecord
import com.example.data.MovementType
import com.example.data.SaleRecord
import com.example.data.StockMovement
import com.example.data.extractMovementUsedKg
import com.example.data.extractSaleFinishedKg
import com.example.data.extractSaleManualNote
import com.example.ui.components.formatKgDecimal
import com.example.ui.components.formatRupiah
import com.example.ui.components.formatStockQuantity
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val calendarLocale = Locale("id", "ID")

private val indonesianMonths = listOf(
    "Januari",
    "Februari",
    "Maret",
    "April",
    "Mei",
    "Juni",
    "Juli",
    "Agustus",
    "September",
    "Oktober",
    "November",
    "Desember",
)

private val indonesianDayNames = listOf(
    "Minggu",
    "Senin",
    "Selasa",
    "Rabu",
    "Kamis",
    "Jumat",
    "Sabtu",
)

data class CalendarDayKey(
    val year: Int,
    val month0: Int,
    val day: Int,
) : Comparable<CalendarDayKey> {
    override fun compareTo(other: CalendarDayKey): Int =
        compareValuesBy(this, other, { it.year }, { it.month0 }, { it.day })
}

data class CalendarGridCell(
    val dayKey: CalendarDayKey,
    val inCurrentMonth: Boolean,
    val isSunday: Boolean,
)

enum class CalendarActivityKind {
    SALE,
    MOVEMENT_IN,
    MOVEMENT_OUT,
    MOVEMENT_ADJUST,
    EXPENSE,
}

enum class CalendarFilter(val label: String) {
    ALL("Semua"),
    SALES("Penjualan"),
    STOCK("Stok"),
    EXPENSES("Biaya"),
}

data class CalendarActivityItem(
    val id: String,
    val kind: CalendarActivityKind,
    val title: String,
    val subtitle: String,
    val amountText: String,
    val timeText: String,
    val sortMillis: Long,
)

data class CalendarDayBucket(
    val dayKey: CalendarDayKey,
    val salesCount: Int = 0,
    val salesRevenue: Long = 0L,
    val movementCount: Int = 0,
    val expenseCount: Int = 0,
    val expenseTotal: Long = 0L,
    val activities: List<CalendarActivityItem> = emptyList(),
)

data class CalendarMonthSummary(
    val salesCount: Int = 0,
    val salesRevenue: Long = 0L,
    val movementCount: Int = 0,
    val expenseCount: Int = 0,
    val expenseTotal: Long = 0L,
)

fun todayCalendarDayKey(timeZone: TimeZone = TimeZone.getDefault()): CalendarDayKey {
    val cal = Calendar.getInstance(timeZone)
    return CalendarDayKey(
        year = cal.get(Calendar.YEAR),
        month0 = cal.get(Calendar.MONTH),
        day = cal.get(Calendar.DAY_OF_MONTH),
    )
}

fun shiftMonth(year: Int, month0: Int, deltaMonths: Int): Pair<Int, Int> {
    val cal = Calendar.getInstance().apply {
        clear()
        set(year, month0, 1)
        add(Calendar.MONTH, deltaMonths)
    }
    return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
}

fun formatMonthYearLabel(year: Int, month0: Int): String {
    val monthName = indonesianMonths.getOrElse(month0.coerceIn(0, 11)) { "" }
    return "$monthName $year"
}

fun formatMonthShortLabel(month0: Int): String =
    indonesianMonths.getOrElse(month0.coerceIn(0, 11)) { "" }.take(3)

fun formatTodayShortDate(dayKey: CalendarDayKey = todayCalendarDayKey()): String =
    "${dayKey.day} ${formatMonthShortLabel(dayKey.month0)} ${dayKey.year}"

fun formatFullIndonesianDate(dayKey: CalendarDayKey): String {
    val cal = Calendar.getInstance().apply {
        clear()
        set(dayKey.year, dayKey.month0, dayKey.day)
    }
    val dayOfWeekIndex = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    val dayName = indonesianDayNames[dayOfWeekIndex]
    val monthName = indonesianMonths.getOrElse(dayKey.month0.coerceIn(0, 11)) { "" }
    return "$dayName, ${dayKey.day} $monthName ${dayKey.year}"
}

fun buildMonthGridCells(year: Int, month0: Int): List<CalendarGridCell> {
    val firstOfMonth = Calendar.getInstance().apply {
        clear()
        set(year, month0, 1)
    }
    val leadingCount = (firstOfMonth.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    val cursor = (firstOfMonth.clone() as Calendar).apply {
        add(Calendar.DAY_OF_MONTH, -leadingCount)
    }

    val cells = ArrayList<CalendarGridCell>(42)
    repeat(42) { index ->
        val cYear = cursor.get(Calendar.YEAR)
        val cMonth0 = cursor.get(Calendar.MONTH)
        val cDay = cursor.get(Calendar.DAY_OF_MONTH)
        cells.add(
            CalendarGridCell(
                dayKey = CalendarDayKey(cYear, cMonth0, cDay),
                inCurrentMonth = cYear == year && cMonth0 == month0,
                isSunday = index % 7 == 0,
            )
        )
        cursor.add(Calendar.DAY_OF_MONTH, 1)
    }
    return cells
}

fun timestampToDayKey(
    timestamp: Timestamp?,
    timeZone: TimeZone = TimeZone.getDefault(),
): CalendarDayKey? {
    val ts = timestamp ?: return null
    val cal = Calendar.getInstance(timeZone).apply {
        time = ts.toDate()
    }
    return CalendarDayKey(
        year = cal.get(Calendar.YEAR),
        month0 = cal.get(Calendar.MONTH),
        day = cal.get(Calendar.DAY_OF_MONTH),
    )
}

fun calculateMillisUntilNextMidnight(
    nowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
): Long {
    val nextMidnight = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return (nextMidnight.timeInMillis - nowMillis).coerceAtLeast(1_000L)
}

fun dayKeyRangeMillis(
    dayKey: CalendarDayKey,
    timeZone: TimeZone = TimeZone.getDefault(),
): Pair<Long, Long> {
    val start = Calendar.getInstance(timeZone).apply {
        clear()
        set(dayKey.year, dayKey.month0, dayKey.day, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val next = (start.clone() as Calendar).apply {
        add(Calendar.DAY_OF_MONTH, 1)
    }
    return start.timeInMillis to next.timeInMillis
}

fun isTimestampOnCalendarDay(
    timestamp: Timestamp?,
    dayKey: CalendarDayKey,
    timeZone: TimeZone = TimeZone.getDefault(),
): Boolean {
    if (timestamp == null) return true
    return timestampToDayKey(timestamp, timeZone) == dayKey
}

fun filterSalesForDay(
    sales: List<SaleRecord>,
    dayKey: CalendarDayKey,
    timeZone: TimeZone = TimeZone.getDefault(),
): List<SaleRecord> = sales.filter { isTimestampOnCalendarDay(it.createdAt, dayKey, timeZone) }

fun filterMovementsForDay(
    movements: List<StockMovement>,
    dayKey: CalendarDayKey,
    timeZone: TimeZone = TimeZone.getDefault(),
): List<StockMovement> = movements.filter { isTimestampOnCalendarDay(it.createdAt, dayKey, timeZone) }

fun filterExpensesForDay(
    expenses: List<ExpenseRecord>,
    dayKey: CalendarDayKey,
    timeZone: TimeZone = TimeZone.getDefault(),
): List<ExpenseRecord> = expenses.filter { isTimestampOnCalendarDay(it.createdAt, dayKey, timeZone) }

fun aggregateCalendarBuckets(
    sales: List<SaleRecord>,
    movements: List<StockMovement>,
    expenses: List<ExpenseRecord>,
    useSackUnit: Boolean,
    timeZone: TimeZone = TimeZone.getDefault(),
): Map<CalendarDayKey, CalendarDayBucket> {
    val timeFormatter = SimpleDateFormat("HH:mm", calendarLocale).apply {
        this.timeZone = timeZone
    }
    val buckets = linkedMapOf<CalendarDayKey, MutableDayBucket>()

    for (sale in sales) {
        val ts = sale.createdAt ?: continue
        val dayKey = timestampToDayKey(ts, timeZone) ?: continue
        val bucket = buckets.getOrPut(dayKey) { MutableDayBucket(dayKey) }
        bucket.salesCount++
        bucket.salesRevenue += sale.totalPrice
        val kg = extractSaleFinishedKg(sale)
        val note = extractSaleManualNote(sale)
        val subtitle = buildString {
            append(formatKgDecimal(kg))
            if (note.isNotBlank()) {
                append(" • ")
                append(note)
            }
        }
        bucket.activities.add(
            CalendarActivityItem(
                id = "sale_${sale.id}",
                kind = CalendarActivityKind.SALE,
                title = "Penjualan ${sale.itemName.ifBlank { "Bahan Jadi" }}",
                subtitle = subtitle,
                amountText = formatRupiah(sale.totalPrice),
                timeText = timeFormatter.format(ts.toDate()),
                sortMillis = ts.toDate().time,
            )
        )
    }

    for (movement in movements) {
        val ts = movement.createdAt ?: continue
        val dayKey = timestampToDayKey(ts, timeZone) ?: continue
        val bucket = buckets.getOrPut(dayKey) { MutableDayBucket(dayKey) }
        bucket.movementCount++
        val kgUsed = extractMovementUsedKg(movement)
        val qtyText = when {
            kgUsed != null -> "-${formatKgDecimal(kgUsed)}"
            movement.delta > 0 -> "+${formatStockQuantity(movement.delta, useSackUnit)}"
            movement.delta < 0 -> formatStockQuantity(movement.delta, useSackUnit)
            else -> "${movement.previousQty} -> ${movement.newQty}"
        }
        val kind = when (movement.typeEnum) {
            MovementType.IN -> CalendarActivityKind.MOVEMENT_IN
            MovementType.OUT -> CalendarActivityKind.MOVEMENT_OUT
            MovementType.ADJUST -> CalendarActivityKind.MOVEMENT_ADJUST
        }
        val subtitle = buildString {
            append(movement.typeEnum.label)
            if (movement.note.isNotBlank()) {
                append(" • ")
                append(movement.note)
            }
        }
        bucket.activities.add(
            CalendarActivityItem(
                id = "mov_${movement.id}",
                kind = kind,
                title = movement.itemName.ifBlank { "Stok Barang" },
                subtitle = subtitle,
                amountText = qtyText,
                timeText = timeFormatter.format(ts.toDate()),
                sortMillis = ts.toDate().time,
            )
        )
    }

    for (expense in expenses) {
        val ts = expense.createdAt ?: continue
        val dayKey = timestampToDayKey(ts, timeZone) ?: continue
        val bucket = buckets.getOrPut(dayKey) { MutableDayBucket(dayKey) }
        bucket.expenseCount++
        bucket.expenseTotal += expense.amount
        bucket.activities.add(
            CalendarActivityItem(
                id = "exp_${expense.id}",
                kind = CalendarActivityKind.EXPENSE,
                title = expense.title.ifBlank { "Pengeluaran" },
                subtitle = expense.note.ifBlank { "Biaya operasional" },
                amountText = "-${formatRupiah(expense.amount)}",
                timeText = timeFormatter.format(ts.toDate()),
                sortMillis = ts.toDate().time,
            )
        )
    }

    return buckets.mapValues { (_, m) ->
        CalendarDayBucket(
            dayKey = m.dayKey,
            salesCount = m.salesCount,
            salesRevenue = m.salesRevenue,
            movementCount = m.movementCount,
            expenseCount = m.expenseCount,
            expenseTotal = m.expenseTotal,
            activities = m.activities.sortedByDescending { it.sortMillis },
        )
    }
}

fun summarizeMonthBuckets(
    buckets: Map<CalendarDayKey, CalendarDayBucket>,
    year: Int,
    month0: Int,
): CalendarMonthSummary {
    var salesCount = 0
    var salesRevenue = 0L
    var movementCount = 0
    var expenseCount = 0
    var expenseTotal = 0L
    for ((key, bucket) in buckets) {
        if (key.year == year && key.month0 == month0) {
            salesCount += bucket.salesCount
            salesRevenue += bucket.salesRevenue
            movementCount += bucket.movementCount
            expenseCount += bucket.expenseCount
            expenseTotal += bucket.expenseTotal
        }
    }
    return CalendarMonthSummary(
        salesCount = salesCount,
        salesRevenue = salesRevenue,
        movementCount = movementCount,
        expenseCount = expenseCount,
        expenseTotal = expenseTotal,
    )
}

private class MutableDayBucket(val dayKey: CalendarDayKey) {
    var salesCount: Int = 0
    var salesRevenue: Long = 0L
    var movementCount: Int = 0
    var expenseCount: Int = 0
    var expenseTotal: Long = 0L
    val activities = mutableListOf<CalendarActivityItem>()
}
