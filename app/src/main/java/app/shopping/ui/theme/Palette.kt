package app.shopping.ui.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Pure colour maths (ARGB longs) so it can be unit tested without Android. */
object Contrast {
    private fun channel(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    /** WCAG 2.x relative luminance. */
    fun luminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    /** WCAG contrast ratio, 1.0 to 21.0. */
    fun ratio(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    fun isDark(argb: Long): Boolean = luminance(argb) < 0.18
}

data class Preset(val id: String, val name: String, val background: Long, val text: Long)

object Palette {
    const val PRESET_MIN_CONTRAST = 7.0
    const val CUSTOM_MIN_CONTRAST = 4.5

    private val candidates = listOf(
        Preset("black_white", "Black / White", 0xFF000000, 0xFFFFFFFF),
        Preset("black_amber", "Black / Amber", 0xFF000000, 0xFFFFC107),
        Preset("black_mint", "Black / Mint", 0xFF000000, 0xFF9CF2C4),
        Preset("navy_white", "Navy / White", 0xFF0B1E3F, 0xFFFFFFFF),
        Preset("green_cream", "Dark green / Cream", 0xFF0E3B2C, 0xFFFFF6DC),
        Preset("white_black", "White / Black", 0xFFFFFFFF, 0xFF000000),
        Preset("cream_brown", "Cream / Dark brown", 0xFFFFF6DC, 0xFF3B2418),
        Preset("charcoal_yellow", "Charcoal / Yellow", 0xFF1E1E1E, 0xFFFFE34D),
    )

    /** Only presets that meet 7:1 are offered. */
    val presets: List<Preset> = candidates.filter { Contrast.ratio(it.background, it.text) >= PRESET_MIN_CONTRAST }

    val default: Preset = presets.first { it.id == "black_white" }

    /** Text-colour swatches for the custom option, before filtering. */
    val swatches: List<Long> = listOf(
        0xFFFFFFFF, 0xFFFFF6DC, 0xFFFFE34D, 0xFFFFC107, 0xFFFF9E80, 0xFF9CF2C4,
        0xFF80D8FF, 0xFFD1C4E9, 0xFF000000, 0xFF3B2418, 0xFF0B1E3F, 0xFF0E3B2C,
        0xFF8E1A3C, 0xFF5E35B1, 0xFF1565C0, 0xFF2E7D32,
    )

    /** Swatches readable (>= 4.5:1) on the given background. */
    fun swatchesFor(background: Long): List<Long> =
        swatches.filter { Contrast.ratio(it, background) >= CUSTOM_MIN_CONTRAST }

    fun byId(id: String?): Preset = presets.firstOrNull { it.id == id } ?: default
}
