package com.leacuvelo.sandbox.stripe.server

data class Product(val amount: Long, val currency: String)

/** El precio lo define el servidor: nunca se acepta un monto enviado por la app. */
val DEMO_PRODUCT = Product(amount = 1_999, currency = "usd")

/**
 * Garantiza un único PaymentIntent por orden. Un PaymentIntent se puede cobrar una sola vez,
 * así que reintentar la misma orden nunca genera un segundo cobro.
 */
class OrderPayments(
    private val stripe: StripeGateway,
    private val store: OrderStore,
    private val product: Product = DEMO_PRODUCT,
) {
    @Synchronized
    fun getOrCreate(orderId: String): PaymentIntent {
        store.paymentIntentId(orderId)?.let { return stripe.retrievePaymentIntent(it) }

        val created = stripe.createPaymentIntent(orderId, product)
        // Se guarda antes de entregar el client secret: no puede haber un pago sin registrar.
        store.save(orderId, created.id)
        // Stripe repite la respuesta original de una clave de idempotencia; se relee el estado actual.
        return stripe.retrievePaymentIntent(created.id)
    }
}
