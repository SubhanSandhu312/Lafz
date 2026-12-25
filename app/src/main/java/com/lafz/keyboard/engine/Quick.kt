package com.lafz.keyboard.engine

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/** Inline maths, unit, currency and date answers, all worked out on the device. */
object Quick {
    data class Answer(val matched: String, val value: String, val label: String)

    /** Units of one currency per US dollar. Refreshed daily by [com.lafz.keyboard.data.Rates]. */
    @Volatile var rates: Map<String, Double> = mapOf(
        "USD" to 1.0, "PKR" to 281.0, "EUR" to 0.86, "GBP" to 0.75, "INR" to 88.0, "AED" to 3.6725, "SAR" to 3.75, "CAD" to 1.39, "AUD" to 1.52, "CNY" to 7.1, "TRY" to 42.0,
    )
    @Volatile var ratesDate: String = "offline estimate"

    private class U(val kind: String, val factor: Double, val label: String)
    private val units: Map<String, U> = buildMap {
        fun add(kind: String, factor: Double, label: String, vararg names: String) = names.forEach { put(it, U(kind, factor, label)) }
        add("length", 0.001, "mm", "mm", "millimetres"); add("length", 0.01, "cm", "cm", "centimetres", "centimeters"); add("length", 1.0, "m", "m", "metre", "metres", "meter", "meters")
        add("length", 1000.0, "km", "km", "kms", "kilometres", "kilometers"); add("length", 0.0254, "in", "inch", "inches"); add("length", 0.3048, "ft", "ft", "foot", "feet")
        add("length", 0.9144, "yd", "yard", "yards"); add("length", 1609.344, "miles", "mile", "miles", "mi")
        add("weight", 0.001, "g", "g", "gram", "grams"); add("weight", 1.0, "kg", "kg", "kgs", "kilo", "kilos"); add("weight", 0.45359237, "lb", "lb", "lbs", "pound", "pounds")
        add("weight", 0.028349523, "oz", "oz", "ounce", "ounces"); add("weight", 0.0116638, "tola", "tola", "tolas"); add("weight", 40.0, "maund", "maund", "mann")
        add("area", 1.0, "m²", "sqm"); add("area", 0.09290304, "sq ft", "sqft"); add("area", 25.2929, "marla", "marla", "marlas"); add("area", 505.857, "kanal", "kanal", "kanals"); add("area", 4046.856, "acre", "acre", "acres")
        add("volume", 0.001, "ml", "ml"); add("volume", 1.0, "litres", "l", "litre", "litres", "liter", "liters"); add("volume", 3.78541, "gal", "gallon", "gallons"); add("volume", 0.24, "cups", "cup", "cups")
        add("time", 1.0, "s", "sec", "seconds"); add("time", 60.0, "min", "min", "mins", "minutes"); add("time", 3600.0, "h", "hour", "hours", "hrs"); add("time", 86400.0, "days", "day", "days"); add("time", 604800.0, "weeks", "week", "weeks")
        add("speed", 1.0, "km/h", "kmh", "kph"); add("speed", 1.609344, "mph", "mph")
        add("data", 1.0, "MB", "mb"); add("data", 1024.0, "GB", "gb"); add("data", 1048576.0, "TB", "tb")
    }
    private val money = mapOf(
        "rs" to "PKR", "rupees" to "PKR", "rupay" to "PKR", "dollar" to "USD", "dollars" to "USD", "$" to "USD", "euro" to "EUR", "euros" to "EUR", "€" to "EUR",
        "£" to "GBP", "riyal" to "SAR", "riyals" to "SAR", "dirham" to "AED", "dirhams" to "AED",
    )
    private fun currency(name: String): String? = money[name] ?: name.uppercase().takeIf { it.length == 3 && it in rates }

    val unitKinds: Map<String, List<Pair<String, String>>> =
        units.entries.groupBy { it.value.kind }.mapValues { (_, list) -> list.distinctBy { it.value.label }.map { it.key to it.value.label } }

    private val maths = Regex("""(?:^|[\s=])((?:[\d.,]+|[-+*/×÷^%() ]|\b)+)=\s*$""")
    private val percentOf = Regex("""([\d.,]+)\s*(?:%|percent)\s*(?:of|ka)\s*([\d.,]+)\s*=?\s*$""", RegexOption.IGNORE_CASE)
    private val conversion = Regex("""(\$|€|£)?\s?(-?[\d.,]+)\s*([a-z$€£]*)\s+(?:to|in|into|mein|=)\s+([a-z]+)\s*=?\s*$""", RegexOption.IGNORE_CASE)
    private val dateShift = Regex("""(?:today\s*\+\s*(\d+)\s*(day|week|month)s?|(\d+)\s*(day|week|month)s?\s+(?:from now|from today|baad))\s*=?\s*$""", RegexOption.IGNORE_CASE)
    private val daysUntil = Regex("""days?\s+(?:until|till|to)\s+(\d{1,2})\s+([a-z]{3,9})\s*=?\s*$""", RegexOption.IGNORE_CASE)

    /** Looks at the end of what was just typed and answers it when it is a sum or a conversion. */
    fun answer(text: String, today: LocalDate = LocalDate.now()): Answer? {
        val line = text.substringAfterLast('\n').takeLast(80)
        percentOf.find(line)?.let { m ->
            val part = number(m.groupValues[1]) ?: return null
            val whole = number(m.groupValues[2]) ?: return null
            return Answer(m.value.trimStart(), format(part * whole / 100), "Percent")
        }
        conversion.find(line)?.let { m ->
            val (sign, amount, from, to) = m.destructured
            val value = number(amount) ?: return null
            convert(value, sign.ifEmpty { from }.lowercase(), to.lowercase())?.let { (v, label) ->
                return Answer(m.value.trimStart(), "${format(v)} $label", if (currency(to.lowercase()) != null) "Rate: $ratesDate" else "Unit")
            }
        }
        dateShift.find(line)?.let { m ->
            val count = (m.groupValues[1] + m.groupValues[3]).toLongOrNull()?.takeIf { it < 100_000 } ?: return null
            val date = when ((m.groupValues[2] + m.groupValues[4]).lowercase()) {
                "week" -> today.plusWeeks(count); "month" -> today.plusMonths(count); else -> today.plusDays(count)
            }
            return Answer(m.value.trimStart(), date.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)), "Date")
        }
        daysUntil.find(line)?.let { m ->
            val month = (1..12).find { java.time.Month.of(it).name.startsWith(m.groupValues[2].take(3).uppercase()) } ?: return null
            val date = runCatching { LocalDate.of(today.year, month, m.groupValues[1].toInt()) }.getOrNull() ?: return null
            val next = if (date.isBefore(today)) date.plusYears(1) else date
            val left = ChronoUnit.DAYS.between(today, next)
            return Answer(m.value.trimStart(), if (left == 1L) "1 day" else "$left days", "Countdown")
        }
        maths.find(line)?.let { m ->
            val sum = m.groupValues[1].trim()
            if (sum.none { it in "+-*/×÷^%" }) return null
            val value = evaluate(sum) ?: return null
            return Answer("$sum=", format(value), "Maths")
        }
        return null
    }

    fun convert(value: Double, from: String, to: String): Pair<Double, String>? {
        val a = currency(from)
        val b = currency(to)
        if (a != null && b != null) return value / rates.getValue(a) * rates.getValue(b) to b
        temperature(value, from, to)?.let { return it }
        val x = units[from] ?: return null
        val y = units[to] ?: return null
        return if (x.kind == y.kind) value * x.factor / y.factor to y.label else null
    }

    private fun temperature(v: Double, from: String, to: String): Pair<Double, String>? {
        val f = from.firstOrNull(); val t = to.firstOrNull()
        val names = setOf("c", "f", "celsius", "fahrenheit", "centigrade")
        if (from !in names || to !in names) return null
        return when {
            f == 'c' && t == 'f' -> v * 9 / 5 + 32 to "°F"
            f == 'f' && t == 'c' -> (v - 32) * 5 / 9 to "°C"
            else -> v to if (t == 'c') "°C" else "°F"
        }
    }

    /** Small recursive-descent parser: + - * / ^ % and brackets. Returns null for anything invalid. */
    fun evaluate(source: String): Double? {
        val s = source.replace('×', '*').replace('÷', '/').replace(",", "").replace(" ", "")
        if (s.isEmpty() || s.length > 100) return null
        var i = 0
        fun peek() = s.getOrNull(i)
        lateinit var sum: () -> Double
        fun atom(): Double {
            if (peek() == '-') { i++; return -atom() }
            if (peek() == '(') { i++; val v = sum(); require(peek() == ')'); i++; return v }
            val start = i
            while (peek()?.let { it.isDigit() || it == '.' } == true) i++
            return s.substring(start, i).toDouble()
        }
        fun postfix(): Double {
            var v = atom()
            if (peek() == '%' && s.getOrNull(i + 1)?.let { it.isDigit() || it == '(' } != true) { i++; v /= 100 }
            return v
        }
        fun power(): Double { val base = postfix(); return if (peek() == '^') { i++; base.pow(power()) } else base }
        fun product(): Double {
            var v = power()
            while (true) v = when (peek()) {
                '*' -> { i++; v * power() }
                '/' -> { i++; v / power() }
                '%' -> { i++; v % power() }
                else -> return v
            }
        }
        sum = {
            var v = product()
            while (peek() == '+' || peek() == '-') { val op = s[i++]; val w = product(); v = if (op == '+') v + w else v - w }
            v
        }
        return runCatching { sum().also { require(i == s.length && it.isFinite()) } }.getOrNull()
    }

    private fun number(s: String) = s.replace(",", "").trimEnd('.').toDoubleOrNull()

    fun format(v: Double): String {
        val pattern = if (abs(v) >= 100 || v == Math.rint(v)) "#,##0.##" else "#,##0.####"
        return DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(v).let { if (it == "-0") "0" else it }
    }
}
