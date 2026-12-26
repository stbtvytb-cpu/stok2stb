package com.example.data

import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Date
import java.util.UUID

class LocalOfflineRepository(
    private val dao: LocalInventoryDao,
) : InventoryStore {

    override fun observeItems(userId: String): Flow<List<StockItem>> =
        dao.observeItems().map { entities ->
            entities.map { it.toStockItem() }
        }

    override fun observeMovements(userId: String): Flow<List<StockMovement>> =
        dao.observeMovements().map { entities ->
            entities.map { it.toStockMovement() }
        }

    override fun observeSales(userId: String): Flow<List<SaleRecord>> =
        dao.observeSales().map { entities ->
            entities.map { it.toSaleRecord() }
        }

    override fun observeExpenses(userId: String): Flow<List<ExpenseRecord>> =
        dao.observeExpenses().map { entities ->
            entities.map { it.toExpenseRecord() }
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
    ): Result<Unit> = try {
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

        val now = System.currentTimeMillis()
        val itemId = newValidId()
        val entity = LocalStockItemEntity(
            id = itemId,
            name = cleanName,
            sku = cleanSku,
            quantity = quantity,
            extraKg = cleanExtraKg,
            minStock = minStock,
            price = price,
            notes = cleanNotes,
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        val initialMovement = if (quantity > 0L) {
            val noteText = if (cleanExtraKg > 0.0) {
                "Stok awal barang baru (+${formatKgForNote(cleanExtraKg)} kg)"
            } else {
                "Stok awal barang baru"
            }
            LocalStockMovementEntity(
                id = newValidId(),
                itemId = itemId,
                itemName = cleanName,
                type = MovementType.IN.name,
                delta = quantity,
                previousQty = 0L,
                newQty = quantity,
                note = noteText,
                createdAtMillis = now,
            )
        } else {
            null
        }
        dao.createItemWithMovement(entity, initialMovement)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun updateItemDetails(
        userId: String,
        itemId: String,
        name: String,
        sku: String,
        minStock: Long,
        price: Long,
        notes: String,
    ): Result<Unit> = try {
        require(itemId.isNotBlank()) { "ID barang tidak boleh kosong." }
        val cleanName = name.trim()
        val cleanSku = sku.trim()
        val cleanNotes = notes.trim()

        require(cleanName.length in 1..100) { "Nama barang wajib 1–100 karakter." }
        require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
        require(minStock in 0L..1_000_000L) { "Batas minimum stok harus antara 0 dan 1.000.000." }
        require(price in 0L..100_000_000_000L) { "Harga tidak valid." }
        require(cleanNotes.length <= 300) { "Catatan maksimal 300 karakter." }

        val existing = dao.getItemById(itemId)
            ?: throw IllegalStateException("Barang tidak ditemukan.")
        dao.updateItem(
            existing.copy(
                name = cleanName,
                sku = cleanSku,
                minStock = minStock,
                price = price,
                notes = cleanNotes,
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun adjustStock(
        userId: String,
        item: StockItem,
        type: MovementType,
        delta: Long,
        note: String,
    ): Result<Unit> = try {
        require(item.id.isNotBlank()) { "ID barang tidak valid." }
        require(delta != 0L) { "Perubahan stok tidak boleh nol." }
        require(delta in -10_000_000L..10_000_000L) { "Jumlah perubahan di luar batas." }

        val existing = dao.getItemById(item.id)
            ?: throw IllegalStateException("Barang tidak ditemukan.")
        val previousQty = existing.quantity
        val newQty = previousQty + delta
        require(newQty in 0L..10_000_000L) {
            if (newQty < 0L) "Stok tidak mencukupi (stok saat ini $previousQty)." else "Total stok melebihi batas."
        }

        val cleanNote = note.trim()
        require(cleanNote.length <= 250) { "Catatan mutasi maksimal 250 karakter." }
        val now = System.currentTimeMillis()
        val movement = LocalStockMovementEntity(
            id = newValidId(),
            itemId = existing.id,
            itemName = existing.name.trim().ifBlank { "Barang" }.take(100),
            type = type.name,
            delta = delta,
            previousQty = previousQty,
            newQty = newQty,
            note = cleanNote,
            createdAtMillis = now,
        )
        dao.adjustStockWithMovement(
            itemId = existing.id,
            newQty = newQty,
            updatedAtMillis = now,
            movement = movement,
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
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
    ): Result<Unit> = try {
        require(rawItem.id.isNotBlank()) { "ID bahan baku tidak valid." }
        val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
        require(rawUsedKg > 0L && finishedAddedKg > 0L) {
            "Jumlah bahan jadi dan bahan baku harus lebih dari 0 kg."
        }

        val existingRaw = dao.getItemById(rawItem.id)
            ?: throw IllegalStateException("Bahan baku tidak ditemukan.")
        val rawTotalKg = roundKgValue(existingRaw.quantity * safeSackWeight + existingRaw.extraKg)
        require(rawUsedKg.toDouble() <= rawTotalKg + 1e-6) {
            "Stok ${existingRaw.name} tidak mencukupi (tersedia ${formatKgForNote(rawTotalKg)} kg)."
        }

        val remainingRawKg = roundKgValue((rawTotalKg - rawUsedKg).coerceAtLeast(0.0))
        val newRawSak = kotlin.math.floor(remainingRawKg / safeSackWeight + 1e-9).toLong()
        val newRawExtraKg = roundKgValue((remainingRawKg - newRawSak * safeSackWeight).coerceAtLeast(0.0))
        val now = System.currentTimeMillis()
        val safeRawName = existingRaw.name.trim().ifBlank { "Bahan Baku" }.take(100)

        val rawDelta = newRawSak - existingRaw.quantity
        val rawMovement = if (rawDelta != 0L) {
            LocalStockMovementEntity(
                id = newValidId(),
                itemId = existingRaw.id,
                itemName = safeRawName,
                type = MovementType.OUT.name,
                delta = rawDelta,
                previousQty = existingRaw.quantity,
                newQty = newRawSak,
                note = "Diolah jadi bahan jadi (-$rawUsedKg kg)".take(250),
                createdAtMillis = now,
            )
        } else {
            null
        }

        if (targetExistingItem != null) {
            require(targetExistingItem.id != existingRaw.id) {
                "Bahan jadi tujuan harus berbeda dengan bahan baku."
            }
            val existingTarget = dao.getItemById(targetExistingItem.id)
                ?: throw IllegalStateException("Barang jadi tujuan tidak ditemukan.")
            val currentTargetKg = roundKgValue(existingTarget.quantity * safeSackWeight + existingTarget.extraKg)
            val newTargetTotalKg = roundKgValue(currentTargetKg + finishedAddedKg)
            val newTargetSak = kotlin.math.floor(newTargetTotalKg / safeSackWeight + 1e-9).toLong()
            val newTargetExtraKg = roundKgValue((newTargetTotalKg - newTargetSak * safeSackWeight).coerceAtLeast(0.0))
            val targetDelta = newTargetSak - existingTarget.quantity
            val targetMovement = if (targetDelta != 0L) {
                LocalStockMovementEntity(
                    id = newValidId(),
                    itemId = existingTarget.id,
                    itemName = existingTarget.name.trim().ifBlank { "Bahan Jadi" }.take(100),
                    type = MovementType.IN.name,
                    delta = targetDelta,
                    previousQty = existingTarget.quantity,
                    newQty = newTargetSak,
                    note = "Produksi dari $safeRawName (+$finishedAddedKg kg)".take(250),
                    createdAtMillis = now,
                )
            } else {
                null
            }

            dao.executeProductionTransaction(
                rawItemId = existingRaw.id,
                newRawSak = newRawSak,
                newRawExtraKg = newRawExtraKg,
                rawMovement = rawMovement,
                targetExistingItemId = existingTarget.id,
                newTargetSak = newTargetSak,
                newTargetExtraKg = newTargetExtraKg,
                newTargetEntity = null,
                targetMovement = targetMovement,
                updatedAtMillis = now,
            )
        } else {
            val cleanName = newTargetName.trim()
            val cleanSku = newTargetSku.trim()
            require(cleanName.length in 1..100) { "Nama bahan jadi wajib 1–100 karakter." }
            require(cleanSku.length <= 40) { "SKU maksimal 40 karakter." }
            require(newTargetMinStock in 0L..1_000_000L) { "Batas minimum stok tidak valid." }
            require(newTargetPrice in 0L..100_000_000_000L) { "Harga tidak valid." }

            val newTargetSak = kotlin.math.floor(finishedAddedKg.toDouble() / safeSackWeight + 1e-9).toLong()
            val newTargetExtraKg = roundKgValue((finishedAddedKg.toDouble() - newTargetSak * safeSackWeight).coerceAtLeast(0.0))
            val newTargetId = newValidId()
            val newTargetEntity = LocalStockItemEntity(
                id = newTargetId,
                name = cleanName,
                sku = cleanSku,
                quantity = newTargetSak,
                extraKg = newTargetExtraKg,
                minStock = newTargetMinStock,
                price = newTargetPrice,
                notes = "Bahan jadi dari $safeRawName".take(300),
                createdAtMillis = now,
                updatedAtMillis = now,
            )
            val targetMovement = if (newTargetSak > 0L) {
                LocalStockMovementEntity(
                    id = newValidId(),
                    itemId = newTargetId,
                    itemName = cleanName,
                    type = MovementType.IN.name,
                    delta = newTargetSak,
                    previousQty = 0L,
                    newQty = newTargetSak,
                    note = "Produksi bahan jadi dari $safeRawName (+$finishedAddedKg kg)".take(250),
                    createdAtMillis = now,
                )
            } else {
                null
            }

            dao.executeProductionTransaction(
                rawItemId = existingRaw.id,
                newRawSak = newRawSak,
                newRawExtraKg = newRawExtraKg,
                rawMovement = rawMovement,
                targetExistingItemId = null,
                newTargetSak = newTargetSak,
                newTargetExtraKg = newTargetExtraKg,
                newTargetEntity = newTargetEntity,
                targetMovement = targetMovement,
                updatedAtMillis = now,
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordSale(
        userId: String,
        item: StockItem,
        quantity: Long,
        unitPrice: Long,
        note: String,
        rawItems: List<StockItem>,
        sackWeightKg: Int,
    ): Result<Unit> = try {
        require(item.id.isNotBlank()) { "ID bahan jadi tidak valid." }
        require(quantity in 1L..10_000_000L) { "Jumlah penjualan harus 1 – 10.000.000 kg." }
        require(unitPrice in 0L..100_000_000_000L) { "Harga satuan tidak valid." }
        val totalPrice = Math.multiplyExact(quantity, unitPrice)
        val cleanNote = note.trim()
        require(cleanNote.length <= 250) { "Catatan penjualan maksimal 250 karakter." }

        val existing = dao.getItemById(item.id)
            ?: throw IllegalStateException("Bahan jadi tidak ditemukan.")
        val safeItemName = existing.name.trim().ifBlank { "Bahan Jadi" }.take(100)
        val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()

        val freshRawEntities = dao.getAllItemsOnce()
            .filter { !it.notes.contains("Bahan jadi", ignoreCase = true) && it.id != existing.id }
            .filter { it.quantity * safeSackWeight + it.extraKg > 0.0 }
        val totalRawKg = roundKgValue(freshRawEntities.sumOf { it.quantity * safeSackWeight + it.extraKg })
        val maxSellableKg = calculateFinishedStockKgLong(totalRawKg)
        require(totalRawKg > 0.0 && quantity <= maxSellableKg) {
            "Stok bahan jadi tidak mencukupi (tersedia $maxSellableKg kg dari ${formatKgForNote(totalRawKg)} kg bahan baku)."
        }

        val now = System.currentTimeMillis()
        val saleEntity = LocalSaleEntity(
            id = newValidId(),
            itemId = existing.id,
            itemName = safeItemName,
            quantity = quantity,
            unitPrice = unitPrice,
            totalPrice = totalPrice,
            note = cleanNote,
            createdAtMillis = now,
        )

        var remainingToDeductKg = calculateRawNeededKgForSale(quantity, totalRawKg)
        val updatedRawEntities = mutableListOf<LocalStockItemEntity>()
        val movementEntities = mutableListOf<LocalStockMovementEntity>()

        for (rawEntity in freshRawEntities) {
            if (remainingToDeductKg <= 1e-6) break
            val currentKg = rawEntity.quantity * safeSackWeight + rawEntity.extraKg
            val takeKg = roundKgValue(minOf(currentKg, remainingToDeductKg))
            val newTotalKg = roundKgValue((currentKg - takeKg).coerceAtLeast(0.0))
            val newSak = kotlin.math.floor(newTotalKg / safeSackWeight + 1e-9).toLong()
            val newExtraKg = roundKgValue((newTotalKg - newSak * safeSackWeight).coerceAtLeast(0.0))
            remainingToDeductKg = roundKgValue((remainingToDeductKg - takeKg).coerceAtLeast(0.0))

            updatedRawEntities.add(
                rawEntity.copy(
                    quantity = newSak,
                    extraKg = newExtraKg,
                    updatedAtMillis = now,
                )
            )

            val rawDelta = newSak - rawEntity.quantity
            val safeRawName = rawEntity.name.trim().ifBlank { "Bahan Baku" }.take(100)
            val formattedTakeKg = formatKgForNote(takeKg)
            val movNote = if (cleanNote.isNotBlank()) {
                "Penjualan $safeItemName ($quantity kg • $cleanNote) [-$formattedTakeKg kg bahan baku]".take(250)
            } else {
                "Penjualan $safeItemName ($quantity kg) [-$formattedTakeKg kg bahan baku]".take(250)
            }
            movementEntities.add(
                LocalStockMovementEntity(
                    id = newValidId(),
                    itemId = rawEntity.id,
                    itemName = safeRawName,
                    type = MovementType.OUT.name,
                    delta = rawDelta,
                    previousQty = rawEntity.quantity,
                    newQty = newSak,
                    note = movNote,
                    createdAtMillis = now,
                )
            )
        }

        dao.recordSaleWithRawDeductions(
            sale = saleEntity,
            updatedRawItems = updatedRawEntities,
            movements = movementEntities,
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordQuickSales(
        userId: String,
        item: StockItem,
        unitPrices: List<Long>,
        rawItems: List<StockItem>,
        sackWeightKg: Int,
    ): Result<Unit> = try {
        require(item.id.isNotBlank()) { "ID bahan jadi tidak valid." }
        require(unitPrices.isNotEmpty() && unitPrices.size <= 100) {
            "Jumlah transaksi harus antara 1 dan 100."
        }
        require(unitPrices.all { it in 1L..100_000_000_000L }) {
            "Harga transaksi harus lebih dari Rp 0."
        }

        val existing = dao.getItemById(item.id)
            ?: throw IllegalStateException("Bahan jadi tidak ditemukan.")
        val safeItemName = existing.name.trim().ifBlank { "Bahan Jadi" }.take(100)
        val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()

        val freshRawEntities = dao.getAllItemsOnce()
            .filter { !it.notes.contains("Bahan jadi", ignoreCase = true) && it.id != existing.id }
            .filter { it.quantity * safeSackWeight + it.extraKg > 0.0 }
        val totalRawKg = roundKgValue(freshRawEntities.sumOf { it.quantity * safeSackWeight + it.extraKg })
        val breakdowns = unitPrices.map { calculateQuickSaleBreakdown(it, existing.price) }
        val totalRawNeededKg = roundKgValue(breakdowns.sumOf { it.rawUsedKg })
        val totalFinishedKg = roundKgValue(breakdowns.sumOf { it.finishedKg })
        require(totalRawKg > 0.0 && totalRawNeededKg <= totalRawKg + 1e-6) {
            "Stok bahan baku tidak mencukupi (butuh ${formatKgForNote(totalRawNeededKg)} kg untuk ${formatKgForNote(totalFinishedKg)} kg bahan jadi; tersedia ${formatKgForNote(totalRawKg)} kg bahan baku)."
        }

        val now = System.currentTimeMillis()
        val rawEntitiesById = freshRawEntities.associateBy { it.id }.toMutableMap()
        val touchedRawIds = linkedSetOf<String>()
        val saleEntities = mutableListOf<LocalSaleEntity>()
        val movementEntities = mutableListOf<LocalStockMovementEntity>()
        var runningTotalRawKg = totalRawKg
        var rawIdx = 0

        breakdowns.forEachIndexed { idx, breakdown ->
            saleEntities.add(
                LocalSaleEntity(
                    id = newValidId(),
                    itemId = existing.id,
                    itemName = safeItemName,
                    quantity = breakdown.saleQuantity,
                    unitPrice = breakdown.saleUnitPrice,
                    totalPrice = breakdown.saleTotalPrice,
                    note = breakdown.saleNote,
                    createdAtMillis = now + idx,
                )
            )

            var remainingToDeductKg = roundKgValue(minOf(runningTotalRawKg, breakdown.rawUsedKg))
            while (remainingToDeductKg > 1e-6 && rawIdx < freshRawEntities.size) {
                val baseRaw = freshRawEntities[rawIdx]
                val curEntity = rawEntitiesById[baseRaw.id] ?: baseRaw
                val currentKg = roundKgValue(curEntity.quantity * safeSackWeight + curEntity.extraKg)
                if (currentKg <= 1e-6) {
                    rawIdx++
                    continue
                }
                val takeKg = roundKgValue(minOf(currentKg, remainingToDeductKg))
                val newTotalKg = roundKgValue((currentKg - takeKg).coerceAtLeast(0.0))
                val newSak = kotlin.math.floor(newTotalKg / safeSackWeight + 1e-9).toLong()
                val newExtraKg = roundKgValue((newTotalKg - newSak * safeSackWeight).coerceAtLeast(0.0))

                rawEntitiesById[curEntity.id] = curEntity.copy(
                    quantity = newSak,
                    extraKg = newExtraKg,
                    updatedAtMillis = now,
                )
                touchedRawIds.add(curEntity.id)
                remainingToDeductKg = roundKgValue((remainingToDeductKg - takeKg).coerceAtLeast(0.0))
                runningTotalRawKg = roundKgValue((runningTotalRawKg - takeKg).coerceAtLeast(0.0))

                val rawDelta = newSak - curEntity.quantity
                val safeRawName = curEntity.name.trim().ifBlank { "Bahan Baku" }.take(100)
                val formattedTakeKg = formatKgForNote(takeKg)
                val movNote = if (breakdown.saleNote.isNotBlank()) {
                    "Penjualan $safeItemName (${breakdown.saleQuantity} kg • ${breakdown.saleNote}) [-$formattedTakeKg kg bahan baku]".take(250)
                } else {
                    "Penjualan $safeItemName (${breakdown.saleQuantity} kg) [-$formattedTakeKg kg bahan baku]".take(250)
                }
                movementEntities.add(
                    LocalStockMovementEntity(
                        id = newValidId(),
                        itemId = curEntity.id,
                        itemName = safeRawName,
                        type = MovementType.OUT.name,
                        delta = rawDelta,
                        previousQty = curEntity.quantity,
                        newQty = newSak,
                        note = movNote,
                        createdAtMillis = now + idx,
                    )
                )

                if (newTotalKg <= 1e-6) {
                    rawIdx++
                }
            }
        }

        val updatedRawEntities = touchedRawIds.mapNotNull { rawEntitiesById[it] }
        dao.recordQuickSalesWithRawDeductions(
            sales = saleEntities,
            updatedRawItems = updatedRawEntities,
            movements = movementEntities,
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteItem(userId: String, itemId: String): Result<Unit> = try {
        require(itemId.isNotBlank()) { "ID barang tidak valid." }
        dao.deleteItemById(itemId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteMovement(userId: String, movementId: String): Result<Unit> = try {
        require(movementId.isNotBlank()) { "ID mutasi tidak valid." }
        dao.deleteMovementById(movementId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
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
    ): Result<Unit> = try {
        require(oldSale.id.isNotBlank()) { "ID penjualan tidak valid." }
        require(!newQuantityKg.isNaN() && !newQuantityKg.isInfinite() && newQuantityKg in 0.01..10_000_000.0) {
            "Jumlah penjualan harus antara 0,01 dan 10.000.000 kg."
        }
        require(newUnitPrice in 0L..100_000_000_000L) { "Harga satuan tidak valid." }
        require(newTotalPrice in 1L..100_000_000_000L) { "Total penjualan harus lebih dari Rp 0." }

        val existingSale = dao.getSaleById(oldSale.id)
            ?: throw IllegalStateException("Transaksi penjualan tidak ditemukan.")
        val payload = buildEditedSalePayload(
            finishedKg = newQuantityKg,
            unitPrice = newUnitPrice,
            totalPrice = newTotalPrice,
            manualNote = newManualNote,
        )
        val safeItemName = existingSale.itemName.trim().ifBlank { "Bahan Jadi" }.take(100)
        val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
        val oldFinishedKg = extractSaleFinishedKg(oldSale)
        val qtyChanged = kotlin.math.abs(payload.finishedKg - oldFinishedKg) > 1e-6
        val noteChanged = existingSale.note.trim() != payload.saleNote
        val now = System.currentTimeMillis()

        val updatedSaleEntity = existingSale.copy(
            quantity = payload.saleQuantity,
            unitPrice = payload.saleUnitPrice,
            totalPrice = payload.saleTotalPrice,
            note = payload.saleNote,
        )

        val updatedRawEntities = mutableListOf<LocalStockItemEntity>()
        val movementIdsToDelete = mutableListOf<String>()
        val newMovementEntities = mutableListOf<LocalStockMovementEntity>()

        if (qtyChanged || noteChanged) {
            val allLocalItems = dao.getAllItemsOnce()
            val allLocalMovements = dao.getAllMovementsOnce()
            val eligibleRawEntities = allLocalItems.filter {
                !it.notes.contains("Bahan jadi", ignoreCase = true) && it.id != existingSale.itemId
            }
            val eligibleRawItems = eligibleRawEntities.map { it.toStockItem() }
            val currentMovements = allLocalMovements.map { it.toStockMovement() }

            val plan = planSaleStockRestoration(
                sale = oldSale,
                rawItems = eligibleRawItems.ifEmpty { rawItems },
                movements = currentMovements.ifEmpty { movements },
                sackWeightKg = sackWeightKg,
            )
            movementIdsToDelete.addAll(plan.movementIdsToDelete)

            if (!qtyChanged) {
                val movById = currentMovements.associateBy { it.id }
                plan.movementIdsToDelete.forEachIndexed { idx, oldMovId ->
                    val oldMov = movById[oldMovId]
                    if (oldMov != null) {
                        val usedKg = extractMovementUsedKg(oldMov) ?: payload.rawUsedKg
                        val formattedUsedKg = formatKgForNote(usedKg)
                        val newMovNote = if (payload.saleNote.isNotBlank()) {
                            "Penjualan $safeItemName (${payload.saleQuantity} kg • ${payload.saleNote}) [-$formattedUsedKg kg bahan baku]".take(250)
                        } else {
                            "Penjualan $safeItemName (${payload.saleQuantity} kg) [-$formattedUsedKg kg bahan baku]".take(250)
                        }
                        newMovementEntities.add(
                            LocalStockMovementEntity(
                                id = newValidId(),
                                itemId = oldMov.itemId,
                                itemName = oldMov.itemName.trim().ifBlank { "Bahan Baku" }.take(100),
                                type = MovementType.OUT.name,
                                delta = oldMov.delta,
                                previousQty = oldMov.previousQty,
                                newQty = oldMov.newQty,
                                note = newMovNote,
                                createdAtMillis = existingSale.createdAtMillis + idx,
                            )
                        )
                    }
                }
            } else {
                val entityById = eligibleRawEntities.associateBy { it.id }
                val workingSacks = eligibleRawEntities.associate { it.id to it.quantity }.toMutableMap()
                val workingExtras = eligibleRawEntities.associate { it.id to roundKgValue(it.extraKg) }.toMutableMap()
                val touchedIds = linkedSetOf<String>()

                plan.stockUpdates.forEach { update ->
                    workingSacks[update.itemId] = update.newQuantitySak
                    workingExtras[update.itemId] = update.newExtraKg
                    touchedIds.add(update.itemId)
                }

                val totalAvailableRawKg = roundKgValue(
                    eligibleRawEntities.sumOf {
                        (workingSacks[it.id] ?: 0L) * safeSackWeight + (workingExtras[it.id] ?: 0.0)
                    }
                )
                require(totalAvailableRawKg >= payload.rawUsedKg - 1e-6) {
                    "Stok bahan baku tidak mencukupi (butuh ${formatKgForNote(payload.rawUsedKg)} kg, tersedia ${formatKgForNote(totalAvailableRawKg)} kg)."
                }

                var remainingToDeductKg = roundKgValue(minOf(totalAvailableRawKg, payload.rawUsedKg))
                var movIdx = 0
                for (rawEntity in eligibleRawEntities) {
                    if (remainingToDeductKg <= 1e-6) break
                    val curSak = workingSacks[rawEntity.id] ?: 0L
                    val curExtra = workingExtras[rawEntity.id] ?: 0.0
                    val currentKg = roundKgValue(curSak * safeSackWeight + curExtra)
                    if (currentKg <= 1e-6) continue

                    val takeKg = roundKgValue(minOf(currentKg, remainingToDeductKg))
                    val newTotalKg = roundKgValue((currentKg - takeKg).coerceAtLeast(0.0))
                    val newSak = kotlin.math.floor(newTotalKg / safeSackWeight + 1e-9).toLong()
                    val newExtraKg = roundKgValue((newTotalKg - newSak * safeSackWeight).coerceAtLeast(0.0))

                    workingSacks[rawEntity.id] = newSak
                    workingExtras[rawEntity.id] = newExtraKg
                    touchedIds.add(rawEntity.id)
                    remainingToDeductKg = roundKgValue((remainingToDeductKg - takeKg).coerceAtLeast(0.0))

                    val rawDelta = newSak - curSak
                    val safeRawName = rawEntity.name.trim().ifBlank { "Bahan Baku" }.take(100)
                    val formattedTakeKg = formatKgForNote(takeKg)
                    val movNote = if (payload.saleNote.isNotBlank()) {
                        "Penjualan $safeItemName (${payload.saleQuantity} kg • ${payload.saleNote}) [-$formattedTakeKg kg bahan baku]".take(250)
                    } else {
                        "Penjualan $safeItemName (${payload.saleQuantity} kg) [-$formattedTakeKg kg bahan baku]".take(250)
                    }
                    newMovementEntities.add(
                        LocalStockMovementEntity(
                            id = newValidId(),
                            itemId = rawEntity.id,
                            itemName = safeRawName,
                            type = MovementType.OUT.name,
                            delta = rawDelta,
                            previousQty = curSak,
                            newQty = newSak,
                            note = movNote,
                            createdAtMillis = existingSale.createdAtMillis + movIdx,
                        )
                    )
                    movIdx++
                }

                touchedIds.forEach { rawId ->
                    val orig = entityById[rawId] ?: return@forEach
                    val finalSak = workingSacks[rawId] ?: 0L
                    val finalExtra = workingExtras[rawId] ?: 0.0
                    if (orig.quantity != finalSak || kotlin.math.abs(orig.extraKg - finalExtra) > 1e-6) {
                        updatedRawEntities.add(
                            orig.copy(
                                quantity = finalSak,
                                extraKg = finalExtra,
                                updatedAtMillis = now,
                            )
                        )
                    }
                }
            }
        }

        dao.updateSaleWithRawAdjustments(
            updatedSale = updatedSaleEntity,
            updatedRawItems = updatedRawEntities,
            movementIdsToDelete = movementIdsToDelete,
            newMovements = newMovementEntities,
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteSale(
        userId: String,
        sale: SaleRecord,
        rawItems: List<StockItem>,
        movements: List<StockMovement>,
        sackWeightKg: Int,
    ): Result<Unit> = try {
        require(sale.id.isNotBlank()) { "ID penjualan tidak valid." }
        val freshItems = dao.getAllItemsOnce().map { it.toStockItem() }
        val freshMovements = dao.getAllMovementsOnce().map { it.toStockMovement() }
        val plan = planSaleStockRestoration(
            sale = sale,
            rawItems = freshItems.ifEmpty { rawItems },
            movements = freshMovements.ifEmpty { movements },
            sackWeightKg = sackWeightKg,
        )
        dao.deleteSaleAndRestoreStock(
            saleId = sale.id,
            stockUpdates = plan.stockUpdates,
            movementIdsToDelete = plan.movementIdsToDelete,
            updatedAtMillis = System.currentTimeMillis(),
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun updateRawRemainingStock(
        userId: String,
        rawItem: StockItem,
        remainingTotalKg: Double,
        sackWeightKg: Int,
        note: String,
    ): Result<Double> = try {
        require(rawItem.id.isNotBlank()) { "ID bahan baku tidak valid." }
        require(!rawItem.isFinishedGood) { "Hanya bahan baku yang dapat diinput sisa stoknya." }

        val existing = dao.getItemById(rawItem.id)
            ?: throw IllegalStateException("Bahan baku tidak ditemukan.")
        val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
        val currentTotalKg = roundKgValue(existing.quantity * safeSackWeight + existing.extraKg)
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

        val now = System.currentTimeMillis()
        val safeRawName = existing.name.trim().ifBlank { "Bahan Baku" }.take(100)
        val kgSuffix = " [-${formatKgForNote(plan.usedKg)} kg bahan baku]"
        val baseNote = note.trim().ifBlank { "Update sisa stok" }
        val movNote = "${baseNote.take((250 - kgSuffix.length).coerceAtLeast(0))}$kgSuffix"
        val rawDelta = plan.newQuantitySak - existing.quantity

        val updatedEntity = existing.copy(
            quantity = plan.newQuantitySak,
            extraKg = plan.newExtraKg,
            updatedAtMillis = now,
        )
        val movementEntity = LocalStockMovementEntity(
            id = newValidId(),
            itemId = existing.id,
            itemName = safeRawName,
            type = MovementType.OUT.name,
            delta = rawDelta,
            previousQty = existing.quantity,
            newQty = plan.newQuantitySak,
            note = movNote,
            createdAtMillis = now,
        )
        dao.updateRawRemainingStockWithMovement(updatedEntity, movementEntity)
        Result.success(plan.usedKg)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun resetRawRemainingStock(
        userId: String,
        rawItem: StockItem,
        movement: StockMovement,
        sackWeightKg: Int,
    ): Result<Double> = try {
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

        val existing = dao.getItemById(rawItem.id)
            ?: throw IllegalStateException("Bahan baku tidak ditemukan.")
        val safeSackWeight = sackWeightKg.coerceAtLeast(1).toDouble()
        val currentTotalKg = roundKgValue(existing.quantity * safeSackWeight + existing.extraKg)
        val plan = calculateRawRemainingResetPlan(
            currentTotalKg = currentTotalKg,
            usedKgToRestore = usedKg,
            sackWeightKg = sackWeightKg,
        )

        val updatedEntity = existing.copy(
            quantity = plan.newQuantitySak,
            extraKg = plan.newExtraKg,
            updatedAtMillis = System.currentTimeMillis(),
        )
        dao.resetRawRemainingStockWithMovement(updatedEntity, movement.id)
        Result.success(plan.restoredTotalKg)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordExpense(
        userId: String,
        title: String,
        amount: Long,
        note: String,
    ): Result<Unit> = try {
        val cleanTitle = title.trim()
        val cleanNote = note.trim()
        require(cleanTitle.length in 1..100) { "Nama pengeluaran wajib 1–100 karakter." }
        require(amount in 1L..100_000_000_000L) { "Nominal pengeluaran harus lebih dari Rp 0." }
        require(cleanNote.length <= 250) { "Keterangan pengeluaran maksimal 250 karakter." }

        dao.insertExpense(
            LocalExpenseEntity(
                id = newValidId(),
                title = cleanTitle,
                amount = amount,
                note = cleanNote,
                createdAtMillis = System.currentTimeMillis(),
            )
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun updateExpense(
        userId: String,
        oldExpense: ExpenseRecord,
        title: String,
        amount: Long,
        note: String,
    ): Result<Unit> = try {
        require(oldExpense.id.isNotBlank()) { "ID pengeluaran tidak valid." }
        val cleanTitle = title.trim()
        val cleanNote = note.trim()
        require(cleanTitle.length in 1..100) { "Nama pengeluaran wajib 1–100 karakter." }
        require(amount in 1L..100_000_000_000L) { "Nominal pengeluaran harus lebih dari Rp 0." }
        require(cleanNote.length <= 250) { "Keterangan pengeluaran maksimal 250 karakter." }

        val existing = dao.getExpenseById(oldExpense.id)
            ?: throw IllegalStateException("Catatan pengeluaran tidak ditemukan.")
        dao.updateExpense(
            existing.copy(
                title = cleanTitle,
                amount = amount,
                note = cleanNote,
            )
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteExpense(
        userId: String,
        expenseId: String,
    ): Result<Unit> = try {
        require(expenseId.isNotBlank()) { "ID pengeluaran tidak valid." }
        dao.deleteExpenseById(expenseId)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun clearTransactionsOutsideDay(
        userId: String,
        dayStartMillis: Long,
        nextDayStartMillis: Long,
        staleMovementIds: Set<String>,
        staleSaleIds: Set<String>,
        staleExpenseIds: Set<String>,
    ): Result<Int> = try {
        val deletedCount = dao.deleteTransactionsOutsideRange(dayStartMillis, nextDayStartMillis)
        Result.success(deletedCount)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun newValidId(): String = UUID.randomUUID().toString().replace("-", "")

    private fun LocalStockItemEntity.toStockItem(): StockItem = StockItem(
        id = id,
        userId = OFFLINE_USER_ID,
        name = name,
        sku = sku,
        quantity = quantity,
        extraKg = extraKg,
        minStock = minStock,
        price = price,
        notes = notes,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis)),
    )

    private fun LocalStockMovementEntity.toStockMovement(): StockMovement = StockMovement(
        id = id,
        userId = OFFLINE_USER_ID,
        itemId = itemId,
        itemName = itemName,
        type = type,
        delta = delta,
        previousQty = previousQty,
        newQty = newQty,
        note = note,
        createdAt = Timestamp(Date(createdAtMillis)),
    )

    private fun LocalSaleEntity.toSaleRecord(): SaleRecord = SaleRecord(
        id = id,
        userId = OFFLINE_USER_ID,
        itemId = itemId,
        itemName = itemName,
        quantity = quantity,
        unitPrice = unitPrice,
        totalPrice = totalPrice,
        note = note,
        createdAt = Timestamp(Date(createdAtMillis)),
    )

    private fun LocalExpenseEntity.toExpenseRecord(): ExpenseRecord = ExpenseRecord(
        id = id,
        userId = OFFLINE_USER_ID,
        title = title,
        amount = amount,
        note = note,
        createdAt = Timestamp(Date(createdAtMillis)),
    )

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

    companion object {
        const val OFFLINE_USER_ID = "local_offline"
    }
}
