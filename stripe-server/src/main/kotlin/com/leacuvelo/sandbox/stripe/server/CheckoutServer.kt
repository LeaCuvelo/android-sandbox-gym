package com.leacuvelo.sandbox.stripe.server

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.InetAddress
import java.net.InetSocketAddress

@Serializable
data class PaymentResponse(
    val paymentIntentId: String,
    val clientSecret: String,
    val publishableKey: String,
    val status: String,
    val amount: Long,
    val currency: String,
)

@Serializable
data class ErrorResponse(val error: String)

/** Expone `POST /orders/{orderId}/payment`. Es idempotente: sirve para iniciar, reintentar y consultar. */
class CheckoutServer(
    port: Int,
    private val payments: OrderPayments,
    private val publishableKey: String,
) {
    // Solo loopback: el backend no queda visible en la red local.
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0)

    val port: Int get() = server.address.port

    init {
        server.createContext("/", ::handle)
    }

    fun start() = server.start()

    fun stop() = server.stop(0)

    private fun handle(exchange: HttpExchange) = exchange.use {
        val orderId = ROUTE.matchEntire(exchange.requestURI.path)?.groupValues?.get(1)
        when {
            orderId == null -> exchange.respond(404, ErrorResponse("not_found"))
            exchange.requestMethod != "POST" -> exchange.respond(405, ErrorResponse("method_not_allowed"))
            else -> handlePayment(exchange, orderId.lowercase())
        }
    }

    private fun handlePayment(exchange: HttpExchange, orderId: String) {
        val intent = try {
            payments.getOrCreate(orderId)
        } catch (_: PaymentIntentNotFoundException) {
            return exchange.respond(410, ErrorResponse("payment_not_found"))
        } catch (error: Exception) {
            // Solo el mensaje de StripeException es propio; otros podrían incluir la clave.
            val detail = (error as? StripeException)?.message ?: error.javaClass.simpleName
            System.err.println("Falló la orden $orderId: $detail")
            return exchange.respond(502, ErrorResponse("payment_provider_unavailable"))
        }
        exchange.respond(200, intent.toResponse())
    }

    private fun PaymentIntent.toResponse() =
        PaymentResponse(id, clientSecret, publishableKey, status, amount, currency)

    private inline fun <reified T> HttpExchange.respond(code: Int, body: T) {
        val bytes = Json.encodeToString(body).toByteArray()
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(code, bytes.size.toLong())
        responseBody.write(bytes)
    }

    private companion object {
        val ROUTE = Regex("/orders/([0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})/payment")
    }
}
