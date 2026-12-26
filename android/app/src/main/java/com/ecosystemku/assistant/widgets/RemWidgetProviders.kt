package com.ecosystemku.assistant.widgets

import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetManager
import android.content.Context

class RemPlannerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        RemWidgetUpdater.refreshPlanner(context, appWidgetIds)
    }
}

class RemClockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        RemWidgetUpdater.refreshClock(context, appWidgetIds)
    }
}

class RemDockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        RemWidgetUpdater.refreshDock(context, appWidgetIds)
    }
}

class RemBalanceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        RemWidgetUpdater.refreshBalance(context, appWidgetIds)
    }
}

class RemRhythmWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        RemWidgetUpdater.refreshRhythm(context, appWidgetIds)
    }
}

class RemFocusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        RemWidgetUpdater.refreshFocus(context, appWidgetIds)
    }
}
