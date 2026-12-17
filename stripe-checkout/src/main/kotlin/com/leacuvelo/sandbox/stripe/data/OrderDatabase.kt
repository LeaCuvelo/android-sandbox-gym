package com.leacuvelo.sandbox.stripe.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.leacuvelo.sandbox.stripe.domain.PaymentStatus
import kotlinx.coroutines.flow.Flow

/** No incluye el client secret: alcanza con pedirlo al backend cuando hay que pagar. */
@Entity(tableName = "orders")
data class OrderEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "payment_id") val paymentId: String,
    /** Se guarda por nombre: renombrar un valor de [PaymentStatus] requiere una migración. */
    val status: PaymentStatus,
    val amount: Long,
    val currency: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Dao
interface OrderDao {
    @Query("SELECT * FROM orders ORDER BY created_at DESC")
    fun observeAll(): Flow<List<OrderEntity>>

    /** Conserva `created_at`. No usa el UPSERT de SQLite porque falta en las API 26 a 29. */
    @Transaction
    suspend fun save(order: OrderEntity) {
        if (insertIfNew(order) == ALREADY_EXISTS) {
            updatePayment(order.id, order.paymentId, order.status, order.amount, order.currency)
        }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(order: OrderEntity): Long

    @Query(
        "UPDATE orders SET payment_id = :paymentId, status = :status, amount = :amount, currency = :currency " +
            "WHERE id = :id",
    )
    suspend fun updatePayment(id: String, paymentId: String, status: PaymentStatus, amount: Long, currency: String)

    private companion object {
        const val ALREADY_EXISTS = -1L
    }
}

@Database(entities = [OrderEntity::class], version = 1)
abstract class OrderDatabase : RoomDatabase() {
    abstract fun orders(): OrderDao
}
