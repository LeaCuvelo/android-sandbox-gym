package com.leacuvelo.sandbox.stripe.domain

import java.io.IOException

enum class PaymentStatus {
    /** Se puede abrir la hoja de pago: todavía no hubo cobro. */
    PAYABLE,
    PROCESSING,
    SUCCEEDED,
    CANCELED,

    /** Estado que no conocemos: por seguridad no se habilita el pago. */
    UNKNOWN,
    ;

    companion object {
        fun fromStripe(status: String): PaymentStatus = when (status) {
            "requires_payment_method", "requires_confirmation", "requires_action" -> PAYABLE
            "processing" -> PROCESSING
            "succeeded" -> SUCCEEDED
            "canceled" -> CANCELED
            else -> UNKNOWN
        }
    }
}

data class Money(val minorUnits: Long, val currency: String)

data class Payment(
    val id: String,
    val clientSecret: String,
    val publishableKey: String,
    val status: PaymentStatus,
    val total: Money,
)

/** Stripe ya no tiene el pago de la orden, por ejemplo porque se cambió de cuenta de test. */
class PaymentNotFoundException : IOException("El pago de la orden no existe")

interface PaymentRepository {
    /**
     * Devuelve el único pago de la orden, con su estado actual. Se puede repetir sin riesgo.
     *
     * @throws PaymentNotFoundException si el pago ya no existe.
     * @throws IOException si no se pudo consultar.
     */
    suspend fun getPayment(orderId: String): Payment
}

interface OrderIdStore {
    /** Id de la orden en curso; se mantiene aunque se cierre la app. */
    fun current(): String

    fun startNew(): String
}
