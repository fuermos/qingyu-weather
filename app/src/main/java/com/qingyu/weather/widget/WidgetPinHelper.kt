package com.qingyu.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast

/**
 * 一键将小组件固定到桌面（Android 8.0+ 的 requestPinAppWidget）。
 * 部分国产桌面不支持该能力或会忽略请求，此时调用方需要给出手动添加的引导。
 */
object WidgetPinHelper {
    const val ACTION_WIDGET_PINNED = "com.qingyu.weather.action.WIDGET_PINNED"

    fun isSupported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return try {
            AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
        } catch (_: Exception) {
            false
        }
    }

    fun providerName(context: Context, kind: WidgetKind): ComponentName =
        ComponentName(context.packageName, WidgetUpdater.providerClass(kind).name)

    /**
     * 弹出系统「添加到桌面」确认框。返回 false 表示当前桌面不支持，或请求未被系统接受。
     * successCallback 会在组件真正固定成功后收到广播。
     */
    fun requestPin(context: Context, kind: WidgetKind): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = try {
            AppWidgetManager.getInstance(context)
        } catch (_: Exception) {
            return false
        }
        if (!manager.isRequestPinAppWidgetSupported) return false
        return try {
            val callbackIntent = Intent(context, WidgetPinReceiver::class.java).apply {
                action = ACTION_WIDGET_PINNED
                putExtra("kind", kind.name)
            }
            val callback = PendingIntent.getBroadcast(
                context,
                4000 + kind.ordinal,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            manager.requestPinAppWidget(providerName(context, kind), null, callback)
        } catch (_: Exception) {
            false
        }
    }
}

class WidgetPinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != WidgetPinHelper.ACTION_WIDGET_PINNED) return
        com.qingyu.weather.i18n.localizedToast(context, "小组件已添加到桌面；如未在第一屏，长按组件拖到第一屏即可", Toast.LENGTH_LONG).show()
    }
}