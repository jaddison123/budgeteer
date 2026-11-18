package com.jude.budgeteer

import android.app.Application
import com.jude.budgeteer.di.AppContainer
import com.jude.budgeteer.work.createNotificationChannel

class BudgeteerApplication : Application() {

    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createNotificationChannel(this)
        container.workScheduler.scheduleDailySync()
    }
}
