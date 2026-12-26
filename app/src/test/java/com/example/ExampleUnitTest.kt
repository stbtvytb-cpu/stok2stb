package com.example

import com.example.data.AppSettings
import com.example.data.ExpenseRecord
import com.example.data.MovementType
import com.example.data.SaleRecord
import com.example.data.StockItem
import com.example.data.StockMovement
import com.example.data.ThemeMode
import com.example.data.buildEditedSalePayload
import com.example.data.calculateFinishedStockKgExact
import com.example.data.calculateQuickSaleBreakdown
import com.example.data.calculateRawMaterialUsageToday
import com.example.data.calculateRawNeededKgForSale
import com.example.data.calculateRawRemainingResetPlan
import com.example.data.calculateRawRemainingStockPlan
import com.example.data.calculateRawTotalKg
import com.example.data.calculateSalesFinancialSummary
import com.example.data.extractSaleFinishedKg
import com.example.data.extractSaleManualNote
import com.example.data.findLatestManualRawRemainingMovement
import com.example.data.isManualRawRemainingMovement
import com.example.data.planSaleStockRestoration
import com.example.data.sortSalesOldestFirst
import com.example.ui.components.parseDecimalKgInput
import com.example.ui.components.sanitizeDecimalKgInput
import com.example.ui.screens.CalendarDayKey
import com.example.ui.screens.aggregateCalendarBuckets
import com.example.ui.screens.buildMonthGridCells
import com.example.ui.screens.calculateMillisUntilNextMidnight
import com.example.ui.screens.dayKeyRangeMillis
import com.example.ui.screens.filterExpensesForDay
import com.example.ui.screens.filterMovementsForDay
import com.example.ui.screens.filterSalesForDay
import com.example.ui.screens.formatMonthYearLabel
import com.example.ui.screens.isTimestampOnCalendarDay
import com.example.ui.screens.shiftMonth
import com.example.ui.screens.summarizeMonthBuckets
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

class ExampleUnitTest {
  @Test
  fun `planSaleStockRestoration restores single raw item and deletes matching movement`() {
    val t0 = Timestamp(Date(1_700_000_000_000L))
    val sale = SaleRecord(
      id = "sale_1",
      itemId = "fin_1",
      itemName = "Tepung",
      quantity = 10L,
      unitPrice = 20_000L,
      totalPrice = 200_000L,
      note = "Budi",
      createdAt = t0,
    )
    val rawItem = StockItem(
      id = "raw_1",
      name = "ckm",
      quantity = 9L,
      extraKg = 22.0, // 247 kg remaining after 8 kg deducted from 255 kg (10 sak + 5 kg)
    )
    val mov = StockMovement(
      id = "mov_1",
      itemId = "raw_1",
      itemName = "ckm",
      type = MovementType.OUT.name,
      delta = -1L,
      previousQty = 10L,
      newQty = 9L,
      note = "Penjualan Tepung (10 kg • Budi) [-8 kg bahan baku]",
      createdAt = t0,
    )

    val plan = planSaleStockRestoration(
      sale = sale,
      rawItems = listOf(rawItem),
      movements = listOf(mov),
      sackWeightKg = 25,
    )

    assertEquals(listOf("mov_1"), plan.movementIdsToDelete)
    assertEquals(1, plan.stockUpdates.size)
    assertEquals("raw_1", plan.stockUpdates[0].itemId)
    assertEquals(10L, plan.stockUpdates[0].newQuantitySak)
    assertEquals(5.0, plan.stockUpdates[0].newExtraKg, 1e-6)
  }

  @Test
  fun `planSaleStockRestoration restores split deduction across multiple raw items and ignores older sale`() {
    val olderTs = Timestamp(Date(1_700_000_000_000L))
    val targetTs = Timestamp(Date(1_700_000_300_000L))
    val sale = SaleRecord(
      id = "sale_2",
      itemId = "fin_1",
      itemName = "Tepung",
      quantity = 10L, // 8 kg raw needed
      note = "",
      createdAt = targetTs,
    )
    val raw1 = StockItem(id = "raw_1", name = "Bahan A", quantity = 0L, extraKg = 0.0)
    val raw2 = StockItem(id = "raw_2", name = "Bahan B", quantity = 1L, extraKg = 22.0)
    val olderMov = StockMovement(
      id = "mov_old",
      itemId = "raw_1",
      type = MovementType.OUT.name,
      note = "Penjualan Tepung (10 kg) [-8 kg bahan baku]",
      createdAt = olderTs,
    )
    val splitMov1 = StockMovement(
      id = "mov_s1",
      itemId = "raw_1",
      type = MovementType.OUT.name,
      note = "Penjualan Tepung (10 kg) [-5 kg bahan baku]",
      createdAt = targetTs,
    )
    val splitMov2 = StockMovement(
      id = "mov_s2",
      itemId = "raw_2",
      type = MovementType.OUT.name,
      note = "Penjualan Tepung (10 kg) [-3 kg bahan baku]",
      createdAt = targetTs,
    )

    val plan = planSaleStockRestoration(
      sale = sale,
      rawItems = listOf(raw1, raw2),
      movements = listOf(olderMov, splitMov1, splitMov2),
      sackWeightKg = 25,
    )

    assertEquals(listOf("mov_s1", "mov_s2"), plan.movementIdsToDelete)
    assertEquals(2, plan.stockUpdates.size)
    assertEquals(0L, plan.stockUpdates[0].newQuantitySak)
    assertEquals(5.0, plan.stockUpdates[0].newExtraKg, 1e-6)
    assertEquals(2L, plan.stockUpdates[1].newQuantitySak)
    assertEquals(0.0, plan.stockUpdates[1].newExtraKg, 1e-6)
  }

  @Test
  fun `planSaleStockRestoration falls back to restoring 0_8x raw kg when movement was already deleted`() {
    val sale = SaleRecord(
      id = "sale_3",
      itemId = "fin_1",
      itemName = "Tepung",
      quantity = 10L,
      createdAt = Timestamp(Date(1_700_000_000_000L)),
    )
    val raw1 = StockItem(id = "raw_1", name = "ckm", quantity = 9L, extraKg = 22.0)

    val plan = planSaleStockRestoration(
      sale = sale,
      rawItems = listOf(raw1),
      movements = emptyList(),
      sackWeightKg = 25,
    )

    assertEquals(emptyList<String>(), plan.movementIdsToDelete)
    assertEquals(1, plan.stockUpdates.size)
    assertEquals(10L, plan.stockUpdates[0].newQuantitySak)
    assertEquals(5.0, plan.stockUpdates[0].newExtraKg, 1e-6)
  }

  @Test
  fun `kg decimal and fraction input sanitization and parsing work for comma dot and fractions`() {
    assertEquals("2,5", sanitizeDecimalKgInput("2,5"))
    assertEquals("2.5", sanitizeDecimalKgInput("2.5"))
    assertEquals("2,58", sanitizeDecimalKgInput("2,5.89a"))
    assertEquals("1/2", sanitizeDecimalKgInput("1/2"))
    assertEquals("1 1/2", sanitizeDecimalKgInput("1 1/2"))

    assertEquals(0.0, parseDecimalKgInput("")!!, 1e-6)
    assertEquals(2.5, parseDecimalKgInput("2,5")!!, 1e-6)
    assertEquals(2.5, parseDecimalKgInput("2.5")!!, 1e-6)
    assertEquals(0.5, parseDecimalKgInput(",5")!!, 1e-6)
    assertEquals(0.5, parseDecimalKgInput(".5")!!, 1e-6)
    assertEquals(0.5, parseDecimalKgInput("1/2")!!, 1e-6)
    assertEquals(0.75, parseDecimalKgInput("3/4")!!, 1e-6)
    assertEquals(1.5, parseDecimalKgInput("1 1/2")!!, 1e-6)
    assertEquals(0.33, parseDecimalKgInput("1/3")!!, 1e-6)
    assertEquals(0.67, parseDecimalKgInput("2/3")!!, 1e-6)
    assertEquals(0.13, parseDecimalKgInput("1/8")!!, 1e-6)
    assertEquals(1.01, com.example.ui.components.roundKg(1.005), 1e-6)
    assertEquals(1.24, com.example.ui.components.roundKg(1.235), 1e-6)
    assertEquals(0.66, com.example.ui.components.roundKg(0.664), 1e-6)
    assertEquals("1,24", com.example.ui.components.formatKgValue(1.235))
    assertEquals(1.53, calculateFinishedStockKgExact(1.22), 1e-6)

    assertNull(parseDecimalKgInput(","))
    assertNull(parseDecimalKgInput("."))
    assertNull(parseDecimalKgInput("1/0"))
    assertNull(parseDecimalKgInput("1/"))
  }

  @Test
  fun `planSaleStockRestoration restores single quick-sale transaction accurately when multiple 1 kg sales exist`() {
    val t0 = Timestamp(Date(1_700_000_000_000L))
    val sale1 = SaleRecord(
      id = "qsale_1",
      itemId = "fin_1",
      itemName = "Tepung",
      quantity = 1L,
      unitPrice = 15_000L,
      totalPrice = 15_000L,
      note = "",
      createdAt = t0,
    )
    val raw1 = StockItem(id = "raw_1", name = "Beras", quantity = 0L, extraKg = 23.4)
    val mov1 = StockMovement(
      id = "qmov_1",
      itemId = "raw_1",
      type = MovementType.OUT.name,
      delta = 0L,
      previousQty = 0L,
      newQty = 0L,
      note = "Penjualan Tepung (1 kg) [-0,8 kg bahan baku]",
      createdAt = t0,
    )
    val mov2 = StockMovement(
      id = "qmov_2",
      itemId = "raw_1",
      type = MovementType.OUT.name,
      delta = 0L,
      previousQty = 0L,
      newQty = 0L,
      note = "Penjualan Tepung (1 kg) [-0,8 kg bahan baku]",
      createdAt = t0,
    )

    val plan = planSaleStockRestoration(
      sale = sale1,
      rawItems = listOf(raw1),
      movements = listOf(mov1, mov2),
      sackWeightKg = 25,
    )

    assertEquals(listOf("qmov_1"), plan.movementIdsToDelete)
    assertEquals(1, plan.stockUpdates.size)
    assertEquals(0L, plan.stockUpdates[0].newQuantitySak)
    assertEquals(24.2, plan.stockUpdates[0].newExtraKg, 1e-6)
  }

  @Test
  fun `calculateRawNeededKgForSale uses exact 0_8 ratio without integer rounding`() {
    assertEquals(0.8, calculateRawNeededKgForSale(1L, 25.0), 1e-6)
    assertEquals(1.6, calculateRawNeededKgForSale(2L, 25.0), 1e-6)
    assertEquals(1.2, calculateRawNeededKgForSale(1.5, 25.0), 1e-6)
    assertEquals(1.0, calculateRawNeededKgForSale(2L, 1.0), 1e-6)
  }

  @Test
  fun `calculateQuickSaleBreakdown computes exact whole fractional and zero-price ratios`() {
    val whole = calculateQuickSaleBreakdown(enteredAmount = 30_000L, itemUnitPrice = 15_000L)
    assertEquals(2.0, whole.finishedKg, 1e-6)
    assertEquals(1.6, whole.rawUsedKg, 1e-6)
    assertEquals(2L, whole.saleQuantity)
    assertEquals(15_000L, whole.saleUnitPrice)
    assertEquals(30_000L, whole.saleTotalPrice)
    assertEquals("", whole.saleNote)

    val fractional = calculateQuickSaleBreakdown(enteredAmount = 22_500L, itemUnitPrice = 15_000L)
    assertEquals(1.5, fractional.finishedKg, 1e-6)
    assertEquals(1.2, fractional.rawUsedKg, 1e-6)
    assertEquals(1L, fractional.saleQuantity)
    assertEquals(22_500L, fractional.saleUnitPrice)
    assertEquals(22_500L, fractional.saleTotalPrice)
    assertEquals("1,5 kg", fractional.saleNote)

    val zeroPrice = calculateQuickSaleBreakdown(enteredAmount = 12_000L, itemUnitPrice = 0L)
    assertEquals(1.0, zeroPrice.finishedKg, 1e-6)
    assertEquals(0.8, zeroPrice.rawUsedKg, 1e-6)
    assertEquals(1L, zeroPrice.saleQuantity)
    assertEquals(12_000L, zeroPrice.saleUnitPrice)
    assertEquals(12_000L, zeroPrice.saleTotalPrice)
    assertEquals("", zeroPrice.saleNote)
  }

  @Test
  fun `planSaleStockRestoration restores fractional quick-sale transaction accurately`() {
    val t0 = Timestamp(Date(1_700_000_000_000L))
    val sale = SaleRecord(
      id = "qsale_frac",
      itemId = "fin_1",
      itemName = "Tepung",
      quantity = 1L,
      unitPrice = 22_500L,
      totalPrice = 22_500L,
      note = "1,5 kg",
      createdAt = t0,
    )
    assertEquals(1.5, extractSaleFinishedKg(sale), 1e-6)

    val raw1 = StockItem(id = "raw_1", name = "Beras", quantity = 0L, extraKg = 23.8)
    val mov1 = StockMovement(
      id = "qmov_frac",
      itemId = "raw_1",
      type = MovementType.OUT.name,
      delta = 0L,
      previousQty = 0L,
      newQty = 0L,
      note = "Penjualan Tepung (1 kg • 1,5 kg) [-1,2 kg bahan baku]",
      createdAt = t0,
    )

    val plan = planSaleStockRestoration(
      sale = sale,
      rawItems = listOf(raw1),
      movements = listOf(mov1),
      sackWeightKg = 25,
    )

    assertEquals(listOf("qmov_frac"), plan.movementIdsToDelete)
    assertEquals(1, plan.stockUpdates.size)
    assertEquals(1L, plan.stockUpdates[0].newQuantitySak)
    assertEquals(0.0, plan.stockUpdates[0].newExtraKg, 1e-6)
  }

  @Test
  fun `buildEditedSalePayload and extractSaleManualNote preserve fractional kg totalPrice and manual note`() {
    val whole = buildEditedSalePayload(
      finishedKg = 3.0,
      unitPrice = 15_000L,
      totalPrice = 45_000L,
      manualNote = "Pak Budi",
    )
    assertEquals(3L, whole.saleQuantity)
    assertEquals(15_000L, whole.saleUnitPrice)
    assertEquals(45_000L, whole.saleTotalPrice)
    assertEquals("Pak Budi", whole.saleNote)
    assertEquals(2.4, whole.rawUsedKg, 1e-6)

    val fractional = buildEditedSalePayload(
      finishedKg = 1.5,
      unitPrice = 15_000L,
      totalPrice = 22_500L,
      manualNote = "Bu Siti",
    )
    assertEquals(1L, fractional.saleQuantity)
    assertEquals(22_500L, fractional.saleUnitPrice)
    assertEquals(22_500L, fractional.saleTotalPrice)
    assertEquals("1,5 kg • Bu Siti", fractional.saleNote)
    assertEquals(1.2, fractional.rawUsedKg, 1e-6)

    val customTotal = buildEditedSalePayload(
      finishedKg = 0.333,
      unitPrice = 15_000L,
      totalPrice = 5_000L,
      manualNote = "Ecer",
    )
    assertEquals(1L, customTotal.saleQuantity)
    assertEquals(5_000L, customTotal.saleUnitPrice)
    assertEquals(5_000L, customTotal.saleTotalPrice)
    assertEquals("0,33 kg • Ecer", customTotal.saleNote)

    val saleWithNote = SaleRecord(
      quantity = fractional.saleQuantity,
      unitPrice = fractional.saleUnitPrice,
      totalPrice = fractional.saleTotalPrice,
      note = fractional.saleNote,
    )
    assertEquals(1.5, extractSaleFinishedKg(saleWithNote), 1e-6)
    assertEquals("Bu Siti", extractSaleManualNote(saleWithNote))

    val saleWithoutNote = SaleRecord(quantity = 1L, unitPrice = 22_500L, totalPrice = 22_500L, note = "1,5 kg")
    assertEquals(1.5, extractSaleFinishedKg(saleWithoutNote), 1e-6)
    assertEquals("", extractSaleManualNote(saleWithoutNote))
  }

  @Test
  fun `sortSalesOldestFirst places earliest transactions first and pending timestamps last`() {
    val oldest = SaleRecord(id = "s1", createdAt = Timestamp(1_700_000_000L, 0))
    val middle = SaleRecord(id = "s2", createdAt = Timestamp(1_700_000_000L, 500))
    val newest = SaleRecord(id = "s3", createdAt = Timestamp(1_700_000_100L, 0))
    val pending = SaleRecord(id = "s4", createdAt = null)

    val sorted = sortSalesOldestFirst(listOf(pending, newest, middle, oldest))
    assertEquals(listOf("s1", "s2", "s3", "s4"), sorted.map { it.id })
  }

  @Test
  fun `calculateSalesFinancialSummary aggregates raw usage by name, expenses, and profit accurately`() {
    val raw1 = StockItem(id = "r1", name = "ckm", quantity = 4L, price = 250_000L) // Rp 10.000/kg at 25 kg/sak
    val raw2 = StockItem(id = "r2", name = "Beras B", quantity = 2L, price = 300_000L) // Rp 12.000/kg
    val fin = StockItem(id = "f1", name = "Tepung", notes = "Bahan jadi", price = 18_000L)

    val sales = listOf(
      SaleRecord(id = "s1", itemId = "f1", itemName = "Tepung", quantity = 10L, unitPrice = 18_000L, totalPrice = 180_000L),
      SaleRecord(id = "s2", itemId = "f1", itemName = "Tepung", quantity = 5L, unitPrice = 18_000L, totalPrice = 90_000L),
    )
    val movements = listOf(
      StockMovement(id = "m1", itemId = "r1", itemName = "ckm", type = MovementType.OUT.name, delta = 0L, note = "Penjualan Tepung (10 kg) [-8 kg bahan baku]"),
      StockMovement(id = "m2", itemId = "r2", itemName = "Beras B", type = MovementType.OUT.name, delta = 0L, note = "Penjualan Tepung (5 kg) [-4 kg bahan baku]"),
      StockMovement(id = "m3", itemId = "r1", itemName = "ckm", type = MovementType.IN.name, delta = 2L, note = "Restok"),
    )
    val expenses = listOf(
      ExpenseRecord(id = "e1", title = "Plastik", amount = 15_000L),
      ExpenseRecord(id = "e2", title = "Listrik", amount = 20_000L),
    )

    val summary = calculateSalesFinancialSummary(
      sales = sales,
      items = listOf(raw1, raw2, fin),
      movements = movements,
      expenses = expenses,
      sackWeightKg = 25,
    )

    assertEquals(270_000L, summary.totalRevenue)
    assertEquals(15.0, summary.totalSoldKg, 1e-6)
    assertEquals(2, summary.rawMaterialUsages.size)
    assertEquals("ckm", summary.rawMaterialUsages[0].itemName)
    assertEquals(8.0, summary.rawMaterialUsages[0].totalUsedKg, 1e-6)
    assertEquals(80_000L, summary.rawMaterialUsages[0].estimatedCostRupiah)
    assertEquals("Beras B", summary.rawMaterialUsages[1].itemName)
    assertEquals(4.0, summary.rawMaterialUsages[1].totalUsedKg, 1e-6)
    assertEquals(48_000L, summary.rawMaterialUsages[1].estimatedCostRupiah)

    assertEquals(12.0, summary.totalRawUsedKg, 1e-6)
    assertEquals(128_000L, summary.rawMaterialCostTotal)
    assertEquals(35_000L, summary.manualExpenseTotal)
    assertEquals(163_000L, summary.totalExpenses)
    assertEquals(107_000L, summary.profit)
  }

  @Test
  fun `calculateRawRemainingStockPlan computes used kg and updates raw usage today and sales summary`() {
    val plan = calculateRawRemainingStockPlan(
      currentTotalKg = 255.0, // 10 sak + 5 kg at 25 kg/sak
      remainingTotalKg = 237.255, // rounds HALF_UP to 237.26 kg
      sackWeightKg = 25,
    )
    assertEquals(17.74, plan.usedKg, 1e-6)
    assertEquals(9L, plan.newQuantitySak)
    assertEquals(12.26, plan.newExtraKg, 1e-6)

    val rawItem = StockItem(
      id = "r1",
      name = "ckm",
      quantity = plan.newQuantitySak,
      extraKg = plan.newExtraKg,
      price = 250_000L,
    )
    val movement = StockMovement(
      id = "m_rem",
      itemId = "r1",
      itemName = "ckm",
      type = MovementType.OUT.name,
      delta = plan.newQuantitySak - 10L,
      previousQty = 10L,
      newQty = plan.newQuantitySak,
      note = "Update sisa stok [-17,74 kg bahan baku]",
      createdAt = Timestamp.now(),
    )

    val todayUsage = calculateRawMaterialUsageToday(
      items = listOf(rawItem),
      movements = listOf(movement),
      sackWeightKg = 25,
    )
    assertEquals(1, todayUsage.size)
    assertEquals("ckm", todayUsage[0].itemName)
    assertEquals(17.74, todayUsage[0].totalUsedKg, 1e-6)
    assertEquals(0L, todayUsage[0].usedSacks)
    assertEquals(17.74, todayUsage[0].remainingKg, 1e-6)

    val salesSummary = calculateSalesFinancialSummary(
      sales = emptyList(),
      items = listOf(rawItem),
      movements = listOf(movement),
      expenses = emptyList(),
      sackWeightKg = 25,
    )
    assertEquals(17.74, salesSummary.totalRawUsedKg, 1e-6)
    assertEquals(177_400L, salesSummary.rawMaterialCostTotal)
  }

  @Test
  fun `findLatestManualRawRemainingMovement picks newest manual remaining movement and ignores sales`() {
    val t1 = Timestamp(Date(1_700_000_000_000L))
    val t2 = Timestamp(Date(1_700_000_060_000L))
    val t3 = Timestamp(Date(1_700_000_120_000L))
    val olderManual = StockMovement(
      id = "m1",
      itemId = "r1",
      type = MovementType.OUT.name,
      note = "Update sisa stok [-10 kg bahan baku]",
      createdAt = t1,
    )
    val newerManual = StockMovement(
      id = "m2",
      itemId = "r1",
      type = MovementType.OUT.name,
      note = "Cek sore [-17,74 kg bahan baku]",
      createdAt = t2,
    )
    val saleMov = StockMovement(
      id = "m3",
      itemId = "r1",
      type = MovementType.OUT.name,
      note = "Penjualan Tepung (10 kg) [-8 kg bahan baku]",
      createdAt = t3,
    )

    assertTrue(isManualRawRemainingMovement(olderManual))
    assertTrue(isManualRawRemainingMovement(newerManual))
    assertFalse(isManualRawRemainingMovement(saleMov))

    val latest = findLatestManualRawRemainingMovement(
      movements = listOf(olderManual, saleMov, newerManual),
      itemId = "r1",
    )
    assertEquals("m2", latest?.id)
  }

  @Test
  fun `calculateRawRemainingResetPlan restores stock back to original sak and extraKg`() {
    val resetPlan = calculateRawRemainingResetPlan(
      currentTotalKg = 232.26,
      usedKgToRestore = 17.74,
      sackWeightKg = 25,
    )
    assertEquals(250.0, resetPlan.restoredTotalKg, 1e-6)
    assertEquals(10L, resetPlan.newQuantitySak)
    assertEquals(0.0, resetPlan.newExtraKg, 1e-6)
  }

  @Test
  fun `AppSettings resolves Fluent Design System independently per applied theme`() {
    val settings = AppSettings(
      themeMode = ThemeMode.LIGHT,
      fluentByTheme = mapOf(
        ThemeMode.LIGHT to true,
        ThemeMode.DARK to false,
        ThemeMode.GRADIENT to true,
        ThemeMode.IMAGE to false,
      ),
    )

    assertTrue(settings.isFluentEnabledFor(ThemeMode.LIGHT))
    assertFalse(settings.isFluentEnabledFor(ThemeMode.DARK))
    assertTrue(settings.isFluentEnabledFor(ThemeMode.GRADIENT))
    assertFalse(settings.isFluentEnabledFor(ThemeMode.IMAGE))
    assertTrue(settings.isFluentDesignActive)

    assertFalse(settings.copy(themeMode = ThemeMode.DARK).isFluentDesignActive)
    assertTrue(settings.copy(themeMode = ThemeMode.GRADIENT).isFluentDesignActive)
    assertFalse(settings.copy(themeMode = ThemeMode.IMAGE).isFluentDesignActive)
  }

  @Test
  fun `buildMonthGridCells generates 42 aligned cells and shifts months accurately`() {
    val dec2026 = buildMonthGridCells(2026, Calendar.DECEMBER)
    assertEquals(42, dec2026.size)
    assertEquals(31, dec2026.count { it.inCurrentMonth })
    assertTrue(dec2026.first().isSunday)
    assertEquals("Desember 2026", formatMonthYearLabel(2026, Calendar.DECEMBER))

    val next = shiftMonth(2026, Calendar.DECEMBER, 1)
    assertEquals(2027 to Calendar.JANUARY, next)
    val prev = shiftMonth(2026, Calendar.JANUARY, -1)
    assertEquals(2025 to Calendar.DECEMBER, prev)
  }

  @Test
  fun `aggregateCalendarBuckets groups sales movements and expenses by day`() {
    val utc = TimeZone.getTimeZone("UTC")
    val cal = Calendar.getInstance(utc).apply {
      clear()
      set(2026, Calendar.DECEMBER, 26, 10, 30, 0)
    }
    val ts = Timestamp(cal.time)
    val buckets = aggregateCalendarBuckets(
      sales = listOf(SaleRecord(id = "s1", itemName = "Tepung", quantity = 5L, totalPrice = 100_000L, createdAt = ts)),
      movements = listOf(StockMovement(id = "m1", itemName = "Gandum", type = MovementType.IN.name, delta = 2L, createdAt = ts)),
      expenses = listOf(ExpenseRecord(id = "e1", title = "Listrik", amount = 50_000L, createdAt = ts)),
      useSackUnit = true,
      timeZone = utc,
    )

    val key = CalendarDayKey(2026, Calendar.DECEMBER, 26)
    val bucket = buckets[key]
    assertEquals(1, bucket?.salesCount)
    assertEquals(100_000L, bucket?.salesRevenue)
    assertEquals(1, bucket?.movementCount)
    assertEquals(1, bucket?.expenseCount)
    assertEquals(50_000L, bucket?.expenseTotal)
    assertEquals(3, bucket?.activities?.size)

    val summary = summarizeMonthBuckets(buckets, 2026, Calendar.DECEMBER)
    assertEquals(100_000L, summary.salesRevenue)
    assertEquals(50_000L, summary.expenseTotal)
    assertEquals(1, summary.movementCount)
  }

  @Test
  fun `daily rollover clears previous-day transactions while preserving remaining stock and calendar history`() {
    val utc = TimeZone.getTimeZone("UTC")
    val day1Cal = Calendar.getInstance(utc).apply {
      clear()
      set(2026, Calendar.DECEMBER, 26, 23, 45, 0)
    }
    val day2Cal = Calendar.getInstance(utc).apply {
      clear()
      set(2026, Calendar.DECEMBER, 27, 0, 5, 0)
    }
    val day1Ts = Timestamp(day1Cal.time)
    val day2Key = CalendarDayKey(2026, Calendar.DECEMBER, 27)
    val day1Key = CalendarDayKey(2026, Calendar.DECEMBER, 26)

    val remainingRawItem = StockItem(id = "r1", name = "Beras", quantity = 7L, extraKg = 12.5, price = 250_000L)
    val yesterdaySale = SaleRecord(
      id = "s_old",
      itemId = "f1",
      itemName = "Tepung",
      quantity = 10L,
      totalPrice = 180_000L,
      createdAt = day1Ts,
    )
    val pendingTodaySale = SaleRecord(
      id = "s_pending",
      itemId = "f1",
      itemName = "Tepung",
      quantity = 2L,
      totalPrice = 36_000L,
      createdAt = null,
    )
    val yesterdayMovement = StockMovement(
      id = "m_old",
      itemId = "r1",
      itemName = "Beras",
      type = MovementType.OUT.name,
      delta = 0L,
      note = "Penjualan Tepung (10 kg) [-8 kg bahan baku]",
      createdAt = day1Ts,
    )
    val yesterdayExpense = ExpenseRecord(
      id = "e_old",
      title = "Plastik",
      amount = 15_000L,
      createdAt = day1Ts,
    )

    // Day 2 starts: yesterday's records are excluded, optimistic null-timestamp writes are included
    assertTrue(isTimestampOnCalendarDay(day1Ts, day1Key, utc))
    assertFalse(isTimestampOnCalendarDay(day1Ts, day2Key, utc))
    assertTrue(isTimestampOnCalendarDay(null, day2Key, utc))

    val day2SalesOnlyOld = filterSalesForDay(listOf(yesterdaySale), day2Key, utc)
    val day2Movements = filterMovementsForDay(listOf(yesterdayMovement), day2Key, utc)
    val day2Expenses = filterExpensesForDay(listOf(yesterdayExpense), day2Key, utc)

    assertTrue(day2SalesOnlyOld.isEmpty())
    assertTrue(day2Movements.isEmpty())
    assertTrue(day2Expenses.isEmpty())
    assertEquals(listOf("s_pending"), filterSalesForDay(listOf(yesterdaySale, pendingTodaySale), day2Key, utc).map { it.id })

    val day2RawUsage = calculateRawMaterialUsageToday(
      items = listOf(remainingRawItem),
      movements = listOf(yesterdayMovement),
      sackWeightKg = 25,
      referenceCalendar = day2Cal,
    )
    assertTrue(day2RawUsage.isEmpty())

    val day2Summary = calculateSalesFinancialSummary(
      sales = day2SalesOnlyOld,
      items = listOf(remainingRawItem),
      movements = day2Movements,
      expenses = day2Expenses,
      sackWeightKg = 25,
    )
    assertEquals(0L, day2Summary.totalRevenue)
    assertEquals(0L, day2Summary.totalExpenses)
    assertEquals(0L, day2Summary.profit)

    // Remaining stock stays completely untouched (7 sak * 25 kg + 12.5 kg = 187.5 kg)
    assertEquals(187.5, calculateRawTotalKg(listOf(remainingRawItem), sackWeightKg = 25), 1e-6)

    // Calendar history for day 1 remains intact
    val buckets = aggregateCalendarBuckets(
      sales = listOf(yesterdaySale),
      movements = listOf(yesterdayMovement),
      expenses = listOf(yesterdayExpense),
      useSackUnit = true,
      timeZone = utc,
    )
    assertEquals(180_000L, buckets[day1Key]?.salesRevenue)
    assertEquals(15_000L, buckets[day1Key]?.expenseTotal)

    // 23:45:00 UTC -> 15 minutes (900_000 ms) until midnight
    assertEquals(900_000L, calculateMillisUntilNextMidnight(day1Cal.timeInMillis, utc))

    val (day2Start, day3Start) = dayKeyRangeMillis(day2Key, utc)
    assertEquals(86_400_000L, day3Start - day2Start)
    assertTrue(day1Cal.timeInMillis < day2Start)
    assertTrue(day2Cal.timeInMillis in day2Start until day3Start)
  }
}
