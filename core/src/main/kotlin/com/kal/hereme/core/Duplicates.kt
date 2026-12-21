package com.kal.hereme.core

import kotlin.math.abs

/**
 * Pulls the bank's transaction reference out of a payment message.
 *
 * Indian bank and UPI messages carry one in a handful of shapes — "Ref 624588859542",
 * "UPI Ref No: 4567…", "RRN 1234…", "UTR: …", "Txn ID T24…". It is the one thing that
 * identifies a transaction regardless of which app showed the message, which is why
 * it anchors duplicate detection.
 */
object TransactionRef {

    private val PATTERN = Regex(
        """\b(?:upi\s*)?(?:ref(?:erence)?|rrn|utr|txn|transaction)\.?\s*""" +
            """(?:no\.?|number|id|#)?\s*[:.\-]?\s*([A-Za-z0-9]*\d[A-Za-z0-9]{5,})""",
        RegexOption.IGNORE_CASE,
    )

    fun extract(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return PATTERN.find(text)?.groupValues?.get(1)?.uppercase()
    }
}

/** One payment the app has already seen and counted (or recognised as a duplicate). */
data class SeenTransaction(
    val reference: String?,
    val amount: Paise,
    val direction: Direction,
    val at: Long,
)

enum class DuplicateReason { SAME_REFERENCE, SAME_AMOUNT_RECENTLY }

data class DuplicateMatch(val reason: DuplicateReason, val original: SeenTransaction)

/**
 * Decides whether an incoming payment message describes a transaction already counted.
 *
 * One payment routinely produces several notifications: the bank SMS shown by both the
 * Messages app and Truecaller, the payment app's own confirmation, and re-posts when a
 * notification updates. Each of those used to move the balance. The rules:
 *
 * 1. Same reference number → same transaction, however far apart and from whichever app.
 * 2. Same amount and direction within [SAME_AMOUNT_WINDOW_MILLIS] → same transaction,
 *    because a payment app's confirmation has no reference to compare. The exception is
 *    when both carry *different* references: those are provably two payments, so two
 *    genuine ₹10 purchases a minute apart still both count.
 * 3. Anything else is new — the same amount later on is a new payment.
 */
object DuplicateDetector {

    const val SAME_AMOUNT_WINDOW_MILLIS = 3L * 60L * 1000L
    const val REFERENCE_MEMORY_MILLIS = 7L * 24L * 60L * 60L * 1000L

    fun check(candidate: SeenTransaction, recent: List<SeenTransaction>): DuplicateMatch? {
        for (seen in recent) {
            val apart = abs(candidate.at - seen.at)

            if (candidate.reference != null &&
                candidate.reference == seen.reference &&
                apart <= REFERENCE_MEMORY_MILLIS
            ) {
                return DuplicateMatch(DuplicateReason.SAME_REFERENCE, seen)
            }
        }

        for (seen in recent) {
            val apart = abs(candidate.at - seen.at)
            if (seen.amount != candidate.amount) continue
            if (seen.direction != candidate.direction) continue
            if (apart > SAME_AMOUNT_WINDOW_MILLIS) continue

            val bothReferenced = candidate.reference != null && seen.reference != null
            if (bothReferenced && candidate.reference != seen.reference) continue

            return DuplicateMatch(DuplicateReason.SAME_AMOUNT_RECENTLY, seen)
        }

        return null
    }
}
