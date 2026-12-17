package com.leacuvelo.sandbox.stripe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.leacuvelo.sandbox.stripe.data.HttpPaymentRepository
import com.leacuvelo.sandbox.stripe.data.PreferencesOrderIdStore
import com.leacuvelo.sandbox.stripe.ui.CheckoutScreen
import com.leacuvelo.sandbox.stripe.ui.CheckoutViewModel
import com.leacuvelo.sandbox.stripe.ui.SheetResult
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult

class MainActivity : ComponentActivity() {

    private val viewModel: CheckoutViewModel by viewModels {
        viewModelFactory {
            initializer {
                CheckoutViewModel(
                    payments = HttpPaymentRepository(BuildConfig.BACKEND_URL),
                    orders = PreferencesOrderIdStore(applicationContext),
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme { CheckoutRoute(viewModel) }
        }
    }
}

@Composable
private fun CheckoutRoute(viewModel: CheckoutViewModel) {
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
    )
}

private fun PaymentSheetResult.toSheetResult(): SheetResult = when (this) {
    is PaymentSheetResult.Completed -> SheetResult.COMPLETED
    is PaymentSheetResult.Canceled -> SheetResult.CANCELED
    is PaymentSheetResult.Failed -> SheetResult.FAILED
}
