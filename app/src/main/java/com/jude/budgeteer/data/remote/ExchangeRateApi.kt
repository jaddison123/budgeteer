package com.jude.budgeteer.data.remote

import com.jude.budgeteer.data.isSupportedCurrency
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.http.GET
import retrofit2.http.Path
import java.math.BigDecimal
import java.time.Instant

/** The open.er-api.com endpoint: latest rates for one base currency. No key needed. */
interface ExchangeRateApi {
    /** Latest rates where one unit of [base] buys `rates[code]` units of each currency. */
    @GET("v6/latest/{base}")
    suspend fun latest(@Path("base") base: String): RatesResponse

    companion object {
        /** HTTPS only; cleartext is never used. */
        const val BASE_URL = "https://open.er-api.com/"
    }
}

/**
 * Raw response body. Every field is optional so a malformed body still deserialises and
 * is then rejected by [validate] with a clear reason, instead of failing somewhere deeper.
 * Rates are kept as [JsonElement] so they can be read as exact decimals, never as Double.
 */
@Serializable
data class RatesResponse(
    val result: String? = null,
    @SerialName("base_code") val baseCode: String? = null,
    @SerialName("time_last_update_unix") val lastUpdateUnix: Long? = null,
    @SerialName("time_next_update_unix") val nextUpdateUnix: Long? = null,
    val rates: Map<String, JsonElement>? = null,
    @SerialName("error-type") val errorType: String? = null,
)

/** A response that passed validation; only these values are ever written to Room. */
data class ValidRates(
    val baseCode: String,
    val providerUpdatedAt: Instant,
    /** Excludes the base currency itself. */
    val rates: Map<String, BigDecimal>,
)

/** Thrown by [validate] when a response can't be trusted. */
class InvalidRatesException(message: String) : Exception(message)

// Wide enough for every real currency pair (1 GBP is about 0.03 CLF and 120,000 LBP), narrow
// enough to reject nonsense such as 0 or 1e300 that would break conversions.
private val MIN_RATE = BigDecimal("0.00000001")
private val MAX_RATE = BigDecimal("1000000000")

/**
 * Checks the response before anything is stored. The whole response is rejected if the
 * envelope is wrong (error result, wrong base, missing timestamps). Individual rates that
 * are not plain numbers, are out of range, or use a code Java doesn't know are dropped;
 * Java's currency data is what tells us how many decimal places a currency has.
 */
fun RatesResponse.validate(requestedBase: String): ValidRates {
    if (result != "success") throw InvalidRatesException("result=$result error=$errorType")
    if (baseCode != requestedBase) throw InvalidRatesException("base $baseCode, wanted $requestedBase")
    val last = lastUpdateUnix?.takeIf { it > 0 } ?: throw InvalidRatesException("missing update time")
    // Not stored, but an envelope whose next update precedes its last one isn't trustworthy.
    if (nextUpdateUnix == null || nextUpdateUnix < last) throw InvalidRatesException("bad next update time")

    val valid = rates.orEmpty()
        .filterKeys { it != requestedBase && isSupportedCurrency(it) }
        .mapNotNull { (code, value) -> value.toRateOrNull()?.let { code to it } }
        .toMap()
    if (valid.isEmpty()) throw InvalidRatesException("no usable rates")

    return ValidRates(
        baseCode = requestedBase,
        providerUpdatedAt = Instant.ofEpochSecond(last),
        rates = valid,
    )
}

private fun JsonElement.toRateOrNull(): BigDecimal? {
    // A quoted string such as "1.2" is not what the API sends, so it is treated as invalid.
    val primitive = this as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    val rate = primitive.content.toBigDecimalOrNull() ?: return null
    return rate.takeIf { it >= MIN_RATE && it <= MAX_RATE }
}
