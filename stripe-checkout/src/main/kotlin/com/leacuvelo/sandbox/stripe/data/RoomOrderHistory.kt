package com.leacuvelo.sandbox.stripe.data

import com.leacuvelo.sandbox.stripe.domain.Money
import com.leacuvelo.sandbox.stripe.domain.Order
import com.leacuvelo.sandbox.stripe.domain.OrderHistory
import com.leacuvelo.sandbox.stripe.domain.Payment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant

class RoomOrderHistory(
    private val orders: OrderDao,
    private val clock: Clock = Clock.systemUTC(),
) : OrderHistory {

    override fun observeOrders(): Flow<List<Order>> =
        orders.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun record(orderId: String, payment: Payment) =
        orders.save(payment.toEntity(orderId, createdAt = clock.millis()))
}

private fun Payment.toEntity(orderId: String, createdAt: Long) = OrderEntity(
    id = orderId,
    paymentId = id,
    status = status,
    amount = total.minorUnits,
    currency = total.currency,
    createdAt = createdAt,
)

private fun OrderEntity.toDomain() = Order(
    id = id,
    paymentId = paymentId,
    status = status,
    total = Money(amount, currency),
    createdAt = Instant.ofEpochMilli(createdAt),
)
