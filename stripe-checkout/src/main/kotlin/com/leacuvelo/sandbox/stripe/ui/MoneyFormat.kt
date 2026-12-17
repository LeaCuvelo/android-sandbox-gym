package com.leacuvelo.sandbox.stripe.ui

import com.leacuvelo.sandbox.stripe.domain.Money
import java.text.NumberFormat
import java.util.Currency

internal fun Money.format(): String {
    val currency = Currency.getInstance(currency.uppercase())
    val amount = minorUnits.toBigDecimal().movePointLeft(currency.defaultFractionDigits)
    return NumberFormat.getCurrencyInstance().apply { this.currency = currency }.format(amount)
}
