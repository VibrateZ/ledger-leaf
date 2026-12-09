package com.ledgerleaf.app.capture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class ReceiptStatus(val label: String) {
    Reading("正在检查"),
    Unrecognized("内容未识别为支付凭证"),
    Queued("已进入待确认"),
    Duplicate("已处理过"),
    StorageError("本机保存失败"),
}

internal data class PaymentNoticeStatus(
    val provider: String,
    val postedAt: Long,
    val result: ReceiptStatus,
)

internal data class PaymentListenerStatus(
    val connected: Boolean = false,
    val latest: PaymentNoticeStatus? = null,
)

internal object PaymentListenerHealth {
    private val current = MutableStateFlow(PaymentListenerStatus())
    val state = current.asStateFlow()

    fun connection(connected: Boolean) = current.update { it.copy(connected = connected) }

    fun received(provider: PaymentProvider, postedAt: Long): PaymentNoticeStatus {
        val notice = PaymentNoticeStatus(provider.label, postedAt, ReceiptStatus.Reading)
        current.update { it.copy(latest = notice) }
        return notice
    }

    fun complete(notice: PaymentNoticeStatus, status: ReceiptStatus) {
        current.update {
            if (it.latest == notice) it.copy(latest = notice.copy(result = status)) else it
        }
    }
}
