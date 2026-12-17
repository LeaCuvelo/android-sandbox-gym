package com.leacuvelo.sandbox.stripe.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.leacuvelo.sandbox.stripe.R
import com.leacuvelo.sandbox.stripe.domain.Money

@Composable
fun CheckoutScreen(
    state: CheckoutUiState,
    onPay: () -> Unit,
    onRefresh: () -> Unit,
    onNewOrder: () -> Unit,
    onHistory: () -> Unit,
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.product_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.test_mode), style = MaterialTheme.typography.bodySmall)
            CheckoutContent(state, onPay, onRefresh, onNewOrder)
            // Con un pago abriéndose no se puede salir: la hoja de Stripe vive en esta pantalla.
            val sheetPending = state == CheckoutUiState.Loading || state == CheckoutUiState.Confirming
            TextButton(onClick = onHistory, enabled = !sheetPending) {
                Text(stringResource(R.string.history))
            }
        }
    }
}

@Composable
private fun CheckoutContent(
    state: CheckoutUiState,
    onPay: () -> Unit,
    onRefresh: () -> Unit,
    onNewOrder: () -> Unit,
) {
    when (state) {
        CheckoutUiState.Loading -> Progress(R.string.loading)
        // La hoja tapa esta pantalla; el botón es la salida si no llegó a abrirse.
        CheckoutUiState.Confirming -> Message(R.string.confirming, R.string.check_status, onRefresh)
        is CheckoutUiState.Ready -> ReadyContent(state, onPay)
        CheckoutUiState.Processing -> Message(R.string.processing, R.string.check_status, onRefresh)
        CheckoutUiState.Unverified -> Message(R.string.unverified, R.string.check_status, onRefresh)
        CheckoutUiState.Closed -> Message(R.string.closed, R.string.new_order, onNewOrder)
        CheckoutUiState.NotFound -> Message(R.string.not_found, R.string.new_order, onNewOrder)
        is CheckoutUiState.Succeeded -> {
            Text(state.total.format(), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.payment_reference, state.paymentId))
            Message(R.string.succeeded, R.string.new_order, onNewOrder)
        }
    }
}

@Composable
private fun ReadyContent(state: CheckoutUiState.Ready, onPay: () -> Unit) {
    val label = if (state.notice == null) R.string.pay else R.string.retry_payment
    when (state.notice) {
        Notice.CANCELED -> Text(stringResource(R.string.payment_canceled))
        Notice.DECLINED -> Text(
            text = stringResource(R.string.payment_declined),
            color = MaterialTheme.colorScheme.error,
        )
        null -> Unit
    }
    Button(onClick = onPay, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label, state.total.format()))
    }
}

@Composable
private fun Progress(text: Int) {
    CircularProgressIndicator()
    Text(stringResource(text))
}

@Composable
private fun Message(text: Int, action: Int, onAction: () -> Unit) {
    Text(stringResource(text))
    Button(onClick = onAction, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(action))
    }
}

@Preview(showBackground = true)
@Composable
private fun DeclinedPreview() {
    MaterialTheme {
        CheckoutScreen(
            state = CheckoutUiState.Ready(Money(1_999, "usd"), Notice.DECLINED),
            onPay = {},
            onRefresh = {},
            onNewOrder = {},
            onHistory = {},
        )
    }
}
