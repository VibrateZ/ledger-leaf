package com.ledgerleaf.app.capture

import com.ledgerleaf.app.intake.IntakeSource
import com.ledgerleaf.app.intake.PaymentIntakePayload
import com.ledgerleaf.app.model.CategoryInference
import com.ledgerleaf.app.model.EntryKind
import java.security.MessageDigest
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

internal enum class PaymentProvider(val packageName: String, val label: String) {
    WeChat("com.tencent.mm", "微信支付"),
    Alipay("com.eg.android.AlipayGphone", "支付宝"),
}

internal object PaymentNotificationParser {
    private const val AMOUNT = """(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\.[0-9]{1,2})?"""
    private const val MERCHANT =
        """商户全称|商户名称|商户简称|商户名|商家名称|消费商户|消费商家|收款商户|交易商户|交易商家|扣款商户|门店名称|门店|商户|商家|交易对方"""
    private const val EXPENSE_MERCHANT = """$MERCHANT|收款方名称|收款单位|收款对象|收款方|收款人|扣费项目|扣款项目|服务名称|订购服务|消费项目"""
    private const val INCOME_MERCHANT = """$MERCHANT|付款方名称|付款对象|对方账户|付款方|付款人|转账方|转出方|转出账户"""
    private const val ITEM_LABEL = """商品说明|商品名称|商品描述|消费名称|商品/服务|商品"""
    private const val NEXT_FIELD =
        """$EXPENSE_MERCHANT|付款方名称|付款对象|对方账户|付款方|付款人|转账方|转出方|转出账户|(?:实付|实收|支付|付款|收款|到账|转账|退款|退回|扣款|扣费|扣除|代扣|代付|交易|消费|订单)?金额|(?:支付|付款|收款|到账|转账|退款|扣款|扣费|交易|通知)?时间|(?:微信支付|支付宝)?(?:支付|交易|业务|账单|退款|转账)(?:订单|单)?号|流水号|商家订单号|商户订单号|商户单号|订单号|付款方式|支付方式|扣款方式|扣款渠道|扣款账户|扣费账号|退款方式|退回方式|$ITEM_LABEL|备注|交易状态|扣费说明"""

    private val foldedCountPrefix = Regex("""^(?:\[\d+条\]|【\d+条】)\s*""")
    private val weChatHeadline = Regex(
        """^(?:微信支付(?:[ ·-]*(?:(?:支付|付款|扣费|扣款|退款|转账)?凭证|(?:支付|付款|扣费|扣款|交易|收款|到账|退款|退回|转账|亲属卡交易)?(?:通知|提醒)|(?:支付|扣费|扣款|自动扣费|自动扣款|退款|转账)?成功|收款(?:到账|成功)|退款(?:到账|成功)|转账(?:到账|收款)))?|微信收款商业版|微信收款助手|微信转账|腾讯乘车码|微信车主服务|亲属卡(?:消费|交易)?(?:提醒|通知)|(?:自动扣费|自动扣款|扣费|扣款|免密支付)(?:成功)?(?:通知|提醒))(?:\s*:.*)?$""",
    )
    private val alipayHeadline = Regex(
        """^(?:支付宝(?:[ ·-]*(?:(?:支付|付款|扣费|扣款|退款|转账)凭证|(?:支付|付款|交易|动账|消费|扣款|扣费|收款|到账|退款|退回|转账|亲情卡交易)?(?:通知|提醒)|(?:支付|付款|扣款|扣费|自动扣款|退款|转账)成功|收款(?:到账|成功)|退款(?:到账|成功)|转账(?:到账|收款)))?|支付宝收钱码|转账通知|转账到账|(?:交易|动账|支出|消费|扣款|扣费|自动扣款|自动续费|免密支付|先享后付|亲情卡|花呗|收款|入账|到账|退款|账单|支付|付款)(?:成功)?(?:提醒|通知))(?:\s*:.*)?$""",
    )
    private val unsupported = Regex(
        """(?:待|未)(?:支付|付款|收款|确认收款)|请(?:您|你|及时|尽快)?(?:确认)?(?:支付|付款|收款|领取|手动还款|还款)|向(?:你|您)发起|(?:支付|付款|收款|退款|转账|扣款|扣费)(?:失败|超时|取消|关闭|过期|申请已提交|处理中)|(?:扣款|扣费)预提醒|将于[^\r\n]{0,20}?(?:自动续费|自动扣款|扣费|扣款)|即将(?:自动续费|自动扣款|扣费|扣款)|预计(?:扣除|扣款|扣费)|本期账单已出账|本期应还|最后还款日|还款提醒|转入(?:余额宝|零钱通)|从(?:余额宝|零钱通)转出|红包|验证码|港币|港元|美元|美金|欧元|日元|英镑|澳元|新台币|新加坡元|HKD|USD|EUR|JPY|GBP|AUD|TWD|SGD""",
        RegexOption.IGNORE_CASE,
    )
    private val conditionalRefund = Regex("""(?:如|若)(?:需(?:要)?|想要|要)(?:申请)?退款(?=[\s,，。；;]|请|可|$)""")
    private val promoTail = Regex(
        """(?:[，,。；;！!\s]+)(?:可|点击|立即|前往|去)?(?:领(?:取)?(?:最高|随机|专属|现金|支付|消费)?|抽(?:取)?|赢(?:取)?|瓜分|送(?:你|您)?|满[0-9.]+元(?:可|立|减|提现|使用|返)|立减|随机减|返现|赚(?:最高)?)[^\r\n]*""",
    )
    private val balanceNoiseTail = Regex(
        """(?:[，,。；;\s]+)(?:当前(?:账户)?(?:可用)?(?:余额|零钱)|账户(?:可用)?余额|剩余零钱|本月已消费|还可(?:使用)?额度|可用额度|累计收益)[^\r\n，,。；;]*""",
    )
    private val expenseCountedAmount = Regex(
        """(?:你|您)?(?:有)?一笔[ \t]*(?:人民币[ \t]*)?(?:¥[ \t]*($AMOUNT)(?![0-9.]|,[0-9])|($AMOUNT)[ \t]*元)(?:的)?(?:支出|消费|付款|支付|扣款|扣费|代扣)""",
    )
    private val incomeCountedAmount = Regex(
        """(?:你|您)?(?:有)?一笔[ \t]*(?:人民币[ \t]*)?(?:¥[ \t]*($AMOUNT)(?![0-9.]|,[0-9])|($AMOUNT)[ \t]*元)(?:的)?(?:收入|收款|进账|入账|到账|转账)""",
    )
    private val refundCountedAmount = Regex(
        """(?:你|您)?(?:有)?一笔[ \t]*(?:人民币[ \t]*)?(?:¥[ \t]*($AMOUNT)(?![0-9.]|,[0-9])|($AMOUNT)[ \t]*元)(?:的)?(?:退款|退回)""",
    )
    private val expense = Regex(
        """(?:支付|付款|消费|扣款|扣费|代扣|自动扣款|自动扣费|先享后付|乘车扣费)成功|成功(?:支付|付款|扣款|扣费|扣除|代扣)|已(?:支付|付款|消费|支出|扣款|扣费|扣除|自动扣款|自动扣费|自动扣除|代扣|代付|完成(?:本期)?自动扣款|使用花呗支付)|(?:支付|付款|扣费|扣款)凭证|亲(?:属|情)卡(?:交易|消费)|(?:支出|消费|扣款|扣费|扣除|代扣|代付)[ \t]*[:：]?[ \t]*(?:人民币[ \t]*)?(?:¥[ \t]*$AMOUNT|$AMOUNT[ \t]*元)""",
    )
    private val income = Regex(
        """收款成功|成功收款|收款到账|已收款|到账成功|到账人民币|收到付款|收到(?:一笔)?(?:新)?(?:收款|转账)|转账(?:收款)?(?:成功|到账)|已收(?:到)?转账|转账已(?:收款|到账|存入)|向(?:你|您)(?:转账|付款)|微信支付收款|已发放昨日收益""",
    )
    private val refund = Regex(
        """退款成功|退款到账|已(?:全额|部分)?退款|全额退款|部分退款|收到退款|成功退款|退款通知|退款已到账|已成功发起退款|原路退回|退回(?:至|到)?(?:零钱|余额|银行卡|原支付|花呗|账户)""",
    )
    private val namedPayment = Regex(
        """(?:(?:你|您)?(?:已)?向|付款给|支付给|成功向)([^\r\n，,；;。:：]+?)(?:成功)?(?:支付|付款)?(?:了|成功)?(?=[ \t]*(?:人民币[ \t]*)?(?:[¥￥]|$AMOUNT[ \t]*元))|(?:(?:你|您)?(?:已)?在)([^\r\n，,；;。:：]+?)(?:成功)?(?:消费|支付|付款|完成消费)(?:了|成功)?(?=[ \t]*(?:人民币[ \t]*)?(?:[¥￥]|$AMOUNT[ \t]*元))|(?:订购的|开通的)([^\r\n，,；;。:：]+?)(?:已(?:通过[^\r\n，,；;。]+?)?(?:自动|成功)?(?:扣款|扣费|代扣|完成))|([^\r\n，,；;。:：]+?)使用(?:你的)?亲(?:属|情)卡(?:消费|付款)""",
    )
    private val namedIncome = Regex(
        """(?:收到|来自)([^\r\n，,；;。:：]+?)(?:的)?(?:付款|收款|支付|转账)(?=[ \t]*(?:人民币[ \t]*)?(?:[¥￥]|$AMOUNT[ \t]*元))|(?:^|[\r\n，,；;。:：])(?:好友)?([^\r\n，,；;。:：]+?)(?:通过扫码)?向(?:你|您)(?:转账|付款)(?=[ \t]*(?:人民币[ \t]*)?(?:[¥￥]|$AMOUNT[ \t]*元))""",
    )
    private val namedRefund = Regex(
        """(?:收到|来自)([^\r\n，,；;。:：]+?)(?:的)?(?:全额|部分)?退款(?=[ \t]*(?:人民币[ \t]*)?(?:[¥￥]|$AMOUNT[ \t]*元))|([^\r\n，,；;。:：]+?)(?:已)?(?:全额|部分)?退款(?=[ \t]*(?:人民币[ \t]*)?(?:[¥￥]|$AMOUNT[ \t]*元))|你在([^\r\n，,；;。:：]+?)购买的商品已(?:成功)?(?:发起)?退款""",
    )
    private val amounts = Regex(
        """(?<![-−])¥[ \t]*($AMOUNT)(?![0-9.]|,[0-9])|(?<![0-9.,¥\-−])($AMOUNT)[ \t]*元""",
    )
    private const val EXPENSE_ACTUAL = "实付(?:金额)?"
    private const val INCOME_ACTUAL = "实收(?:金额)?"
    private const val REFUND_ACTUAL = "退款(?:金额)?|退回(?:金额)?"
    private const val EXPENSE_SETTLEMENT = "支付金额|付款金额|消费金额|扣款金额|扣费金额|扣除金额|代扣金额|代付金额|消费总额"
    private const val INCOME_SETTLEMENT = "到账金额|收款金额|转账金额|昨日收益"
    private val expenseActual = settlementAmount(EXPENSE_ACTUAL)
    private val incomeActual = settlementAmount(INCOME_ACTUAL)
    private val refundActual = settlementAmount(REFUND_ACTUAL)
    private val expenseSettlement = settlementAmount(EXPENSE_SETTLEMENT)
    private val incomeSettlement = settlementAmount(INCOME_SETTLEMENT)
    private val expenseResultAmount = resultAmount(
        "支付成功|付款成功|消费成功|扣款成功|扣费成功|代扣成功|已支付|已付款|已支出|已消费|已扣款|已扣费|已扣除|已自动扣款|已自动扣费|已自动扣除|已成功扣除|已成功代扣|已代扣|已代付(?:停车费)?|支出|消费|扣款|扣费|扣除|代扣|代付|支付|付款",
    )
    private val incomeResultAmount = resultAmount(
        "收款成功|成功收款|收款到账|已收款|已到账|到账成功|到账|收款|转账到账|转账成功|转账收款|收到转账|收到一笔转账|向(?:你|您)(?:转账|付款)|已发放昨日收益|微信支付收款|转账",
    )
    private val refundResultAmount = resultAmount("退款成功|退款到账|已退款|全额退款|部分退款|收到退款|退回|退款")
    private val conciseReceipt = Regex(
        """^(?:(?:微信支付|支付宝)\s*:?\s*)?(?:收款到账|收款|成功收款|已到账|到账|转账到账|收到转账)\s*[:：]?\s*(?:人民币\s*)?(?:¥\s*$AMOUNT|$AMOUNT\s*元)(?![0-9.]|,[0-9])""",
    )
    private val weChatChatTransferReceipt = Regex(
        """(?:\[转账\]|【转账】)\s*(?:已收款|朋友已确认收款|已存入零钱)""",
    )
    private val alipayResultTitle = Regex(
        """^(?:支付成功|付款成功|消费成功|扣款成功|扣费成功|自动扣款成功|收款成功|成功收款|收款到账|退款成功|退款到账|转账成功|转账到账|收到转账)(?:\s*:.*)?$""",
    )
    private val primaryTradeReference = Regex(
        """(?:^|[\s，,；;|])(?:微信支付单号|支付宝交易号|交易订单号|交易单号|退款单号|支付单号|交易号|业务单号|流水号)\s*[:：]?\s*([A-Za-z0-9_-]{8,64})(?![A-Za-z0-9_-])""",
    )
    private val fallbackTradeReference = Regex(
        """(?:^|[\s，,；;|])(?:商家订单号|商户订单号|商户单号|订单号)\s*[:：]\s*([A-Za-z0-9_-]{8,64})(?![A-Za-z0-9_-])""",
    )
    private val expenseMerchant = merchantField(EXPENSE_MERCHANT)
    private val incomeMerchant = merchantField(INCOME_MERCHANT)
    private val itemMerchant = merchantField(ITEM_LABEL)
    private val inboxField = Regex("""^(?:您的|你的)?(?:本次)?($NEXT_FIELD|实付|实收|优惠金额|账户余额|余额)\s*:\s*.+$""")
    private val inboxMerchantLabel = Regex("""$EXPENSE_MERCHANT|付款方名称|付款方""")
    private val inboxActualLabel = Regex("""$EXPENSE_ACTUAL|$INCOME_ACTUAL|$REFUND_ACTUAL""")
    private val inboxSettlementLabel = Regex("""$EXPENSE_SETTLEMENT|$INCOME_SETTLEMENT""")
    private val inboxResult = Regex(
        """^(?:付款成功|支付成功|消费成功|已付款|已支付|收款成功|收款到账|成功收款|已收款|已到账|到账成功|退款成功|退款到账|已退款)(?:[ \t]*:?[ \t]*(?:人民币[ \t]*)?(?:¥[ \t]*$AMOUNT|$AMOUNT[ \t]*元))?[。.]?$""",
    )

    fun parse(
        provider: PaymentProvider,
        notificationKey: String,
        postTime: Long,
        titles: List<String>,
        details: List<String>,
        eventTime: Long = postTime,
        coalesceUpdates: Boolean = false,
    ): PaymentIntakePayload? {
        val normalizedTitles = titles.map(::normalize).filter(String::isNotEmpty)
        val normalizedDetails = details.map(::normalize).filter(String::isNotEmpty)
        val hasHeading = normalizedTitles.any {
            isPaymentHeading(provider, it) || provider == PaymentProvider.Alipay && alipayResultTitle.matches(it)
        }
        val isWeChatChatTransfer = provider == PaymentProvider.WeChat &&
            normalizedDetails.any(weChatChatTransferReceipt::containsMatchIn)
        if (!hasHeading && !isWeChatChatTransfer) {
            if (!genericTitles(provider, normalizedTitles) ||
                normalizedDetails.none { hasPaymentPrefix(provider, it) }
            ) return null
        }

        val text = (normalizedTitles + normalizedDetails).distinct().joinToString("\n")
        val scrubbedText = balanceNoiseTail.replace(
            promoTail.replace(conditionalRefund.replace(text, ""), ""),
            "",
        )
        if (unsupported.containsMatchIn(scrubbedText)) return null
        val namedMerchants = namedPayment.findAll(scrubbedText).mapNotNull { match ->
            match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.let(::cleanExtractedMerchant)
        }.toList()
        val namedPayers = namedIncome.findAll(scrubbedText).mapNotNull { match ->
            match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.let(::cleanExtractedMerchant)
        }.toList()
        val namedRefundMerchants = namedRefund.findAll(scrubbedText).mapNotNull { match ->
            match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.let(::cleanExtractedMerchant)
        }.toList()
        val isRefund = refund.containsMatchIn(scrubbedText) ||
            refundCountedAmount.containsMatchIn(scrubbedText) ||
            namedRefundMerchants.isNotEmpty()
        val isIncome = !isRefund && (
            income.containsMatchIn(scrubbedText) ||
                incomeCountedAmount.containsMatchIn(scrubbedText) ||
                namedPayers.isNotEmpty() ||
                isWeChatChatTransfer ||
                (normalizedTitles + normalizedDetails).any(conciseReceipt::containsMatchIn)
            )
        val isExpense = !isRefund && !isIncome && (
            expense.containsMatchIn(scrubbedText) ||
                expenseCountedAmount.containsMatchIn(scrubbedText) ||
                namedMerchants.isNotEmpty()
            )
        val kind = when {
            isRefund -> EntryKind.Refund
            isExpense -> EntryKind.Expense
            isIncome -> EntryKind.Income
            else -> return null
        }

        val amountFen = when (kind) {
            EntryKind.Refund -> refundActual.findAmounts(scrubbedText)
                .ifEmpty { refundCountedAmount.findAmounts(scrubbedText) }
                .ifEmpty { refundResultAmount.findAmounts(scrubbedText) }
                .ifEmpty { incomeSettlement.findAmounts(scrubbedText) }
                .ifEmpty { amounts.findAmounts(scrubbedText) }
                .singleOrNull()
            EntryKind.Expense -> expenseActual.findAmounts(scrubbedText)
                .ifEmpty { expenseSettlement.findAmounts(scrubbedText) }
                .ifEmpty { expenseCountedAmount.findAmounts(scrubbedText) }
                .ifEmpty { expenseResultAmount.findAmounts(scrubbedText) }
                .ifEmpty { amounts.findAmounts(scrubbedText) }
                .singleOrNull()
            EntryKind.Income -> incomeActual.findAmounts(scrubbedText)
                .ifEmpty { incomeSettlement.findAmounts(scrubbedText) }
                .ifEmpty { incomeCountedAmount.findAmounts(scrubbedText) }
                .ifEmpty { incomeResultAmount.findAmounts(scrubbedText) }
                .ifEmpty { amounts.findAmounts(scrubbedText) }
                .singleOrNull()
        } ?: return null

        val labeledMerchants = when (kind) {
            EntryKind.Refund -> (expenseMerchant.findAll(scrubbedText) + incomeMerchant.findAll(scrubbedText))
                .mapNotNull { cleanExtractedMerchant(it.groupValues[1]) }
                .distinct()
                .toList()
            EntryKind.Expense -> expenseMerchant.findAll(scrubbedText)
                .mapNotNull { cleanExtractedMerchant(it.groupValues[1]) }
                .distinct()
                .toList()
            EntryKind.Income -> incomeMerchant.findAll(scrubbedText)
                .mapNotNull { cleanExtractedMerchant(it.groupValues[1]) }
                .distinct()
                .toList()
        }
        val itemFallback = itemMerchant.findAll(scrubbedText)
            .mapNotNull { cleanExtractedMerchant(it.groupValues[1]) }
            .distinct()
            .toList()
        val naturalMerchants = when (kind) {
            EntryKind.Refund -> namedRefundMerchants
            EntryKind.Expense -> namedMerchants
            EntryKind.Income -> namedPayers
        }
        val chatSenderFallback = if (isWeChatChatTransfer) {
            normalizedTitles.firstOrNull { !genericTitles(provider, listOf(it)) && !isPaymentHeading(provider, it) }
                ?.let(::cleanExtractedMerchant)
        } else null
        val merchant = labeledMerchants.firstOrNull()
            ?: naturalMerchants.firstOrNull()
            ?: itemFallback.firstOrNull()
            ?: chatSenderFallback
            ?: ""
        val reference = primaryTradeReference.findAll(scrubbedText).map { it.groupValues[1] }.firstOrNull()
            ?: fallbackTradeReference.findAll(scrubbedText).map { it.groupValues[1] }.firstOrNull()
        val category = CategoryInference.infer(
            kind = kind,
            merchant = merchant,
            item = itemFallback.firstOrNull().orEmpty(),
        )
        val occurredAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(postTime), ZoneId.systemDefault())
        val subCategory = CategoryInference.inferSubCategory(
            category = category,
            occurredAt = occurredAt,
            merchant = merchant,
            item = itemFallback.firstOrNull().orEmpty(),
        )
        val identity = if (reference == null) {
            "${provider.packageName}\u0000notification\u0000$notificationKey\u0000$eventTime"
        } else {
            "${provider.packageName}\u0000trade\u0000$reference"
        }
        val revisionKey = if (coalesceUpdates && reference == null) {
            fingerprint("${provider.packageName}\u0000notification-revision\u0000$notificationKey\u0000$text")
        } else null

        return PaymentIntakePayload(
            source = IntakeSource.Notification,
            sourcePackage = provider.packageName,
            sourceLabel = provider.label,
            kind = kind,
            amountFen = amountFen,
            occurredAtMs = postTime,
            eventId = fingerprint(identity),
            merchant = merchant.takeIf(String::isNotEmpty),
            category = category,
            subCategory = subCategory,
            revisionKey = revisionKey,
            tradeRef = reference.orEmpty(),
        )
    }

    fun parseInbox(
        provider: PaymentProvider,
        notificationKey: String,
        postTime: Long,
        titles: List<String>,
        lines: List<String>,
    ): PaymentIntakePayload? {
        val rows = lines.map(::normalize).filter(String::isNotEmpty)
        val last = rows.lastOrNull() ?: return null
        val lastReceipt = parse(provider, notificationKey, postTime, titles, listOf(last), coalesceUpdates = true)
        if (rows.size == 1) return lastReceipt
        if (expense.containsMatchIn(last) || income.containsMatchIn(last) || refund.containsMatchIn(last) ||
            expenseCountedAmount.containsMatchIn(last) || incomeCountedAmount.containsMatchIn(last) ||
            refundCountedAmount.containsMatchIn(last) ||
            namedPayment.containsMatchIn(last) || namedRefund.containsMatchIn(last) || conciseReceipt.containsMatchIn(last)
        ) {
            if (lastReceipt != null) return lastReceipt
        }

        val seenFields = mutableSetOf<String>()
        var heading: String? = null
        var seenResult = false
        var seenAmount = false
        for (row in rows) {
            val label = inboxField.matchEntire(row)?.groupValues?.get(1)
            if (label != null) {
                val field = when {
                    inboxMerchantLabel.matches(label) -> "merchant"
                    inboxActualLabel.matches(label) -> "actual amount"
                    inboxSettlementLabel.matches(label) -> "settlement amount"
                    else -> label
                }
                if (!seenFields.add(field)) return lastReceipt
                if (field == "actual amount" || field == "settlement amount") {
                    seenAmount = seenAmount || hasLabeledAmount(row)
                }
                continue
            }
            val result = row.removePrefix(provider.label + ":").trim()
            when {
                inboxResult.matches(result) || conciseReceipt.matches(result) -> {
                    if (seenResult) return lastReceipt
                    seenResult = true
                    seenAmount = seenAmount || amounts.containsMatchIn(result)
                }
                row.substringAfter(':', "").isBlank() && isPaymentHeading(provider, row) -> {
                    if (heading != null) return lastReceipt
                    heading = row
                }
                else -> return lastReceipt
            }
        }
        if (seenFields.isEmpty() || !seenAmount) return lastReceipt
        val effectiveTitles = if (heading != null && genericTitles(provider, titles.map(::normalize))) {
            titles + heading
        } else titles
        return parse(provider, notificationKey, postTime, effectiveTitles, rows, coalesceUpdates = true) ?: lastReceipt
    }

    fun isPaymentHeading(provider: PaymentProvider, heading: String): Boolean =
        when (provider) {
            PaymentProvider.WeChat -> weChatHeadline
            PaymentProvider.Alipay -> alipayHeadline
        }.matches(normalize(heading))

    fun isWeChatChatTransfer(text: String): Boolean =
        weChatChatTransferReceipt.containsMatchIn(normalize(text))

    private fun hasPaymentPrefix(provider: PaymentProvider, text: String): Boolean {
        if (text.startsWith(provider.label + ":")) return true
        if (text.startsWith(provider.label) && conciseReceipt.containsMatchIn(text)) return true
        return text.startsWith("[${provider.label}]") || text.startsWith("【${provider.label}】")
    }

    private fun normalize(text: String): String =
        foldedCountPrefix.replace(Normalizer.normalize(text, Normalizer.Form.NFKC).trim(), "")

    private fun genericTitles(provider: PaymentProvider, titles: List<String>): Boolean =
        titles.all { it.isEmpty() || it == "服务通知" || it == "微信" && provider == PaymentProvider.WeChat }

    private fun hasLabeledAmount(text: String): Boolean =
        expenseActual.containsMatchIn(text) || incomeActual.containsMatchIn(text) ||
            refundActual.containsMatchIn(text) ||
            expenseSettlement.containsMatchIn(text) || incomeSettlement.containsMatchIn(text)

    private fun fingerprint(input: String): String = MessageDigest.getInstance("SHA-256")
        .digest(input.toByteArray(Charsets.UTF_8)).toHexString()

    private fun settlementAmount(labels: String) = Regex(
        """(?:^|[^\p{L}])(?:您的|你的)?(?:本次)?(?:$labels)[ \t]*[:：]?[ \t]*(?:人民币[ \t]*)?¥?(\s*$AMOUNT)(?![0-9.]|,[0-9])""",
    )

    private fun resultAmount(labels: String) = Regex(
        """(?:$labels)[ \t]*[:：]?[ \t]*(?:人民币[ \t]*)?(?:¥[ \t]*($AMOUNT)(?![0-9.]|,[0-9])|($AMOUNT)[ \t]*元)""",
    )

    private fun Regex.findAmounts(text: String): List<Long> =
        findAll(text).mapNotNull { match ->
            match.groupValues.drop(1).first(String::isNotEmpty)
                .trim().replace(",", "").toBigDecimalOrNull()?.movePointRight(2)?.let {
                    try {
                        it.longValueExact().takeIf { amount -> amount > 0 }
                    } catch (_: ArithmeticException) {
                        null
                    }
                }
        }.distinct().toList()

    private fun cleanExtractedMerchant(raw: String): String? {
        val cleaned = raw.trim()
            .trim('「', '」', '“', '”', '"', '\'', '【', '】')
            .trim()
        if (cleaned.isEmpty() || cleaned == "/" || cleaned == "-") return null
        if (cleaned in setOf("微信支付", "支付宝", "付款成功", "支付成功", "收款成功", "消费成功", "退款成功", "退款到账", "扣款成功", "扣费成功", "通过扫码", "花呗", "余额宝", "零钱", "银行卡")) return null
        return cleaned
    }

    private fun merchantField(labels: String): Regex = Regex(
        """(?:^|[\s，,；;|])(?:$labels)[ \t]*[:：][ \t]*([^\r\n，,；;|]+?)(?=\s+(?:$NEXT_FIELD)[ \t]*[:：]|[\r\n，,；;|]|$)""",
    )
}
