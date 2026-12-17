package com.leacuvelo.sandbox.stripe.server

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

@Serializable
data class PaymentIntent(
    val id: String,
    val status: String,
    val amount: Long,
    val currency: String,
    @SerialName("client_secret") val clientSecret: String,
)

open class StripeException(message: String) : IOException(message)

/** El PaymentIntent no existe en esta cuenta: se cambiaron las claves o se borraron los datos de test. */
class PaymentIntentNotFoundException : StripeException("Stripe no encuentra el PaymentIntent")

interface StripeGateway {
    fun createPaymentIntent(orderId: String, product: Product): PaymentIntent
    fun retrievePaymentIntent(id: String): PaymentIntent
}

class HttpStripeGateway(
    private val secretKey: String,
    private val baseUrl: String = "https://api.stripe.com",
) : StripeGateway {

    private val client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()
    private val json = Json { ignoreUnknownKeys = true }

    override fun createPaymentIntent(orderId: String, product: Product): PaymentIntent {
        val form = mapOf(
            "amount" to product.amount.toString(),
            "currency" to product.currency,
            "automatic_payment_methods[enabled]" to "true",
            "metadata[order_id]" to orderId,
        ).entries.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }

        return send(
            request("/v1/payment_intents")
                // Si se corta la red y repetimos el POST, Stripe devuelve el mismo PaymentIntent.
                .header("Idempotency-Key", "order-$orderId")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)),
        )
    }

    override fun retrievePaymentIntent(id: String): PaymentIntent =
        send(request("/v1/payment_intents/${encode(id)}").GET())

    private fun request(path: String): HttpRequest.Builder =
        HttpRequest.newBuilder(URI.create(baseUrl + path))
            .timeout(TIMEOUT)
            .header("Authorization", "Bearer $secretKey")

    private fun send(request: HttpRequest.Builder): PaymentIntent {
        val response = client.send(request.build(), HttpResponse.BodyHandlers.ofString())
        // No se incluye el cuerpo: los errores de Stripe pueden traer parte de la clave.
        if (response.statusCode() == 404) throw PaymentIntentNotFoundException()
        if (response.statusCode() != 200) throw StripeException("Stripe respondió HTTP ${response.statusCode()}")
        return json.decodeFromString(response.body())
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(15)
    }
}
