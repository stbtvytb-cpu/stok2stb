package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.LocalExpenseEntity
import com.example.data.LocalOfflineRepository
import com.example.data.LocalSaleEntity
import com.example.data.LocalStockItemEntity
import com.example.data.LocalStockMovementEntity
import com.example.data.MovementType
import com.example.data.SettingsStore
import com.example.data.StokKuDatabase
import com.example.data.ThemeMode
import com.example.ui.screens.CalendarDayKey
import com.example.ui.screens.dayKeyRangeMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `SettingsStore persists Fluent Design toggle independently per theme mode`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = SettingsStore(context)

    store.setThemeMode(ThemeMode.LIGHT)
    store.setFluentDesign(ThemeMode.LIGHT, true)
    store.setFluentDesign(ThemeMode.GRADIENT, true)
    store.setFluentDesign(ThemeMode.DARK, false)
    store.setFluentDesign(ThemeMode.IMAGE, false)

    assertTrue(store.settings.value.isFluentDesignActive)

    store.setThemeMode(ThemeMode.DARK)
    assertFalse(store.settings.value.isFluentDesignActive)

    store.setThemeMode(ThemeMode.GRADIENT)
    assertTrue(store.settings.value.isFluentDesignActive)

    val reloadedStore = SettingsStore(context)
    assertTrue(reloadedStore.settings.value.isFluentEnabledFor(ThemeMode.LIGHT))
    assertFalse(reloadedStore.settings.value.isFluentEnabledFor(ThemeMode.DARK))
    assertTrue(reloadedStore.settings.value.isFluentEnabledFor(ThemeMode.GRADIENT))
    assertFalse(reloadedStore.settings.value.isFluentEnabledFor(ThemeMode.IMAGE))
    assertTrue(reloadedStore.settings.value.isFluentDesignActive)
  }

  @Test
  fun `clearTransactionsOutsideDay deletes previous-day transactions while preserving stock items`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, StokKuDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val dao = db.localInventoryDao()
      val repository = LocalOfflineRepository(dao)

      val utc = TimeZone.getTimeZone("UTC")
      val day1Millis = Calendar.getInstance(utc).apply {
        clear()
        set(2026, Calendar.DECEMBER, 26, 22, 30, 0)
      }.timeInMillis
      val day2Key = CalendarDayKey(2026, Calendar.DECEMBER, 27)
      val (day2Start, day3Start) = dayKeyRangeMillis(day2Key, utc)
      val day2Millis = day2Start + 60_000L

      dao.insertItem(
        LocalStockItemEntity(
          id = "raw_beras",
          name = "Beras",
          sku = "BRS-01",
          quantity = 12L,
          extraKg = 7.5,
          minStock = 3L,
          price = 300_000L,
          notes = "",
          createdAtMillis = day1Millis,
          updatedAtMillis = day1Millis,
        )
      )
      dao.insertMovement(
        LocalStockMovementEntity(
          id = "mov_old",
          itemId = "raw_beras",
          itemName = "Beras",
          type = MovementType.OUT.name,
          delta = -2L,
          previousQty = 14L,
          newQty = 12L,
          note = "Input sisa stok [-50 kg bahan baku]",
          createdAtMillis = day1Millis,
        )
      )
      dao.insertMovement(
        LocalStockMovementEntity(
          id = "mov_today",
          itemId = "raw_beras",
          itemName = "Beras",
          type = MovementType.IN.name,
          delta = 1L,
          previousQty = 11L,
          newQty = 12L,
          note = "Restok pagi",
          createdAtMillis = day2Millis,
        )
      )
      dao.insertSale(
        LocalSaleEntity(
          id = "sale_old",
          itemId = "raw_beras",
          itemName = "Tepung",
          quantity = 5L,
          unitPrice = 18_000L,
          totalPrice = 90_000L,
          note = "",
          createdAtMillis = day1Millis,
        )
      )
      dao.insertExpense(
        LocalExpenseEntity(
          id = "exp_old",
          title = "Plastik",
          amount = 15_000L,
          note = "",
          createdAtMillis = day1Millis,
        )
      )

      val result = repository.clearTransactionsOutsideDay(
        userId = LocalOfflineRepository.OFFLINE_USER_ID,
        dayStartMillis = day2Start,
        nextDayStartMillis = day3Start,
      )

      assertTrue(result.isSuccess)
      assertEquals(3, result.getOrNull())

      val remainingItems = repository.observeItems(LocalOfflineRepository.OFFLINE_USER_ID).first()
      assertEquals(1, remainingItems.size)
      assertEquals(12L, remainingItems.first().quantity)
      assertEquals(7.5, remainingItems.first().extraKg, 1e-6)

      val remainingMovements = repository.observeMovements(LocalOfflineRepository.OFFLINE_USER_ID).first()
      assertEquals(listOf("mov_today"), remainingMovements.map { it.id })

      val remainingSales = repository.observeSales(LocalOfflineRepository.OFFLINE_USER_ID).first()
      assertTrue(remainingSales.isEmpty())

      val remainingExpenses = repository.observeExpenses(LocalOfflineRepository.OFFLINE_USER_ID).first()
      assertTrue(remainingExpenses.isEmpty())
    } finally {
      db.close()
    }
  }
}
