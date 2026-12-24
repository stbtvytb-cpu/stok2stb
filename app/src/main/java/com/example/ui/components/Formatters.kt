package com.example.ui.components

import com.example.data.StockItem
import com.google.firebase.Timestamp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private val indonesianLocale = Locale("id", "ID")

fun formatRupiah(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(indonesianLocale)
    return "Rp ${formatter.format(amount)}"
}

fun formatCompactNumber(value: Long): String {
    val formatter = NumberFormat.getNumberInstance(indonesianLocale)
    return formatter.format(value)
}

fun roundKg(kg: Double): Double =
    if (kg.isNaN() || kg.isInfinite()) {
        0.0
    } else {
        BigDecimal.valueOf(kg).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

fun sanitizeDecimalKgInput(input: String): String {
    val trimmedLeading = input.trimStart()
    if (trimmedLeading.contains('/')) {
        val sb = StringBuilder()
        var hasSlash = false
        var hasSpace = false
        for (ch in trimmedLeading) {
            when {
                ch.isDigit() -> sb.append(ch)
                ch == ' ' && !hasSpace && !hasSlash && sb.isNotEmpty() -> {
                    hasSpace = true
                    sb.append(' ')
                }
                ch == '/' && !hasSlash && sb.any { it.isDigit() } && sb.lastOrNull()?.isDigit() == true -> {
                    hasSlash = true
                    sb.append('/')
                }
            }
        }
        return sb.toString()
    }

    val sb = StringBuilder()
    var hasSeparator = false
    var decimals = 0
    for (ch in trimmedLeading) {
        when {
            ch.isDigit() -> {
                if (!hasSeparator || decimals < 2) {
                    sb.append(ch)
                    if (hasSeparator) decimals++
                }
            }
            (ch == ',' || ch == '.') && !hasSeparator -> {
                hasSeparator = true
                sb.append(ch)
            }
        }
    }
    return sb.toString()
}

fun parseDecimalKgInput(text: String): Double? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return 0.0
    if (trimmed.contains('/')) {
        val slashParts = trimmed.split('/')
        if (slashParts.size != 2) return null
        val left = slashParts[0].trim()
        val denominator = slashParts[1].trim().toLongOrNull() ?: return null
        if (left.isEmpty() || denominator <= 0L) return null

        val leftParts = left.split(Regex("\\s+"))
        val value = when (leftParts.size) {
            1 -> {
                val numerator = leftParts[0].toLongOrNull() ?: return null
                numerator.toDouble() / denominator.toDouble()
            }
            2 -> {
                val whole = leftParts[0].toLongOrNull() ?: return null
                val numerator = leftParts[1].toLongOrNull() ?: return null
                whole.toDouble() + (numerator.toDouble() / denominator.toDouble())
            }
            else -> return null
        }
        if (value.isNaN() || value.isInfinite() || value < 0.0) return null
        return roundKg(value)
    }
    if (trimmed == "," || trimmed == ".") return null
    val normalized = trimmed.replace(',', '.')
    if (normalized.count { it == '.' } > 1) return null
    val withTrailingZero = if (normalized.endsWith('.')) "${normalized}0" else normalized
    val withLeadingZero = if (withTrailingZero.startsWith('.')) "0$withTrailingZero" else withTrailingZero
    val parsed = withLeadingZero.toDoubleOrNull() ?: return null
    if (parsed.isNaN() || parsed.isInfinite() || parsed < 0.0) return null
    return roundKg(parsed)
}

fun formatKgValue(kg: Double): String {
    val safeKg = roundKg(kg).coerceAtLeast(0.0)
    if (abs(safeKg - safeKg.roundToLong()) < 1e-6) {
        return formatCompactNumber(safeKg.roundToLong())
    }
    val symbols = DecimalFormatSymbols(indonesianLocale)
    val formatter = DecimalFormat("#,##0.##", symbols).apply {
        roundingMode = RoundingMode.HALF_UP
    }
    return formatter.format(safeKg)
}

fun formatKgDecimal(kg: Double): String = "${formatKgValue(kg)} kg"

fun formatTimestamp(timestamp: Timestamp?): String {
    val date = (timestamp ?: Timestamp.now()).toDate()
    val formatter = SimpleDateFormat("dd MMM yyyy, HH:mm", indonesianLocale)
    return formatter.format(date)
}

fun formatStockQuantity(quantity: Long, useSackUnit: Boolean): String {
    val num = formatCompactNumber(quantity)
    return if (useSackUnit) "$num sak" else num
}

fun formatStockDisplay(quantity: Long, extraKg: Double, useSackUnit: Boolean): String {
    val base = formatStockQuantity(quantity, useSackUnit)
    return if (extraKg > 1e-6) "$base + ${formatKgDecimal(extraKg)}" else base
}

fun formatTotalWeightKg(quantity: Long, sackWeightKg: Int, extraKg: Double = 0.0): String {
    val totalKg = roundKg(quantity * sackWeightKg.toDouble() + extraKg)
    return formatKgDecimal(totalKg)
}

fun formatStockHeaderTitle(items: List<StockItem>): String = when (items.size) {
    0 -> "Jumlah Stok Barang"
    1 -> "Jumlah Stok ${items.first().name}"
    2 -> "Jumlah Stok ${items[0].name} & ${items[1].name}"
    else -> "Jumlah Stok ${items[0].name}, ${items[1].name} (+${items.size - 2} lainnya)"
}
