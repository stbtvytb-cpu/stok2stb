package com.example.data

import android.content.Context
import com.example.R
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class InventoryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val networkMonitor: NetworkMonitor? = null,
) : InventoryStore {

    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        networkMonitor = NetworkMonitor(context.applicationContext),
    )

    init {
        configurePersistentOfflineCache(db)
    }

    private val _pendingItemWrites = MutableStateFlow(0)
    private val _pendingMovementWrites = MutableStateFlow(0)
    private val _pendingSaleWrites = MutableStateFlow(0)
    private val _pendingExpenseWrites = MutableStateFlow(0)
    private val _pendingWritesCount = MutableStateFlow(0)

    override fun observePendingWritesCount(): Flow<Int> = _pendingWritesCount.asStateFlow()

    private fun updatePendingTotal() {
        _pendingWritesCount.value =
            _pendingItemWrites.value +
                _pendingMovementWrites.value +
                _pendingSaleWrites.value +
                _pendingExpenseWrites.value
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    override fun observeItems(userId: String): Flow<List<StockItem>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/items"
        emitAll(
            db.collection("users").document(userId).collection("items")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _pendingItemWrites.value = snapshot.documents.count { it.metadata.hasPendingWrites() }
                    updatePendingTotal()
                    snapshot.toObjects(
                        StockItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeMovements(userId: String): Flow<List<StockMovement>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/movements"
        emitAll(
            db.collection("users").document(userId).collection("movements")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _pendingMovementWrites.value = snapshot.documents.count { it.metadata.hasPendingWrites() }
                    updatePendingTotal()
                    snapshot.toObjects(
                        StockMovement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeSales(userId: String): Flow<List<SaleRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/sales"
        emitAll(
            db.collection("users").document(userId).collection("sales")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _pendingSaleWrites.value = snapshot.documents.count { it.metadata.hasPendingWrites() }
                    updatePendingTotal()
                    sortSalesOldestFirst(
                        snapshot.toObjects(
                            SaleRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeExpenses(userId: String): Flow<List<ExpenseRecord>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/expenses"
        emitAll(
            db.collection("users").document(userId).collection("expenses")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _pendingExpenseWrites.value = snapshot.documents.count { it.metadata.hasPendingWrites() }
                    updatePendingTotal()
                    sortExpensesOldestFirst(
                        snapshot.toObjects(
                            ExpenseRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun createItem(
        userId: String,
        name: String,
        sku: String,
        quantity: Long,
        extraKg: Double,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit> {
        var docPath = "users/$userId/items"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            val cleanName = name.trim()
            val cleanSku = sku.trim()
            val cleanNotes = notes.trim()
            val cleanExtraKg = roundKgValue(extraKg)

            require(cleanName.length in 1..100) { "Nama barang wajib 1–100 karakter." }
            require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
            require(quantity in 0L..10_000_000L) { "Jumlah stok harus antara 0 dan 10.000.000." }
            require(!extraKg.isNaN() && !extraKg.isInfinite() && cleanExtraKg in 0.0..10_000_000.0) {
                "Penambahan stok kg harus antara 0 dan 10.000.000."
            }
            require(minStock in 0L..1_000_000L) { "Batas minimum stok harus antara 0 dan 1.000.000." }
            require(price in 0L..100_000_000_000L) { "Harga tidak valid." }
            require(cleanNotes.length <= 300) { "Catatan maksimal 300 karakter." }

            val itemRef = db.collection("users").document(uid).collection("items").document()
            docPath = itemRef.path

            val itemPayload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "sku" to cleanSku,
                "quantity" to quantity,
                "extraKg" to cleanExtraKg,
                "minStock" to minStock,
                "price" to price,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val batch = db.batch()
            batch.set(itemRef, itemPayload)

            if (quantity > 0L) {
                val movementRef = db.collection("users").document(uid).collection("movements").document()
                val noteText = if (cleanExtraKg > 0.0) {
                    "Stok awal barang baru (+${formatKgForNote(cleanExtraKg)} kg)"
                } else {
                    "Stok awal barang baru"
                }
                val movementPayload = mapOf(
                    "userId" to uid,
                    "itemId" to itemRef.id,
                    "itemName" to cleanName,
                    "type" to MovementType.IN.name,
                    "delta" to quantity,
                    "previousQty" to 0L,
                    "newQty" to quantity,
                    "note" to noteText,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                batch.set(movementRef, movementPayload)
            }

            awaitOrEnqueue(batch.commit(), OperationType.CREATE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateItemDetails(
        userId: String,
        itemId: String,
        name: String,
        sku: String,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit> {
        var docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(itemId.isNotBlank()) { "ID barang tidak boleh kosong." }

            val cleanName = name.trim()
            val cleanSku = sku.trim()
            val cleanNotes = notes.trim()

            require(cleanName.length in 1..100) { "Nama barang wajib 1–100 karakter." }
            require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
            require(minStock in 0L..1_000_000L) { "Batas minimum stok harus antara 0 dan 1.000.000." }
            require(price in 0L..100_000_000_000L) { "Harga tidak valid." }
            require(cleanNotes.length <= 300) { "Catatan maksimal 300 karakter." }

            val itemRef = db.collection("users").document(uid).collection("items").document(itemId)
            docPath = itemRef.path
            val task = itemRef.update(
                mapOf(
                    "name" to cleanName,
                    "sku" to cleanSku,
                    "minStock" to minStock,
                    "price" to price,
                    "notes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            awaitOrEnqueue(task, OperationType.UPDATE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun adjustStock(
        userId: String,
        item: StockItem,
        type: MovementType,
        delta: Long,
        note: String,
    ): Result<Unit> {
        var docPath = "users/$userId/items/${item.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(item.id.isNotBlank()) { "ID barang tidak valid." }
            require(delta != 0L) { "Perubahan stok tidak boleh nol." }
            require(delta in -10_000_000L..10_000_000L) { "Jumlah perubahan di luar batas." }

            val previousQty = item.quantity
            val newQty = previousQty + delta
            require(newQty in 0L..10_000_000L) {
                if (newQty < 0L) "Stok tidak mencukupi (stok saat ini $previousQty)." else "Total stok melebihi batas."
            }

            val cleanNote = note.trim()
            require(cleanNote.length <= 250) { "Catatan mutasi maksimal 250 karakter." }
            val safeItemName = item.name.trim().ifBlank { "Barang" }.take(100)

            val itemRef = db.collection("users").document(uid).collection("items").document(item.id)
            docPath = itemRef.path
            val movementRef = db.collection("users").document(uid).collection("movements").document()

            val batch = db.batch()
            batch.update(
                itemRef,
                mapOf(
                    "quantity" to newQty,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                movementRef,
                mapOf(
                    "userId" to uid,
                    "itemId" to item.id,
                    "itemName" to safeItemName,
                    "type" to type.name,
                    "delta" to delta,
                    "previousQty" to previousQty,
                    "newQty" to newQty,
                    "note" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            awaitOrEnqueue(batch.commit(), OperationType.WRITE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun produceFinishedGoods(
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
    ): Result<Unit> {
        var docPath = "users/$userId/items/${rawItem.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(rawItem.id.isNotBlank()) { "ID bahan baku tidak valid." }
            val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
            require(rawUsedKg > 0L && finishedAddedKg > 0L) {
                "Jumlah bahan jadi dan bahan baku harus lebih dari 0 kg."
            }

            val rawTotalKg = roundKgValue(rawItem.quantity * safeSackWeight + rawItem.extraKg)
            require(rawUsedKg.toDouble() <= rawTotalKg + 1e-6) {
                "Stok ${rawItem.name} tidak mencukupi (tersedia ${formatKgForNote(rawTotalKg)} kg)."
            }

            val remainingRawKg = roundKgValue((rawTotalKg - rawUsedKg).coerceAtLeast(0.0))
            val newRawSak = kotlin.math.floor(remainingRawKg / safeSackWeight + 1e-9).toLong()
            val newRawExtraKg = roundKgValue((remainingRawKg - newRawSak * safeSackWeight).coerceAtLeast(0.0))
            require(newRawSak in 0L..10_000_000L && newRawExtraKg in 0.0..10_000_000.0) {
                "Sisa stok bahan baku di luar batas."
            }

            val itemsCol = db.collection("users").document(uid).collection("items")
            val movsCol = db.collection("users").document(uid).collection("movements")
            val rawRef = itemsCol.document(rawItem.id)
            docPath = rawRef.path

            val batch = db.batch()
            batch.update(
                rawRef,
                mapOf(
                    "quantity" to newRawSak,
                    "extraKg" to newRawExtraKg,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )

            val rawDelta = newRawSak - rawItem.quantity
            val safeRawName = rawItem.name.trim().ifBlank { "Bahan Baku" }.take(100)
            if (rawDelta != 0L) {
                val rawMovRef = movsCol.document()
                batch.set(
                    rawMovRef,
                    mapOf(
                        "userId" to uid,
                        "itemId" to rawItem.id,
                        "itemName" to safeRawName,
                        "type" to MovementType.OUT.name,
                        "delta" to rawDelta,
                        "previousQty" to rawItem.quantity,
                        "newQty" to newRawSak,
                        "note" to "Diolah jadi bahan jadi (-$rawUsedKg kg)".take(250),
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            if (targetExistingItem != null) {
                require(targetExistingItem.id.isNotBlank()) { "ID barang jadi tujuan tidak valid." }
                require(targetExistingItem.id != rawItem.id) { "Bahan jadi tujuan harus berbeda dengan bahan baku." }
                val currentTargetKg = roundKgValue(targetExistingItem.quantity * safeSackWeight + targetExistingItem.extraKg)
                val newTargetTotalKg = roundKgValue(currentTargetKg + finishedAddedKg)
                val newTargetSak = kotlin.math.floor(newTargetTotalKg / safeSackWeight + 1e-9).toLong()
                val newTargetExtraKg = roundKgValue((newTargetTotalKg - newTargetSak * safeSackWeight).coerceAtLeast(0.0))
                require(newTargetSak in 0L..10_000_000L && newTargetExtraKg in 0.0..10_000_000.0) {
                    "Total stok bahan jadi melebihi batas."
                }

                val targetRef = itemsCol.document(targetExistingItem.id)
                batch.update(
                    targetRef,
                    mapOf(
                        "quantity" to newTargetSak,
                        "extraKg" to newTargetExtraKg,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val targetDelta = newTargetSak - targetExistingItem.quantity
                val safeTargetName = targetExistingItem.name.trim().ifBlank { "Bahan Jadi" }.take(100)
                if (targetDelta != 0L) {
                    val targetMovRef = movsCol.document()
                    batch.set(
                        targetMovRef,
                        mapOf(
                            "userId" to uid,
                            "itemId" to targetExistingItem.id,
                            "itemName" to safeTargetName,
                            "type" to MovementType.IN.name,
                            "delta" to targetDelta,
                            "previousQty" to targetExistingItem.quantity,
                            "newQty" to newTargetSak,
                            "note" to "Produksi dari $safeRawName (+$finishedAddedKg kg)".take(250),
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            } else {
                val cleanName = newTargetName.trim()
                val cleanSku = newTargetSku.trim()
                require(cleanName.length in 1..100) { "Nama bahan jadi wajib 1–100 karakter." }
                require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
                require(newTargetMinStock in 0L..1_000_000L) { "Batas minimum stok tidak valid." }
                require(newTargetPrice in 0L..100_000_000_000L) { "Harga tidak valid." }

                val newTargetSak = kotlin.math.floor(finishedAddedKg.toDouble() / safeSackWeight + 1e-9).toLong()
                val newTargetExtraKg = roundKgValue((finishedAddedKg.toDouble() - newTargetSak * safeSackWeight).coerceAtLeast(0.0))
                require(newTargetSak in 0L..10_000_000L && newTargetExtraKg in 0.0..10_000_000.0) {
                    "Total stok bahan jadi melebihi batas."
                }

                val targetRef = itemsCol.document()
                batch.set(
                    targetRef,
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "sku" to cleanSku,
                        "quantity" to newTargetSak,
                        "extraKg" to newTargetExtraKg,
                        "minStock" to newTargetMinStock,
                        "price" to newTargetPrice,
                        "notes" to "Bahan jadi dari $safeRawName".take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                if (newTargetSak > 0L) {
                    val targetMovRef = movsCol.document()
                    batch.set(
                        targetMovRef,
                        mapOf(
                            "userId" to uid,
                            "itemId" to targetRef.id,
                            "itemName" to cleanName,
                            "type" to MovementType.IN.name,
                            "delta" to newTargetSak,
                            "previousQty" to 0L,
                            "newQty" to newTargetSak,
                            "note" to "Produksi bahan jadi dari $safeRawName (+$finishedAddedKg kg)".take(250),
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }

            awaitOrEnqueue(batch.commit(), OperationType.WRITE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun recordSale(
        userId: String,
        item: StockItem,
        quantity: Long,
        unitPrice: Long,
        note: String,
        rawItems: List<StockItem>,
        sackWeightKg: Int,
    ): Result<Unit> {
        var docPath = "users/$userId/sales"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(item.id.isNotBlank()) { "ID bahan jadi tidak valid." }
            require(quantity in 1L..10_000_000L) { "Jumlah penjualan harus 1 – 10.000.000 kg." }
            require(unitPrice in 0L..100_000_000_000L) { "Harga satuan tidak valid." }
            val totalPrice = Math.multiplyExact(quantity, unitPrice)
            val cleanNote = note.trim()
            require(cleanNote.length <= 250) { "Catatan penjualan maksimal 250 karakter." }
            val safeItemName = item.name.trim().ifBlank { "Bahan Jadi" }.take(100)

            val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
            val availableRawItems = rawItems
                .filter { !it.isFinishedGood && it.id != item.id && it.totalWeightKg(sackWeightKg) > 0.0 }
            val totalRawKg = roundKgValue(availableRawItems.sumOf { it.totalWeightKg(sackWeightKg) })
            val maxSellableKg = calculateFinishedStockKgLong(totalRawKg)
            require(totalRawKg > 0.0 && quantity <= maxSellableKg) {
                "Stok bahan jadi tidak mencukupi (tersedia $maxSellableKg kg dari ${formatKgForNote(totalRawKg)} kg bahan baku)."
            }

            val userRef = db.collection("users").document(uid)
            val saleRef = userRef.collection("sales").document()
            docPath = saleRef.path

            val batch = db.batch()
            batch.set(
                saleRef,
                mapOf(
                    "userId" to uid,
                    "itemId" to item.id,
                    "itemName" to safeItemName,
                    "quantity" to quantity,
                    "unitPrice" to unitPrice,
                    "totalPrice" to totalPrice,
                    "note" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )

            var remainingToDeductKg = calculateRawNeededKgForSale(quantity, totalRawKg)
            for (rawItem in availableRawItems) {
                if (remainingToDeductKg <= 1e-6) break
                val currentKg = rawItem.totalWeightKg(sackWeightKg)
                val takeKg = roundKgValue(minOf(currentKg, remainingToDeductKg))
                val newTotalKg = roundKgValue((currentKg - takeKg).coerceAtLeast(0.0))
                val newSak = kotlin.math.floor(newTotalKg / safeSackWeight + 1e-9).toLong()
                val newExtraKg = roundKgValue((newTotalKg - newSak * safeSackWeight).coerceAtLeast(0.0))
                remainingToDeductKg = roundKgValue((remainingToDeductKg - takeKg).coerceAtLeast(0.0))

                val rawRef = userRef.collection("items").document(rawItem.id)
                batch.update(
                    rawRef,
                    mapOf(
                        "quantity" to newSak,
                        "extraKg" to newExtraKg,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                val rawDelta = newSak - rawItem.quantity
                val safeRawName = rawItem.name.trim().ifBlank { "Bahan Baku" }.take(100)
                val movRef = userRef.collection("movements").document()
                val formattedTakeKg = formatKgForNote(takeKg)
                val movNote = if (cleanNote.isNotBlank()) {
                    "Penjualan $safeItemName ($quantity kg • $cleanNote) [-$formattedTakeKg kg bahan baku]".take(250)
                } else {
                    "Penjualan $safeItemName ($quantity kg) [-$formattedTakeKg kg bahan baku]".take(250)
                }
                batch.set(
                    movRef,
                    mapOf(
                        "userId" to uid,
                        "itemId" to rawItem.id,
                        "itemName" to safeRawName,
                        "type" to MovementType.OUT.name,
                        "delta" to rawDelta,
                        "previousQty" to rawItem.quantity,
                        "newQty" to newSak,
                        "note" to movNote,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            awaitOrEnqueue(batch.commit(), OperationType.CREATE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun recordQuickSales(
        userId: String,
        item: StockItem,
        unitPrices: List<Long>,
        rawItems: List<StockItem>,
        sackWeightKg: Int,
    ): Result<Unit> {
        var docPath = "users/$userId/sales"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(item.id.isNotBlank()) { "ID bahan jadi tidak valid." }
            require(unitPrices.isNotEmpty() && unitPrices.size <= 100) {
                "Jumlah transaksi harus antara 1 dan 100."
            }
            require(unitPrices.all { it in 1L..100_000_000_000L }) {
                "Harga transaksi harus lebih dari Rp 0."
            }
            val safeItemName = item.name.trim().ifBlank { "Bahan Jadi" }.take(100)

            val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
            val availableRawItems = rawItems
                .filter { !it.isFinishedGood && it.id != item.id && it.totalWeightKg(sackWeightKg) > 0.0 }
            val totalRawKg = roundKgValue(availableRawItems.sumOf { it.totalWeightKg(sackWeightKg) })
            val breakdowns = unitPrices.map { calculateQuickSaleBreakdown(it, item.price) }
            val totalRawNeededKg = roundKgValue(breakdowns.sumOf { it.rawUsedKg })
            val totalFinishedKg = roundKgValue(breakdowns.sumOf { it.finishedKg })
            require(totalRawKg > 0.0 && totalRawNeededKg <= totalRawKg + 1e-6) {
                "Stok bahan baku tidak mencukupi (butuh ${formatKgForNote(totalRawNeededKg)} kg untuk ${formatKgForNote(totalFinishedKg)} kg bahan jadi; tersedia ${formatKgForNote(totalRawKg)} kg bahan baku)."
            }

            val userRef = db.collection("users").document(uid)
            docPath = userRef.collection("sales").path
            val batch = db.batch()

            val rawSacks = availableRawItems.associate { it.id to it.quantity }.toMutableMap()
            val rawExtras = availableRawItems.associate { it.id to roundKgValue(it.extraKg) }.toMutableMap()
            val touchedRawIds = linkedSetOf<String>()
            var runningTotalRawKg = totalRawKg
            var rawIdx = 0

            for (breakdown in breakdowns) {
                val saleRef = userRef.collection("sales").document()
                batch.set(
                    saleRef,
                    mapOf(
                        "userId" to uid,
                        "itemId" to item.id,
                        "itemName" to safeItemName,
                        "quantity" to breakdown.saleQuantity,
                        "unitPrice" to breakdown.saleUnitPrice,
                        "totalPrice" to breakdown.saleTotalPrice,
                        "note" to breakdown.saleNote,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )

                var remainingToDeductKg = roundKgValue(minOf(runningTotalRawKg, breakdown.rawUsedKg))
                while (remainingToDeductKg > 1e-6 && rawIdx < availableRawItems.size) {
                    val rawItem = availableRawItems[rawIdx]
                    val curSak = rawSacks[rawItem.id] ?: 0L
                    val curExtra = rawExtras[rawItem.id] ?: 0.0
                    val currentKg = roundKgValue(curSak * safeSackWeight + curExtra)
                    if (currentKg <= 1e-6) {
                        rawIdx++
                        continue
                    }
                    val takeKg = roundKgValue(minOf(currentKg, remainingToDeductKg))
                    val newTotalKg = roundKgValue((currentKg - takeKg).coerceAtLeast(0.0))
                    val newSak = kotlin.math.floor(newTotalKg / safeSackWeight + 1e-9).toLong()
                    val newExtraKg = roundKgValue((newTotalKg - newSak * safeSackWeight).coerceAtLeast(0.0))

                    rawSacks[rawItem.id] = newSak
                    rawExtras[rawItem.id] = newExtraKg
                    touchedRawIds.add(rawItem.id)
                    remainingToDeductKg = roundKgValue((remainingToDeductKg - takeKg).coerceAtLeast(0.0))
                    runningTotalRawKg = roundKgValue((runningTotalRawKg - takeKg).coerceAtLeast(0.0))

                    val rawDelta = newSak - curSak
                    val safeRawName = rawItem.name.trim().ifBlank { "Bahan Baku" }.take(100)
                    val movRef = userRef.collection("movements").document()
                    val formattedTakeKg = formatKgForNote(takeKg)
                    val movNote = if (breakdown.saleNote.isNotBlank()) {
                        "Penjualan $safeItemName (${breakdown.saleQuantity} kg • ${breakdown.saleNote}) [-$formattedTakeKg kg bahan baku]".take(250)
                    } else {
                        "Penjualan $safeItemName (${breakdown.saleQuantity} kg) [-$formattedTakeKg kg bahan baku]".take(250)
                    }
                    batch.set(
                        movRef,
                        mapOf(
                            "userId" to uid,
                            "itemId" to rawItem.id,
                            "itemName" to safeRawName,
                            "type" to MovementType.OUT.name,
                            "delta" to rawDelta,
                            "previousQty" to curSak,
                            "newQty" to newSak,
                            "note" to movNote,
                            "createdAt" to FieldValue.serverTimestamp(),
                        ),
                    )

                    if (newTotalKg <= 1e-6) {
                        rawIdx++
                    }
                }
            }

            touchedRawIds.forEach { rawId ->
                val rawRef = userRef.collection("items").document(rawId)
                batch.update(
                    rawRef,
                    mapOf(
                        "quantity" to (rawSacks[rawId] ?: 0L),
                        "extraKg" to (rawExtras[rawId] ?: 0.0),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            awaitOrEnqueue(batch.commit(), OperationType.CREATE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteItem(userId: String, itemId: String): Result<Unit> {
        var docPath = "users/$userId/items/$itemId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(itemId.isNotBlank()) { "ID barang tidak valid." }
            val itemRef = db.collection("users").document(uid).collection("items").document(itemId)
            docPath = itemRef.path
            awaitOrEnqueue(itemRef.delete(), OperationType.DELETE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteMovement(userId: String, movementId: String): Result<Unit> {
        var docPath = "users/$userId/movements/$movementId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(movementId.isNotBlank()) { "ID mutasi tidak valid." }
            val movRef = db.collection("users").document(uid).collection("movements").document(movementId)
            docPath = movRef.path
            awaitOrEnqueue(movRef.delete(), OperationType.DELETE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateSale(
        userId: String,
        oldSale: SaleRecord,
        newQuantityKg: Double,
        newUnitPrice: Long,
        newTotalPrice: Long,
        newManualNote: String,
        rawItems: List<StockItem>,
        movements: List<StockMovement>,
        sackWeightKg: Int,
    ): Result<Unit> {
        var docPath = "users/$userId/sales/${oldSale.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(oldSale.id.isNotBlank()) { "ID penjualan tidak valid." }
            require(oldSale.itemId.isNotBlank()) { "ID bahan jadi tidak valid." }
            require(!newQuantityKg.isNaN() && !newQuantityKg.isInfinite() && newQuantityKg in 0.01..10_000_000.0) {
                "Jumlah penjualan harus antara 0,01 dan 10.000.000 kg."
            }
            require(newUnitPrice in 0L..100_000_000_000L) { "Harga satuan tidak valid." }
            require(newTotalPrice in 1L..100_000_000_000L) { "Total penjualan harus lebih dari Rp 0." }

            val payload = buildEditedSalePayload(
                finishedKg = newQuantityKg,
                unitPrice = newUnitPrice,
                totalPrice = newTotalPrice,
                manualNote = newManualNote,
            )
            val safeItemName = oldSale.itemName.trim().ifBlank { "Bahan Jadi" }.take(100)
            val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
            val oldFinishedKg = extractSaleFinishedKg(oldSale)
            val qtyChanged = kotlin.math.abs(payload.finishedKg - oldFinishedKg) > 1e-6
            val noteChanged = oldSale.note.trim() != payload.saleNote

            val userRef = db.collection("users").document(uid)
            val saleRef = userRef.collection("sales").document(oldSale.id)
            docPath = saleRef.path

            val batch = db.batch()
            batch.update(
                saleRef,
                mapOf(
                    "quantity" to payload.saleQuantity,
                    "unitPrice" to payload.saleUnitPrice,
                    "totalPrice" to payload.saleTotalPrice,
                    "note" to payload.saleNote,
                ),
            )

            if (qtyChanged || noteChanged) {
                val eligibleRawItems = rawItems.filter { !it.isFinishedGood && it.id != oldSale.itemId }
                val plan = planSaleStockRestoration(
                    sale = oldSale,
                    rawItems = eligibleRawItems,
                    movements = movements,
                    sackWeightKg = sackWeightKg,
                )

                if (!qtyChanged) {
                    val movById = movements.associateBy { it.id }
                    plan.movementIdsToDelete.forEach { oldMovId ->
                        batch.delete(userRef.collection("movements").document(oldMovId))
                        val oldMov = movById[oldMovId]
                        if (oldMov != null) {
                            val usedKg = extractMovementUsedKg(oldMov) ?: payload.rawUsedKg
                            val formattedUsedKg = formatKgForNote(usedKg)
                            val newMovNote = if (payload.saleNote.isNotBlank()) {
                                "Penjualan $safeItemName (${payload.saleQuantity} kg • ${payload.saleNote}) [-$formattedUsedKg kg bahan baku]".take(250)
                            } else {
                                "Penjualan $safeItemName (${payload.saleQuantity} kg) [-$formattedUsedKg kg bahan baku]".take(250)
                            }
                            val newMovRef = userRef.collection("movements").document()
                            batch.set(
                                newMovRef,
                                mapOf(
                                    "userId" to uid,
                                    "itemId" to oldMov.itemId,
                                    "itemName" to oldMov.itemName.trim().ifBlank { "Bahan Baku" }.take(100),
                                    "type" to MovementType.OUT.name,
                                    "delta" to oldMov.delta,
                                    "previousQty" to oldMov.previousQty,
                                    "newQty" to oldMov.newQty,
                                    "note" to newMovNote,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                ),
                            )
                        }
                    }
                } else {
                    val originalById = eligibleRawItems.associateBy { it.id }
                    val workingSacks = eligibleRawItems.associate { it.id to it.quantity }.toMutableMap()
                    val workingExtras = eligibleRawItems.associate { it.id to roundKgValue(it.extraKg) }.toMutableMap()
                    val touchedIds = linkedSetOf<String>()

                    plan.stockUpdates.forEach { update ->
                        workingSacks[update.itemId] = update.newQuantitySak
                        workingExtras[update.itemId] = update.newExtraKg
                        touchedIds.add(update.itemId)
                    }

                    val totalAvailableRawKg = roundKgValue(
                        eligibleRawItems.sumOf {
                            (workingSacks[it.id] ?: 0L) * safeSackWeight + (workingExtras[it.id] ?: 0.0)
                        }
                    )
                    require(totalAvailableRawKg >= payload.rawUsedKg - 1e-6) {
                        "Stok bahan baku tidak mencukupi (butuh ${formatKgForNote(payload.rawUsedKg)} kg, tersedia ${formatKgForNote(totalAvailableRawKg)} kg)."
                    }

                    plan.movementIdsToDelete.forEach { oldMovId ->
                        batch.delete(userRef.collection("movements").document(oldMovId))
                    }

                    var remainingToDeductKg = roundKgValue(minOf(totalAvailableRawKg, payload.rawUsedKg))
                    for (rawItem in eligibleRawItems) {
                        if (remainingToDeductKg <= 1e-6) break
                        val curSak = workingSacks[rawItem.id] ?: 0L
                        val curExtra = workingExtras[rawItem.id] ?: 0.0
                        val currentKg = roundKgValue(curSak * safeSackWeight + curExtra)
                        if (currentKg <= 1e-6) continue

                        val takeKg = roundKgValue(minOf(currentKg, remainingToDeductKg))
                        val newTotalKg = roundKgValue((currentKg - takeKg).coerceAtLeast(0.0))
                        val newSak = kotlin.math.floor(newTotalKg / safeSackWeight + 1e-9).toLong()
                        val newExtraKg = roundKgValue((newTotalKg - newSak * safeSackWeight).coerceAtLeast(0.0))

                        workingSacks[rawItem.id] = newSak
                        workingExtras[rawItem.id] = newExtraKg
                        touchedIds.add(rawItem.id)
                        remainingToDeductKg = roundKgValue((remainingToDeductKg - takeKg).coerceAtLeast(0.0))

                        val rawDelta = newSak - curSak
                        val safeRawName = rawItem.name.trim().ifBlank { "Bahan Baku" }.take(100)
                        val formattedTakeKg = formatKgForNote(takeKg)
                        val movNote = if (payload.saleNote.isNotBlank()) {
                            "Penjualan $safeItemName (${payload.saleQuantity} kg • ${payload.saleNote}) [-$formattedTakeKg kg bahan baku]".take(250)
                        } else {
                            "Penjualan $safeItemName (${payload.saleQuantity} kg) [-$formattedTakeKg kg bahan baku]".take(250)
                        }
                        val movRef = userRef.collection("movements").document()
                        batch.set(
                            movRef,
                            mapOf(
                                "userId" to uid,
                                "itemId" to rawItem.id,
                                "itemName" to safeRawName,
                                "type" to MovementType.OUT.name,
                                "delta" to rawDelta,
                                "previousQty" to curSak,
                                "newQty" to newSak,
                                "note" to movNote,
                                "createdAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }

                    touchedIds.forEach { rawId ->
                        val orig = originalById[rawId]
                        val finalSak = workingSacks[rawId] ?: 0L
                        val finalExtra = workingExtras[rawId] ?: 0.0
                        if (orig == null || orig.quantity != finalSak || kotlin.math.abs(orig.extraKg - finalExtra) > 1e-6) {
                            batch.update(
                                userRef.collection("items").document(rawId),
                                mapOf(
                                    "quantity" to finalSak,
                                    "extraKg" to finalExtra,
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                ),
                            )
                        }
                    }
                }
            }

            awaitOrEnqueue(batch.commit(), OperationType.UPDATE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteSale(
        userId: String,
        sale: SaleRecord,
        rawItems: List<StockItem>,
        movements: List<StockMovement>,
        sackWeightKg: Int,
    ): Result<Unit> {
        var docPath = "users/$userId/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(sale.id.isNotBlank()) { "ID penjualan tidak valid." }

            val userRef = db.collection("users").document(uid)
            val saleRef = userRef.collection("sales").document(sale.id)
            docPath = saleRef.path

            val plan = planSaleStockRestoration(
                sale = sale,
                rawItems = rawItems,
                movements = movements,
                sackWeightKg = sackWeightKg,
            )

            val batch = db.batch()
            plan.stockUpdates.forEach { update ->
                val itemRef = userRef.collection("items").document(update.itemId)
                batch.update(
                    itemRef,
                    mapOf(
                        "quantity" to update.newQuantitySak,
                        "extraKg" to update.newExtraKg,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            plan.movementIdsToDelete.forEach { movId ->
                batch.delete(userRef.collection("movements").document(movId))
            }
            batch.delete(saleRef)

            awaitOrEnqueue(batch.commit(), OperationType.DELETE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateRawRemainingStock(
        userId: String,
        rawItem: StockItem,
        remainingTotalKg: Double,
        sackWeightKg: Int,
        note: String,
    ): Result<Double> {
        var docPath = "users/$userId/items/${rawItem.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(rawItem.id.isNotBlank()) { "ID bahan baku tidak valid." }
            require(!rawItem.isFinishedGood) { "Hanya bahan baku yang dapat diinput sisa stoknya." }

            val currentTotalKg = rawItem.totalWeightKg(sackWeightKg)
            val safeRemainingKg = roundKgValue(remainingTotalKg)
            require(safeRemainingKg in 0.0..10_000_000.0) {
                "Sisa stok harus antara 0 – 10.000.000 kg."
            }
            val plan = calculateRawRemainingStockPlan(
                currentTotalKg = currentTotalKg,
                remainingTotalKg = safeRemainingKg,
                sackWeightKg = sackWeightKg,
            )
            require(plan.usedKg >= 0.01 && safeRemainingKg < currentTotalKg) {
                "Sisa stok harus lebih kecil dari stok saat ini (${formatKgForNote(currentTotalKg)} kg)."
            }

            val userRef = db.collection("users").document(uid)
            val rawRef = userRef.collection("items").document(rawItem.id)
            docPath = rawRef.path
            val movRef = userRef.collection("movements").document()

            val safeRawName = rawItem.name.trim().ifBlank { "Bahan Baku" }.take(100)
            val kgSuffix = " [-${formatKgForNote(plan.usedKg)} kg bahan baku]"
            val baseNote = note.trim().ifBlank { "Update sisa stok" }
            val movNote = "${baseNote.take((250 - kgSuffix.length).coerceAtLeast(0))}$kgSuffix"
            val rawDelta = plan.newQuantitySak - rawItem.quantity

            val batch = db.batch()
            batch.update(
                rawRef,
                mapOf(
                    "quantity" to plan.newQuantitySak,
                    "extraKg" to plan.newExtraKg,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(
                movRef,
                mapOf(
                    "userId" to uid,
                    "itemId" to rawItem.id,
                    "itemName" to safeRawName,
                    "type" to MovementType.OUT.name,
                    "delta" to rawDelta,
                    "previousQty" to rawItem.quantity,
                    "newQty" to plan.newQuantitySak,
                    "note" to movNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )

            awaitOrEnqueue(batch.commit(), OperationType.WRITE, docPath)
            Result.success(plan.usedKg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun resetRawRemainingStock(
        userId: String,
        rawItem: StockItem,
        movement: StockMovement,
        sackWeightKg: Int,
    ): Result<Double> {
        var docPath = "users/$userId/items/${rawItem.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(rawItem.id.isNotBlank()) { "ID bahan baku tidak valid." }
            require(!rawItem.isFinishedGood) { "Hanya bahan baku yang dapat direset sisa stoknya." }
            require(movement.id.isNotBlank() && movement.itemId == rawItem.id) {
                "Catatan sisa stok tidak valid."
            }
            require(isManualRawRemainingMovement(movement)) {
                "Catatan mutasi ini bukan input sisa stok."
            }
            val usedKg = extractMovementUsedKg(movement) ?: 0.0
            require(usedKg >= 0.01) { "Jumlah pemakaian pada catatan sisa stok tidak valid." }

            val currentTotalKg = rawItem.totalWeightKg(sackWeightKg)
            val plan = calculateRawRemainingResetPlan(
                currentTotalKg = currentTotalKg,
                usedKgToRestore = usedKg,
                sackWeightKg = sackWeightKg,
            )

            val userRef = db.collection("users").document(uid)
            val rawRef = userRef.collection("items").document(rawItem.id)
            val movRef = userRef.collection("movements").document(movement.id)
            docPath = rawRef.path

            val batch = db.batch()
            batch.update(
                rawRef,
                mapOf(
                    "quantity" to plan.newQuantitySak,
                    "extraKg" to plan.newExtraKg,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.delete(movRef)

            awaitOrEnqueue(batch.commit(), OperationType.WRITE, docPath)
            Result.success(plan.restoredTotalKg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun recordExpense(
        userId: String,
        title: String,
        amount: Long,
        note: String,
    ): Result<Unit> {
        var docPath = "users/$userId/expenses"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            val cleanTitle = title.trim()
            val cleanNote = note.trim()
            require(cleanTitle.length in 1..100) { "Nama pengeluaran wajib 1–100 karakter." }
            require(amount in 1L..100_000_000_000L) { "Nominal pengeluaran harus lebih dari Rp 0." }
            require(cleanNote.length <= 250) { "Keterangan pengeluaran maksimal 250 karakter." }

            val expRef = db.collection("users").document(uid).collection("expenses").document()
            docPath = expRef.path
            awaitOrEnqueue(
                expRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "amount" to amount,
                        "note" to cleanNote,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ),
                OperationType.CREATE,
                docPath,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateExpense(
        userId: String,
        oldExpense: ExpenseRecord,
        title: String,
        amount: Long,
        note: String,
    ): Result<Unit> {
        var docPath = "users/$userId/expenses/${oldExpense.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(oldExpense.id.isNotBlank()) { "ID pengeluaran tidak valid." }
            val cleanTitle = title.trim()
            val cleanNote = note.trim()
            require(cleanTitle.length in 1..100) { "Nama pengeluaran wajib 1–100 karakter." }
            require(amount in 1L..100_000_000_000L) { "Nominal pengeluaran harus lebih dari Rp 0." }
            require(cleanNote.length <= 250) { "Keterangan pengeluaran maksimal 250 karakter." }

            val expRef = db.collection("users").document(uid).collection("expenses").document(oldExpense.id)
            docPath = expRef.path
            awaitOrEnqueue(
                expRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "amount" to amount,
                        "note" to cleanNote,
                    )
                ),
                OperationType.UPDATE,
                docPath,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteExpense(
        userId: String,
        expenseId: String,
    ): Result<Unit> {
        val docPath = "users/$userId/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; operasi dibatalkan." }
            require(expenseId.isNotBlank()) { "ID pengeluaran tidak valid." }
            val expRef = db.collection("users").document(uid).collection("expenses").document(expenseId)
            awaitOrEnqueue(expRef.delete(), OperationType.DELETE, docPath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun clearTransactionsOutsideDay(
        userId: String,
        dayStartMillis: Long,
        nextDayStartMillis: Long,
        staleMovementIds: Set<String>,
        staleSaleIds: Set<String>,
        staleExpenseIds: Set<String>,
    ): Result<Int> {
        var currentPath = "users/$userId/movements"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; pembersihan transaksi dibatalkan." }
            val userDoc = db.collection("users").document(uid)
            val targets = listOf(
                Triple(userDoc.collection("movements"), "users/$uid/movements", staleMovementIds),
                Triple(userDoc.collection("sales"), "users/$uid/sales", staleSaleIds),
                Triple(userDoc.collection("expenses"), "users/$uid/expenses", staleExpenseIds),
            )
            var deletedCount = 0
            for ((collection, colPath, hintedIds) in targets) {
                currentPath = colPath
                val docIdsToDelete = collectStaleDocIds(
                    collection = collection,
                    dayStartMillis = dayStartMillis,
                    nextDayStartMillis = nextDayStartMillis,
                    hintedStaleIds = hintedIds,
                )
                docIdsToDelete.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { docId ->
                        batch.delete(collection.document(docId))
                    }
                    awaitOrEnqueue(batch.commit(), OperationType.DELETE, colPath)
                    deletedCount += chunk.size
                }
            }
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, currentPath)
            Result.failure(e)
        }
    }

    private suspend fun collectStaleDocIds(
        collection: CollectionReference,
        dayStartMillis: Long,
        nextDayStartMillis: Long,
        hintedStaleIds: Set<String>,
    ): List<String> {
        val snapshot = try {
            val isOnline = networkMonitor?.isCurrentlyOnline() ?: true
            if (isOnline) {
                withTimeoutOrNull(ONLINE_WRITE_TIMEOUT_MS) {
                    collection.get().await()
                } ?: collection.get(Source.CACHE).await()
            } else {
                collection.get(Source.CACHE).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            try {
                collection.get(Source.CACHE).await()
            } catch (cacheCancel: CancellationException) {
                throw cacheCancel
            } catch (_: Exception) {
                null
            }
        }
        val staleFromQuery = snapshot?.documents.orEmpty().mapNotNull { doc ->
            val ts = doc.getTimestamp("createdAt") ?: return@mapNotNull null
            val millis = ts.toDate().time
            if (millis < dayStartMillis || millis >= nextDayStartMillis) doc.id else null
        }
        return (staleFromQuery + hintedStaleIds)
            .distinct()
            .filter { isValidDocumentId(it) }
    }

    private fun isValidDocumentId(id: String): Boolean =
        id.length in 1..128 && VALID_ID_REGEX.matches(id)

    suspend fun syncLocalOfflineData(userId: String, localDao: LocalInventoryDao): Result<Int> {
        val basePath = "users/$userId/items"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesi pengguna berubah; sinkronisasi dibatalkan." }
            val localItems = localDao.getAllItemsOnce()
            val localMovements = localDao.getAllMovementsOnce()
            val localSales = localDao.getAllSalesOnce()
            val localExpenses = localDao.getAllExpensesOnce()
            if (localItems.isEmpty() && localMovements.isEmpty() && localSales.isEmpty() && localExpenses.isEmpty()) {
                return Result.success(0)
            }

            val itemsCol = db.collection("users").document(uid).collection("items")
            localItems.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { item ->
                    val ref = itemsCol.document(item.id)
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "name" to item.name.trim().take(100),
                            "sku" to item.sku.trim().take(40),
                            "quantity" to item.quantity.coerceIn(0L, 10_000_000L),
                            "extraKg" to roundKgValue(item.extraKg).coerceIn(0.0, 10_000_000.0),
                            "minStock" to item.minStock.coerceIn(0L, 1_000_000L),
                            "price" to item.price.coerceIn(0L, 100_000_000_000L),
                            "notes" to item.notes.trim().take(300),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }

            val existingItemIds = localItems.map { it.id }.toSet()
            val movementsCol = db.collection("users").document(uid).collection("movements")
            localMovements
                .filter {
                    it.itemId in existingItemIds &&
                        (it.delta != 0L || (it.type == MovementType.OUT.name && it.note.isNotBlank()))
                }
                .chunked(400)
                .forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { mov ->
                        val ref = movementsCol.document(mov.id)
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "itemId" to mov.itemId,
                                "itemName" to mov.itemName.trim().ifBlank { "Barang" }.take(100),
                                "type" to MovementType.fromRaw(mov.type).name,
                                "delta" to mov.delta,
                                "previousQty" to mov.previousQty.coerceAtLeast(0L),
                                "newQty" to mov.newQty.coerceAtLeast(0L),
                                "note" to mov.note.trim().take(250),
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    batch.commit().await()
                }

            val salesCol = db.collection("users").document(uid).collection("sales")
            localSales
                .filter { it.itemId in existingItemIds && it.quantity >= 1L }
                .chunked(400)
                .forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { sale ->
                        val safeQty = sale.quantity.coerceIn(1L, 10_000_000L)
                        val safePrice = sale.unitPrice.coerceIn(0L, 100_000_000_000L)
                        val ref = salesCol.document(sale.id)
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "itemId" to sale.itemId,
                                "itemName" to sale.itemName.trim().ifBlank { "Bahan Jadi" }.take(100),
                                "quantity" to safeQty,
                                "unitPrice" to safePrice,
                                "totalPrice" to safeQty * safePrice,
                                "note" to sale.note.trim().take(250),
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    batch.commit().await()
                }

            val expensesCol = db.collection("users").document(uid).collection("expenses")
            localExpenses
                .filter { it.title.trim().isNotEmpty() && it.amount >= 1L }
                .chunked(400)
                .forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { exp ->
                        val ref = expensesCol.document(exp.id)
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "title" to exp.title.trim().take(100),
                                "amount" to exp.amount.coerceIn(1L, 100_000_000_000L),
                                "note" to exp.note.trim().take(250),
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    batch.commit().await()
                }

            localDao.clearAll()
            Result.success(localItems.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    private suspend fun <T> awaitOrEnqueue(
        task: Task<T>,
        operationType: OperationType,
        path: String,
    ) {
        task.addOnFailureListener { error ->
            handleFirestoreError(error, operationType, path)
        }
        val isOnline = networkMonitor?.isCurrentlyOnline() ?: true
        if (!isOnline) {
            return
        }
        withTimeoutOrNull(ONLINE_WRITE_TIMEOUT_MS) {
            task.await()
        }
    }

    companion object {
        private const val ONLINE_WRITE_TIMEOUT_MS = 3500L
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")

        private fun formatKgForNote(kg: Double): String {
            val rounded = roundKgValue(kg).coerceAtLeast(0.0)
            val longVal = kotlin.math.round(rounded).toLong()
            return if (kotlin.math.abs(rounded - longVal) < 1e-6) {
                longVal.toString()
            } else {
                String.format(java.util.Locale.US, "%.2f", rounded)
                    .trimEnd('0')
                    .trimEnd('.')
                    .replace('.', ',')
            }
        }

        private fun configurePersistentOfflineCache(db: FirebaseFirestore) {
            try {
                val settings = firestoreSettings {
                    setLocalCacheSettings(persistentCacheSettings {})
                }
                db.firestoreSettings = settings
            } catch (_: IllegalStateException) {
                // Firestore already initialized; persistent cache is active by default on Android
            }
        }
    }
}
