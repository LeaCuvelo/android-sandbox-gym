package com.leacuvelo.sandbox.stripe.data

import android.content.Context
import com.leacuvelo.sandbox.stripe.domain.OrderIdStore
import java.util.UUID

class PreferencesOrderIdStore(context: Context) : OrderIdStore {

    private val preferences = context.getSharedPreferences("checkout", Context.MODE_PRIVATE)

    override fun current(): String = preferences.getString(KEY_ORDER_ID, null) ?: startNew()

    override fun startNew(): String {
        val orderId = UUID.randomUUID().toString()
        // commit() y no apply(): el id tiene que estar en disco antes de poder pagar.
        check(preferences.edit().putString(KEY_ORDER_ID, orderId).commit()) { "No se pudo guardar la orden" }
        return orderId
    }

    private companion object {
        const val KEY_ORDER_ID = "order_id"
    }
}
