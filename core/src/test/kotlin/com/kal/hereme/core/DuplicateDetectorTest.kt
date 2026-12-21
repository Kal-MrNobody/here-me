package com.kal.hereme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DuplicateDetectorTest {

    private val minute = 60_000L
    private val hour = 60L * minute

    private fun seen(rupees: Long, at: Long, ref: String? = null, dir: Direction = Direction.DEBIT) =
        SeenTransaction(ref, Paise.ofRupees(rupees), dir, at)

    // --- the real bug: one SMS shown by both Truecaller and Messages -------------------

    @Test
    fun `the same SMS from two apps counts once`() {
        val messagesCopy = seen(10, at = 0, ref = "624588859542")
        val truecallerCopy = seen(10, at = 2_000, ref = "624588859542")

        val match = DuplicateDetector.check(truecallerCopy, listOf(messagesCopy))

        assertNotNull(match)
        assertEquals(DuplicateReason.SAME_REFERENCE, match!!.reason)
    }

    @Test
    fun `a late re-post of the same reference is still caught hours later`() {
        val first = seen(500, at = 0, ref = "999888777666")
        val repost = seen(500, at = 5 * hour, ref = "999888777666")

        assertEquals(DuplicateReason.SAME_REFERENCE, DuplicateDetector.check(repost, listOf(first))!!.reason)
    }

    // --- payment app confirmation + bank SMS for one payment ---------------------------

    @Test
    fun `GPay confirmation then bank SMS for the same payment counts once`() {
        val gpay = seen(112, at = 0, ref = null)
        val bankSms = seen(112, at = 40_000, ref = "624588859542")

        assertEquals(DuplicateReason.SAME_AMOUNT_RECENTLY, DuplicateDetector.check(bankSms, listOf(gpay))!!.reason)
    }

    @Test
    fun `the same message added twice in a row is caught`() {
        val credit = seen(100, at = 0, dir = Direction.CREDIT)
        val again = seen(100, at = 1_000, dir = Direction.CREDIT)

        assertNotNull(DuplicateDetector.check(again, listOf(credit)))
    }

    // --- things that must still count ----------------------------------------------

    @Test
    fun `two genuine same-amount payments with different references both count`() {
        val chai1 = seen(10, at = 0, ref = "111111111111")
        val chai2 = seen(10, at = minute, ref = "222222222222")

        assertNull(DuplicateDetector.check(chai2, listOf(chai1)))
    }

    @Test
    fun `the same amount after the window is a new payment`() {
        val morning = seen(50, at = 0)
        val later = seen(50, at = DuplicateDetector.SAME_AMOUNT_WINDOW_MILLIS + 1)

        assertNull(DuplicateDetector.check(later, listOf(morning)))
    }

    @Test
    fun `a debit and a credit of the same amount are different transactions`() {
        val sent = seen(100, at = 0, dir = Direction.DEBIT)
        val received = seen(100, at = 5_000, dir = Direction.CREDIT)

        assertNull(DuplicateDetector.check(received, listOf(sent)))
    }

    @Test
    fun `a different amount at the same moment is a different payment`() {
        assertNull(DuplicateDetector.check(seen(80, at = 0), listOf(seen(81, at = 0))))
    }

    @Test
    fun `nothing seen before means new`() {
        assertNull(DuplicateDetector.check(seen(10, at = 0, ref = "123456789012"), emptyList()))
    }
}
