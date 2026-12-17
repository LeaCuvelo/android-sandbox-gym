package com.leacuvelo.sandbox.stripe.server

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

private const val ORDER = "11111111-2222-3333-4444-555555555555"
private const val SECRET = "secreto-de-prueba"

/** Prueba el backend por HTTP contra un Stripe falso, también por HTTP. */
class CheckoutServerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val stripe = FakeStripe()
    private lateinit var server: CheckoutServer

    @Before
    fun setUp() {
        server = startServer()
    }

    @After
    fun tearDown() {
        server.stop()
        stripe.stop()
    }

    @Test
    fun `retrying an order reuses its payment intent`() {
        val first = post("/orders/$ORDER/payment")
        val second = post("/orders/$ORDER/payment")

        assertEquals(200, first.statusCode())
        assertEquals(first.body(), second.body())
        assertEquals(listOf("order-$ORDER"), stripe.idempotencyKeys)
        assertTrue(stripe.lastForm.contains("amount=1999&currency=usd"))
        assertTrue(stripe.lastForm.contains("automatic_payment_methods%5Benabled%5D=true"))
    }

    @Test
    fun `order keeps its payment intent after a server restart`() {
        post("/orders/$ORDER/payment")
        server.stop()
        server = startServer()
        stripe.status = "succeeded"

        val response = post("/orders/$ORDER/payment")

        assertTrue(response.body().contains("\"status\":\"succeeded\""))
        assertEquals(1, stripe.idempotencyKeys.size)
    }

    @Test
    fun `stripe failure returns a generic error`() {
        stripe.errorCode = 500

        val response = post("/orders/$ORDER/payment")

        assertEquals(502, response.statusCode())
        assertFalse(response.body().contains("detalle interno"))
    }

    @Test
    fun `response never contains the secret key`() {
        assertFalse(post("/orders/$ORDER/payment").body().contains(SECRET))
    }

    @Test
    fun `rejects order ids that are not uuids`() {
        assertEquals(404, post("/orders/abc/payment").statusCode())
        assertTrue(stripe.idempotencyKeys.isEmpty())
    }

    @Test
    fun `rejects missing and live keys`() {
        assertThrows(IllegalArgumentException::class.java) { StripeKeys.fromEnv(emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) {
            StripeKeys.fromEnv(mapOf("STRIPE_SECRET_KEY" to "sk_live_x", "STRIPE_PUBLISHABLE_KEY" to "pk_test_x"))
        }
    }

    @Test
    fun `trims line endings and rejects malformed keys`() {
        val keys = StripeKeys.fromEnv(
            mapOf("STRIPE_SECRET_KEY" to "sk_test_x\r", "STRIPE_PUBLISHABLE_KEY" to "pk_test_x\r"),
        )
        assertEquals("sk_test_x", keys.secret)
        assertThrows(IllegalArgumentException::class.java) {
            StripeKeys.fromEnv(mapOf("STRIPE_SECRET_KEY" to "sk_test_x\ny", "STRIPE_PUBLISHABLE_KEY" to "pk_test_x"))
        }
    }

    @Test
    fun `payment missing in stripe is reported as gone`() {
        post("/orders/$ORDER/payment")
        stripe.errorCode = 404

        assertEquals(410, post("/orders/$ORDER/payment").statusCode())
        assertEquals(1, stripe.idempotencyKeys.size)
    }

    @Test
    fun `failed disk write does not leave the order in memory`() {
        val blocker = folder.newFile("no-es-carpeta").toPath()
        val store = FileOrderStore(blocker.resolve("orders.properties"))

        assertThrows(IOException::class.java) { store.save(ORDER, "pi_1") }

        assertNull(store.paymentIntentId(ORDER))
    }

    private fun startServer(): CheckoutServer {
        val store = FileOrderStore(folder.root.toPath().resolve("orders.properties"))
        val payments = OrderPayments(HttpStripeGateway(SECRET, stripe.url), store)
        return CheckoutServer(0, payments, "publicable-de-prueba").also { it.start() }
    }

    private fun post(path: String): HttpResponse<String> = HttpClient.newHttpClient().send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:${server.port}$path"))
            .POST(HttpRequest.BodyPublishers.noBody()).build(),
        HttpResponse.BodyHandlers.ofString(),
    )
}

private class FakeStripe {
    var status = "requires_payment_method"
    var errorCode: Int? = null
    var lastForm = ""
    val idempotencyKeys = mutableListOf<String>()

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/v1/payment_intents") { exchange ->
            if (exchange.requestMethod == "POST") {
                idempotencyKeys += exchange.requestHeaders.getFirst("Idempotency-Key")
                lastForm = exchange.requestBody.readBytes().decodeToString()
            }
            val body = if (errorCode != null) "detalle interno" else intentJson()
            exchange.sendResponseHeaders(errorCode ?: 200, body.length.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
        }
        start()
    }

    val url get() = "http://127.0.0.1:${server.address.port}"

    fun stop() = server.stop(0)

    private fun intentJson() =
        """{"id":"pi_1","status":"$status","amount":1999,"currency":"usd","client_secret":"cs","livemode":false}"""
}
