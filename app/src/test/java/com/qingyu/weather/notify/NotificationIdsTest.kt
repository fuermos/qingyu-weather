package com.qingyu.weather.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationIdsTest {

    private fun band(base: Int): IntRange = base..(base + NotificationIds.SLOT_MASK)

    private fun assertDisjoint(label: String, bands: List<Pair<String, IntRange>>) {
        for (i in bands.indices) {
            for (j in i + 1 until bands.size) {
                val (nameA, a) = bands[i]
                val (nameB, b) = bands[j]
                assertTrue(
                    "$label 区间重叠：$nameA=$a 与 $nameB=$b",
                    a.last < b.first || b.last < a.first
                )
            }
        }
    }

    private fun findLegacyValueWithSlot(prefix: String, target: Int): String {
        for (i in 0 until 200000) {
            val value = "$prefix$i"
            if ((value.hashCode() and 0x3FF) == target) return value
        }
        error("找不到旧槽位 $target")
    }

    @Test
    fun notificationBandsDoNotOverlap() {
        assertDisjoint(
            "通知 ID",
            listOf(
                "预警" to band(NotificationIds.ALERT_BASE),
                "降水" to band(NotificationIds.RAIN_BASE),
                "天气突变" to band(NotificationIds.CHANGE_BASE),
                "地震速报" to band(NotificationIds.QUAKE_BASE),
                "天气闹钟" to (NotificationIds.ALARM_ID..NotificationIds.ALARM_ID)
            )
        )
        assertTrue(NotificationIds.ALARM_ID > band(NotificationIds.QUAKE_BASE).last)
    }

    @Test
    fun requestCodeBandsDoNotOverlap() {
        assertDisjoint(
            "requestCode",
            listOf(
                "预警" to band(NotificationIds.ALERT_REQUEST_BASE),
                "降水" to band(NotificationIds.RAIN_REQUEST_BASE),
                "天气突变" to band(NotificationIds.CHANGE_REQUEST_BASE),
                "地震速报" to band(NotificationIds.QUAKE_REQUEST_BASE),
                "天气闹钟" to (NotificationIds.ALARM_REQUEST..NotificationIds.ALARM_REQUEST)
            )
        )
        assertTrue(NotificationIds.ALARM_REQUEST > band(NotificationIds.QUAKE_REQUEST_BASE).last)
    }

    @Test
    fun generatedIdsStayInOwnBandAndDoNotCollideAcrossChannels() {
        repeat(300) { i ->
            val cityId = "city-$i"
            val eventId = "event-$i"
            val alertKey = "alert-key-$i"

            assertTrue(NotificationIds.alert(alertKey) in band(NotificationIds.ALERT_BASE))
            assertTrue(NotificationIds.rain(cityId) in band(NotificationIds.RAIN_BASE))
            assertTrue(NotificationIds.change(cityId) in band(NotificationIds.CHANGE_BASE))
            assertTrue(NotificationIds.quake(eventId) in band(NotificationIds.QUAKE_BASE))
            assertNotEquals(NotificationIds.ALARM_ID, NotificationIds.rain(cityId))
            assertNotEquals(NotificationIds.ALARM_ID, NotificationIds.change(cityId))

            assertTrue(NotificationIds.alertRequest(alertKey) in band(NotificationIds.ALERT_REQUEST_BASE))
            assertTrue(NotificationIds.rainRequest(cityId) in band(NotificationIds.RAIN_REQUEST_BASE))
            assertTrue(NotificationIds.changeRequest(cityId) in band(NotificationIds.CHANGE_REQUEST_BASE))
            assertTrue(NotificationIds.quakeRequest(eventId) in band(NotificationIds.QUAKE_REQUEST_BASE))

            val requestCodes = listOf(
                NotificationIds.alertRequest(alertKey),
                NotificationIds.rainRequest(cityId),
                NotificationIds.changeRequest(cityId),
                NotificationIds.quakeRequest(eventId),
                NotificationIds.ALARM_REQUEST
            )
            assertEquals(5, requestCodes.toSet().size)
        }
    }

    @Test
    fun idsAreStableForSameInput() {
        assertEquals(NotificationIds.rain("ningxiang"), NotificationIds.rain("ningxiang"))
        assertEquals(NotificationIds.change("ningxiang"), NotificationIds.change("ningxiang"))
        assertEquals(NotificationIds.quake("evt-1"), NotificationIds.quake("evt-1"))
        assertEquals(NotificationIds.alertRequest("k"), NotificationIds.alertRequest("k"))
        assertEquals(NotificationIds.rainRequest("ningxiang"), NotificationIds.rainRequest("ningxiang"))
        assertEquals(NotificationIds.changeRequest("ningxiang"), NotificationIds.changeRequest("ningxiang"))
        assertEquals(NotificationIds.quakeRequest("evt-1"), NotificationIds.quakeRequest("evt-1"))
    }

    @Test
    fun legacyOverlapCasesAreSeparatedNow() {
        // 旧实现：降水 3000 + 槽位 900 = 3900，会与闹钟 3900 撞号。
        val rainAlarmCollision = findLegacyValueWithSlot("legacy-rain-alarm-", 900)
        assertEquals(3900, NotificationIds.legacyRain(rainAlarmCollision))
        assertNotEquals(NotificationIds.ALARM_ID, NotificationIds.rain(rainAlarmCollision))

        // 旧实现：降水槽位 700 与天气突变槽位 200 都等于 3700。
        val rainCity = findLegacyValueWithSlot("legacy-rain-change-", 700)
        val changeCity = findLegacyValueWithSlot("legacy-rain-change-", 200)
        assertEquals(3700, NotificationIds.legacyRain(rainCity))
        assertEquals(3700, NotificationIds.legacyChange(changeCity))
        assertNotEquals(NotificationIds.rain(rainCity), NotificationIds.change(changeCity))
        assertNotEquals(NotificationIds.rainRequest(rainCity), NotificationIds.changeRequest(changeCity))
    }

    @Test
    fun alertNotificationKeyUsesSharedAlertBand() {
        val id = AlertNotificationKey.notificationId("ningxiang|高温|橙色|2026-12-27")
        assertEquals(
            NotificationIds.alert("ningxiang|高温|橙色|2026-12-27"),
            id
        )
        assertTrue(id in band(NotificationIds.ALERT_BASE))
    }
}
