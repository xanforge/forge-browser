package com.xanforge.forgebrowser

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Home-screen widget: search, Status Saver, Downloads, Incognito. */
class ForgeWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context, manager: AppWidgetManager, ids: IntArray,
    ) {
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_forge)
            fun pending(action: String, request: Int): PendingIntent {
                val intent = Intent(context, MainActivity::class.java).apply {
                    this.action = action
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                return PendingIntent.getActivity(
                    context, request, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            views.setOnClickPendingIntent(
                R.id.widget_search, pending(ACTION_SEARCH, 1))
            views.setOnClickPendingIntent(
                R.id.widget_status, pending(ACTION_STATUS, 2))
            views.setOnClickPendingIntent(
                R.id.widget_downloads, pending(ACTION_DOWNLOADS, 3))
            views.setOnClickPendingIntent(
                R.id.widget_incognito, pending(ACTION_INCOGNITO, 4))
            views.setOnClickPendingIntent(
                R.id.widget_root, pending(ACTION_SEARCH, 5))
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        const val ACTION_SEARCH = "com.xanforge.forgebrowser.WIDGET_SEARCH"
        const val ACTION_STATUS = "com.xanforge.forgebrowser.WIDGET_STATUS"
        const val ACTION_DOWNLOADS = "com.xanforge.forgebrowser.WIDGET_DOWNLOADS"
        const val ACTION_INCOGNITO = "com.xanforge.forgebrowser.WIDGET_INCOGNITO"
    }
}
