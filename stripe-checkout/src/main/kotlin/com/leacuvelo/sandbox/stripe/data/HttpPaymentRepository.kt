package com.leacuvelo.sandbox.stripe.data

import com.leacuvelo.sandbox.stripe.domain.Money
import com.leacuvelo.sandbox.stripe.domain.Payment
import com.leacuvelo.sandbox.stripe.domain.PaymentNotFoundException
import com.leacuvelo.sandbox.stripe.domain.PaymentRepository
import com.leacuvelo.sandbox.stripe.domain.PaymentStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.HttpURLConnection.HTTP_GONE
import java.util.concurrent.TimeUnit

class HttpPaymentRepository(private val baseUrl: String) : PaymentRepository {

    // El backend puede encadenar dos llamadas a Stripe de hasta 15 s cada una.
    private val client = OkHttpClient.Builder().callTimeout(40, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun getPayment(orderId: String): Payment = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl/orders/$orderId/payment")
            .post(ByteArray(0).toRequestBody())
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == HTTP_GONE) throw PaymentNotFoundException()
            if (!response.isSuccessful) throw IOException("El backend respondió HTTP ${response.code}")
            parse(response.body.string())
        }
    }

    private fun parse(body: String): Payment = try {
        json.decodeFromString<PaymentDto>(body).toDomain()
    } catch (error: SerializationException) {
        throw IOException("Respuesta inválida del backend", error)
    }
}

@Serializable
private data class PaymentDto(
    val paymentIntentId: String,
    val clientSecret: String,
    val publishableKey: String,
    val status: String,
    val amount: Long,
    val currency: String,
) {
    fun toDomain() = Payment(
        id = paymentIntentId,
        clientSecret = clientSecret,
        publishableKey = publishableKey,
        status = PaymentStatus.fromStripe(status),
        total = Money(amount, currency),
    )
}
