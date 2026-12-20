package com.qingyu.weather.data

object LifeIndices {

    fun compute(data: WeatherData): List<LifeIndex> {
        val list = ArrayList<LifeIndex>(6)
        val current = data.current
        val today = data.today
        val temp = current.temp ?: today?.let { avg(it.high, it.low) }

        // 穿衣
        if (temp != null) {
            val (level, advice) = when {
                temp >= 30 -> "短袖短裤" to "天气炎热，建议穿透气短袖，注意防暑补水"
                temp >= 24 -> "短袖薄衫" to "体感偏热，短袖或薄长袖即可"
                temp >= 18 -> "长袖薄外套" to "早晚微凉，建议长袖搭配薄外套"
                temp >= 10 -> "外套毛衣" to "天气转凉，建议穿上毛衣或夹克"
                temp >= 0 -> "棉衣羽绒" to "气温较低，注意保暖，建议棉衣或薄羽绒"
                else -> "厚羽绒服" to "天气寒冷，务必穿厚羽绒服并做好头手保暖"
            }
            list.add(LifeIndex("🧥", "穿衣指数", level, advice))
        }

        // 洗车
        val rainSoon = data.hourly.take(24).any {
            WeatherCodes.isRainy(it.code) || WeatherCodes.isSnowy(it.code)
        } || (today?.precipProb ?: 0) >= 50 || WeatherCodes.isRainy(current.code)
        list.add(
            if (rainSoon) {
                LifeIndex("🚗", "洗车指数", "不宜", "未来 24 小时有降水，洗车后容易白洗")
            } else {
                LifeIndex("🚗", "洗车指数", "适宜", "未来 24 小时无明显降水，适合洗车")
            }
        )

        // 运动
        val badAir = (data.aqi?.aqi ?: 0) > 150
        val badWeather = WeatherCodes.isSevere(current.code) ||
            WeatherCodes.isThunder(current.code) ||
            WeatherCodes.isDusty(current.code) ||
            WeatherCodes.isHazy(current.code) ||
            WeatherCodes.isRainy(current.code) ||
            (temp != null && (temp >= 35 || temp <= -5))
        val sportLevel = when {
            badAir || badWeather -> "不宜"
            (data.aqi?.aqi ?: 0) > 100 -> "减少户外"
            else -> "适宜"
        }
        val sportAdvice = when (sportLevel) {
            "不宜" -> "天气或空气质量不佳，建议改为室内运动"
            "减少户外" -> "空气质量一般，敏感人群减少剧烈户外运动"
            else -> "天气不错，适合跑步、打球等户外运动"
        }
        list.add(LifeIndex("🏃", "运动指数", sportLevel, sportAdvice))

        // 紫外线
        current.uvIndex?.let { uv ->
            list.add(
                LifeIndex(
                    "🕶️", "紫外线", "${uv}级 · ${WeatherCodes.uvLevel(uv)}",
                    WeatherCodes.uvAdvice(uv)
                )
            )
        }

        // 晾晒
        val humid = (current.humidity ?: 0) >= 85
        val dryOk = !rainSoon && !humid
        list.add(
            if (dryOk) {
                LifeIndex("👕", "晾晒指数", "适宜", "天气干爽，衣物容易晾干")
            } else {
                LifeIndex("👕", "晾晒指数", "不太适宜", "湿度偏高或有降水，建议室内晾晒")
            }
        )

        // 感冒
        val diff = if (today?.high != null && today.low != null) today.high - today.low else 0
        val coldRisk = diff >= 10 || (today?.low ?: 99) <= 3 || (temp != null && temp < 5)
        list.add(
            if (coldRisk) {
                LifeIndex("🛡️", "感冒指数", "较易发", "昼夜温差大或气温偏低，注意及时增减衣物")
            } else {
                LifeIndex("🛡️", "感冒指数", "少发", "气温较平稳，感冒风险较低")
            }
        )

        return list
    }

    private fun avg(high: Int?, low: Int?): Double? {
        if (high == null || low == null) return null
        return (high + low) / 2.0
    }
}