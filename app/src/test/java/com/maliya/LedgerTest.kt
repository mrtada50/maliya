package com.maliya
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LedgerTest {
    private val s = Ledger.summary(listOf(Entry(Type.OPENING, 100_000), Entry(Type.INCOME, 50_000),
        Entry(Type.EXPENSE, 20_000), Entry(Type.DEPOSIT, 40_000), Entry(Type.WITHDRAW, 10_000), Entry(Type.ADJUST_DOWN, 5_000)))
    @Test fun savingsNotCountedTwice() { assertEquals(125_000L, s.total); assertEquals(30_000L, s.savings); assertEquals(95_000L, s.available) }
    @Test fun rejectsBadAmounts() {
        assertFalse(Ledger.valid(Entry(Type.EXPENSE, 0), s))
        assertFalse(Ledger.valid(Entry(Type.WITHDRAW, 30_001), s))
        assertFalse(Ledger.valid(Entry(Type.DEPOSIT, 95_001), s))
    }
    @Test fun forecastNeedsData() {
        assertNull(Ledger.forecast(10_000, 2, 30))
        assertEquals(100_000L, Ledger.forecast(10_000, 3, 30))
    }
    @Test fun financialMonth() {
        assertEquals(LocalDate.of(2026, 11, 25), Ledger.monthStart(LocalDate.of(2026, 12, 24), 25))
        assertEquals(LocalDate.of(2026, 12, 25), Ledger.monthStart(LocalDate.of(2026, 12, 25), 25))
    }
}
