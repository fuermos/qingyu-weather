package com.qingyu.weather.i18n

/** 应用语言。默认简体中文，首批额外支持 English；新增语言只需扩展语言包。 */
enum class AppLanguage(val id: String, val nativeName: String) {
    ZH("zh", "简体中文"),
    EN("en", "English");

    companion object {
        val DEFAULT_ID = ZH.id
        fun normalize(id: String?): String = if (id == EN.id) EN.id else DEFAULT_ID
        fun fromId(id: String?): AppLanguage = if (normalize(id) == EN.id) EN else ZH
    }
}