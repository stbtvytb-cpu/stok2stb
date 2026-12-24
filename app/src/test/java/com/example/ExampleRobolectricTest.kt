package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SettingsStore
import com.example.data.ThemeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
}
