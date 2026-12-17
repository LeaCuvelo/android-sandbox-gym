package com.leacuvelo.sandbox.stripe.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.leacuvelo.sandbox.stripe.domain.Order
import com.leacuvelo.sandbox.stripe.domain.OrderHistory
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class OrderHistoryViewModel(history: OrderHistory) : ViewModel() {

    /** `null` mientras se lee la base, para no mostrar un historial vacío que no es tal. */
    val orders: StateFlow<List<Order>?> = history.observeOrders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private companion object {
        /** Sobrevive a una rotación sin volver a leer la base. */
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
