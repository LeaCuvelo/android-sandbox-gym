package com.leacuvelo.sandbox.stripe.ui

import com.leacuvelo.sandbox.stripe.domain.Money

sealed interface CheckoutUiState {
    data object Loading : CheckoutUiState

    /** Se puede pagar. [notice] explica cómo terminó el intento anterior, si hubo. */
    data class Ready(val total: Money, val notice: Notice? = null) : CheckoutUiState

    /** La hoja de Stripe está abierta. */
    data object Confirming : CheckoutUiState

    data object Processing : CheckoutUiState

    data class Succeeded(val paymentId: String, val total: Money) : CheckoutUiState

    data object Closed : CheckoutUiState

    /** Stripe no tiene el pago de esta orden; solo se sale creando otra a mano. */
    data object NotFound : CheckoutUiState

    /** No sabemos si se cobró: solo se ofrece consultar, nunca pagar. */
    data object Unverified : CheckoutUiState
}

enum class Notice { CANCELED, DECLINED }

enum class SheetResult { COMPLETED, CANCELED, FAILED }
