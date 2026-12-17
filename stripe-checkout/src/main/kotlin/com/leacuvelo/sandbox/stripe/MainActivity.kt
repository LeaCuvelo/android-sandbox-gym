package com.leacuvelo.sandbox.stripe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.leacuvelo.sandbox.stripe.data.HttpPaymentRepository
import com.leacuvelo.sandbox.stripe.data.PreferencesOrderIdStore
import com.leacuvelo.sandbox.stripe.data.RecordingPaymentRepository
import com.leacuvelo.sandbox.stripe.ui.CheckoutScreen
import com.leacuvelo.sandbox.stripe.ui.CheckoutViewModel
import com.leacuvelo.sandbox.stripe.ui.OrderHistoryScreen
import com.leacuvelo.sandbox.stripe.ui.OrderHistoryViewModel
import com.leacuvelo.sandbox.stripe.ui.SheetResult
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult

class MainActivity : ComponentActivity() {

    private val orderHistory get() = (application as StripeCheckoutApp).orderHistory

    private val checkoutViewModel: CheckoutViewModel by viewModels {
        viewModelFactory {
            initializer {
                CheckoutViewModel(
                    payments = RecordingPaymentRepository(
                        payments = HttpPaymentRepository(BuildConfig.BACKEND_URL),
                        history = orderHistory,
                    ),
                    orders = PreferencesOrderIdStore(applicationContext),
                )
            }
        }
    }

    private val historyViewModel: OrderHistoryViewModel by viewModels {
        viewModelFactory { initializer { OrderHistoryViewModel(orderHistory) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme { AppContent(checkoutViewModel, historyViewModel) }
        }
    }
}

@Composable
private fun AppContent(checkoutViewModel: CheckoutViewModel, historyViewModel: OrderHistoryViewModel) {
    var showHistory by rememberSaveable { mutableStateOf(false) }
    if (showHistory) {
        val orders by historyViewModel.orders.collectAsStateWithLifecycle()
        BackHandler { showHistory = false }
        OrderHistoryScreen(orders, onBack = { showHistory = false })
    } else {
        CheckoutRoute(checkoutViewModel, onHistory = { showHistory = true })
    }
}

@Composable
private fun CheckoutRoute(viewModel: CheckoutViewModel, onHistory: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val merchantName = stringResource(R.string.app_name)
    val paymentSheet = remember(viewModel) {
        PaymentSheet.Builder { result -> viewModel.onSheetResult(result.toSheetResult()) }
    }.build()

    LaunchedEffect(viewModel, paymentSheet) {
        viewModel.openSheet.collect { payment ->
            // La clave publicable llega del backend: el APK no contiene ninguna clave.
            PaymentConfiguration.init(context, payment.publishableKey)
            paymentSheet.presentWithPaymentIntent(
                payment.clientSecret,
                PaymentSheet.Configuration.Builder(merchantName).build(),
            )
        }
    }

    CheckoutScreen(
        state = state,
        onPay = viewModel::pay,
        onRefresh = viewModel::refresh,
        onNewOrder = viewModel::startNewOrder,
        onHistory = onHistory,
    )
}

private fun PaymentSheetResult.toSheetResult(): SheetResult = when (this) {
    is PaymentSheetResult.Completed -> SheetResult.COMPLETED
    is PaymentSheetResult.Canceled -> SheetResult.CANCELED
    is PaymentSheetResult.Failed -> SheetResult.FAILED
}
