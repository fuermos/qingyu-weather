package com.qingyu.weather.notify

import com.qingyu.weather.data.AlertItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AlertNotificationKeyTest {

    private fun alert(
        title: String = "高温（数值参考）",
        level: String = "橙色",
        pubTime: String = "2026-12-27"
    ) = AlertItem(
        title = title,
        type = "高温",
        level = level,
        detail = "注意防暑",
        pubTime = pubTime
    )

    @Test
    fun sameAlertInDifferentCitiesGetsDistinctKeysAndIds() {
        val a = alert()
        val changsha = AlertNotificationKey.key("changsha", a)
        val ningxiang = AlertNotificationKey.key("ningxiang", a)

        assertNotEquals(changsha, ningxiang)
        assertNotEquals(
            AlertNotificationKey.notificationId(changsha),
            AlertNotificationKey.notificationId(ningxiang)
        )
    }

    @Test
    fun sameCitySameAlertIsStableAcrossRefreshes() {
        val a = alert()
        assertEquals(
            AlertNotificationKey.key("ningxiang", a),
            AlertNotificationKey.key(" ningxiang ", a)
        )
        assertEquals(
            AlertNotificationKey.notificationId(AlertNotificationKey.key("ningxiang", a)),
            AlertNotificationKey.notificationId(AlertNotificationKey.key("ningxiang", alert()))
        )
    }

    @Test
    fun notificationIdStaysInAlertBand() {
        val id = AlertNotificationKey.notificationId(AlertNotificationKey.key("ningxiang", alert()))
        assertEquals(true, id in NotificationIds.ALERT_BASE..(NotificationIds.ALERT_BASE + NotificationIds.SLOT_MASK))
    }
}