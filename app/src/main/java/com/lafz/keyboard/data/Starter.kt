package com.lafz.keyboard.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** Templates that ship with the app, plus the packs shown in the prompt marketplace. */
object Starter {
    val shortcuts = listOf(
        Shortcut(trigger = "/email", body = "Dear Sir/Madam,\n\nI hope this message finds you well. I am writing regarding \n\nKind regards,", pack = "Mine"),
        Shortcut(trigger = "/apology", body = "I am truly sorry about this. It was not my intention, and I will make sure it does not happen again.", pack = "Mine"),
        Shortcut(trigger = "/salam", body = "Assalam-o-Alaikum! Umeed hai aap khairiyat se honge.", pack = "Mine"),
    )

    val packs = listOf(
        Pack("Campus Life", "Leave requests, deadline extensions and group work", "🎓", 0, listOf(
            Shortcut(trigger = "/leave", body = "Respected Sir/Madam,\n\nI am unable to attend class today because I am unwell. Kindly grant me leave for one day.\n\nYours obediently,"),
            Shortcut(trigger = "/extension", body = "Respected Sir/Madam, I would be grateful if you could extend the deadline for my assignment by two days. I will submit it as soon as possible."),
            Shortcut(trigger = "/group", body = "Hi everyone! Let us split the work today so nobody is rushed later. Which part would you each like to take?"),
        )),
        Pack("Job Hunt", "Follow-ups, introductions and thank-you notes", "💼", 1, listOf(
            Shortcut(trigger = "/followup", body = "I wanted to follow up on my application. I remain very interested in the role and would be happy to share anything else you need."),
            Shortcut(trigger = "/intro", body = "Hello! I came across your profile and really admire your work. I would love to connect and learn from your experience."),
            Shortcut(trigger = "/thanks", body = "Thank you for taking the time to speak with me today. I enjoyed our conversation and look forward to hearing from you."),
        )),
        Pack("Desi Family Group", "Duas, wishes and polite ways out", "🏡", 2, listOf(
            Shortcut(trigger = "/dua", body = "Allah aap ko sehat aur khushiyan ata farmaye. Ameen 🤲"),
            Shortcut(trigger = "/mubarak", body = "Bohat bohat mubarak ho! Allah nazar-e-bad se bachaye 🌸"),
            Shortcut(trigger = "/late", body = "Bas raste mein hoon, 10 minute mein pohanch raha hoon!"),
        )),
        Pack("Small Business", "Orders, payments and customer care", "🛍️", 3, listOf(
            Shortcut(trigger = "/order", body = "Thank you for your order! It has been confirmed and will reach you in 3 to 5 working days."),
            Shortcut(trigger = "/payment", body = "This is a gentle reminder that your payment is due. Please ignore this message if you have already paid."),
            Shortcut(trigger = "/sorry", body = "We are sorry for the trouble. Please share your order number and we will fix this right away."),
        )),
        Pack("Boundaries", "Say no kindly, without over-explaining", "🌿", 4, listOf(
            Shortcut(trigger = "/no", body = "Thank you for thinking of me! I cannot take this on right now, but I hope it goes really well."),
            Shortcut(trigger = "/busy", body = "I am in the middle of something at the moment. Can I get back to you this evening?"),
            Shortcut(trigger = "/space", body = "I need a little time to think about this. I will message you when I am ready to talk."),
        )),
    )

    /** A pack as plain text, so friends can share templates over any chat app. */
    fun export(name: String, items: List<Shortcut>): String {
        val json = JSONObject().put("n", name).put("s", JSONArray(items.map { JSONObject().put("t", it.trigger).put("b", it.body) }))
        return "LAFZ1:" + Base64.encodeToString(json.toString().toByteArray(), Base64.NO_WRAP or Base64.URL_SAFE)
    }

    fun import(code: String): List<Shortcut>? = runCatching {
        val token = Regex("LAFZ1:([A-Za-z0-9_=-]+)").find(code)!!.groupValues[1]
        val json = JSONObject(String(Base64.decode(token, Base64.URL_SAFE)))
        val items = json.getJSONArray("s")
        (0 until minOf(items.length(), 50)).map { i ->
            val item = items.getJSONObject(i)
            Shortcut(trigger = cleanTrigger(item.getString("t")), body = item.getString("b").take(2000), pack = json.getString("n").take(40))
        }.filter { it.trigger.length > 1 }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun cleanTrigger(raw: String) = "/" + raw.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(20)
}

data class Pack(val name: String, val about: String, val emoji: String, val hue: Int, val items: List<Shortcut>)
