package com.dianet.core.db

import java.util.Locale

/** Money is stored as Long minor units (price * 100) to avoid floating point errors. */
object Money {
    fun toCents(value: Double): Long = Math.round(value * 100.0)
    fun fromCents(cents: Long): Double = cents / 100.0
    fun format(cents: Long): String =
        if (cents % 100L == 0L) String.format(Locale.US, "%,d", cents / 100L)
        else String.format(Locale.US, "%,.2f", cents / 100.0)
}
