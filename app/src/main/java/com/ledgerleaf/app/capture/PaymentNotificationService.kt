package com.ledgerleaf.app.capture

import android.app.Notification
import android.database.sqlite.SQLiteException
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.ledgerleaf.app.data.LedgerStore
import com.ledgerleaf.app.intake.PaymentIntake
import com.ledgerleaf.app.intake.PaymentIntakePayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PaymentNotificationService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val paymentIntake by lazy { PaymentIntake(LedgerStore.get(applicationContext)) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        PaymentListenerHealth.connection(true)
    }

    override fun onListenerDisconnected() {
        PaymentListenerHealth.connection(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val provider = PaymentProvider.entries.firstOrNull { it.packageName == sbn.packageName } ?: return
        val notification = sbn.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val notificationKey = sbn.key
        val postTime = sbn.postTime
        val notice = PaymentListenerHealth.received(provider, postTime)

        scope.launch {
            val receipt = notification.receipt(provider, notificationKey, postTime)
            val result = if (receipt == null) {
                ReceiptStatus.Unrecognized
            } else try {
                if (paymentIntake.submit(receipt.toJson())) ReceiptStatus.Queued
                else ReceiptStatus.Duplicate
            } catch (_: SQLiteException) {
                ReceiptStatus.StorageError
            }
            PaymentListenerHealth.complete(notice, result)
        }
    }

    override fun onDestroy() {
        PaymentListenerHealth.connection(false)
        scope.cancel()
        super.onDestroy()
    }

    private fun Notification.receipt(
        provider: PaymentProvider,
        notificationKey: String,
        postTime: Long,
    ): PaymentIntakePayload? {
        val extras = extras ?: return null
        val messaging = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(this)
        if (messaging != null) {
            if (messaging.isGroupConversation) return null
            val latest = messaging.messages.lastOrNull() ?: return null
            val sender = latest.person?.name?.toString() ?: return null
            val text = latest.text?.toString() ?: return null
            val isChatTransfer = provider == PaymentProvider.WeChat && PaymentNotificationParser.isWeChatChatTransfer(text)
            if (!PaymentNotificationParser.isPaymentHeading(provider, sender) && !isChatTransfer) return null
            return PaymentNotificationParser.parse(
                provider, notificationKey, postTime, listOf(sender), listOf(text),
                eventTime = latest.timestamp.takeIf { it > 0 } ?: postTime,
            )
        }

        val titles = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
        )
        val inboxLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map(CharSequence::toString)
        if (!inboxLines.isNullOrEmpty()) {
            return PaymentNotificationParser.parseInbox(provider, notificationKey, postTime, titles, inboxLines)
        }
        val details = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString(),
        )
        return PaymentNotificationParser.parse(provider, notificationKey, postTime, titles, details, coalesceUpdates = true)
    }
}
