package com.qingyu.weather.data

import android.location.LocationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V112LogicTest {

    @Test
    fun locationSelectorPrefersAccuracyAndRecencyBalance() {
        val now = 10_000_000L
        val oldAccurate = LocationCandidate(28.25, 112.55, now - 4 * 60_000L, 45f, "gps")
        val newCoarse = LocationCandidate(28.20, 112.97, now - 5_000L, 800f, "network")
        val picked = LocationSelector.pickBest(listOf(oldAccurate, newCoarse), now)
        assertEquals(oldAccurate, picked)

        val freshGood = LocationCandidate(28.25, 112.55, now - 3_000L, 260f, "network")
        assertEquals(freshGood, LocationSelector.pickBest(listOf(oldAccurate, newCoarse, freshGood), now))
    }

    @Test
    fun locationSelectorRejectsStaleAndCoarseCandidates() {
        val now = 10_000_000L
        val stale = LocationCandidate(28.25, 112.55, now - 11 * 60_000L, 30f, "gps")
        val coarse = LocationCandidate(28.25, 112.55, now - 5_000L, 2500f, "network")
        val unknownAccuracy = LocationCandidate(28.25, 112.55, now - 5_000L, 0f, "passive")
        val future = LocationCandidate(28.25, 112.55, now + 5 * 60_000L, 20f, "gps")
        assertNull(LocationSelector.pickBest(listOf(stale, coarse, unknownAccuracy, future), now))
        assertTrue(LocationSelector.shouldRequestFresh(null))

        // 回退只要求坐标有效，优先最近位置。
        assertEquals(coarse, LocationSelector.pickFallback(listOf(stale, coarse), now))
        // 0,0 是无效占位坐标，不参与回退。
        val zero = LocationCandidate(0.0, 0.0, now, 10f, "network")
        assertEquals(stale, LocationSelector.pickFallback(listOf(zero, stale), now))
    }

    @Test
    fun locationSelectorRequestsFreshOnlyForPoorAccuracy() {
        val now = 10_000_000L
        val accurate = LocationCandidate(28.25, 112.55, now - 30_000L, 120f, "gps")
        val coarse = LocationCandidate(28.25, 112.55, now - 30_000L, 900f, "network")
        assertFalse(LocationSelector.shouldRequestFresh(accurate))
        assertTrue(LocationSelector.shouldRequestFresh(coarse))
        assertEquals(
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER),
            LocationSelector.providerOrder(true, true)
        )
        assertEquals(listOf(LocationManager.NETWORK_PROVIDER), LocationSelector.providerOrder(false, true))
        assertTrue(LocationSelector.providerOrder(false, false).isEmpty())
    }

    @Test
    fun deviceStatusFormatsCompactValues() {
        val status = DeviceStatus(
            memUsedMb = 4096,
            memTotalMb = 8192,
            storageFreeGb = 12.4,
            storageTotalGb = 128.0,
            cpuCores = 8
        )
        assertEquals(50, status.memPercent)
        assertEquals("📱 内存 50% · 存储可用 12G", status.widgetLine())
        assertEquals("50%", status.appMemoryValue())
        assertEquals("4.0G / 8.0G", status.appMemoryDetail())
        assertEquals("12G", status.appStorageValue())
        assertEquals("共 128G", status.appStorageDetail())
        assertEquals("5.2G", DeviceStatus.formatGb(5.24))
        assertEquals("0G", DeviceStatus.formatGb(0.0))
        assertNotNull(status.widgetLine())
    }

    @Test
    fun photonReverseKeepsCountyNameAndAddsTownDetail() {
        val raw = """
            {"features":[{"properties":{
              "city":"长沙市","county":"宁乡市","district":"玉潭街道","locality":"玉潭街道",
              "state":"湖南省","country":"中国"
            }}]}
        """.trimIndent()
        val place = PhotonReverse.parse(raw)
        assertNotNull(place)
        assertEquals("宁乡市", place!!.name)
        assertEquals("玉潭街道", place.detail)
        assertTrue(place.affiliation.contains("湖南省"))

        val cityOnly = PhotonReverse.parse(
            """{"features":[{"properties":{"city":"长沙市","district":"芙蓉区","state":"湖南省","country":"中国"}}]}"""
        )
        assertNotNull(cityOnly)
        assertEquals("长沙市", cityOnly!!.name)
        assertEquals("", cityOnly.detail)
    }
}