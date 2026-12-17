package com.leacuvelo.sandbox.stripe

import com.leacuvelo.sandbox.stripe.domain.Money
import com.leacuvelo.sandbox.stripe.domain.OrderIdStore
import com.leacuvelo.sandbox.stripe.domain.Payment
import com.leacuvelo.sandbox.stripe.domain.PaymentNotFoundException
import com.leacuvelo.sandbox.stripe.domain.PaymentRepository
import com.leacuvelo.sandbox.stripe.domain.PaymentStatus
import com.leacuvelo.sandbox.stripe.ui.CheckoutUiState
import com.leacuvelo.sandbox.stripe.ui.CheckoutViewModel
import com.leacuvelo.sandbox.stripe.ui.Notice
import com.leacuvelo.sandbox.stripe.ui.SheetResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException

private val TOTAL = Money(1_999, "usd")

@OptIn(ExperimentalCoroutinesApi::class)
class CheckoutViewModelTest {

    private val payments = FakePayments()
    private val orders = FakeOrders()
    private val openedSheets = mutableListOf<Payment>()

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `double tap opens a single sheet`() = runTest {
        val viewModel = readyViewModel()

        viewModel.pay()
        viewModel.pay()
        advanceUntilIdle()

        assertEquals(1, openedSheets.size)
        assertEquals(CheckoutUiState.Confirming, viewModel.state.value)
    }

    @Test
    fun `declined payment is retried on the same order`() = runTest {
        val viewModel = readyViewModel()

        viewModel.payWithResult(SheetResult.FAILED)
        assertEquals(CheckoutUiState.Ready(TOTAL, Notice.DECLINED), viewModel.state.value)
        viewModel.pay()
        advanceUntilIdle()

        assertEquals(2, openedSheets.size)
        assertEquals(setOf("order-1"), payments.requestedOrders.toSet())
    }

    @Test
    fun `canceled sheet allows paying again`() = runTest {
        val viewModel = readyViewModel()

        viewModel.payWithResult(SheetResult.CANCELED)

        assertEquals(CheckoutUiState.Ready(TOTAL, Notice.CANCELED), viewModel.state.value)
    }

    @Test
    fun `sheet failure after a real charge ends as succeeded`() = runTest {
        val viewModel = readyViewModel()

        viewModel.payWithResult(SheetResult.FAILED, statusAfter = PaymentStatus.SUCCEEDED)

        assertEquals(CheckoutUiState.Succeeded("pi_1", TOTAL), viewModel.state.value)
    }

    @Test
    fun `unknown outcome blocks paying until status is checked`() = runTest {
        val viewModel = readyViewModel()
        viewModel.pay()
        advanceUntilIdle()
        payments.failure = IOException("sin conexión")
        viewModel.onSheetResult(SheetResult.COMPLETED)
        advanceUntilIdle()
        assertEquals(CheckoutUiState.Unverified, viewModel.state.value)

        viewModel.pay()
        viewModel.startNewOrder()
        advanceUntilIdle()
        assertEquals(1, openedSheets.size)
        assertEquals("order-1", orders.current())

        payments.failure = null
        payments.status = PaymentStatus.SUCCEEDED
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(CheckoutUiState.Succeeded("pi_1", TOTAL), viewModel.state.value)
    }

    @Test
    fun `payment completed elsewhere does not open the sheet`() = runTest {
        val viewModel = readyViewModel()
        payments.status = PaymentStatus.SUCCEEDED

        viewModel.pay()
        advanceUntilIdle()

        assertEquals(emptyList<Payment>(), openedSheets)
        assertEquals(CheckoutUiState.Succeeded("pi_1", TOTAL), viewModel.state.value)
    }

    @Test
    fun `new order starts only after the previous one finished`() = runTest {
        val viewModel = readyViewModel()
        viewModel.startNewOrder()
        assertEquals("order-1", orders.current())

        viewModel.payWithResult(SheetResult.COMPLETED, statusAfter = PaymentStatus.SUCCEEDED)
        viewModel.startNewOrder()

        assertEquals("order-2", orders.current())
    }

    @Test
    fun `missing payment allows starting a new order`() = runTest {
        val viewModel = readyViewModel()
        payments.failure = PaymentNotFoundException()
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(CheckoutUiState.NotFound, viewModel.state.value)

        viewModel.startNewOrder()

        assertEquals("order-2", orders.current())
    }

    @Test
    fun `canceled query does not overwrite a newer state`() = runTest {
        val viewModel = readyViewModel()
        payments.failWhenCanceled = true
        viewModel.refresh()
        runCurrent()

        payments.failWhenCanceled = false
        payments.status = PaymentStatus.SUCCEEDED
        viewModel.onSheetResult(SheetResult.COMPLETED)
        advanceUntilIdle()

        assertEquals(CheckoutUiState.Succeeded("pi_1", TOTAL), viewModel.state.value)
    }

    @Test
    fun `unrecognized stripe status is never payable`() {
        assertEquals(PaymentStatus.UNKNOWN, PaymentStatus.fromStripe("requires_capture"))
        assertEquals(PaymentStatus.PAYABLE, PaymentStatus.fromStripe("requires_action"))
    }

    private fun TestScope.readyViewModel(): CheckoutViewModel {
        val viewModel = CheckoutViewModel(payments, orders)
        // Unconfined: advanceUntilIdle() no espera a las corrutinas de backgroundScope.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.openSheet.collect { openedSheets += it }
        }
        advanceUntilIdle()
        assertEquals(CheckoutUiState.Ready(TOTAL), viewModel.state.value)
        return viewModel
    }

    context(scope: TestScope)
    private fun CheckoutViewModel.payWithResult(
        result: SheetResult,
        statusAfter: PaymentStatus = PaymentStatus.PAYABLE,
    ) {
        pay()
        scope.advanceUntilIdle()
        payments.status = statusAfter
        onSheetResult(result)
        scope.advanceUntilIdle()
    }
}

private class FakePayments : PaymentRepository {
    var status = PaymentStatus.PAYABLE
    var failure: IOException? = null
    var failWhenCanceled = false
    val requestedOrders = mutableListOf<String>()

    override suspend fun getPayment(orderId: String): Payment {
        requestedOrders += orderId
        failure?.let { throw it }
        if (failWhenCanceled) failLateOnCancel()
        return Payment("pi_1", "secreto", "publicable", status, TOTAL)
    }
}

/** Imita a OkHttp: al cancelar lanza IOException, y acá además termina después de la consulta nueva. */
private suspend fun failLateOnCancel(): Nothing = try {
    awaitCancellation()
} catch (_: CancellationException) {
    withContext(NonCancellable) { delay(1_000) }
    throw IOException("interrumpida")
}

private class FakeOrders : OrderIdStore {
    private var number = 1

    override fun current() = "order-$number"

    override fun startNew(): String {
        number++
        return current()
    }
}
