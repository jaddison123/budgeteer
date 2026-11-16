package com.jude.budgeteer.data.repository

import com.jude.budgeteer.FakeExchangeRateApi
import com.jude.budgeteer.FakeRateDao
import com.jude.budgeteer.data.local.RateEntity
import com.jude.budgeteer.data.remote.RatesResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** When rates are downloaded, and that stored rates survive a failed download. */
class RateRepositoryTest {

    private val now = Instant.parse("2026-11-15T12:00:00Z")
    private val dao = FakeRateDao()
    private val api = FakeExchangeRateApi()
    private val repository = RateRepository(api, dao, clock = { now })

    private fun storeRate(fetchedAt: Instant) {
        dao.rows.value = listOf(
            RateEntity(
                baseCode = "GBP",
                currencyCode = "USD",
                date = LocalDate.of(2026, 11, 14),
                rate = BigDecimal("1.30"),
                providerUpdatedAt = Instant.parse("2026-11-14T00:02:00Z"),
                fetchedAt = fetchedAt,
            ),
        )
    }

    private val goodResponse = RatesResponse(
        result = "success",
        baseCode = "GBP",
        lastUpdateUnix = Instant.parse("2026-11-15T00:02:00Z").epochSecond,
        nextUpdateUnix = Instant.parse("2026-11-16T00:02:00Z").epochSecond,
        rates = mapOf("GBP" to JsonPrimitive(1), "USD" to JsonPrimitive(BigDecimal("1.32"))),
    )

    @Test
    fun `rates younger than 12 hours are not downloaded again`() = runTest {
        storeRate(fetchedAt = now - Duration.ofHours(11))
        assertNull(repository.refreshIfStale())
        assertEquals(0, api.calls)
    }

    @Test
    fun `rates 12 hours old are downloaded again`() = runTest {
        storeRate(fetchedAt = now - Duration.ofHours(12))
        api.response = goodResponse
        assertEquals(RefreshOutcome.UPDATED, repository.refreshIfStale())
        assertEquals(BigDecimal("1.32"), repository.observeRate("USD").first()?.rate)
    }

    @Test
    fun `refresh button downloads even when rates are fresh`() = runTest {
        storeRate(fetchedAt = now)
        api.response = goodResponse
        assertEquals(RefreshOutcome.UPDATED, repository.refresh())
        assertEquals(1, api.calls)
    }

    @Test
    fun `offline keeps the stored rate`() = runTest {
        storeRate(fetchedAt = now - Duration.ofDays(2))
        assertEquals(RefreshOutcome.OFFLINE, repository.refreshIfStale())
        assertEquals(BigDecimal("1.30"), repository.observeRate("USD").first()?.rate)
    }

    @Test
    fun `invalid response fails and keeps the stored rate`() = runTest {
        storeRate(fetchedAt = now - Duration.ofDays(2))
        api.response = goodResponse.copy(baseCode = "USD")
        assertEquals(RefreshOutcome.FAILED, repository.refresh())
        assertEquals(BigDecimal("1.30"), repository.observeRate("USD").first()?.rate)
    }
}
