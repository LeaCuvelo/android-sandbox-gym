package com.leacuvelo.sandbox.stripe

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.leacuvelo.sandbox.stripe.data.OrderDatabase
import com.leacuvelo.sandbox.stripe.data.RecordingPaymentRepository
import com.leacuvelo.sandbox.stripe.data.RoomOrderHistory
import com.leacuvelo.sandbox.stripe.domain.Money
import com.leacuvelo.sandbox.stripe.domain.Order
import com.leacuvelo.sandbox.stripe.domain.OrderHistory
import com.leacuvelo.sandbox.stripe.domain.Payment
import com.leacuvelo.sandbox.stripe.domain.PaymentRepository
import com.leacuvelo.sandbox.stripe.domain.PaymentStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

private val CREATED: Instant = Instant.parse("2026-12-17T10:00:00Z")
private val PAYMENT = Payment("pi_1", "secreto", "publicable", PaymentStatus.PAYABLE, Money(1_999, "usd"))

/** Prueba el historial contra un SQLite real en memoria. El SDK 35 es el último que corre con JDK 17. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class OrderHistoryTest {

    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        OrderDatabase::class.java,
    ).build()
    private val clock = MutableClock(CREATED)
    private val history = RoomOrderHistory(database.orders(), clock)

    @After
    fun tearDown() = database.close()

    @Test
    fun `status change updates the order and keeps its creation date`() = runTest {
        history.record("order-1", PAYMENT)
        clock.now = CREATED.plusSeconds(60)
        history.record("order-1", PAYMENT.copy(status = PaymentStatus.SUCCEEDED))

        assertEquals(
            listOf(Order("order-1", "pi_1", PaymentStatus.SUCCEEDED, PAYMENT.total, CREATED)),
            history.observeOrders().first(),
        )
    }

    @Test
    fun `newest order comes first`() = runTest {
        history.record("order-1", PAYMENT)
        clock.now = CREATED.plusSeconds(60)
        history.record("order-2", PAYMENT.copy(id = "pi_2"))

        assertEquals(listOf("order-2", "order-1"), history.observeOrders().first().map { it.id })
    }

    @Test
    fun `querying a payment records it`() = runTest {
        val repository = RecordingPaymentRepository(paymentsReturning { PAYMENT }, history)

        assertEquals(PAYMENT, repository.getPayment("order-1"))

        assertEquals(listOf("order-1"), history.observeOrders().first().map { it.id })
    }

    @Test
    fun `failed query records nothing and keeps the error`() = runTest {
        val repository = RecordingPaymentRepository(paymentsReturning { throw IOException("sin conexión") }, history)

        val result = runCatching { repository.getPayment("order-1") }

        assertEquals("sin conexión", (result.exceptionOrNull() as IOException).message)
        assertEquals(emptyList<Order>(), history.observeOrders().first())
    }

    @Test
    fun `database failure does not block the payment`() = runTest {
        val repository = RecordingPaymentRepository(paymentsReturning { PAYMENT }, BrokenHistory)

        assertEquals(PAYMENT, repository.getPayment("order-1"))
    }
}

private fun paymentsReturning(result: () -> Payment) = object : PaymentRepository {
    override suspend fun getPayment(orderId: String): Payment = result()
}

private object BrokenHistory : OrderHistory {
    override fun observeOrders(): Flow<List<Order>> = emptyFlow()

    override suspend fun record(orderId: String, payment: Payment): Unit = throw SQLiteException("disco lleno")
}

private class MutableClock(var now: Instant) : Clock() {
    override fun instant(): Instant = now

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId): Clock = this
}
