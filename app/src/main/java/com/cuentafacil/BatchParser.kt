package com.cuentafacil

import java.text.Normalizer
import java.util.Locale

object BatchParser {
    private fun fold(s: String) = Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    private val units = listOf("cero","uno","dos","tres","cuatro","cinco","seis","siete","ocho","nueve","diez","once","doce","trece","catorce","quince","dieciseis","diecisiete","dieciocho","diecinueve","veinte","veintiuno","veintidos","veintitres","veinticuatro","veinticinco","veintiseis","veintisiete","veintiocho","veintinueve")
        .withIndex().associate { it.value to it.index } + mapOf("un" to 1,"una" to 1,"veintiun" to 21,"veintiuna" to 21)
    private val tens = listOf("treinta","cuarenta","cincuenta","sesenta","setenta","ochenta","noventa").withIndex().associate { it.value to (it.index+3)*10 }
    private val hundreds = mapOf("cien" to 100,"ciento" to 100,"doscientos" to 200,"trescientos" to 300,"cuatrocientos" to 400,"quinientos" to 500,"seiscientos" to 600,"setecientos" to 700,"ochocientos" to 800,"novecientos" to 900)
    private val scale = mapOf("mil" to 1000L,"luca" to 1000L,"lucas" to 1000L,"millon" to 1000000L,"millones" to 1000000L)
    private val currencyWords = setOf("peso","pesos","ars","sope","sopes","mango","mangos")
    private val moneyScales = mapOf("luca" to 1000L,"lucas" to 1000L,"luquita" to 1000L,"luquitas" to 1000L,"gamba" to 100L,"gambas" to 100L,"palo" to 1000000L,"palos" to 1000000L,"palito" to 1000000L,"palitos" to 1000000L)
    private val tokenPattern = Regex("[0-9]+(?:[.,][0-9]+)*|\\p{L}+|[$,;.!?\\n:]")
    private val lead = Regex("^(?:(?:compr[eé]|pagu[eé]|gast[eé]|anot[aá]|tambi[eé]n|despu[eé]s|y|en|de)\\s+)+", RegexOption.IGNORE_CASE)
    private val connector = Regex("\\s+(?:por|a|cost[oó]|me sali[oó]|me cost[oó]|sale|costaron|salieron|a raz[oó]n de)\\s*$", RegexOption.IGNORE_CASE)
    private val perUnit = Regex("^\\s*(?:cada uno|cada una|cada|por unidad|la unidad)\\b", RegexOption.IGNORE_CASE)
    private val correction = Regex("^[\\s,;.!?:]*(?:no|perd[oó]n|digo|mejor|quise decir)\\b[\\s,;.!?:]*(?:(?:son|eran|fueron|por|en realidad|perd[oó]n|digo)\\b[\\s,;.!?:]*)*", RegexOption.IGNORE_CASE)
    private val separator = Regex("^[\\s,;.!?:]+")
    private val amountLead = Regex("^(?:(?:y|tambi[eé]n|despu[eé]s)\\s+)*(?:pagu[eé]|gast[eé])\\s*$", RegexOption.IGNORE_CASE)
    private val priceFirst = Regex("^\\s+(?:de|en)\\s+", RegexOption.IGNORE_CASE)
    private data class Token(val raw: String, val start: Int, val end: Int) { val key get() = fold(raw) }
    private data class Amount(val cents: Long, val next: Int, val marked: Boolean = false)
    private fun tokens(s: String) = tokenPattern.findAll(s).map { Token(it.value,it.range.first,it.range.last+1) }.toList()
    private fun small(ts: List<Token>, start: Int): Pair<Long,Int>? {
        var i = start
        var n = 0L
        val first = ts.getOrNull(i)?.key ?: return null
        if (first in hundreds) { n += hundreds.getValue(first); i++; if (first == "cien") return n to i }
        val k = ts.getOrNull(i)?.key
        if (k in tens) {
            n += tens.getValue(k!!); i++
            val u = ts.getOrNull(i+1)?.key
            if (ts.getOrNull(i)?.key == "y" && u in units && units.getValue(u!!) in 1..9) { n += units.getValue(u); i += 2 }
        } else if (k in units) { n += units.getValue(k!!); i++ }
        else if (i == start && first.matches(Regex("[0-9]+"))) { n = first.toLongOrNull()?.takeIf { it <= 9999999999L } ?: return null; i++ }
        return if (i == start) null else n to i
    }
    private fun whole(ts: List<Token>, start: Int): Pair<Long,Int>? {
        var i = start
        var total = 0L
        var previousScale = Long.MAX_VALUE
        while (i < ts.size) {
            val part = small(ts,i)
            val after = part?.second ?: i
            val sc = scale[ts.getOrNull(after)?.key] ?: moneyScales[ts.getOrNull(after)?.key]?.takeIf { part != null }
            if (sc != null && sc < previousScale) {
                total += (part?.first ?: 1L)*sc
                if (total > 9999999999L) return null
                previousScale = sc; i = after+1
                if (ts.getOrNull(i)?.key == "y" && ts.getOrNull(i+1)?.key in setOf("medio","media")) { total += sc/2; i += 2; break }
            } else {
                if (part != null) { total += part.first; i = after }
                break
            }
        }
        return if (i > start && total <= 9999999999L) total to i else null
    }
    private fun amount(ts: List<Token>, start: Int): Amount? {
        var i = start
        if (ts.getOrNull(i)?.raw == "$") i++
        val first = ts.getOrNull(i) ?: return null
        val numeric = Money.parse(first.raw)
        val halfScale = moneyScales[ts.getOrNull(i+1)?.key]?.takeIf { first.key in setOf("medio","media") }
        val w = if (halfScale != null) (halfScale/2) to (i+2) else whole(ts,i)
        var cents: Long
        if (w != null && (numeric == null || w.second > i+1)) { cents = w.first*100; i = w.second }
        else if (numeric != null) { cents = numeric; i++ }
        else return null
        // A literal currency suffix is decisive. Slang is accepted only in a price context.
        var marked = ts.getOrNull(start)?.raw == "$" || (start until i).any { ts[it].key in moneyScales }
        if (ts.getOrNull(i)?.key in currencyWords) { marked = true; i++ }
        if (ts.getOrNull(i)?.key in setOf("verde","verdes","dolar","dolares","usd","euro","euros")) return null
        // Only interpret a following number as cents when explicitly indicated.
        val join = ts.getOrNull(i)?.key
        if (join == "con" || join == "y" || join == "coma") {
            val p = small(ts,i+1)
            if (p != null && p.first in 0..99 && (join == "coma" || ts.getOrNull(p.second)?.key in setOf("centavo","centavos"))) {
                cents += if (join == "coma" && p.first < 10 && ts.getOrNull(i+1)?.raw?.length == 1) p.first*10 else p.first
                i = p.second
                if (ts.getOrNull(i)?.key in setOf("centavo","centavos")) i++
            }
        }
        return Amount(cents,i,marked).takeIf { cents in 1..999999999999L }
    }
    // Narrow, observed speech-recognition mistakes; never guess an unrelated product.
    private val productAliases = listOf(
        Regex("\\bvil[aá]n\\s+ves\\b",RegexOption.IGNORE_CASE) to "milanesa",
        Regex("\\bmilanese\\b",RegexOption.IGNORE_CASE) to "milanesa",
        Regex("\\bwow\\b",RegexOption.IGNORE_CASE) to "huevo"
    )
    internal fun normalizeSpeech(s: String): String {
        var text = s.replace(Regex("[\\u00A0\\u202F\\u2007\\u2009]")," ")
            .replace(Regex("[\"“”]")," ")
        val numberWords = (units.keys + tens.keys + hundreds.keys).sortedByDescending { it.length }
        text = Regex("\\p{L}+").replace(text) { m ->
            val key = fold(m.value)
            if(key.endsWith("mil") && key.removeSuffix("mil") in numberWords) key.removeSuffix("mil")+" mil"
            else if(key in numberWords && key != m.value.lowercase(Locale.ROOT)) key
            else m.value
        }
        val words = numberWords.joinToString("|")
        // Recover punctuation or pauses inserted between the coefficient and mil.
        text = text.replace(Regex("\\b($words|\\d{1,3})[\\s.,;:!?]+mil\\b",RegexOption.IGNORE_CASE),"$1 mil")
        text = text.replace(Regex("\\b(\\d{1,3})mil\\b",RegexOption.IGNORE_CASE),"$1 mil")
        val digitWords = units.filterValues { it in 1..9 }.keys.joinToString("|")
        text = text.replace(Regex("\\b(?:veinti\\s+|veinte\\s+y\\s+)($digitWords)\\b",RegexOption.IGNORE_CASE)) { m ->
            val n = 20 + units.getValue(fold(m.groupValues[1]))
            units.entries.first { it.value == n }.key
        }
        val grouped = Regex("(?<![\\d.,])([1-9]\\d{0,2})(?:[\\s.,]+\\d{3})+(?![\\d])")
        text = grouped.replace(text) { match ->
            val value = match.value
            val groups = value.split(Regex("[\\s.,]+"))
            val hasPunctuation = value.any { it == '.' || it == ',' }
            if(hasPunctuation || groups.drop(1).all { it == "000" }) groups.joinToString("") else value
        }
        return text.trim()
    }
    private fun name(s: String): String {
        var text = s.trim().trim(',', ';', '.', ':', '!', '?').trim().replace(lead,"").trim()
        if (fold(text) in setOf("y","tambien","despues","compre","anota")) return ""
        for ((pattern,replacement) in productAliases) text = text.replace(pattern,replacement)
        text = text.replace(Regex("\\bhuevos?\\s+media\\s+docena\\b",RegexOption.IGNORE_CASE),"6 huevos")
            .replace(Regex("\\bmedia\\s+docena\\s+(?:de\\s+)?huevos?\\b",RegexOption.IGNORE_CASE),"6 huevos")
            .replace(Regex("\\bmilanesas?\\s+medio\\s+kilo\\b",RegexOption.IGNORE_CASE),"½ kg de milanesa")
            .replace(Regex("\\bmedio\\s+kilo\\s+(?:de\\s+)?milanesas?\\b",RegexOption.IGNORE_CASE),"½ kg de milanesa")
        text = text.replace(Regex("\\bmedio\\s+kilo(?:gramo)?\\b",RegexOption.IGNORE_CASE),"½ kg")
        return text.replace(Regex("\\s+")," ").trim()
    }
    private fun quantity(s: String): Long? {
        val ts = tokens(s)
        val q = whole(ts,0) ?: return null
        return q.first.takeIf { it in 1..10000 && q.second < ts.size }
    }
    fun parse(text: String): List<VoiceDraft> {
        val raw = normalizeSpeech(text)
        if (raw.isBlank()) return emptyList()
        val ts = tokens(raw)
        val result = mutableListOf<VoiceDraft>()
        var cursor = 0
        var i = 0
        while (i < ts.size) {
            val t = ts[i]
            if (t.start < cursor) { i++; continue }
            val a = amount(ts,i)
            if (a == null) { i++; continue }
            val before = raw.substring(cursor,t.start)
            val chunks = before.split(Regex("[;\\n]+|,(?![0-9])")).map { it.trim() }.filter { it.isNotBlank() }
            val last = chunks.lastOrNull() ?: before
            // Leading quantity remains part of the product, including after a list conjunction.
            var desc = name(last.replace(connector,""))
            val end = ts[a.next-1].end
            // Numbers at the start of a product (e.g. "dos paquetes") are not prices.
            val explicit = connector.containsMatchIn(before) || a.marked
            if (desc.isBlank() && !a.marked && !amountLead.matches(last.trim()) && !priceFirst.containsMatchIn(raw.substring(end))) { i = a.next; continue }
            if (!explicit && desc.isNotBlank() && a.next < ts.size && ts[a.next].key in setOf("kilo","kilos","gramos","litro","litros","paquete","paquetes","unidad","unidades","botella","botellas","docena","docenas","kg","g","ml","medio","media")) { i = a.next; continue }
            var finalEnd = end
            var value = a.cents
            // Explicit price-first wording: "gasté 5000 en nafta".
            val pf = priceFirst.find(raw.substring(end))
            if (pf != null && (desc.isBlank() || amountLead.matches(last.trim()))) {
                val start = end + pf.range.last+1
                val stop = Regex("[,;\\n]|\\s+y\\s+",RegexOption.IGNORE_CASE).find(raw,start)?.range?.first ?: raw.length
                desc = name(raw.substring(start,stop))
                finalEnd = stop
            }
            if (desc.isBlank() && a.marked) {
                // Price first, including a bare price with no product. Stop before another explicit price.
                val start = end
                val tail = raw.substring(start)
                val boundary = Regex("[;\\n,]|\\s+y\\s+",RegexOption.IGNORE_CASE).find(tail)?.range?.first ?: tail.length
                val candidate = tail.substring(0,boundary)
                val nextAmount = tokens(candidate).let { ct -> ct.indices.any { j -> amount(ct,j)?.marked == true } }
                if (!nextAmount) { desc = name(candidate); finalEnd = start + boundary }
            }
            if (desc.isBlank() && !a.marked) { i = a.next; continue }
            val unit = perUnit.find(raw.substring(finalEnd))
            if (unit != null) {
                val q = quantity(desc)
                if (q == null || value > 999999999999L/q) {
                    result.add(VoiceDraft(desc + " (precio por unidad)",null))
                    finalEnd += unit.range.last+1
                    cursor = finalEnd; i = a.next; continue
                }
                value *= q
                finalEnd += unit.range.last+1
            }
            // Explicit spoken corrections replace the immediately preceding price.
            val fix = correction.find(raw.substring(finalEnd))
            if (fix != null) {
                val start = finalEnd + fix.range.last+1
                val j = ts.indexOfFirst { it.start >= start }
                val replacement = if (j >= 0) amount(ts,j) else null
                if (replacement != null && raw.substring(start, ts[j].start).isBlank()) {
                    value = replacement.cents
                    finalEnd = ts[replacement.next-1].end
                }
            }
            chunks.dropLast(1).map(::name).filter { it.isNotBlank() }.forEach { result.add(VoiceDraft(it,null)) }
            result.add(VoiceDraft(desc,value))
            cursor = finalEnd
            i = a.next
            while (i < ts.size && ts[i].start < cursor) i++
            val tail = raw.substring(cursor)
            val sep = separator.find(tail)
            if (sep != null) cursor += sep.range.last+1
        }
        val remaining = raw.substring(cursor).trim()
        if (remaining.isNotBlank()) {
            remaining.split(Regex("[,;\\n]+|\\s+y\\s+",RegexOption.IGNORE_CASE)).map(::name).filter { it.isNotBlank() }.forEach { result.add(VoiceDraft(it,null)) }
        }
        return result.ifEmpty { listOf(VoiceDraft(raw,null)) }
    }
}
