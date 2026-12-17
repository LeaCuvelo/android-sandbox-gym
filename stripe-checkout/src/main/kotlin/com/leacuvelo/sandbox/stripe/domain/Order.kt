package com.leacuvelo.sandbox.stripe.domain

import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Orden del historial, con el último estado que confirmó el backend. */
data class Order(
    val id: String,
    val paymentId: String,
    val status: PaymentStatus,
    val total: Money,
    val createdAt: Instant,
)

interface OrderHistory {
    /** Emite las órdenes, de la más nueva a la más vieja, cada vez que cambian. */
    fun observeOrders(): Flow<List<Order>>

    /** Agrega la orden o, si ya estaba, actualiza su pago sin cambiar la fecha de creación. */
    suspend fun record(orderId: String, payment: Payment)
}
