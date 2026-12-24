package com.qingyu.weather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFontSizeTest {
    @Test
    fun keepsOldIdsAndAddsLargerTiers() {
        assertEquals(WidgetFontSize.SMALL, WidgetFontSize.fromId("small"))
        assertEquals(WidgetFontSize.STANDARD, WidgetFontSize.fromId("standard"))
        assertEquals(WidgetFontSize.LARGE, WidgetFontSize.fromId("large"))
        assertEquals(WidgetFontSize.XLARGE, WidgetFontSize.fromId("xlarge"))
        assertEquals(WidgetFontSize.XXLARGE, WidgetFontSize.fromId("xxlarge"))
        assertEquals(WidgetFontSize.STANDARD, WidgetFontSize.fromId(null))
        assertEquals(WidgetFontSize.STANDARD, WidgetFontSize.fromId("unknown"))
        assertEquals(1.60f, WidgetFontSize.XXLARGE.scale, 0.0001f)
        assertEquals("160%", WidgetFontSize.XXLARGE.percentText)
    }

    @Test
    fun previewCapsTinyWidgetsButAllowsLargeWidgetsToGrow() {
        assertEquals(1.20f, WidgetFontSize.XXLARGE.previewScaleFor(WidgetKind.MINI), 0.0001f)
        assertEquals(1.20f, WidgetFontSize.XXLARGE.previewScaleFor(WidgetKind.COMPACT), 0.0001f)
        assertTrue(WidgetFontSize.XXLARGE.previewScaleFor(WidgetKind.FULL) >
            WidgetFontSize.XLARGE.previewScaleFor(WidgetKind.FULL))
        assertEquals(WidgetFontSize.SMALL.scale, WidgetFontSize.SMALL.previewScaleFor(WidgetKind.FULL), 0.0001f)
    }
}