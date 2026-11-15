package com.jude.budgeteer

import android.app.Application
import com.jude.budgeteer.di.AppContainer
import com.jude.budgeteer.work.BudgetNotifier

/** Application entry point; owns the [AppContainer] for the lifetime of the process. */
class BudgeteerApplication : Application() {

    /** Shared dependencies, read by ViewModel factories and workers. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Channels must exist before anything is posted; creating them again is a no-op.
        BudgetNotifier(this).createChannels()
        container.workScheduler.scheduleDailySync()
    }
}
