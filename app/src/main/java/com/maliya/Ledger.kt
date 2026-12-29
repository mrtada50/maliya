package com.maliya
import java.time.LocalDate

enum class Type { OPENING, INCOME, EXPENSE, ADJUST_UP, ADJUST_DOWN, DEPOSIT, WITHDRAW }
data class Entry(val type: Type, val amount: Long)
data class Summary(val total: Long, val savings: Long) { val available get() = total - savings }

object Ledger {
    fun summary(list: List<Entry>): Summary {
        var total = 0L; var saved = 0L
        for ((type, a) in list) when (type) {
            Type.OPENING, Type.INCOME, Type.ADJUST_UP -> total = Math.addExact(total, a)
            Type.EXPENSE, Type.ADJUST_DOWN -> total = Math.subtractExact(total, a)
            Type.DEPOSIT -> saved = Math.addExact(saved, a)
            Type.WITHDRAW -> saved = Math.subtractExact(saved, a)
        }
        return Summary(total, saved)
    }
    fun valid(e: Entry, s: Summary) = e.amount > 0 && when (e.type) {
        Type.DEPOSIT -> e.amount <= s.available
        Type.WITHDRAW -> e.amount <= s.savings
        else -> true
    }
    fun forecast(spent: Long, elapsed: Int, days: Int): Long? =
        if (elapsed < 3 || spent <= 0) null else Math.multiplyExact(spent, days.toLong()) / elapsed
    fun monthStart(day: LocalDate, startDay: Int): LocalDate {
        val m = if (day.dayOfMonth >= startDay) day else day.minusMonths(1)
        return m.withDayOfMonth(minOf(startDay, m.lengthOfMonth()))
    }
}
