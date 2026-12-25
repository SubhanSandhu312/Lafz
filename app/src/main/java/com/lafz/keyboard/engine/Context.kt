package com.lafz.keyboard.engine

import android.text.InputType
import android.view.inputmethod.EditorInfo

/** App-aware mode: what kind of writing the current app calls for. */
enum class AppMode(val label: String, val hint: String, val emoji: String) {
    Chat("Chat", "Short and conversational, no subject line or sign-off.", "💬"),
    Email("Email", "Structured: greeting, clear body, polite close.", "✉️"),
    Professional("LinkedIn", "Punchy and professional, strong first line.", "💼"),
    Social("Social", "Punchy and short, made to be read in a feed.", "✨"),
    Notes("Notes", "Clear and well organised.", "📝"),
    General("Any app", "Clear everyday writing.", "⌨️");

    companion object {
        private val known = mapOf(
            "com.whatsapp" to Chat, "com.whatsapp.w4b" to Chat, "org.telegram.messenger" to Chat, "com.facebook.orca" to Chat,
            "org.thoughtcrime.securesms" to Chat, "com.google.android.apps.messaging" to Chat, "com.samsung.android.messaging" to Chat,
            "com.discord" to Chat, "com.snapchat.android" to Chat, "com.Slack" to Chat, "com.microsoft.teams" to Chat,
            "com.google.android.gm" to Email, "com.microsoft.office.outlook" to Email, "com.yahoo.mobile.client.android.mail" to Email,
            "com.samsung.android.email.provider" to Email, "com.linkedin.android" to Professional,
            "com.twitter.android" to Social, "com.instagram.android" to Social, "com.zhiliaoapp.musically" to Social,
            "com.facebook.katana" to Social, "com.instagram.barcelona" to Social, "com.reddit.frontpage" to Social,
            "com.google.android.keep" to Notes, "com.google.android.apps.docs.editors.docs" to Notes, "com.microsoft.office.word" to Notes,
            "com.samsung.android.app.notes" to Notes, "notion.id" to Notes,
        )

        fun of(pkg: String?, inputType: Int = 0): AppMode = known[pkg] ?: when (inputType and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT -> Email
            InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE -> Chat
            else -> General
        }
    }
}

/** Decides when the assistant must switch itself off completely. */
object SensitiveGuard {
    enum class Reason(val message: String) {
        Password("Password field. AI is off."),
        Card("Card or code field. AI is off."),
        Bank("Banking app. AI is off."),
        Blocked("You turned AI off for this app."),
        Private("Private typing. AI is off."),
    }

    private val passwordTypes = setOf(
        InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
    )
    private val bankPackages = setOf(
        "com.techlogix.mobilinkcustomer", "pk.com.telenor.phoenix", "com.hbl.android.hblmobilebanking", "invo8.meezan.mb",
        "com.ubl.digital", "com.mcb.mcblive", "com.nayapay.app", "com.sadapay.app", "com.paypal.android.p2pmobile",
        "com.google.android.apps.walletnfcrel",
    )
    private val bankWords = Regex("bank|wallet|easypaisa|jazzcash|nayapay|sadapay|payoneer|paypal|binance", RegexOption.IGNORE_CASE)
    private val cardHint = Regex(
        """\b(card|cvv|cvc|cvv2|otp|pin|mpin|passcode|password|iban|cnic|one[- ]time|expiry|mm/yy|security code|account (no|number)|verification code)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun check(info: EditorInfo?, blocked: Set<String>): Reason? {
        info ?: return null
        val pkg = info.packageName.orEmpty()
        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        val isText = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT
        val isNumber = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER
        val hints = listOfNotNull(info.hintText, info.label, info.fieldName).joinToString(" ")
        return when {
            isText && variation in passwordTypes -> Reason.Password
            isNumber && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD -> Reason.Password
            cardHint.containsMatchIn(hints) -> Reason.Card
            pkg in bankPackages || bankWords.containsMatchIn(pkg) -> Reason.Bank
            pkg in blocked -> Reason.Blocked
            info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0 -> Reason.Private
            else -> null
        }
    }

    private val digits = Regex("""(?:\d[ -]?){13,19}""")

    /** Last line of defence: a card number typed into an ordinary chat is not sent either. */
    private val bareCode = Regex("""\s*(?:[A-Za-z]-)?\d(?:[ -]?\d){3,7}\s*""")
    private val codeMessage = Regex("""\b(otp|one[- ]time|verification code|security code|passcode|login code|pin code|code is|do not share|don't share)\b""", RegexOption.IGNORE_CASE)
    private val codeInside = Regex("""\b\d(?:[ -]?\d){3,7}\b""")

    /** One-time codes, and messages that carry one. These are never kept, shown again or offered to the AI. */
    fun isSecret(text: String): Boolean =
        bareCode.matches(text) || hasCardNumber(text) || (codeMessage.containsMatchIn(text) && codeInside.containsMatchIn(text))

    fun hasCardNumber(text: String): Boolean = digits.findAll(text).any { m ->
        val d = m.value.filter(Char::isDigit)
        d.length in 13..19 && d.reversed().mapIndexed { i, c ->
            val n = c - '0'
            if (i % 2 == 1) (n * 2).let { if (it > 9) it - 9 else it } else n
        }.sum() % 10 == 0
    }
}
