package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.Locale

enum class MovementType(val label: String) {
    IN("Stok Masuk"),
    OUT("Stok Keluar"),
    ADJUST("Penyesuaian");

    companion object {
        fun fromRaw(raw: String): MovementType =
            entries.firstOrNull { it.name == raw } ?: ADJUST
    }
}

@Keep
@IgnoreExtraProperties
data class StockItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val sku: String = "",
    val quantity: Long = 0L,
    val extraKg: Double = 0.0,
    val minStock: Long = 5L,
    val price: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val isFinishedGood: Boolean
        get() = notes.contains("Bahan jadi", ignoreCase = true)

    val stockStatus: StockHealthStatus
        get() = when {
            quantity <= 0L && extraKg <= 0.0 -> StockHealthStatus.OUT_OF_STOCK
            minStock > 0L && quantity <= minStock -> StockHealthStatus.LOW_STOCK
            else -> StockHealthStatus.HEALTHY
        }

    val totalValue: Long
        get() = quantity * price

    fun effectiveStockStatus(calculatedFinishedKgLong: Long): StockHealthStatus =
        if (isFinishedGood) {
            when {
                calculatedFinishedKgLong <= 0L -> StockHealthStatus.OUT_OF_STOCK
                minStock > 0L && calculatedFinishedKgLong <= minStock -> StockHealthStatus.LOW_STOCK
                else -> StockHealthStatus.HEALTHY
            }
        } else {
            stockStatus
        }
}

const val RAW_TO_FINISHED_RATIO = 0.8

fun roundKgValue(kg: Double): Double =
    if (kg.isNaN() || kg.isInfinite()) {
        0.0
    } else {
        BigDecimal.valueOf(kg).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

fun StockItem.totalWeightKg(sackWeightKg: Int): Double {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
    return roundKgValue(quantity * safeSackWeight + extraKg)
}

fun calculateRawTotalKg(items: List<StockItem>, sackWeightKg: Int): Double =
    roundKgValue(items.filter { !it.isFinishedGood }.sumOf { it.totalWeightKg(sackWeightKg) })

fun calculateFinishedStockKgExact(rawTotalKg: Double): Double =
    roundKgValue((rawTotalKg.coerceAtLeast(0.0) * 10.0) / 8.0)

fun calculateFinishedStockKgLong(rawTotalKg: Double): Long =
    kotlin.math.floor((rawTotalKg.coerceAtLeast(0.0) * 10.0) / 8.0 + 1e-9).toLong()

fun calculateRawNeededKgForSale(finishedQtyKg: Long, maxRawKg: Double): Double =
    calculateRawNeededKgForSale(finishedQtyKg.toDouble(), maxRawKg)

fun calculateRawNeededKgForSale(finishedQtyKg: Double, maxRawKg: Double): Double {
    val needed = roundKgValue(finishedQtyKg.coerceAtLeast(0.0) * RAW_TO_FINISHED_RATIO)
    return if (maxRawKg > 0.0) needed.coerceIn(0.0, roundKgValue(maxRawKg)) else needed
}

data class QuickSaleCalculation(
    val finishedKg: Double,
    val rawUsedKg: Double,
    val saleQuantity: Long,
    val saleUnitPrice: Long,
    val saleTotalPrice: Long,
    val saleNote: String,
)

private val QUICK_SALE_NOTE_KG_REGEX = Regex("""^(\d+(?:[.,]\d+)?)\s*kg(?:\s*•\s*(.*))?$""")

fun extractSaleFinishedKg(sale: SaleRecord): Double =
    QUICK_SALE_NOTE_KG_REGEX.matchEntire(sale.note.trim())
        ?.groupValues
        ?.getOrNull(1)
        ?.replace(',', '.')
        ?.toDoubleOrNull()
        ?.let(::roundKgValue)
        ?: sale.quantity.toDouble()

fun extractSaleManualNote(sale: SaleRecord): String {
    val trimmed = sale.note.trim()
    val match = QUICK_SALE_NOTE_KG_REGEX.matchEntire(trimmed)
    return if (match != null) {
        match.groupValues.getOrNull(2)?.trim().orEmpty()
    } else {
        trimmed
    }
}

private fun formatKgCompactNote(kg: Double): String {
    val rounded = roundKgValue(kg).coerceAtLeast(0.0)
    val longVal = kotlin.math.round(rounded).toLong()
    return if (kotlin.math.abs(rounded - longVal) < 1e-6) {
        longVal.toString()
    } else {
        String.format(Locale.US, "%.2f", rounded)
            .trimEnd('0')
            .trimEnd('.')
            .replace('.', ',')
    }
}

fun buildEditedSalePayload(
    finishedKg: Double,
    unitPrice: Long,
    totalPrice: Long,
    manualNote: String,
): QuickSaleCalculation {
    val safeFinishedKg = roundKgValue(finishedKg).coerceIn(0.01, 10_000_000.0)
    val safeUnitPrice = unitPrice.coerceIn(0L, 100_000_000_000L)
    val safeTotalPrice = totalPrice.coerceIn(0L, 100_000_000_000L)
    val cleanManualNote = manualNote.trim().take(200)
    val rawUsedKg = roundKgValue(safeFinishedKg * RAW_TO_FINISHED_RATIO).coerceAtLeast(0.01)
    val roundedWhole = kotlin.math.round(safeFinishedKg).toLong()
    val isWholeKg = kotlin.math.abs(safeFinishedKg - roundedWhole) < 1e-6 && roundedWhole in 1L..10_000_000L

    if (isWholeKg) {
        val exactProduct = runCatching { Math.multiplyExact(roundedWhole, safeUnitPrice) }.getOrNull()
        if (exactProduct == safeTotalPrice) {
            return QuickSaleCalculation(
                finishedKg = roundedWhole.toDouble(),
                rawUsedKg = rawUsedKg,
                saleQuantity = roundedWhole,
                saleUnitPrice = safeUnitPrice,
                saleTotalPrice = safeTotalPrice,
                saleNote = cleanManualNote,
            )
        }
        val kgTag = "$roundedWhole kg"
        val fullNote = if (cleanManualNote.isNotBlank()) {
            "$kgTag • $cleanManualNote".take(250)
        } else {
            kgTag
        }
        return QuickSaleCalculation(
            finishedKg = roundedWhole.toDouble(),
            rawUsedKg = rawUsedKg,
            saleQuantity = 1L,
            saleUnitPrice = safeTotalPrice,
            saleTotalPrice = safeTotalPrice,
            saleNote = fullNote,
        )
    }

    val kgTag = "${formatKgCompactNote(safeFinishedKg)} kg"
    val fullNote = if (cleanManualNote.isNotBlank()) {
        "$kgTag • $cleanManualNote".take(250)
    } else {
        kgTag
    }
    return QuickSaleCalculation(
        finishedKg = safeFinishedKg,
        rawUsedKg = rawUsedKg,
        saleQuantity = 1L,
        saleUnitPrice = safeTotalPrice,
        saleTotalPrice = safeTotalPrice,
        saleNote = fullNote,
    )
}

fun calculateQuickSaleBreakdown(
    enteredAmount: Long,
    itemUnitPrice: Long,
): QuickSaleCalculation {
    val safeEntered = enteredAmount.coerceAtLeast(0L)
    if (itemUnitPrice <= 0L) {
        val rawKg = roundKgValue(1.0 * RAW_TO_FINISHED_RATIO)
        return QuickSaleCalculation(
            finishedKg = 1.0,
            rawUsedKg = rawKg,
            saleQuantity = 1L,
            saleUnitPrice = safeEntered,
            saleTotalPrice = safeEntered,
            saleNote = "",
        )
    }

    val finishedKg = roundKgValue(safeEntered.toDouble() / itemUnitPrice.toDouble()).coerceAtLeast(0.01)
    val rawUsedKg = roundKgValue(finishedKg * RAW_TO_FINISHED_RATIO).coerceAtLeast(0.01)
    val exactWholeKg = if (safeEntered > 0L && safeEntered % itemUnitPrice == 0L) {
        safeEntered / itemUnitPrice
    } else {
        null
    }

    return if (exactWholeKg != null && exactWholeKg in 1L..10_000_000L) {
        QuickSaleCalculation(
            finishedKg = exactWholeKg.toDouble(),
            rawUsedKg = rawUsedKg,
            saleQuantity = exactWholeKg,
            saleUnitPrice = itemUnitPrice,
            saleTotalPrice = safeEntered,
            saleNote = "",
        )
    } else {
        QuickSaleCalculation(
            finishedKg = finishedKg,
            rawUsedKg = rawUsedKg,
            saleQuantity = 1L,
            saleUnitPrice = safeEntered,
            saleTotalPrice = safeEntered,
            saleNote = "${formatKgCompactNote(finishedKg)} kg",
        )
    }
}

enum class StockHealthStatus {
    HEALTHY,
    LOW_STOCK,
    OUT_OF_STOCK,
}

@Keep
@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val type: String = MovementType.IN.name,
    val delta: Long = 0L,
    val previousQty: Long = 0L,
    val newQty: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val typeEnum: MovementType
        get() = MovementType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class SaleRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val quantity: Long = 0L,
    val unitPrice: Long = 0L,
    val totalPrice: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

fun sortSalesOldestFirst(sales: List<SaleRecord>): List<SaleRecord> =
    sales.sortedWith(
        compareBy<SaleRecord>(
            { it.createdAt?.seconds ?: Long.MAX_VALUE },
            { it.createdAt?.nanoseconds ?: Int.MAX_VALUE },
            { it.id },
        )
    )

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class RawMaterialUsageToday(
    val itemId: String,
    val itemName: String,
    val totalUsedKg: Double,
    val usedSacks: Long,
    val remainingKg: Double,
)

private val KG_USAGE_NOTE_REGEX = Regex("""-(\d+(?:[.,]\d+)?)\s*kg""")

fun extractMovementUsedKg(movement: StockMovement): Double? =
    KG_USAGE_NOTE_REGEX.find(movement.note)
        ?.groupValues
        ?.getOrNull(1)
        ?.replace(',', '.')
        ?.toDoubleOrNull()
        ?.let(::roundKgValue)

@Keep
@IgnoreExtraProperties
data class ExpenseRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

fun sortExpensesOldestFirst(expenses: List<ExpenseRecord>): List<ExpenseRecord> =
    expenses.sortedWith(
        compareBy<ExpenseRecord>(
            { it.createdAt?.seconds ?: Long.MAX_VALUE },
            { it.createdAt?.nanoseconds ?: Int.MAX_VALUE },
            { it.id },
        )
    )

data class RawMaterialUsageSummary(
    val itemId: String,
    val itemName: String,
    val totalUsedKg: Double,
    val usedSacks: Long,
    val remainingKg: Double,
    val pricePerSak: Long,
    val estimatedCostRupiah: Long,
)

data class SalesFinancialSummary(
    val totalRevenue: Long,
    val totalSoldKg: Double,
    val rawMaterialUsages: List<RawMaterialUsageSummary>,
    val totalRawUsedKg: Double,
    val rawMaterialCostTotal: Long,
    val manualExpenseTotal: Long,
    val totalExpenses: Long,
    val profit: Long,
)

fun calculateRawMaterialUsageAll(
    items: List<StockItem>,
    movements: List<StockMovement>,
    sackWeightKg: Int,
): List<RawMaterialUsageSummary> {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
    val itemById = items.associateBy { it.id }

    val usageByItemId = linkedMapOf<String, Pair<String, Double>>()
    for (movement in movements) {
        val isUsage = movement.typeEnum == MovementType.OUT ||
            (movement.typeEnum == MovementType.ADJUST && movement.delta < 0L)
        if (!isUsage) continue

        val linkedItem = itemById[movement.itemId]
        if (linkedItem?.isFinishedGood == true) continue

        val usedKg = extractMovementUsedKg(movement)
            ?: if (movement.delta < 0L) (-movement.delta) * safeSackWeight else 0.0
        if (usedKg <= 0.0) continue

        val displayName = linkedItem?.name?.takeIf { it.isNotBlank() }
            ?: movement.itemName.ifBlank { "Bahan Baku" }
        val existing = usageByItemId[movement.itemId]
        usageByItemId[movement.itemId] = displayName to roundKgValue((existing?.second ?: 0.0) + usedKg)
    }

    return usageByItemId.entries
        .map { (itemId, pair) ->
            val totalKg = pair.second
            val usedSacks = kotlin.math.floor(totalKg / safeSackWeight + 1e-9).toLong()
            val remainingKg = roundKgValue((totalKg - usedSacks * safeSackWeight).coerceAtLeast(0.0))
            val pricePerSak = (itemById[itemId]?.price ?: 0L).coerceAtLeast(0L)
            val estimatedCost = if (pricePerSak > 0L) {
                kotlin.math.round(totalKg * (pricePerSak.toDouble() / safeSackWeight)).toLong()
            } else {
                0L
            }
            RawMaterialUsageSummary(
                itemId = itemId,
                itemName = pair.first,
                totalUsedKg = totalKg,
                usedSacks = usedSacks,
                remainingKg = remainingKg,
                pricePerSak = pricePerSak,
                estimatedCostRupiah = estimatedCost,
            )
        }
        .sortedByDescending { it.totalUsedKg }
}

fun calculateSalesFinancialSummary(
    sales: List<SaleRecord>,
    items: List<StockItem>,
    movements: List<StockMovement>,
    expenses: List<ExpenseRecord>,
    sackWeightKg: Int,
): SalesFinancialSummary {
    val totalRevenue = sales.sumOf { it.totalPrice }
    val totalSoldKg = roundKgValue(sales.sumOf { extractSaleFinishedKg(it) })
    val rawUsages = calculateRawMaterialUsageAll(
        items = items,
        movements = movements,
        sackWeightKg = sackWeightKg,
    )
    val totalRawUsedKg = roundKgValue(rawUsages.sumOf { it.totalUsedKg })
    val rawMaterialCostTotal = rawUsages.sumOf { it.estimatedCostRupiah }
    val manualExpenseTotal = expenses.sumOf { it.amount }
    val totalExpenses = rawMaterialCostTotal + manualExpenseTotal
    val profit = totalRevenue - totalExpenses
    return SalesFinancialSummary(
        totalRevenue = totalRevenue,
        totalSoldKg = totalSoldKg,
        rawMaterialUsages = rawUsages,
        totalRawUsedKg = totalRawUsedKg,
        rawMaterialCostTotal = rawMaterialCostTotal,
        manualExpenseTotal = manualExpenseTotal,
        totalExpenses = totalExpenses,
        profit = profit,
    )
}

fun calculateRawMaterialUsageToday(
    items: List<StockItem>,
    movements: List<StockMovement>,
    sackWeightKg: Int,
    referenceCalendar: Calendar = Calendar.getInstance(),
): List<RawMaterialUsageToday> {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
    val itemById = items.associateBy { it.id }

    val todayYear = referenceCalendar.get(Calendar.YEAR)
    val todayDay = referenceCalendar.get(Calendar.DAY_OF_YEAR)
    val movCal = Calendar.getInstance(referenceCalendar.timeZone)

    val usageByItemId = linkedMapOf<String, Pair<String, Double>>()
    for (movement in movements) {
        val isUsage = movement.typeEnum == MovementType.OUT ||
            (movement.typeEnum == MovementType.ADJUST && movement.delta < 0L)
        if (!isUsage) continue

        val linkedItem = itemById[movement.itemId]
        if (linkedItem?.isFinishedGood == true) continue

        val ts = movement.createdAt
        if (ts != null) {
            movCal.time = ts.toDate()
            if (movCal.get(Calendar.YEAR) != todayYear || movCal.get(Calendar.DAY_OF_YEAR) != todayDay) {
                continue
            }
        }

        val usedKg = extractMovementUsedKg(movement)
            ?: if (movement.delta < 0L) (-movement.delta) * safeSackWeight else 0.0
        if (usedKg <= 0.0) continue

        val displayName = linkedItem?.name?.takeIf { it.isNotBlank() }
            ?: movement.itemName.ifBlank { "Bahan Baku" }
        val existing = usageByItemId[movement.itemId]
        usageByItemId[movement.itemId] = displayName to roundKgValue((existing?.second ?: 0.0) + usedKg)
    }

    return usageByItemId.entries
        .map { (itemId, pair) ->
            val totalKg = pair.second
            val usedSacks = kotlin.math.floor(totalKg / safeSackWeight + 1e-9).toLong()
            val remainingKg = roundKgValue((totalKg - usedSacks * safeSackWeight).coerceAtLeast(0.0))
            RawMaterialUsageToday(
                itemId = itemId,
                itemName = pair.first,
                totalUsedKg = totalKg,
                usedSacks = usedSacks,
                remainingKg = remainingKg,
            )
        }
        .sortedByDescending { it.totalUsedKg }
}

data class RestoredStockUpdate(
    val itemId: String,
    val newQuantitySak: Long,
    val newExtraKg: Double,
)

data class SaleDeletePlan(
    val stockUpdates: List<RestoredStockUpdate>,
    val movementIdsToDelete: List<String>,
)

fun planSaleStockRestoration(
    sale: SaleRecord,
    rawItems: List<StockItem>,
    movements: List<StockMovement>,
    sackWeightKg: Int,
): SaleDeletePlan {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
    val eligibleRawItems = rawItems.filter { !it.isFinishedGood && it.id != sale.itemId }
    val rawById = eligibleRawItems.associateBy { it.id }

    val safeItemName = sale.itemName.trim().ifBlank { "Bahan Jadi" }.take(100)
    val cleanNote = sale.note.trim()
    val expectedPrefix = if (cleanNote.isNotBlank()) {
        "Penjualan $safeItemName (${sale.quantity} kg • $cleanNote".take(200)
    } else {
        "Penjualan $safeItemName (${sale.quantity} kg)"
    }
    val effectiveFinishedKg = extractSaleFinishedKg(sale)
    val expectedRawKg = roundKgValue(effectiveFinishedKg * RAW_TO_FINISHED_RATIO)
        .coerceAtLeast(0.01)
    val saleMillis = sale.createdAt?.toDate()?.time

    val candidates = movements
        .asSequence()
        .filter {
            it.typeEnum == MovementType.OUT &&
                it.itemId != sale.itemId &&
                it.note.startsWith(expectedPrefix)
        }
        .mapNotNull { mov ->
            val usedKg = extractMovementUsedKg(mov) ?: return@mapNotNull null
            val movMillis = mov.createdAt?.toDate()?.time
            val diffMillis = if (saleMillis != null && movMillis != null) {
                kotlin.math.abs(movMillis - saleMillis)
            } else {
                0L
            }
            Triple(mov, usedKg, diffMillis)
        }
        .filter { (_, _, diffMillis) -> saleMillis == null || diffMillis <= 60_000L }
        .sortedBy { it.third }
        .toList()

    val restoredByItemId = linkedMapOf<String, Double>()
    val movementIdsToDelete = mutableListOf<String>()

    if (candidates.isNotEmpty()) {
        var pickedKg = 0.0
        for ((mov, usedKg, _) in candidates) {
            if (pickedKg >= expectedRawKg - 1e-6) break
            movementIdsToDelete.add(mov.id)
            if (mov.itemId in rawById) {
                restoredByItemId[mov.itemId] = roundKgValue((restoredByItemId[mov.itemId] ?: 0.0) + usedKg)
            }
            pickedKg = roundKgValue(pickedKg + usedKg)
        }
    } else if (eligibleRawItems.isNotEmpty()) {
        val fallbackItem = eligibleRawItems.first()
        restoredByItemId[fallbackItem.id] = expectedRawKg
    }

    val stockUpdates = restoredByItemId.entries.mapNotNull { (itemId, addKg) ->
        val item = rawById[itemId] ?: return@mapNotNull null
        val currentTotalKg = item.quantity * safeSackWeight + item.extraKg
        val restoredTotalKg = roundKgValue(currentTotalKg + addKg)
        val newSak = kotlin.math.floor(restoredTotalKg / safeSackWeight + 1e-9).toLong().coerceIn(0L, 10_000_000L)
        val newExtraKg = roundKgValue((restoredTotalKg - newSak * safeSackWeight).coerceAtLeast(0.0)).coerceIn(0.0, 10_000_000.0)
        RestoredStockUpdate(
            itemId = item.id,
            newQuantitySak = newSak,
            newExtraKg = newExtraKg,
        )
    }

    return SaleDeletePlan(
        stockUpdates = stockUpdates,
        movementIdsToDelete = movementIdsToDelete,
    )
}

data class RawRemainingStockPlan(
    val usedKg: Double,
    val newQuantitySak: Long,
    val newExtraKg: Double,
)

fun calculateRawRemainingStockPlan(
    currentTotalKg: Double,
    remainingTotalKg: Double,
    sackWeightKg: Int,
): RawRemainingStockPlan {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
    val safeCurrentKg = roundKgValue(currentTotalKg).coerceAtLeast(0.0)
    val safeRemainingKg = roundKgValue(remainingTotalKg).coerceAtLeast(0.0)
    val usedKg = roundKgValue((safeCurrentKg - safeRemainingKg).coerceAtLeast(0.0))
    val newSak = kotlin.math.floor(safeRemainingKg / safeSackWeight + 1e-9).toLong()
        .coerceIn(0L, 10_000_000L)
    val newExtraKg = roundKgValue((safeRemainingKg - newSak * safeSackWeight).coerceAtLeast(0.0))
        .coerceIn(0.0, 10_000_000.0)
    return RawRemainingStockPlan(
        usedKg = usedKg,
        newQuantitySak = newSak,
        newExtraKg = newExtraKg,
    )
}

private val MANUAL_REMAINING_NOTE_REGEX = Regex(""".*\[-(\d+(?:[.,]\d+)?)\s*kg bahan baku\]$""")

fun isManualRawRemainingMovement(movement: StockMovement): Boolean {
    if (movement.typeEnum != MovementType.OUT) return false
    val trimmed = movement.note.trim()
    if (trimmed.startsWith("Penjualan ")) return false
    return MANUAL_REMAINING_NOTE_REGEX.matches(trimmed) &&
        (extractMovementUsedKg(movement) ?: 0.0) >= 0.01
}

fun findLatestManualRawRemainingMovement(
    movements: List<StockMovement>,
    itemId: String,
): StockMovement? = movements
    .asSequence()
    .filter { it.itemId == itemId && isManualRawRemainingMovement(it) }
    .maxWithOrNull(
        compareBy<StockMovement>(
            { it.createdAt?.seconds ?: Long.MAX_VALUE },
            { it.createdAt?.nanoseconds ?: Int.MAX_VALUE },
            { it.id },
        )
    )

data class RawRemainingResetPlan(
    val restoredTotalKg: Double,
    val newQuantitySak: Long,
    val newExtraKg: Double,
)

fun calculateRawRemainingResetPlan(
    currentTotalKg: Double,
    usedKgToRestore: Double,
    sackWeightKg: Int,
): RawRemainingResetPlan {
    val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
    val safeCurrentKg = roundKgValue(currentTotalKg).coerceAtLeast(0.0)
    val safeRestoreKg = roundKgValue(usedKgToRestore).coerceAtLeast(0.0)
    val maxTotalKg = roundKgValue(10_000_000.0 * safeSackWeight)
    val restoredTotalKg = roundKgValue((safeCurrentKg + safeRestoreKg).coerceAtMost(maxTotalKg))
    val newSak = kotlin.math.floor(restoredTotalKg / safeSackWeight + 1e-9).toLong()
        .coerceIn(0L, 10_000_000L)
    val newExtraKg = roundKgValue((restoredTotalKg - newSak * safeSackWeight).coerceAtLeast(0.0))
        .coerceIn(0.0, 10_000_000.0)
    return RawRemainingResetPlan(
        restoredTotalKg = restoredTotalKg,
        newQuantitySak = newSak,
        newExtraKg = newExtraKg,
    )
}

