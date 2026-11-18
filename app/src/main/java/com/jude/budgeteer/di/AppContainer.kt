package com.jude.budgeteer.di

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.jude.budgeteer.data.local.BudgeteerDatabase
import com.jude.budgeteer.data.remote.ExchangeRateApi
import com.jude.budgeteer.data.remote.RATES_BASE_URL
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.SettingsRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import com.jude.budgeteer.work.WorkScheduler
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

private val Context.dataStore by preferencesDataStore(name = "settings")

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database by lazy {
        Room.databaseBuilder(appContext, BudgeteerDatabase::class.java, "budgeteer.db").build()
    }

    private val api by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        val json = Json { ignoreUnknownKeys = true }
        Retrofit.Builder()
            .baseUrl(RATES_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ExchangeRateApi::class.java)
    }

    val rateRepository by lazy { RateRepository(api, database.rateDao()) }
    val settingsRepository by lazy { SettingsRepository(appContext.dataStore) }
    val transactionRepository by lazy { TransactionRepository(database.transactionDao()) }
    val workScheduler by lazy { WorkScheduler(appContext) }
}
