package com.kal.hereme.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.kal.hereme.core.Direction
import com.kal.hereme.core.DuplicateDetector
import com.kal.hereme.core.DuplicateMatch
import com.kal.hereme.core.DuplicateReason
import com.kal.hereme.core.EntryType
import com.kal.hereme.core.Money
import com.kal.hereme.core.PaymentParser
import com.kal.hereme.core.SeenTransaction
import com.kal.hereme.data.AppSettings
import com.kal.hereme.data.BalanceRepository
import com.kal.hereme.hereMe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Where the balance learns that money moved.
 *
 * This reads the confirmation notification the payment app has already posted, rather
 * than watching what gets typed inside it. Watching the typing would mean an
 * AccessibilityService reading another app's input field — the same API a keylogger
 * uses, which payment apps actively detect and which breaks on every redesign. The
 * notification arrives about a second later and keeps working.
 */
class PaymentNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * One notification at a time. The Messages copy and the Truecaller copy of a bank SMS
     * arrive within milliseconds of each other; processed in parallel, both would check
     * for duplicates before either had been saved, and both would count.
     */
    private val gate = Mutex()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        if (notification.isOngoing) return

        val packageName = notification.packageName ?: return
        if (packageName == this.packageName) return

        val extras = notification.notification?.extras ?: return
        val title = extras.getCharSequence(NotificationCompat.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT)?.toString()

        scope.launch { gate.withLock { handle(packageName, title, text, bigText) } }
    }

    private suspend fun handle(
        packageName: String,
        title: String?,
        text: String?,
        bigText: String?,
    ) {
        val app = applicationContext.hereMe
        val settings: AppSettings = app.settings.settings.first()

        val watched = packageName in settings.watchedPackages
        val financial = PaymentParser.looksFinancial(title, text, bigText)

        // Ignore everything that is neither from a watched app nor looks like money — most
        // of what a phone posts. Anything past this point is worth a line in the debug log.
        if (!watched && !financial) return

        val payment = PaymentParser.parse(packageName, title, text, bigText)

        // Has this transaction already been counted — from this app, another app, or a
        // re-post? Checked against the database, so it holds across listener restarts.
        val now = System.currentTimeMillis()
        val duplicate = if (payment != null && watched) {
            DuplicateDetector.check(
                SeenTransaction(payment.reference, payment.amount, payment.direction, now),
                app.repository.recentSeenTransactions(now),
            )
        } else {
            null
        }

        var applied = false
        val outcome: String = when {
            payment == null ->
                "Seen, but no amount/direction recognised"

            !watched ->
                "Recognised ${direction(payment.direction)} ${Money.format(payment.amount)} — " +
                    "but this app isn't watched yet. Tap “Watch this app”."

            duplicate != null ->
                describeDuplicate(duplicate, now)

            else -> {
                app.repository.record(
                    delta = payment.delta,
                    type = EntryType.AUTO_PAYMENT,
                    counterparty = payment.counterparty,
                    sourcePackage = packageName,
                    rawText = listOfNotNull(title, text, bigText).distinct().joinToString(" · "),
                )
                applied = true
                // The bubble is watching the ledger, so recording the entry is all it takes
                // for the number on screen to start draining.
                "Applied ${direction(payment.direction)} ${Money.format(payment.amount)}"
            }
        }

        app.repository.logNotification(packageName, title, text, bigText, outcome, applied)
    }

    private fun direction(d: Direction): String = if (d == Direction.DEBIT) "−" else "+"

    /** Says why something was skipped, so the Debug tab explains every non-count. */
    private fun describeDuplicate(match: DuplicateMatch, now: Long): String {
        val prefix = BalanceRepository.DUPLICATE_OUTCOME_PREFIX
        val original = match.original
        val ago = ago(now - original.at)
        return when (match.reason) {
            DuplicateReason.SAME_REFERENCE ->
                "$prefix — ref ${original.reference} was already counted $ago. Not counted again."

            DuplicateReason.SAME_AMOUNT_RECENTLY ->
                "$prefix — the same ${direction(original.direction)}${Money.format(original.amount)} " +
                    "was counted $ago. Treated as the same payment, not counted again."
        }
    }

    private fun ago(millis: Long): String {
        val seconds = (millis / 1000L).coerceAtLeast(0L)
        return when {
            seconds < 90L -> "${seconds}s ago"
            seconds < 90L * 60L -> "${seconds / 60L} min ago"
            seconds < 48L * 3600L -> "${seconds / 3600L} h ago"
            else -> "${seconds / 86400L} days ago"
        }
    }
}
