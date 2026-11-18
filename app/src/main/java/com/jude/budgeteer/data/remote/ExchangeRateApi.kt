package com.jude.budgeteer.data.remote

import com.jude.budgeteer.data.isSupportedCurrency
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path
import java.math.BigDecimal
import java.time.Instant

const val RATES_BASE_URL = "https://open.er-api.com/"

interface ExchangeRateApi {
    @GET("v6/latest/{base}")
    suspend fun latest(@Path("base") base: String): RatesResponse
}

// Fields are optional so an error response still parses and validate() can reject it.
@Serializable
data class RatesResponse(
    val result: String? = null,
    @SerialName("base_code") val baseCode: String? = null,
    @SerialName("time_last_update_unix") val lastUpdateUnix: Long? = null,
    @SerialName("time_next_update_unix") val nextUpdateUnix: Long? = null,
    val rates: Map<String, Double>? = null,
    @SerialName("error-type") val errorType: String? = null,
)

data class ValidRates(
    val baseCode: String,
    val providerUpdatedAt: Instant,
    val rates: Map<String, BigDecimal>,
)

class InvalidRatesException(message: String) : Exception(message)

private val MIN_RATE = BigDecimal("0.00000001")
private val MAX_RATE = BigDecimal("1000000000")

fun RatesResponse.validate(requestedBase: String): ValidRates {
    if (result != "success") throw InvalidRatesException("result=$result error=$errorType")
    if (baseCode != requestedBase) throw InvalidRatesException("base $baseCode, wanted $requestedBase")
    val last = lastUpdateUnix
    if (last == null || last <= 0) throw InvalidRatesException("missing update time")
    if (nextUpdateUnix == null || nextUpdateUnix < last) throw InvalidRatesException("bad next update time")

    val valid = mutableMapOf<String, BigDecimal>()
    for ((code, value) in rates.orEmpty()) {
        if (code == requestedBase || !isSupportedCurrency(code)) continue
        if (value.isNaN() || value.isInfinite()) continue
        // Converted straight away so all the maths afterwards is BigDecimal.
        val rate = value.toBigDecimal()
        if (rate < MIN_RATE || rate > MAX_RATE) continue
        valid[code] = rate
    }
    if (valid.isEmpty()) throw InvalidRatesException("no usable rates")

    return ValidRates(requestedBase, Instant.ofEpochSecond(last), valid)
}
