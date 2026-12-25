package com.qingyu.weather.data

import android.location.LocationManager

/**
 * 单个定位候选。抽出成纯数据类，避免单测依赖 Android Framework 的 Location。
 */
data class LocationCandidate(
    val latitude: Double,
    val longitude: Double,
    val timeMs: Long,
    val accuracyMeters: Float,
    val provider: String = ""
) {
    val hasValidCoordinate: Boolean
        get() = latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)

    val hasUsableAccuracy: Boolean
        get() = accuracyMeters.isFinite() && accuracyMeters > 0f
}

/**
 * 定位候选筛选：
 * - 上次位置只在 10 分钟内且精度不超过 2km 时参与择优；
 * - 综合「精度 + 时间衰减」评分（1 秒约等于 2 米误差），避免几公里精度的网络定位
 *   压过稍旧但更准的 GPS 定位；
 * - 精度差于 500m 时触发一次新定位，避免宁乡这类区县边界被粗定位带到隔壁区县；
 * - 新定位与旧定位合并后仍用同一套规则择优，全部失败才回退最近一次位置。
 */
object LocationSelector {
    const val MAX_LAST_KNOWN_AGE_MS = 10 * 60 * 1000L
    const val FUTURE_TOLERANCE_MS = 2 * 60 * 1000L
    const val GOOD_ACCURACY_METERS = 500f
    const val MAX_USABLE_ACCURACY_METERS = 2000f
    const val UNKNOWN_ACCURACY_METERS = 3000f

    private const val AGE_PENALTY_METERS_PER_SECOND = 2.0

    fun pickBest(
        candidates: List<LocationCandidate>,
        nowMs: Long,
        maxAgeMs: Long = MAX_LAST_KNOWN_AGE_MS,
        maxAccuracyMeters: Float = MAX_USABLE_ACCURACY_METERS
    ): LocationCandidate? {
        data class Scored(val candidate: LocationCandidate, val score: Double)

        return candidates.asSequence()
            .filter { it.hasValidCoordinate && it.hasUsableAccuracy }
            .mapNotNull { candidate ->
                val age = nowMs - candidate.timeMs
                if (age < -FUTURE_TOLERANCE_MS || age > maxAgeMs) return@mapNotNull null
                if (candidate.accuracyMeters > maxAccuracyMeters) return@mapNotNull null
                val ageSec = age.coerceAtLeast(0L) / 1000.0
                Scored(
                    candidate,
                    candidate.accuracyMeters + ageSec * AGE_PENALTY_METERS_PER_SECOND
                )
            }
            .minWithOrNull(
                compareBy<Scored> { it.score }
                    .thenByDescending { it.candidate.timeMs }
                    .thenBy { it.candidate.accuracyMeters }
            )
            ?.candidate
    }

    fun shouldRequestFresh(best: LocationCandidate?): Boolean =
        best == null || best.accuracyMeters > GOOD_ACCURACY_METERS

    /** 回退用：不限制精度与新鲜度，优先最近一次有效坐标。 */
    fun pickFallback(candidates: List<LocationCandidate>, nowMs: Long): LocationCandidate? =
        candidates.asSequence()
            .filter { it.hasValidCoordinate && it.timeMs <= nowMs + FUTURE_TOLERANCE_MS }
            .sortedWith(
                compareByDescending<LocationCandidate> { it.timeMs }
                    .thenBy { if (it.hasUsableAccuracy) it.accuracyMeters else Float.MAX_VALUE }
            )
            .firstOrNull()

    /** GPS 优先，其次网络；调用方会并行请求全部可用 provider。 */
    fun providerOrder(gpsEnabled: Boolean, networkEnabled: Boolean): List<String> = buildList {
        if (gpsEnabled) add(LocationManager.GPS_PROVIDER)
        if (networkEnabled) add(LocationManager.NETWORK_PROVIDER)
    }
}