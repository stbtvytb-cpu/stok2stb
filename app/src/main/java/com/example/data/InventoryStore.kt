package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface InventoryStore {
    fun observeItems(userId: String): Flow<List<StockItem>>

    fun observeMovements(userId: String): Flow<List<StockMovement>>

    fun observeSales(userId: String): Flow<List<SaleRecord>>

    fun observeExpenses(userId: String): Flow<List<ExpenseRecord>>

    fun observePendingWritesCount(): Flow<Int> = flowOf(0)

    suspend fun createItem(
        userId: String,
        name: String,
        sku: String,
        quantity: Long,
        extraKg: Double = 0.0,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit>

    suspend fun updateItemDetails(
        userId: String,
        itemId: String,
        name: String,
        sku: String,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit>

    suspend fun adjustStock(
        userId: String,
        item: StockItem,
        type: MovementType,
        delta: Long,
        note: String,
    ): Result<Unit>

    suspend fun produceFinishedGoods(
        userId: String,
        rawItem: StockItem,
        rawUsedKg: Long,
        finishedAddedKg: Long,
        sackWeightKg: Int,
        targetExistingItem: StockItem?,
        newTargetName: String,
        newTargetSku: String,
        newTargetMinStock: Long,
        newTargetPrice: Long,
    ): Result<Unit>

    suspend fun recordSale(
        userId: String,
        item: StockItem,
        quantity: Long,
        unitPrice: Long,
        note: String,
        rawItems: List<StockItem> = emptyList(),
        sackWeightKg: Int = 25,
    ): Result<Unit>

    suspend fun recordQuickSales(
        userId: String,
        item: StockItem,
        unitPrices: List<Long>,
        rawItems: List<StockItem> = emptyList(),
        sackWeightKg: Int = 25,
    ): Result<Unit>

    suspend fun deleteItem(userId: String, itemId: String): Result<Unit>

    suspend fun deleteMovement(userId: String, movementId: String): Result<Unit>

    suspend fun updateSale(
        userId: String,
        oldSale: SaleRecord,
        newQuantityKg: Double,
        newUnitPrice: Long,
        newTotalPrice: Long,
        newManualNote: String,
        rawItems: List<StockItem> = emptyList(),
        movements: List<StockMovement> = emptyList(),
        sackWeightKg: Int = 25,
    ): Result<Unit>

    suspend fun deleteSale(
        userId: String,
        sale: SaleRecord,
        rawItems: List<StockItem> = emptyList(),
        movements: List<StockMovement> = emptyList(),
        sackWeightKg: Int = 25,
    ): Result<Unit>

    suspend fun recordExpense(
        userId: String,
        title: String,
        amount: Long,
        note: String,
    ): Result<Unit>

    suspend fun updateExpense(
        userId: String,
        oldExpense: ExpenseRecord,
        title: String,
        amount: Long,
        note: String,
    ): Result<Unit>

    suspend fun updateRawRemainingStock(
        userId: String,
        rawItem: StockItem,
        remainingTotalKg: Double,
        sackWeightKg: Int,
        note: String,
    ): Result<Double>

    suspend fun resetRawRemainingStock(
        userId: String,
        rawItem: StockItem,
        movement: StockMovement,
        sackWeightKg: Int,
    ): Result<Double>

    suspend fun deleteExpense(
        userId: String,
        expenseId: String,
    ): Result<Unit>

    suspend fun clearTransactionsOutsideDay(
        userId: String,
        dayStartMillis: Long,
        nextDayStartMillis: Long,
        staleMovementIds: Set<String> = emptySet(),
        staleSaleIds: Set<String> = emptySet(),
        staleExpenseIds: Set<String> = emptySet(),
    ): Result<Int>
}
