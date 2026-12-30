package com.qingyu.weather.data

enum class CityNameError {
    EMPTY,
    TOO_LONG
}

/** 已保存城市的显示名称规则：只影响展示名，不改城市 ID、坐标与组件绑定。 */
object CityDisplayName {
    const val MAX_LENGTH = 20

    private val whitespace = Regex("[\\s\\u3000]+")

    fun normalize(raw: String): String = raw.trim().replace(whitespace, " ")

    fun validate(raw: String): CityNameError? {
        val name = normalize(raw)
        return when {
            name.isEmpty() -> CityNameError.EMPTY
            name.codePointCount(0, name.length) > MAX_LENGTH -> CityNameError.TOO_LONG
            else -> null
        }
    }

    fun renamed(city: City, raw: String): City? {
        if (validate(raw) != null) return null
        val name = normalize(raw)
        return if (name == city.name) city else city.copy(name = name)
    }

    /** 重新选择同一城市时保留用户设置的显示名，其余字段按最新搜索结果更新。 */
    fun mergeForExisting(existing: City, incoming: City): City {
        if (existing.id != incoming.id) return incoming
        return incoming.copy(name = existing.name)
    }
}