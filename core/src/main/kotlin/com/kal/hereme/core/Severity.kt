package com.kal.hereme.core

import kotlin.math.abs

/**
 * How dramatic the on-screen reaction to a payment should be.
 *
 * The idea is that spending should *feel* like something, and feel like more when it is
 * more. A ₹7 chai is a spark; ₹80 is a blade through the number; ₹400 is acid eating it;
 * ₹3,000 is an explosion; ₹20,000 is a cataclysm. Tiers follow the digit count of the
 * rupee amount, which is how people actually read the size of a spend.
 */
enum class Severity {
    SPARK,      // ₹1–9      one digit   — a flick of sparks
    SLASH,      // ₹10–99    two digits  — a fiery sword cuts the number
    ACID,       // ₹100–999  three digits— an acid burst dissolves it
    BLAST,      // ₹1,000–9,999 four digits — an explosion
    CATACLYSM,  // ₹10,000+  five digits+ — lightning shatters it
}

object SeverityScale {

    /** Classifies a payment amount by how many rupee digits it has. */
    fun of(amount: Paise): Severity {
        val rupees = abs(amount.raw) / 100L
        return when {
            rupees < 10L -> Severity.SPARK
            rupees < 100L -> Severity.SLASH
            rupees < 1_000L -> Severity.ACID
            rupees < 10_000L -> Severity.BLAST
            else -> Severity.CATACLYSM
        }
    }
}
