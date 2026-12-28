package com.qingyu.weather.i18n

import org.json.JSONObject

/**
 * English 语言包：
 * - 精确词条放在 resources/i18n/en.json，便于后续扩充其他语言；
 * - 中文动态句式在 dynamic 中用正则模板翻译，保留温度、时间、计数等运行时数值。
 */
object EnglishPack {

    private val exact: Map<String, String> by lazy { loadExact() }
    private val dynamic: List<Rule> by lazy { buildDynamic() }

    fun translate(text: String): String {
        exact[text]?.let { return it }
        for (rule in dynamic) {
            val match = rule.regex.matchEntire(text)
            if (match != null) return rule.render(match)
        }
        return fallback(text)
    }

    private fun loadExact(): Map<String, String> {
        return try {
            val stream = EnglishPack::class.java.classLoader
                ?.getResourceAsStream("i18n/en.json") ?: return emptyMap()
            val raw = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(raw)
            val map = HashMap<String, String>(json.length() * 2)
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = json.optString(key, "")
                if (key.isNotBlank() && value.isNotBlank()) map[key] = value
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private data class Rule(val regex: Regex, val render: (MatchResult) -> String)

    private fun r(pattern: String, render: (MatchResult) -> String): Rule =
        Rule(Regex(pattern), render)

    private fun digits(group: String): String = group.trim()

    /**
     * 动态句式翻译。只匹配整串，避免误伤城市名、用户名等用户数据。
     */
    private fun buildDynamic(): List<Rule> = listOf(
        // 需要优先匹配的完整句式（顺序在通用规则之前）
        r("""^天气更新失败：(.+)，已保留上次缓存$""") { "Weather update failed: ${I18n.tr(it.groupValues[1])}, showing cached data" },
        r("""^预计(.+)左右气温(.+?)约 ([\d.-]+)°C（(.+)°→(.+)°）$""") {
            val verb = when (it.groupValues[2]) {
                "下降" -> "drop"
                "上升" -> "rise"
                "升高" -> "rise"
                else -> "change"
            }
            "Around ${it.groupValues[1]}, temperature will $verb about ${it.groupValues[3]}°C (${it.groupValues[4]}°→${it.groupValues[5]}°)"
        },
        r("""^预计(.+)左右可能有(.+?)（概率约 (\d+)%）$""") {
            "Around ${it.groupValues[1]}, possible ${I18n.tr(it.groupValues[2])} (about ${it.groupValues[3]}% chance)"
        },
        r("""^(.+)级 · (.+)$""") { "Level ${it.groupValues[1]} · ${I18n.tr(it.groupValues[2])}" },
        r("""^(US AQI|AQI) (\d+) (.+)$""") { "${it.groupValues[1]} ${it.groupValues[2]} ${I18n.tr(it.groupValues[3])}" },
        r("""^☔ (.+) 降雨提醒$""") { "☔ Rain reminder for ${it.groupValues[1]}" },
        r("""^❄️ (.+) 降雪提醒$""") { "❄️ Snow reminder for ${it.groupValues[1]}" },
        r("""^☔ (.+)$""") { "☔ ${I18n.tr(it.groupValues[1])}" },
        r("""^🌐 地震速报（信息参考）· M(.+) · 距(.+)约 (\d+)km$""") {
            "🌐 Earthquake info (reference) · M${it.groupValues[1]} · ~${it.groupValues[3]} km from ${it.groupValues[2]}"
        },
        r("""^(.+)气象提醒，(.+)$""") { "Weather reminder for ${it.groupValues[1]}: ${I18n.tr(it.groupValues[2])}" },
        r("""^(.+)预警（数值参考）$""") { "${I18n.tr(it.groupValues[1])} alert (numeric reference)" },
        r("""^(.+)预警$""") { "${I18n.tr(it.groupValues[1])} alert" },
        r("""^未开启桌面计步同步$""") { "Desktop step sync is off" },
        r("""^已同步今日 (\d+) 步到桌面$""") { "Synced ${it.groupValues[1]} steps to desktop" },
        r("""^桌面接收失败（HTTP (\d+)），请确认电脑端组件已启动$""") { "Desktop returned HTTP ${it.groupValues[1]}; check that the widget is running" },
        r("""^连接桌面失败，请检查同一 Wi-Fi 与地址：(.+)$""") { "Cannot reach desktop; check Wi-Fi and address: ${it.groupValues[1]}" },
        r("""^无法访问计步传感器$""") { "Cannot access step sensor" },
        r("""^无法注册计步传感器，请检查身体活动权限$""") { "Cannot register step sensor; check physical activity permission" },
        r("""^未读取到计步数据（无计步传感器或系统未授权）$""") { "No step data received (no sensor or permission denied)" },

        // 温度 / 风力 / 空气质量等组合行
        r("""^\s*(\d+)级 · (.+) km/h$""") { " Wind force ${it.groupValues[1]} · ${it.groupValues[2]} km/h" },
        r("""^ · 体感 (.+)°$""") { " · Feels like ${it.groupValues[1]}°" },
        r("""^ · 体感 (.+)$""") { " · Feels like ${it.groupValues[1]}" },
        r("""^体感 ([\d.]+)°$""") { "Feels like ${it.groupValues[1]}°" },
        r("""^最高 ([\d.]+)°\s+最低 ([\d.]+)°$""") { "High ${it.groupValues[1]}°  Low ${it.groupValues[2]}°" },
        r("""^最高 ([\d.]+)° · 最低 ([\d.]+)°$""") { "High ${it.groupValues[1]}° · Low ${it.groupValues[2]}°" },
        r("""^最高 (.+)° · 最低 (.+)°$""") { "High ${it.groupValues[1]}° · Low ${it.groupValues[2]}°" },

        // 时间 / 缓存 / 更新
        r("""^(\d+) 分钟前$""") { "${it.groupValues[1]} min ago" },
        r("""^(\d+) 小时前$""") { "${it.groupValues[1]} h ago" },
        r("""^(\d+) 天前$""") { "${it.groupValues[1]} d ago" },
        r("""^(\d+)小时前$""") { "${it.groupValues[1]}h ago" },
        r("""^缓存 · (.+)$""") { "Cache · ${I18n.tr(it.groupValues[1])}" },
        r("""^缓存 · (\d+)小时前$""") { "Cache · ${it.groupValues[1]}h ago" },
        r("""^(.+) 更新$""") { "Updated ${it.groupValues[1]}" },
        r("""^(\d+):(\d+) 更新$""") { "Updated ${it.groupValues[1]}:${it.groupValues[2]}" },

        // 日历 / 农历 / 节日
        r("""^(\d+)月(\d+)日 (.+)$""") { "${monthEn(it.groupValues[1])} ${it.groupValues[2]} ${it.groupValues[3]}" },
        r("""^(\d+)/(\d+) (.+)$""") { "${monthShortEn(it.groupValues[1])}/${it.groupValues[2]} ${it.groupValues[3]}" },
        r("""^农历(闰?)(.+)月(.+)$""") { "Lunar ${if (it.groupValues[1].isNotEmpty()) "leap " else ""}${it.groupValues[2]}/${it.groupValues[3]}" },

        // 预警 / 天气提醒
        r("""^(.+)预警$""") { "${it.groupValues[1]} alert" },
        r("""^（(.+)预警）$""") { " (${it.groupValues[1]} alert)" },
        r("""^⚠️ (\d+) 条预警$""") { "⚠️ ${it.groupValues[1]} alerts" },
        r("""^(.+)气象提醒，$""") { "Weather reminder for ${it.groupValues[1]}, " },
        r("""^🔔? ?(.+) 天气突变提醒$""") { "🌡️ ${it.groupValues[1]} weather change alert" },
        r("""^☔ (.+) 降雨提醒$""") { "☔ Rain reminder for ${it.groupValues[1]}" },
        r("""^❄️ (.+) 降雪提醒$""") { "❄️ Snow reminder for ${it.groupValues[1]}" },
        r("""^⏰ 天气闹钟 · (.+)$""") { "⏰ Weather alarm · ${I18n.tr(it.groupValues[1])}" },

        // 骑摩托建议
        r("""^推荐 (\d+) 段骑摩托好时光$""") { "Recommended: ${it.groupValues[1]} great riding windows" },
        r("""^今天有 (\d+) 段骑摩托好时光$""") { "${it.groupValues[1]} good riding windows today" },
        r("""^推荐 (.+)–(.+) 骑摩托$""") { "Recommended motorcycle ride: ${it.groupValues[1]}–${it.groupValues[2]}" },
        r("""^今天日落已过，推荐明天再骑车$""") { "Sunset has passed; ride tomorrow" },
        r("""^今天日落已过，明天再骑车出发吧$""") { "Sunset has passed; plan your ride for tomorrow" },
        r("""^今天已于 (.+) 日落，明天日出时间 (.+)，建议在白天光线充足的时段骑摩托。$""") {
            "Sunset was at ${it.groupValues[1]} today; tomorrow's sunrise is ${it.groupValues[2]}. Ride in a daylight window."
        },
        r("""^(.+)，今天剩余时段不适合骑摩托，建议改乘其他交通方式。$""") {
            "${I18n.tr(it.groupValues[1])}. Motorcycle riding is not ideal for the rest of today; consider other transport."
        },

        // 散步建议
        r("""^日照 (\d+)小时(\d+)分$""") { "Daylight ${it.groupValues[1]}h ${it.groupValues[2]}m" },
        r("""^今日(.+?)，日落前 1 小时光线柔和，适合散步与拍照。$""") { "Today: ${I18n.tr(it.groupValues[1])}. The hour before sunset is soft and great for a walk or photos." },
        r("""^今天有 (\d+) 段散步好时光$""") { "${it.groupValues[1]} good walking windows today" },
        r("""^推荐 (\d+) 段散步好时光$""") { "Recommended: ${it.groupValues[1]} great walking windows" },
        r("""^推荐 (.+)–(.+) 散步$""") { "Recommended walk: ${it.groupValues[1]}–${it.groupValues[2]}" },
        r("""^今天已于 (.+) 日落，明天日出时间 (.+)，建议在白天合适时段散步。$""") {
            "Sunset was at ${it.groupValues[1]} today; tomorrow's sunrise is ${it.groupValues[2]}. Take a walk in a suitable daytime window."
        },
        r("""^降水(\d+)%$""") { "Rain ${it.groupValues[1]}%" },
        r("""^(.+)，今天剩余时段不太适合户外散步，建议改为室内活动。$""") {
            "${it.groupValues[1]}. Outdoor walking is not ideal for the rest of today; try indoor activities instead."
        },

        // 首页 / 城市 / 设置计数与版本
        r("""^(\d+) 个城市 · 首页左右滑动切换$""") { "${it.groupValues[1]} cities · Swipe left or right on Home" },
        r("""^我的城市 · (\d+)$""") { "My cities · ${it.groupValues[1]}" },
        r("""^搜索结果 · (\d+)$""") { "Search results · ${it.groupValues[1]}" },
        r("""^已保存 (\d+) 个城市$""") { "${it.groupValues[1]} cities saved" },
        r("""^搜到的天气…$""") { " weather…" },
        r("""^正在获取(.+)天气…$""") { "Fetching weather for ${it.groupValues[1]}…" },
        r("""^当前版本 v(.+)$""") { "Current version v${it.groupValues[1]}" },
        r("""^发现新版本 v(.+)$""") { "New version v${it.groupValues[1]}" },
        r("""^新版本 v(.+)$""") { "New version v${it.groupValues[1]}" },
        r("""^一键升级到 v(.+)$""") { "Update to v${it.groupValues[1]}" },
        r("""^立即安装 v(.+)$""") { "Install v${it.groupValues[1]} now" },
        r("""^正在下载安装包 (\d+)%$""") { "Downloading update ${it.groupValues[1]}%" },
        r("""^晴屿天气 v(.+) · 自用开源项目$""") { "Qingyu Weather v${it.groupValues[1]} · Open-source project" },
        r("""^更新来源：GitHub Release（(.+)）。无法访问 GitHub 时可稍后重试或到仓库手动下载。$""") {
            "Update source: GitHub Release (${it.groupValues[1]}). If GitHub is unreachable, retry later or download manually from the repository."
        },
        r("""^确定删除「(.+)」吗？该城市的本地天气缓存会一并清除；如果桌面组件单独绑定了该城市，需要重新配置。$""") {
            "Delete “${it.groupValues[1]}”? Its local weather cache will also be cleared; widgets bound to this city will need to be reconfigured."
        },
        r("""^首要污染物：(.+)$""") { "Primary pollutant: ${it.groupValues[1]}" },
        r("""^CPU (\d+) 核 · 刷新天气时同步读取，不常驻后台$""") { "CPU ${it.groupValues[1]} cores · Read during refresh, no background service" },
        r("""^(\d+)°C / 3 小时$""") { "${it.groupValues[1]}°C / 3 h" },
        r("""^\+(\d+)% / 3 小时$""") { "+${it.groupValues[1]}% / 3 h" },
        r("""^背景透明度（所有组件同步） · 当前 (.+)$""") { "Background opacity (all widgets) · ${I18n.tr(it.groupValues[1])}" },
        r("""^预览字号（所有组件同步） · 当前 (.+) (\d+)%（预览按安全比例示意）$""") {
            "Preview text size (all widgets) · ${I18n.tr(it.groupValues[1])} ${it.groupValues[2]}% (scaled preview)"
        },
        r("""^组件字号（全局） · 当前 (\d+)%，所有组件同步$""") { "Widget text size (global) · ${it.groupValues[1]}%, synced to all widgets" },
        r("""^组件字体：(.+)$""") { "Widget font: ${I18n.tr(it.groupValues[1])}" },
        r("""^组件配色：(.+)$""") { "Widget theme: ${I18n.tr(it.groupValues[1])}" },

        // 故障与升级反馈
        r("""^天气更新失败：(.+)$""") { "Weather update failed: ${I18n.tr(it.groupValues[1])}" },
        r("""^定位失败：(.+)$""") { "Location failed: ${I18n.tr(it.groupValues[1])}" },
        r("""^搜索失败：(.+)$""") { "Search failed: ${I18n.tr(it.groupValues[1])}" },
        r("""^导出备份失败：(.+)$""") { "Failed to export backup: ${I18n.tr(it.groupValues[1])}" },
        r("""^备份版本：v(.+)$""") { "Backup version: v${it.groupValues[1]}" },
        r("""^包含城市：(\d+) 个$""") { "Cities: ${it.groupValues[1]}" },
        r("""^导出时间：(.+)$""") { "Exported: ${it.groupValues[1]}" },
        r("""^检查更新失败：(.+)$""") { "Update check failed: ${I18n.tr(it.groupValues[1])}" },
        r("""^下载失败：(.+)$""") { "Download failed: ${I18n.tr(it.groupValues[1])}" },
        r("""^下载失败 HTTP (\d+)$""") { "Download failed (HTTP ${it.groupValues[1]})" },
        r("""^GitHub 返回 HTTP (\d+)$""") { "GitHub returned HTTP ${it.groupValues[1]}" },

        // 小组件状态行
        r("""^📱 内存 (\d+)% · 存储可用 (.+)$""") { "📱 RAM ${it.groupValues[1]}% · Free ${it.groupValues[2]}" },
        r("""^明天 (.+)°/(.+)°$""") { "Tomorrow ${it.groupValues[1]}°/${it.groupValues[2]}°" },
        r("""^明天 (.+)$""") { "Tomorrow: ${it.groupValues[1]}" },
        r("""^未来 3 小时降水概率最高 (\d+)%$""") { "Max rain chance in next 3 h: ${it.groupValues[1]}%" },
        r("""^共 (.+)$""") { "Total ${it.groupValues[1]}" },
        r("""^(\d+)时$""") { "${it.groupValues[1]}:00" },

        // 地震 / 语音
        r("""^USGS 测定：(.+) 发生 M(.+) 地震，距(.+) 约 (.+) 公里$""") {
            "USGS: M${it.groupValues[2]} earthquake at ${it.groupValues[1]}, about ${it.groupValues[4]} km from ${it.groupValues[3]}"
        },
        r("""^距离(.+)约 (\d+) 公里。信息仅供参考，请以官方发布为准。$""") {
            "About ${it.groupValues[2]} km from ${it.groupValues[1]}. For reference only; follow official sources."
        },
        r("""^Open-Meteo 数值参考：最低气温 (.+)°C，请注意防寒保暖。$""") {
            "Open-Meteo estimate: low of ${it.groupValues[1]}°C. Stay warm."
        },
        r("""^Open-Meteo 数值参考：最高气温 (.+)°C，请注意防暑降温。$""") {
            "Open-Meteo estimate: high of ${it.groupValues[1]}°C. Protect against heat."
        },
        r("""^Open-Meteo 数值参考：阵风/风速约 (.+) km/h，请注意高空坠物。$""") {
            "Open-Meteo estimate: gusts around ${it.groupValues[1]} km/h. Watch for falling objects."
        }
    )

    private fun monthEn(month: String): String = when (month.toIntOrNull()) {
        1 -> "Jan"; 2 -> "Feb"; 3 -> "Mar"; 4 -> "Apr"; 5 -> "May"; 6 -> "Jun"
        7 -> "Jul"; 8 -> "Aug"; 9 -> "Sep"; 10 -> "Oct"; 11 -> "Nov"; 12 -> "Dec"
        else -> month
    }

    private fun monthShortEn(month: String): String = monthEn(month)

    /**
     * 兜底：把以空格/圆点分隔的复合文案拆开逐段翻译，让「晴 · 5°/12°」这类未单独收录的拼接
     * 也能保持英文；仍不匹配的片段原样保留中文，避免空字符串。
     */
    private fun fallback(text: String): String {
        if (text.length > 120) return text
        val separators = listOf(" · ", " / ", "、", "，", ", ")
        for (sep in separators) {
            if (text.contains(sep)) {
                val parts = text.split(sep)
                if (parts.size in 2..6) {
                    val translated = parts.map { part ->
                        exact[part] ?: dynamic.firstNotNullOfOrNull { rule ->
                            rule.regex.matchEntire(part)?.let(rule.render)
                        } ?: part
                    }
                    if (translated != parts) return translated.joinToString(sep)
                }
            }
        }
        return text
    }
}