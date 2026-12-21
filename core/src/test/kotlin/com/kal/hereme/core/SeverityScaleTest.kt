package com.kal.hereme.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SeverityScaleTest {

    @Test
    fun `digit count picks the tier`() {
        assertEquals(Severity.SPARK, SeverityScale.of(Paise.ofRupees(1)))
        assertEquals(Severity.SPARK, SeverityScale.of(Paise.ofRupees(9)))
        assertEquals(Severity.SLASH, SeverityScale.of(Paise.ofRupees(10)))
        assertEquals(Severity.SLASH, SeverityScale.of(Paise.ofRupees(99)))
        assertEquals(Severity.ACID, SeverityScale.of(Paise.ofRupees(100)))
        assertEquals(Severity.ACID, SeverityScale.of(Paise.ofRupees(999)))
        assertEquals(Severity.BLAST, SeverityScale.of(Paise.ofRupees(1_000)))
        assertEquals(Severity.BLAST, SeverityScale.of(Paise.ofRupees(9_999)))
        assertEquals(Severity.CATACLYSM, SeverityScale.of(Paise.ofRupees(10_000)))
        assertEquals(Severity.CATACLYSM, SeverityScale.of(Paise.ofRupees(5_00_000)))
    }

    @Test
    fun `paise below a rupee round down into the amount's tier`() {
        // ₹99.99 is still two digits of rupees.
        assertEquals(Severity.SLASH, SeverityScale.of(Paise(9_999)))
        // ₹100.00 exactly tips into three digits.
        assertEquals(Severity.ACID, SeverityScale.of(Paise(10_000)))
    }

    @Test
    fun `sign does not matter — a debit and a credit of the same size match`() {
        assertEquals(SeverityScale.of(Paise.ofRupees(80)), SeverityScale.of(Paise.ofRupees(-80)))
    }
}
