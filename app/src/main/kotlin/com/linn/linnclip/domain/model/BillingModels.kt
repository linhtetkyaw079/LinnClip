package com.linn.linnclip.domain.model

/**
 * Credit + subscription data, exactly as the server reports it.
 * Nothing here carries a hardcoded price: the Plans screen shows only
 * what GET plans / GET me returned, or an error with retry.
 */

/** The signed-in account from GET me. */
data class UserAccount(
    val telegramId: Long,
    /** Public LinnClip ID ("LC-XXXXXX") — shown instead of the raw
     *  Telegram ID. Null only from an older server. */
    val linnclipId: String? = null,
    /** Telegram display name captured at login; null until next login
     *  for accounts created before the server stored it. */
    val name: String? = null,
    /** Telegram @username without "@"; null when the user has none. */
    val username: String? = null,
    /** "free" / "starter" / "pro" / "premium" as sent by the server. */
    val plan: String,
    /** ISO expiry for a paid plan; null on Free. */
    val planExpiry: String?,
    val credits: Int,
) {
    val planDisplayName: String get() = planDisplayName(plan)
    val isPaid: Boolean get() = plan.lowercase() != "free"
}

/** One subscription plan from GET plans. */
data class PlanOption(
    val id: String,
    val name: String,
    val priceMmk: Int,
    val credits: Int,
    val popular: Boolean,
)

/** The one-off credit pack from GET plans (null when the server omits it). */
data class CreditPack(
    val id: String,
    val credits: Int,
    val priceMmk: Int,
)

/** Per-tool credit costs from GET plans. */
data class ToolCosts(
    val recap: Int,
    val subtitles: Int,
    val voiceover: Int,
    /** Translate cost; 5 when an older server does not send it yet. */
    val translate: Int = 5,
    /** Splitter cost; 5 when an older server does not send it yet. */
    val splitter: Int = 5,
    /** Long to Short cost; 10 when an older server does not send it yet. */
    val longToShort: Int = 10,
    /** Dhamma Studio cost; 5 when an older server does not send it yet. */
    val dhamma: Int = 5,
    val longVideoSeconds: Int,
    val longVideoMultiplier: Int,
)

/** Manual-payment numbers from GET plans; either may be unset (null). */
data class PaymentNumbers(
    val kpayNumber: String?,
    val wavepayNumber: String?,
) {
    val hasAny: Boolean get() = !kpayNumber.isNullOrBlank() || !wavepayNumber.isNullOrBlank()
}

/** Everything GET plans returned, parsed defensively. */
data class PlansCatalog(
    val plans: List<PlanOption>,
    val pack: CreditPack?,
    val toolCosts: ToolCosts?,
    val payment: PaymentNumbers,
)

/** One submitted payment from GET payments. */
data class PaymentRecord(
    val id: String,
    val itemId: String,
    val amountMmk: Int,
    val credits: Int,
    /** "pending" / "approved" / "rejected" as sent by the server. */
    val status: String,
    val createdAt: String?,
)

/** The server's answer to a submitted payment screenshot. */
data class PaymentReceipt(
    val paymentId: String,
    val status: String,
    val itemId: String,
    val amountMmk: Int,
    val credits: Int,
)

/** HTTP 402 detail: the job needs more credits than the balance holds. */
data class InsufficientCredits(
    val needed: Int,
    val balance: Int,
    val messageMy: String?,
    val messageEn: String?,
)

/** "pro" -> "Pro"; unknown ids are shown capitalised, never hidden. */
fun planDisplayName(plan: String): String = when (plan.lowercase()) {
    "free" -> "Free"
    "starter" -> "Starter"
    "pro" -> "Pro"
    "premium" -> "Premium"
    else -> plan.replaceFirstChar { it.uppercase() }
}
