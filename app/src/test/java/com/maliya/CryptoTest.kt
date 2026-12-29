package com.maliya
import org.junit.Assert.*
import org.junit.Test

class CryptoTest {
    private val sealed = Crypto.seal("data".toByteArray(), "secret")
    @Test fun roundTrip() = assertEquals("data", String(Crypto.open(sealed, "secret")))
    @Test fun wrongPasswordFails() { assertThrows(Exception::class.java) { Crypto.open(sealed, "wrong") } }
}
