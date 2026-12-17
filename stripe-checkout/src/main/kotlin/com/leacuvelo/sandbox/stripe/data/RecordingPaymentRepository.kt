package com.leacuvelo.sandbox.stripe.data

import android.database.SQLException
import android.util.Log
import com.leacuvelo.sandbox.stripe.domain.OrderHistory
import com.leacuvelo.sandbox.stripe.domain.Payment
import com.leacuvelo.sandbox.stripe.domain.PaymentRepository

/** Guarda en el historial cada estado que confirma el backend, sin que el checkout lo sepa. */
class RecordingPaymentRepository(
    private val payments: PaymentRepository,
    private val history: OrderHistory,
) : PaymentRepository {

    override suspend fun getPayment(orderId: String): Payment {
        val payment = payments.getPayment(orderId)
        try {
            history.record(orderId, payment)
        } catch (error: SQLException) {
            // El historial es informativo: si falla el disco, el pago sigue su curso.
            Log.w("OrderHistory", "No se pudo guardar la orden $orderId", error)
        }
        return payment
    }
}
