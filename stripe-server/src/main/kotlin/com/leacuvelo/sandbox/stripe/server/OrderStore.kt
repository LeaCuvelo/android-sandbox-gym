package com.leacuvelo.sandbox.stripe.server

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties

/** Recuerda qué PaymentIntent le corresponde a cada orden. */
interface OrderStore {
    fun paymentIntentId(orderId: String): String?
    fun save(orderId: String, paymentIntentId: String)
}

class FileOrderStore(private val file: Path) : OrderStore {

    private var orders = Properties().apply {
        if (Files.exists(file)) Files.newBufferedReader(file).use(::load)
    }

    override fun paymentIntentId(orderId: String): String? = orders.getProperty(orderId)

    override fun save(orderId: String, paymentIntentId: String) {
        val updated = Properties().apply {
            putAll(orders)
            setProperty(orderId, paymentIntentId)
        }
        val directory = file.toAbsolutePath().parent
        Files.createDirectories(directory)
        val temp = Files.createTempFile(directory, "orders", ".tmp")
        Files.newBufferedWriter(temp).use { updated.store(it, null) }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        // Recién ahora: si falla el disco, la orden no puede quedar registrada solo en memoria.
        orders = updated
    }
}
