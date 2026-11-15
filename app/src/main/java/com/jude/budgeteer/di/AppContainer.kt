package com.jude.budgeteer.di

import android.content.Context
import androidx.room.Room
import com.jude.budgeteer.data.local.BudgeteerDatabase
import com.jude.budgeteer.data.remote.ExchangeRateApi
import com.jude.budgeteer.data.repository.RateRepository
import com.jude.budgeteer.data.repository.TransactionRepository
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Manual dependency container, created once in [com.jude.budgeteer.BudgeteerApplication].
 * Holds the single instances of the database, API client and repositories so ViewModel
 * factories can share them. Everything is lazy so start-up does not open the database on
 * the main thread or build the HTTP client before it is needed.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** The currency totals are kept in. Fixed until Settings (milestone 4) makes it a choice. */
    val homeCurrency: String = DEFAULT_HOME_CURRENCY

    private val database: BudgeteerDatabase by lazy {
        Room.databaseBuilder(appContext, BudgeteerDatabase::class.java, "budgeteer.db").build()
    }

    private val exchangeRateApi: ExchangeRateApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        // The API adds fields over time; ignoring unknown ones keeps old app versions working.
        val json = Json { ignoreUnknownKeys = true }
        Retrofit.Builder()
            .baseUrl(ExchangeRateApi.BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ExchangeRateApi::class.java)
    }

    /** Expenses, read and written by the Transactions screens. */
    val transactionRepository: TransactionRepository by lazy {
        TransactionRepository(database.transactionDao(), homeCurrency)
    }

    /** Exchange rates, downloaded into Room and read from there. */
    val rateRepository: RateRepository by lazy {
        RateRepository(exchangeRateApi, database.rateDao())
    }

    private companion object {
        const val DEFAULT_HOME_CURRENCY = "GBP"
        const val TIMEOUT_SECONDS = 15L
    }
}
