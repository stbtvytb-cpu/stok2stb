package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExpenseRecord
import com.example.data.InventoryRepository
import com.example.data.InventoryStore
import com.example.data.LocalInventoryDao
import com.example.data.MovementType
import com.example.data.NetworkMonitor
import com.example.data.SaleRecord
import com.example.data.StockHealthStatus
import com.example.data.StockItem
import com.example.data.StockMovement
import com.example.data.UiState
import com.example.data.calculateFinishedStockKgLong
import com.example.data.calculateRawTotalKg
import com.example.data.roundKgValue
import com.example.ui.components.formatKgDecimal
import com.example.ui.screens.CalendarDayKey
import com.example.ui.screens.dayKeyRangeMillis
import com.example.ui.screens.isTimestampOnCalendarDay
import com.example.ui.screens.todayCalendarDayKey
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class CatalogFilter {
    ALL,
    LOW_STOCK,
}

data class InventorySummary(
    val totalProducts: Int = 0,
    val totalUnits: Long = 0L,
    val totalExtraKg: Double = 0.0,
    val totalValue: Long = 0L,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
)

class InventoryViewModel(
    private val repository: InventoryStore,
    private val currentUserId: String,
    val isLocalOfflineMode: Boolean,
    networkMonitor: NetworkMonitor,
    private val localDao: LocalInventoryDao? = null,
    private val cloudSyncRepository: InventoryRepository? = null,
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = networkMonitor.observeOnline()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = networkMonitor.isCurrentlyOnline(),
        )

    val pendingWritesCount: StateFlow<Int> = repository.observePendingWritesCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0,
        )

    val localPendingSyncCount: StateFlow<Int> = (localDao?.observeItemCount() ?: flowOf(0))
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0,
        )

    private val _isSyncingLocal = MutableStateFlow(false)
    val isSyncingLocal: StateFlow<Boolean> = _isSyncingLocal.asStateFlow()

    val itemsState: StateFlow<UiState<List<StockItem>>> = repository.observeItems(currentUserId)
        .map<List<StockItem>, UiState<List<StockItem>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing items", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat data barang."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val movementsState: StateFlow<UiState<List<StockMovement>>> = repository.observeMovements(currentUserId)
        .map<List<StockMovement>, UiState<List<StockMovement>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing movements", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat riwayat stok."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val salesState: StateFlow<UiState<List<SaleRecord>>> = repository.observeSales(currentUserId)
        .map<List<SaleRecord>, UiState<List<SaleRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing sales", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat data penjualan."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val expensesState: StateFlow<UiState<List<ExpenseRecord>>> = repository.observeExpenses(currentUserId)
        .map<List<ExpenseRecord>, UiState<List<ExpenseRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing expenses", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat data pengeluaran."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _catalogFilter = MutableStateFlow(CatalogFilter.ALL)
    val catalogFilter: StateFlow<CatalogFilter> = _catalogFilter.asStateFlow()

    private val _movementFilter = MutableStateFlow<MovementType?>(null)
    val movementFilter: StateFlow<MovementType?> = _movementFilter.asStateFlow()

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _sackWeightKg = MutableStateFlow(25)
    private val _activeDayKey = MutableStateFlow(todayCalendarDayKey())
    private val rolloverMutex = Mutex()
    private var lastPurgedDayKey: CalendarDayKey? = null
    private var attemptedStaleIdsForDay: Set<String> = emptySet()

    private data class RolloverSnapshot(
        val dayKey: CalendarDayKey,
        val movements: List<StockMovement>,
        val sales: List<SaleRecord>,
        val expenses: List<ExpenseRecord>,
    )

    init {
        viewModelScope.launch {
            combine(
                _activeDayKey,
                movementsState,
                salesState,
                expensesState,
            ) { dayKey, movState, saleState, expState ->
                RolloverSnapshot(
                    dayKey = dayKey,
                    movements = (movState as? UiState.Success)?.data.orEmpty(),
                    sales = (saleState as? UiState.Success)?.data.orEmpty(),
                    expenses = (expState as? UiState.Success)?.data.orEmpty(),
                )
            }.collect { snapshot ->
                purgeStaleTransactionsIfNeeded(snapshot)
            }
        }
    }

    fun onActiveDayChanged(dayKey: CalendarDayKey) {
        if (_activeDayKey.value != dayKey) {
            _activeDayKey.value = dayKey
            _movementFilter.value = null
        }
    }

    private suspend fun purgeStaleTransactionsIfNeeded(snapshot: RolloverSnapshot) {
        rolloverMutex.withLock {
            val dayKey = snapshot.dayKey
            if (lastPurgedDayKey != dayKey) {
                attemptedStaleIdsForDay = emptySet()
            }
            val staleMovIds = snapshot.movements
                .filter { it.createdAt != null && !isTimestampOnCalendarDay(it.createdAt, dayKey) }
                .map { it.id }
                .toSet()
            val staleSaleIds = snapshot.sales
                .filter { it.createdAt != null && !isTimestampOnCalendarDay(it.createdAt, dayKey) }
                .map { it.id }
                .toSet()
            val staleExpenseIds = snapshot.expenses
                .filter { it.createdAt != null && !isTimestampOnCalendarDay(it.createdAt, dayKey) }
                .map { it.id }
                .toSet()
            val allStaleIds = staleMovIds + staleSaleIds + staleExpenseIds
            val dayChanged = lastPurgedDayKey != dayKey
            val hasNewStaleDocs = allStaleIds.any { it !in attemptedStaleIdsForDay }
            if (!dayChanged && !hasNewStaleDocs) return@withLock

            val previousPurgedDay = lastPurgedDayKey
            val (dayStartMillis, nextDayStartMillis) = dayKeyRangeMillis(dayKey)
            val result = repository.clearTransactionsOutsideDay(
                userId = currentUserId,
                dayStartMillis = dayStartMillis,
                nextDayStartMillis = nextDayStartMillis,
                staleMovementIds = staleMovIds,
                staleSaleIds = staleSaleIds,
                staleExpenseIds = staleExpenseIds,
            )
            attemptedStaleIdsForDay = attemptedStaleIdsForDay + allStaleIds
            result.onSuccess { deletedCount ->
                lastPurgedDayKey = dayKey
                if (deletedCount > 0 || (previousPurgedDay != null && previousPurgedDay != dayKey)) {
                    _messages.tryEmit(
                        "Tanggal berganti: semua transaksi sebelumnya dikosongkan, sisa stok tetap dipertahankan."
                    )
                }
            }.onFailure { error ->
                Log.w(TAG, "Failed clearing stale transactions for $dayKey", error)
            }
        }
    }

    fun updateSackWeightKg(weightKg: Int) {
        _sackWeightKg.value = weightKg.coerceIn(1, 500)
    }

    val summary: StateFlow<InventorySummary> = combine(itemsState, _sackWeightKg) { state, sackWeight ->
        val items = (state as? UiState.Success)?.data.orEmpty()
        val rawItems = items.filter { !it.isFinishedGood }
        val calculatedFinishedKgLong = calculateFinishedStockKgLong(calculateRawTotalKg(items, sackWeight))
        InventorySummary(
            totalProducts = items.size,
            totalUnits = rawItems.sumOf { it.quantity },
            totalExtraKg = roundKgValue(rawItems.sumOf { it.extraKg }),
            totalValue = rawItems.sumOf { it.totalValue },
            lowStockCount = items.count { it.effectiveStockStatus(calculatedFinishedKgLong) == StockHealthStatus.LOW_STOCK },
            outOfStockCount = items.count { it.effectiveStockStatus(calculatedFinishedKgLong) == StockHealthStatus.OUT_OF_STOCK },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = InventorySummary(),
    )

    val filteredItems: StateFlow<List<StockItem>> = combine(
        itemsState,
        _searchQuery,
        _catalogFilter,
        _sackWeightKg,
    ) { state, query, filter, sackWeight ->
        val items = (state as? UiState.Success)?.data.orEmpty()
        val calculatedFinishedKgLong = calculateFinishedStockKgLong(calculateRawTotalKg(items, sackWeight))
        val trimmed = query.trim().lowercase()
        items.filter { item ->
            val matchesQuery = trimmed.isEmpty() ||
                item.name.lowercase().contains(trimmed) ||
                item.sku.lowercase().contains(trimmed)
            val matchesFilter = when (filter) {
                CatalogFilter.ALL -> true
                CatalogFilter.LOW_STOCK -> item.effectiveStockStatus(calculatedFinishedKgLong) != StockHealthStatus.HEALTHY
            }
            matchesQuery && matchesFilter
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList(),
    )

    val filteredMovements: StateFlow<List<StockMovement>> = combine(
        movementsState,
        _movementFilter,
    ) { state, typeFilter ->
        val movements = (state as? UiState.Success)?.data.orEmpty()
        if (typeFilter == null) movements
        else movements.filter { it.typeEnum == typeFilter }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList(),
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCatalogFilter(filter: CatalogFilter) {
        _catalogFilter.value = filter
    }

    fun selectMovementFilter(type: MovementType?) {
        _movementFilter.value = type
    }

    fun createItem(
        name: String,
        sku: String,
        quantity: Long,
        extraKg: Double = 0.0,
        minStock: Long,
        price: Long,
        notes: String,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.createItem(
                userId = currentUserId,
                name = name,
                sku = sku,
                quantity = quantity,
                extraKg = extraKg,
                minStock = minStock,
                price = price,
                notes = notes,
            )
            _isMutating.value = false
            result.onSuccess {
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit("Barang \"${name.trim()}\" berhasil ditambahkan$suffix.")
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal menambah barang.")
            }
        }
    }

    fun updateItemDetails(
        itemId: String,
        name: String,
        sku: String,
        minStock: Long,
        price: Long,
        notes: String,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateItemDetails(
                userId = currentUserId,
                itemId = itemId,
                name = name,
                sku = sku,
                minStock = minStock,
                price = price,
                notes = notes,
            )
            _isMutating.value = false
            result.onSuccess {
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit("Detail \"${name.trim()}\" diperbarui$suffix.")
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal memperbarui barang.")
            }
        }
    }

    fun adjustStock(
        item: StockItem,
        type: MovementType,
        delta: Long,
        note: String,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.adjustStock(
                userId = currentUserId,
                item = item,
                type = type,
                delta = delta,
                note = note,
            )
            _isMutating.value = false
            result.onSuccess {
                val sign = if (delta > 0) "+$delta" else "$delta"
                _messages.tryEmit("Stok ${item.name} diperbarui ($sign).")
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal mengubah stok.")
            }
        }
    }

    fun produceFinishedGoods(
        rawItem: StockItem,
        rawUsedKg: Long,
        finishedAddedKg: Long,
        sackWeightKg: Int,
        targetExistingItem: StockItem?,
        newTargetName: String,
        newTargetSku: String,
        newTargetMinStock: Long,
        newTargetPrice: Long,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.produceFinishedGoods(
                userId = currentUserId,
                rawItem = rawItem,
                rawUsedKg = rawUsedKg,
                finishedAddedKg = finishedAddedKg,
                sackWeightKg = sackWeightKg,
                targetExistingItem = targetExistingItem,
                newTargetName = newTargetName,
                newTargetSku = newTargetSku,
                newTargetMinStock = newTargetMinStock,
                newTargetPrice = newTargetPrice,
            )
            _isMutating.value = false
            result.onSuccess {
                val targetLabel = targetExistingItem?.name ?: newTargetName.trim()
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit(
                    "Berhasil memproses $finishedAddedKg kg \"$targetLabel\" dari $rawUsedKg kg \"${rawItem.name}\"$suffix."
                )
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal memproses bahan jadi.")
            }
        }
    }

    fun deleteItem(item: StockItem, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteItem(currentUserId, item.id)
            _isMutating.value = false
            result.onSuccess {
                _messages.tryEmit("\"${item.name}\" dihapus dari inventaris.")
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal menghapus barang.")
            }
        }
    }

    fun recordSale(
        item: StockItem,
        quantity: Long,
        unitPrice: Long,
        note: String,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val currentItems = (itemsState.value as? UiState.Success)?.data.orEmpty()
            val rawItems = currentItems.filter { !it.isFinishedGood }
            val result = repository.recordSale(
                userId = currentUserId,
                item = item,
                quantity = quantity,
                unitPrice = unitPrice,
                note = note,
                rawItems = rawItems,
                sackWeightKg = _sackWeightKg.value,
            )
            _isMutating.value = false
            result.onSuccess {
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit("Penjualan \"${item.name}\" (${quantity} kg) berhasil dicatat$suffix.")
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal mencatat penjualan.")
            }
        }
    }

    fun recordQuickSales(
        item: StockItem,
        unitPrices: List<Long>,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val currentItems = (itemsState.value as? UiState.Success)?.data.orEmpty()
            val rawItems = currentItems.filter { !it.isFinishedGood }
            val result = repository.recordQuickSales(
                userId = currentUserId,
                item = item,
                unitPrices = unitPrices,
                rawItems = rawItems,
                sackWeightKg = _sackWeightKg.value,
            )
            _isMutating.value = false
            result.onSuccess {
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                val msg = if (unitPrices.size == 1) {
                    "Penjualan \"${item.name}\" berhasil dicatat$suffix."
                } else {
                    "${unitPrices.size} transaksi penjualan \"${item.name}\" berhasil dicatat$suffix."
                }
                _messages.tryEmit(msg)
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal mencatat penjualan.")
            }
        }
    }

    fun deleteMovement(movement: StockMovement) {
        viewModelScope.launch {
            val result = repository.deleteMovement(currentUserId, movement.id)
            result.onSuccess {
                _messages.tryEmit("Catatan riwayat dihapus.")
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal menghapus riwayat.")
            }
        }
    }

    fun updateSale(
        oldSale: SaleRecord,
        newQuantityKg: Double,
        newUnitPrice: Long,
        newTotalPrice: Long,
        newManualNote: String,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val currentItems = (itemsState.value as? UiState.Success)?.data.orEmpty()
            val rawItems = currentItems.filter { !it.isFinishedGood }
            val currentMovements = (movementsState.value as? UiState.Success)?.data.orEmpty()
            val result = repository.updateSale(
                userId = currentUserId,
                oldSale = oldSale,
                newQuantityKg = newQuantityKg,
                newUnitPrice = newUnitPrice,
                newTotalPrice = newTotalPrice,
                newManualNote = newManualNote,
                rawItems = rawItems,
                movements = currentMovements,
                sackWeightKg = _sackWeightKg.value,
            )
            _isMutating.value = false
            result.onSuccess {
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit("Transaksi \"${oldSale.itemName}\" diperbarui$suffix.")
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal memperbarui penjualan.")
            }
        }
    }

    private val deletingSaleIds = mutableSetOf<String>()

    fun deleteSale(sale: SaleRecord) {
        if (!deletingSaleIds.add(sale.id)) return
        viewModelScope.launch {
            try {
                val currentItems = (itemsState.value as? UiState.Success)?.data.orEmpty()
                val rawItems = currentItems.filter { !it.isFinishedGood }
                val currentMovements = (movementsState.value as? UiState.Success)?.data.orEmpty()
                val result = repository.deleteSale(
                    userId = currentUserId,
                    sale = sale,
                    rawItems = rawItems,
                    movements = currentMovements,
                    sackWeightKg = _sackWeightKg.value,
                )
                result.onSuccess {
                    _messages.tryEmit("Catatan penjualan dihapus dan stok dikembalikan.")
                }.onFailure { error ->
                    deletingSaleIds.remove(sale.id)
                    _messages.tryEmit(error.localizedMessage ?: "Gagal menghapus penjualan.")
                }
            } catch (e: CancellationException) {
                deletingSaleIds.remove(sale.id)
                throw e
            }
        }
    }

    fun updateRawRemainingStock(
        rawItem: StockItem,
        remainingTotalKg: Double,
        note: String,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateRawRemainingStock(
                userId = currentUserId,
                rawItem = rawItem,
                remainingTotalKg = remainingTotalKg,
                sackWeightKg = _sackWeightKg.value,
                note = note,
            )
            _isMutating.value = false
            result.onSuccess { usedKg ->
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit(
                    "Sisa stok \"${rawItem.name}\" diperbarui (${formatKgDecimal(usedKg)} terpakai)$suffix."
                )
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal memperbarui sisa stok bahan baku.")
            }
        }
    }

    fun resetRawRemainingStock(
        rawItem: StockItem,
        movement: StockMovement,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.resetRawRemainingStock(
                userId = currentUserId,
                rawItem = rawItem,
                movement = movement,
                sackWeightKg = _sackWeightKg.value,
            )
            _isMutating.value = false
            result.onSuccess { restoredTotalKg ->
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit(
                    "Sisa stok \"${rawItem.name}\" direset ke ${formatKgDecimal(restoredTotalKg)}$suffix."
                )
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal mereset sisa stok bahan baku.")
            }
        }
    }

    fun recordExpense(
        title: String,
        amount: Long,
        note: String,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.recordExpense(
                userId = currentUserId,
                title = title,
                amount = amount,
                note = note,
            )
            _isMutating.value = false
            result.onSuccess {
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit("Pengeluaran \"${title.trim()}\" dicatat$suffix.")
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal mencatat pengeluaran.")
            }
        }
    }

    fun updateExpense(
        oldExpense: ExpenseRecord,
        title: String,
        amount: Long,
        note: String,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateExpense(
                userId = currentUserId,
                oldExpense = oldExpense,
                title = title,
                amount = amount,
                note = note,
            )
            _isMutating.value = false
            result.onSuccess {
                val suffix = if (!isOnline.value || isLocalOfflineMode) " (tersimpan offline)" else ""
                _messages.tryEmit("Pengeluaran \"${title.trim()}\" diperbarui$suffix.")
                onComplete()
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal memperbarui pengeluaran.")
            }
        }
    }

    fun deleteExpense(expense: ExpenseRecord) {
        viewModelScope.launch {
            val result = repository.deleteExpense(currentUserId, expense.id)
            result.onSuccess {
                _messages.tryEmit("Catatan pengeluaran dihapus.")
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal menghapus pengeluaran.")
            }
        }
    }

    fun syncLocalOfflineToCloud() {
        val dao = localDao ?: return
        val cloudRepo = cloudSyncRepository ?: return
        if (isLocalOfflineMode || _isSyncingLocal.value) return
        if (!isOnline.value) {
            _messages.tryEmit("Hubungkan ke internet untuk menyinkronkan data lokal.")
            return
        }
        viewModelScope.launch {
            _isSyncingLocal.value = true
            val result = cloudRepo.syncLocalOfflineData(currentUserId, dao)
            _isSyncingLocal.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count barang dari mode offline berhasil disinkronkan ke cloud.")
            }.onFailure { error ->
                _messages.tryEmit(error.localizedMessage ?: "Gagal menyinkronkan data lokal.")
            }
        }
    }

    fun showMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun clearLocalOfflineData() {
        val dao = localDao ?: return
        if (!isLocalOfflineMode) return
        viewModelScope.launch {
            runCatching { dao.clearAll() }
                .onSuccess {
                    _messages.tryEmit("Semua data offline lokal berhasil dihapus.")
                }
                .onFailure { error ->
                    _messages.tryEmit(error.localizedMessage ?: "Gagal menghapus data lokal.")
                }
        }
    }

    private companion object {
        const val TAG = "InventoryVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
