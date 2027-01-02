package com.qingyu.weather.notify

import com.qingyu.weather.data.AlertItem

/** 预警通知去重键与通知 ID 的纯逻辑，供通知和单元测试共用。 */
object AlertNotificationKey {
    const val ID_BASE = NotificationIds.ALERT_BASE

    fun key(cityId: String, alert: AlertItem): String =
        "${cityId.trim()}|${alert.title}|${alert.level}|${alert.pubTime}"

    fun notificationId(key: String): Int = NotificationIds.alert(key)
}