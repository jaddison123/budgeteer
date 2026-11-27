package com.jude.budgeteer

import android.app.Application
import com.jude.budgeteer.di.AppContainer

class BudgeteerApplication : Application() {

    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
