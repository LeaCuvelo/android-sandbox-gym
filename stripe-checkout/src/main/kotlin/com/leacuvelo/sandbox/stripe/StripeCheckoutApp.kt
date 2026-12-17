package com.leacuvelo.sandbox.stripe

import android.app.Application
import androidx.room.Room
import com.leacuvelo.sandbox.stripe.data.OrderDatabase
import com.leacuvelo.sandbox.stripe.data.RoomOrderHistory
import com.leacuvelo.sandbox.stripe.domain.OrderHistory

class StripeCheckoutApp : Application() {

    /** Una sola base por proceso: con dos instancias, la lista no se enteraría de los cambios. */
    val orderHistory: OrderHistory by lazy {
        RoomOrderHistory(Room.databaseBuilder(this, OrderDatabase::class.java, "orders.db").build().orders())
    }
}
