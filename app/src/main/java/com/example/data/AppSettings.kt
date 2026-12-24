package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class ThemeMode(val label: String, val description: String) {
    LIGHT("Terang", "Tampilan cerah dan bersih"),
    DARK("Gelap", "Latar gelap nyaman di mata"),
    GRADIENT("Gradient", "Gradasi warna lembut & modern"),
    IMAGE("Gambar", "Latar gambar bawaan atau galeri"),
}

enum class GradientPreset(val label: String) {
    EMERALD_PINE("Zamrud"),
    OCEAN_INDIGO("Samudra"),
    WARM_SUNSET("Senja"),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val gradientPreset: GradientPreset = GradientPreset.EMERALD_PINE,
    val customBackgroundImagePath: String = "",
    val customBackgroundVersion: Long = 0L,
    val dynamicColor: Boolean = false,
    val defaultMinStock: Long = 5L,
    val showLowStockAlerts: Boolean = true,
    val confirmBeforeDelete: Boolean = true,
    val useSackUnit: Boolean = false,
    val sackWeightKg: Int = 25,
    val ownerName: String = "",
    val businessName: String = "",
    val businessRole: String = "Pemilik Usaha",
    val phoneNumber: String = "",
    val businessAddress: String = "",
    val fluentByTheme: Map<ThemeMode, Boolean> = ThemeMode.entries.associateWith { false },
) {
    fun isFluentEnabledFor(mode: ThemeMode): Boolean = fluentByTheme[mode] == true

    val isFluentDesignActive: Boolean
        get() = isFluentEnabledFor(themeMode)
}

class SettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun readSettings(): AppSettings {
        val rawTheme = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)
        val theme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.DARK
        val rawGradient = prefs.getString(KEY_GRADIENT_PRESET, GradientPreset.EMERALD_PINE.name)
        val gradientPreset = GradientPreset.entries.firstOrNull { it.name == rawGradient }
            ?: GradientPreset.EMERALD_PINE
        val savedImagePath = prefs.getString(KEY_CUSTOM_BG_PATH, "").orEmpty()
        val validImagePath = if (savedImagePath.isNotBlank() && File(savedImagePath).exists()) {
            savedImagePath
        } else {
            ""
        }
        return AppSettings(
            themeMode = theme,
            gradientPreset = gradientPreset,
            customBackgroundImagePath = validImagePath,
            customBackgroundVersion = prefs.getLong(KEY_CUSTOM_BG_VERSION, 0L),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
            defaultMinStock = prefs.getLong(KEY_DEFAULT_MIN_STOCK, 5L).coerceIn(0L, 1_000_000L),
            showLowStockAlerts = prefs.getBoolean(KEY_SHOW_LOW_STOCK_ALERTS, true),
            confirmBeforeDelete = prefs.getBoolean(KEY_CONFIRM_BEFORE_DELETE, true),
            useSackUnit = prefs.getBoolean(KEY_USE_SACK_UNIT, false),
            sackWeightKg = prefs.getInt(KEY_SACK_WEIGHT_KG, 25).coerceIn(1, 500),
            ownerName = prefs.getString(KEY_OWNER_NAME, "").orEmpty(),
            businessName = prefs.getString(KEY_BUSINESS_NAME, "").orEmpty(),
            businessRole = prefs.getString(KEY_BUSINESS_ROLE, "Pemilik Usaha").orEmpty()
                .ifBlank { "Pemilik Usaha" },
            phoneNumber = prefs.getString(KEY_PHONE_NUMBER, "").orEmpty(),
            businessAddress = prefs.getString(KEY_BUSINESS_ADDRESS, "").orEmpty(),
            fluentByTheme = ThemeMode.entries.associateWith { mode ->
                prefs.getBoolean(fluentKeyFor(mode), false)
            },
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setGradientPreset(preset: GradientPreset) {
        prefs.edit()
            .putString(KEY_GRADIENT_PRESET, preset.name)
            .putString(KEY_THEME_MODE, ThemeMode.GRADIENT.name)
            .apply()
        _settings.value = _settings.value.copy(
            themeMode = ThemeMode.GRADIENT,
            gradientPreset = preset,
        )
    }

    suspend fun saveCustomBackgroundImage(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val resolver = appContext.contentResolver
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            } ?: return@withContext false

            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                return@withContext false
            }

            val maxDimension = 1920
            var sampleSize = 1
            while (
                (boundsOptions.outWidth / sampleSize) > maxDimension ||
                (boundsOptions.outHeight / sampleSize) > maxDimension
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            val bitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext false

            val outFile = File(appContext.filesDir, CUSTOM_BG_FILE_NAME)
            val tempFile = File(appContext.filesDir, "$CUSTOM_BG_FILE_NAME.tmp")
            try {
                FileOutputStream(tempFile).use { out ->
                    val compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    if (!compressed) return@withContext false
                }
                if (outFile.exists()) {
                    outFile.delete()
                }
                if (!tempFile.renameTo(outFile)) {
                    tempFile.copyTo(outFile, overwrite = true)
                    tempFile.delete()
                }
            } finally {
                bitmap.recycle()
            }

            val version = System.currentTimeMillis()
            prefs.edit()
                .putString(KEY_CUSTOM_BG_PATH, outFile.absolutePath)
                .putLong(KEY_CUSTOM_BG_VERSION, version)
                .putString(KEY_THEME_MODE, ThemeMode.IMAGE.name)
                .apply()

            _settings.value = _settings.value.copy(
                themeMode = ThemeMode.IMAGE,
                customBackgroundImagePath = outFile.absolutePath,
                customBackgroundVersion = version,
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clearCustomBackgroundImage() {
        val outFile = File(appContext.filesDir, CUSTOM_BG_FILE_NAME)
        if (outFile.exists()) {
            outFile.delete()
        }
        prefs.edit()
            .remove(KEY_CUSTOM_BG_PATH)
            .remove(KEY_CUSTOM_BG_VERSION)
            .apply()
        _settings.value = _settings.value.copy(
            customBackgroundImagePath = "",
            customBackgroundVersion = 0L,
        )
    }

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _settings.value = _settings.value.copy(dynamicColor = enabled)
    }

    fun setFluentDesign(mode: ThemeMode, enabled: Boolean) {
        prefs.edit().putBoolean(fluentKeyFor(mode), enabled).apply()
        val updated = _settings.value.fluentByTheme.toMutableMap().apply {
            put(mode, enabled)
        }
        _settings.value = _settings.value.copy(fluentByTheme = updated)
    }

    fun setDefaultMinStock(value: Long) {
        val clamped = value.coerceIn(0L, 1_000_000L)
        prefs.edit().putLong(KEY_DEFAULT_MIN_STOCK, clamped).apply()
        _settings.value = _settings.value.copy(defaultMinStock = clamped)
    }

    fun setShowLowStockAlerts(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_LOW_STOCK_ALERTS, enabled).apply()
        _settings.value = _settings.value.copy(showLowStockAlerts = enabled)
    }

    fun setConfirmBeforeDelete(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONFIRM_BEFORE_DELETE, enabled).apply()
        _settings.value = _settings.value.copy(confirmBeforeDelete = enabled)
    }

    fun setUseSackUnit(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_SACK_UNIT, enabled).apply()
        _settings.value = _settings.value.copy(useSackUnit = enabled)
    }

    fun setSackWeightKg(weightKg: Int) {
        val clamped = weightKg.coerceIn(1, 500)
        prefs.edit().putInt(KEY_SACK_WEIGHT_KG, clamped).apply()
        _settings.value = _settings.value.copy(sackWeightKg = clamped)
    }

    fun updateProfile(
        ownerName: String,
        businessName: String,
        businessRole: String,
        phoneNumber: String,
        businessAddress: String,
    ) {
        val cleanOwner = ownerName.trim()
        val cleanBusiness = businessName.trim()
        val cleanRole = businessRole.trim().ifBlank { "Pemilik Usaha" }
        val cleanPhone = phoneNumber.trim()
        val cleanAddress = businessAddress.trim()
        prefs.edit()
            .putString(KEY_OWNER_NAME, cleanOwner)
            .putString(KEY_BUSINESS_NAME, cleanBusiness)
            .putString(KEY_BUSINESS_ROLE, cleanRole)
            .putString(KEY_PHONE_NUMBER, cleanPhone)
            .putString(KEY_BUSINESS_ADDRESS, cleanAddress)
            .apply()
        _settings.value = _settings.value.copy(
            ownerName = cleanOwner,
            businessName = cleanBusiness,
            businessRole = cleanRole,
            phoneNumber = cleanPhone,
            businessAddress = cleanAddress,
        )
    }

    private companion object {
        const val PREFS_NAME = "stokku_settings_prefs"
        const val CUSTOM_BG_FILE_NAME = "custom_theme_bg.jpg"
        const val KEY_THEME_MODE = "theme_mode_v3"
        const val KEY_GRADIENT_PRESET = "theme_gradient_preset"
        const val KEY_CUSTOM_BG_PATH = "theme_custom_bg_path"
        const val KEY_CUSTOM_BG_VERSION = "theme_custom_bg_version"
        const val KEY_DYNAMIC_COLOR = "dynamic_color"
        const val KEY_DEFAULT_MIN_STOCK = "default_min_stock"
        const val KEY_SHOW_LOW_STOCK_ALERTS = "show_low_stock_alerts"
        const val KEY_CONFIRM_BEFORE_DELETE = "confirm_before_delete"
        const val KEY_USE_SACK_UNIT = "use_sack_unit"
        const val KEY_SACK_WEIGHT_KG = "sack_weight_kg_v2"
        const val KEY_OWNER_NAME = "profile_owner_name"
        const val KEY_BUSINESS_NAME = "profile_business_name"
        const val KEY_BUSINESS_ROLE = "profile_business_role"
        const val KEY_PHONE_NUMBER = "profile_phone_number"
        const val KEY_BUSINESS_ADDRESS = "profile_business_address"
        const val KEY_FLUENT_PREFIX = "theme_fluent_design_"

        fun fluentKeyFor(mode: ThemeMode): String = "$KEY_FLUENT_PREFIX${mode.name}"
    }
}
