package com.jude.budgeteer.data.remote

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

class RatesResponseTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun parse(body: String): RatesResponse = json.decodeFromString(body)

    // Trimmed from a real response fetched on 15 November 2026.
    private val sample = """
        {"result":"success","provider":"https://www.exchangerate-api.com",
         "time_last_update_unix":1794700952,"time_next_update_unix":1794788542,
         "base_code":"GBP",
         "rates":{"GBP":1,"USD":1.322067,"JPY":204.913,"EUR":1.139528,"CLF":0.033233}}
    """.trimIndent()

    @Test
    fun `valid response keeps exact decimals and drops the base`() {
        val valid = parse(sample).validate("GBP")
        assertEquals(BigDecimal("1.322067"), valid.rates["USD"])
        assertEquals(BigDecimal("0.033233"), valid.rates["CLF"])
        assertFalse("GBP" in valid.rates)
        assertEquals(Instant.ofEpochSecond(1794700952), valid.providerUpdatedAt)
    }

    @Test
    fun `error result is rejected`() {
        val error = parse("""{"result":"error","error-type":"unsupported-code"}""")
        assertThrows(InvalidRatesException::class.java) { error.validate("GBP") }
    }

    @Test
    fun `response for a different base is rejected`() {
        assertThrows(InvalidRatesException::class.java) { parse(sample).validate("USD") }
    }

    @Test
    fun `missing timestamps are rejected`() {
        val body = """{"result":"success","base_code":"GBP","rates":{"USD":1.3}}"""
        assertThrows(InvalidRatesException::class.java) { parse(body).validate("GBP") }
    }

    @Test
    fun `bad individual rates are dropped`() {
        val body = """
            {"result":"success","base_code":"GBP",
             "time_last_update_unix":100,"time_next_update_unix":200,
             "rates":{"USD":1.3,"EUR":0,"JPY":-5,"SEK":1e300,"ABC":2.0,"usd":1.3}}
        """.trimIndent()
        val valid = parse(body).validate("GBP")
        assertEquals(setOf("USD"), valid.rates.keys)
    }

    @Test
    fun `a rate that is not a number rejects the whole response`() {
        for (bad in listOf("\"abc\"", "null", "true")) {
            val body = """{"result":"success","base_code":"GBP","rates":{"USD":$bad}}"""
            assertThrows(SerializationException::class.java) { parse(body) }
        }
    }

    @Test
    fun `response with no usable rates is rejected`() {
        val body = """
            {"result":"success","base_code":"GBP",
             "time_last_update_unix":100,"time_next_update_unix":200,"rates":{"ABC":2.0}}
        """.trimIndent()
        assertThrows(InvalidRatesException::class.java) { parse(body).validate("GBP") }
    }

    @Test
    fun `next update before last update is rejected`() {
        val body = """
            {"result":"success","base_code":"GBP",
             "time_last_update_unix":200,"time_next_update_unix":100,"rates":{"USD":1.3}}
        """.trimIndent()
        assertThrows(InvalidRatesException::class.java) { parse(body).validate("GBP") }
    }
}
