package com.formeofficial.ciunas.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Counts the free emergency unblocks: 3 each calendar month.
 * They refill on the 1st. Unused ones do not carry over.
 */
data class EmergencyUnblocks(val month: String, val used: Int) {

    /** How many are left this month. */
    fun remaining(today: LocalDate = LocalDate.now()): Int =
        (FREE_PER_MONTH - usedIn(today)).coerceAtLeast(0)

    /** The count after using one, or null if none are left. */
    fun useOne(today: LocalDate = LocalDate.now()): EmergencyUnblocks? {
        if (remaining(today) == 0) return null
        // Keep the later month if the clock was moved back.
        return EmergencyUnblocks(maxOf(month, keyFor(today)), usedIn(today) + 1)
    }

    /**
     * A saved month later than today (the clock was moved back) still counts,
     * so moving the clock back does not refill them.
     */
    private fun usedIn(today: LocalDate): Int = if (month >= keyFor(today)) used else 0

    companion object {
        const val FREE_PER_MONTH = 3

        /** "2027-01" style keys sort in date order as plain text. */
        private fun keyFor(day: LocalDate): String = YearMonth.from(day).toString()

        /** "1 February" */
        fun nextRefillText(today: LocalDate = LocalDate.now()): String =
            YearMonth.from(today).plusMonths(1).atDay(1)
                .format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK))
    }
}

/** Bought emergency unblocks. They last until used. */
data class BoughtUnblocks(
    val left: Int,
    /** Purchases already added, so the same one can never count twice. */
    val added: List<String>,
) {
    fun add(purchase: String, count: Int): BoughtUnblocks =
        if (purchase in added) this else BoughtUnblocks(left + count, (added + purchase).takeLast(100))

    /** Null if there are none. */
    fun useOne(): BoughtUnblocks? = if (left > 0) copy(left = left - 1) else null
}
