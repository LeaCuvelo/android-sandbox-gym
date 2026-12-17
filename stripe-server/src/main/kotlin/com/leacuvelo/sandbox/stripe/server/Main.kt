package com.leacuvelo.sandbox.stripe.server

import java.nio.file.Path
import kotlin.system.exitProcess

private const val PORT = 8787

fun main() {
    val keys = try {
        StripeKeys.fromEnv(System.getenv())
    } catch (error: IllegalArgumentException) {
        System.err.println(error.message)
        exitProcess(1)
    }
    val payments = OrderPayments(
        stripe = HttpStripeGateway(keys.secret),
        store = FileOrderStore(Path.of("data", "orders.properties")),
    )
    val server = CheckoutServer(PORT, payments, keys.publishable)
    server.start()
    println("Backend de prueba en http://127.0.0.1:$PORT (Ctrl+C para cortar)")
}
