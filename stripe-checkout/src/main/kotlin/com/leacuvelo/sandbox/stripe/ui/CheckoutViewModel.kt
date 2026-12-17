package com.leacuvelo.sandbox.stripe.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leacuvelo.sandbox.stripe.domain.OrderIdStore
import com.leacuvelo.sandbox.stripe.domain.Payment
import com.leacuvelo.sandbox.stripe.domain.PaymentNotFoundException
import com.leacuvelo.sandbox.stripe.domain.PaymentRepository
import com.leacuvelo.sandbox.stripe.domain.PaymentStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * El resultado de la hoja de Stripe nunca se toma como verdad: después de cada intento, y antes de
 * cada reintento, se consulta el estado real del pago de la orden.
 */
class CheckoutViewModel(
    private val payments: PaymentRepository,
    private val orders: OrderIdStore,
) : ViewModel() {

    private val mutableState = MutableStateFlow<CheckoutUiState>(CheckoutUiState.Loading)
    val state: StateFlow<CheckoutUiState> = mutableState.asStateFlow()

    private val sheetRequests = Channel<Payment>(Channel.CONFLATED)

    /** Cada elemento pide abrir la hoja de pago una sola vez. */
    val openSheet: Flow<Payment> = sheetRequests.receiveAsFlow()

    private var syncJob: Job? = null

    init {
        refresh()
    }

    fun refresh() = sync { it.toUiState() }

    fun pay() {
        // Un segundo toque encuentra otro estado y no hace nada.
        if (mutableState.value !is CheckoutUiState.Ready) return
        sync { payment ->
            if (payment.status == PaymentStatus.PAYABLE) {
                sheetRequests.trySend(payment)
                CheckoutUiState.Confirming
            } else {
                payment.toUiState()
            }
        }
    }

    fun onSheetResult(result: SheetResult) {
        val notice = if (result == SheetResult.CANCELED) Notice.CANCELED else Notice.DECLINED
        sync { it.toUiState(notice) }
    }

    fun startNewOrder() {
        when (mutableState.value) {
            is CheckoutUiState.Succeeded, CheckoutUiState.Closed, CheckoutUiState.NotFound -> {
                orders.startNew()
                refresh()
            }
            else -> Unit
        }
    }

    private fun sync(next: (Payment) -> CheckoutUiState) {
        syncJob?.cancel()
        mutableState.value = CheckoutUiState.Loading
        syncJob = viewModelScope.launch {
            mutableState.value = try {
                next(payments.getPayment(orders.current()))
            } catch (error: IOException) {
                // Al cancelar, OkHttp lanza IOException: una consulta vieja no debe pisar el estado nuevo.
                currentCoroutineContext().ensureActive()
                if (error is PaymentNotFoundException) CheckoutUiState.NotFound else CheckoutUiState.Unverified
            }
        }
    }

    private fun Payment.toUiState(notice: Notice? = null): CheckoutUiState = when (status) {
        PaymentStatus.PAYABLE -> CheckoutUiState.Ready(total, notice)
        PaymentStatus.PROCESSING -> CheckoutUiState.Processing
        PaymentStatus.SUCCEEDED -> CheckoutUiState.Succeeded(id, total)
        PaymentStatus.CANCELED -> CheckoutUiState.Closed
        PaymentStatus.UNKNOWN -> CheckoutUiState.Unverified
    }
}
