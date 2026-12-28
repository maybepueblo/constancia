package com.constancia.app

import android.app.Application
import com.constancia.app.notification.MaintenanceScheduler
import com.constancia.app.notification.MidnightAlarm
import com.constancia.app.notification.ReminderNotifier
import com.constancia.app.notification.WeeklySummaryAlarm
import com.constancia.app.widget.WidgetSync
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ConstanciaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderNotifier.createChannels(this)
        MaintenanceScheduler.enqueue(this)
        MidnightAlarm.schedule(this)
        WeeklySummaryAlarm.schedule(this)
        WidgetSync.start(this)
    }
}
