package com.cuentafacil

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

object Money {
    private val locale = Locale.forLanguageTag("es-AR")
    private val currencyFormatter = ThreadLocal.withInitial { NumberFormat.getCurrencyInstance(locale) }
    fun format(cents: Long): String = currencyFormatter.get()!!.format(BigDecimal.valueOf(cents, 2))
    // Argentine notation: 12.500,50 or 12500,50; ungrouped decimal point also accepted.
    private val grouped = Regex("[0-9]{1,3}(\\.[0-9]{3})+(,[0-9]{1,2})?")
    private val decimal = Regex("[0-9]+([,.][0-9]{1,2})?")
    fun parse(input: String): Long? {
        val s = input.trim().replace(" ", "")
        val normalized = when {
            s.matches(grouped) -> s.replace(".", "").replace(',', '.')
            s.matches(decimal) -> s.replace(',', '.')
            else -> return null
        }
        return runCatching { BigDecimal(normalized).movePointRight(2).longValueExact() }.getOrNull()?.takeIf { it in 1..999999999999L }
    }
    fun edit(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',')
}
