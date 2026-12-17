package com.leacuvelo.sandbox.stripe.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.leacuvelo.sandbox.stripe.R
import com.leacuvelo.sandbox.stripe.domain.Money
import com.leacuvelo.sandbox.stripe.domain.Order
import com.leacuvelo.sandbox.stripe.domain.PaymentStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun OrderHistoryScreen(orders: List<Order>?, onBack: () -> Unit) {
    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Text(stringResource(R.string.history), style = MaterialTheme.typography.headlineMedium)
            when {
                orders == null -> Unit
                orders.isEmpty() -> Text(stringResource(R.string.history_empty))
                else -> LazyColumn {
                    items(orders, key = Order::id) { OrderRow(it) }
                }
            }
        }
    }
}

@Composable
private fun OrderRow(order: Order) {
    ListItem(
        overlineContent = { Text(order.createdAt.format()) },
        supportingContent = { Text(stringResource(R.string.payment_reference, order.paymentId)) },
        trailingContent = { Text(stringResource(order.status.label())) },
    ) {
        Text(order.total.format())
    }
    HorizontalDivider()
}

@StringRes
private fun PaymentStatus.label(): Int = when (this) {
    PaymentStatus.PAYABLE -> R.string.order_unpaid
    PaymentStatus.PROCESSING -> R.string.order_processing
    PaymentStatus.SUCCEEDED -> R.string.order_succeeded
    PaymentStatus.CANCELED -> R.string.order_canceled
    PaymentStatus.UNKNOWN -> R.string.order_unknown
}

private fun Instant.format(): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(this)

@Preview(showBackground = true)
@Composable
private fun OrderHistoryPreview() {
    MaterialTheme {
        OrderHistoryScreen(
            orders = listOf(
                Order("order-1", "pi_1", PaymentStatus.SUCCEEDED, Money(1_999, "usd"), Instant.EPOCH),
            ),
            onBack = {},
        )
    }
}
