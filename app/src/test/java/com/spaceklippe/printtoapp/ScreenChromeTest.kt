package com.spaceklippe.printtoapp

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenChromeTest {

    @Test
    fun phoneWidthKeepsTheBasePadding() {
        assertEquals(48, ScreenChrome.sidePaddingPx(screenWidthPx = 1080, maxContentPx = 1000, basePx = 48))
    }

    @Test
    fun wideScreenCentresContentAtTheMaximumWidth() {
        assertEquals(700, ScreenChrome.sidePaddingPx(screenWidthPx = 2400, maxContentPx = 1000, basePx = 48))
    }
}
