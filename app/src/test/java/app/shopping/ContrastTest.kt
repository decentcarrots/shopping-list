package app.shopping

import app.shopping.ui.theme.Contrast
import app.shopping.ui.theme.Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test fun blackOnWhiteIs21() {
        assertEquals(21.0, Contrast.ratio(0xFF000000, 0xFFFFFFFF), 0.01)
    }

    @Test fun sameColourIs1() {
        assertEquals(1.0, Contrast.ratio(0xFF777777, 0xFF777777), 0.0001)
    }

    @Test fun ratioIsSymmetric() {
        assertEquals(Contrast.ratio(0xFF0B1E3F, 0xFFFFFFFF), Contrast.ratio(0xFFFFFFFF, 0xFF0B1E3F), 1e-9)
    }

    @Test fun knownReferenceValue() {
        // #767676 on white is the classic 4.54:1 AA threshold colour.
        assertEquals(4.54, Contrast.ratio(0xFF767676, 0xFFFFFFFF), 0.01)
    }

    @Test fun everyPresetMeetsSevenToOne() {
        assertTrue(Palette.presets.isNotEmpty())
        Palette.presets.forEach {
            val r = Contrast.ratio(it.background, it.text)
            assertTrue("${it.name} is %.2f:1".format(r), r >= 7.0)
        }
    }

    @Test fun allEightSuggestedPresetsSurvive() {
        assertEquals(
            listOf("black_white", "black_amber", "black_mint", "navy_white", "green_cream",
                "white_black", "cream_brown", "charcoal_yellow"),
            Palette.presets.map { it.id },
        )
    }

    @Test fun defaultIsBlackWhite() {
        assertEquals(0xFF000000, Palette.default.background)
        assertEquals(0xFFFFFFFF, Palette.default.text)
    }

    @Test fun pinkOnWhiteIsRejected() {
        assertTrue(Contrast.ratio(0xFFFF80AB, 0xFFFFFFFF) < 7.0)
        assertTrue(0xFFFF80AB !in Palette.swatchesFor(0xFFFFFFFF))
    }

    @Test fun customSwatchesMeetFourPointFiveOnEveryPresetBackground() {
        Palette.presets.forEach { p ->
            val options = Palette.swatchesFor(p.background)
            assertTrue("no swatches for ${p.name}", options.isNotEmpty())
            options.forEach { assertTrue(Contrast.ratio(it, p.background) >= 4.5) }
            // And everything filtered out really fails.
            (Palette.swatches - options.toSet()).forEach { assertTrue(Contrast.ratio(it, p.background) < 4.5) }
        }
    }

    @Test fun swatchesRecomputeWithBackground() {
        val onBlack = Palette.swatchesFor(0xFF000000)
        val onWhite = Palette.swatchesFor(0xFFFFFFFF)
        assertTrue(0xFFFFFFFF in onBlack && 0xFFFFFFFF !in onWhite)
        assertTrue(0xFF000000 in onWhite && 0xFF000000 !in onBlack)
    }
}
