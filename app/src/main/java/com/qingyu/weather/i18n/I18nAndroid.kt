package com.qingyu.weather.i18n

import android.content.Context
import android.widget.Toast

/** 统一的 Toast 出口：文案先翻译再展示。 */
fun localizedToast(context: Context, text: CharSequence, duration: Int): Toast {
    return Toast.makeText(context, I18n.tr(text.toString()), duration)
}