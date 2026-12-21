package com.kal.hereme.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionRefTest {

    @Test
    fun `reads the reference out of the HDFC SMS you actually received`() {
        val sms = "[6 unread]Sent Rs.10.00 From HDFC Bank A/C *5489 To GHANSHYAM MOHANLAL SHADIJ " +
            "On 02/09/26 Ref 624588859542 Not You? Call 18002586161/SMS BLOCK UPI to 7308080808"
        assertEquals("624588859542", TransactionRef.extract(sms))
    }

    @Test
    fun `reads the common bank and UPI shapes`() {
        assertEquals("456712345678", TransactionRef.extract("Rs.500 debited. UPI Ref No: 456712345678"))
        assertEquals("456712345678", TransactionRef.extract("UPI Ref: 456712345678 Avl Bal Rs.100"))
        assertEquals("612345678901", TransactionRef.extract("credited by Rs.200 RRN 612345678901"))
        assertEquals("HDFCR52024090212345", TransactionRef.extract("UTR: HDFCR52024090212345"))
        assertEquals("T2409021234567890", TransactionRef.extract("Txn ID T2409021234567890 successful"))
    }

    @Test
    fun `an account fragment, VPA, or a refund word is not a reference`() {
        assertNull(TransactionRef.extract("Sent Rs.10 From HDFC Bank A/C *5489"))
        assertNull(TransactionRef.extract("Paid to rahul@okaxis UPI ID rahul@okaxis"))
        assertNull(TransactionRef.extract("Your refund of Rs.500 is processed"))
        assertNull(TransactionRef.extract("You paid ₹112 to Rahul"))
        assertNull(TransactionRef.extract(null))
    }

    @Test
    fun `the parser attaches the reference to the payment`() {
        val payment = PaymentParser.parse(
            "com.android.mms", "HDFC Bank",
            "Sent Rs.10.00 From HDFC Bank A/C *5489 To SHOP On 02/09/26 Ref 624588859542",
        )
        assertEquals("624588859542", payment!!.reference)
    }
}
