package com.jude.budgeteer

import android.app.Application
import com.jude.budgeteer.di.AppContainer

/** Application entry point; owns the [AppContainer] for the lifetime of the process. */
class BudgeteerApplication : Application() {

    /** Shared dependencies, read by ViewModel factories. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
