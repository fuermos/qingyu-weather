package com.qingyu.weather.notify

/**
 * 本地通知 ID 与 PendingIntent requestCode 的统一分段。
 *
 * 同一应用内用相同通知 ID 调用 NotificationManager.notify 会直接替换旧通知，
 * 因此预警、降水、天气突变、地震速报各占一段互不重叠的哈希槽位，闹钟单独固定一槽。
 * 槽位使用 hashCode 的低 20 位（约 105 万个），降低多城市同渠道撞号概率。
 * PendingIntent 的 requestCode 单独分段，避免 FLAG_UPDATE_CURRENT 把其他提醒的跳转 extra 覆盖。
 */
object NotificationIds {
    const val SLOT_MASK = 0xFFFFF
    const val BAND_SIZE = SLOT_MASK + 1

    // 通知 ID（每段 2,000,000 间隔，段内 1,048,576 个槽位）
    const val ALERT_BASE = 10_000_000
    const val RAIN_BASE = 12_000_000
    const val CHANGE_BASE = 14_000_000
    const val QUAKE_BASE = 16_000_000
    const val ALARM_ID = 18_000_000

    // PendingIntent requestCode（独立命名空间，避免与通知 ID 混淆）
    const val ALERT_REQUEST_BASE = 100_000_000
    const val RAIN_REQUEST_BASE = 102_000_000
    const val CHANGE_REQUEST_BASE = 104_000_000
    const val QUAKE_REQUEST_BASE = 106_000_000
    const val ALARM_REQUEST = 108_000_000

    private const val LEGACY_SLOT_MASK = 0x3FF

    private fun slot(value: String): Int = value.hashCode() and SLOT_MASK

    private fun legacySlot(value: String): Int = value.hashCode() and LEGACY_SLOT_MASK

    fun alert(key: String): Int = ALERT_BASE + slot(key)

    fun rain(cityId: String): Int = RAIN_BASE + slot(cityId)

    fun change(cityId: String): Int = CHANGE_BASE + slot(cityId)

    fun quake(eventId: String): Int = QUAKE_BASE + slot(eventId)

    fun alertRequest(key: String): Int = ALERT_REQUEST_BASE + slot(key)

    fun rainRequest(cityId: String): Int = RAIN_REQUEST_BASE + slot(cityId)

    fun changeRequest(cityId: String): Int = CHANGE_REQUEST_BASE + slot(cityId)

    fun quakeRequest(eventId: String): Int = QUAKE_REQUEST_BASE + slot(eventId)

    /** 旧版无城市 extra 的降水通知 ID，仅用于升级后清理遗留通知。 */
    fun legacyRain(cityId: String): Int = 3000 + legacySlot(cityId)

    /** 旧版无城市 extra 的天气突变通知 ID，仅用于升级后清理遗留通知。 */
    fun legacyChange(cityId: String): Int = 3500 + legacySlot(cityId)
}
