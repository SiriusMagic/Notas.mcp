package com.zirakusa.notas.data

/**
 * «Enlaces y datos detectados»: web addresses, e-mails and phone numbers in a note's text, so a tap can offer to open,
 * call, write, save as contact or copy them. Pure (tested in LinksTest); nothing is looked up on the internet.
 */
object Links {
    enum class Kind { URL, EMAIL, PHONE }
    data class Link(val kind: Kind, val start: Int, val end: Int, val value: String)

    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val url = Regex("(?i)\\b(?:https?://|www\\.)[^\\s<>\\[\\]]+")
    private val phone = Regex("(?<![\\w+])\\+?\\d[\\d ()-]{5,}\\d(?!\\w)")

    fun find(text: String): List<Link> {
        val found = mutableListOf<Link>()
        email.findAll(text).forEach { found.add(Link(Kind.EMAIL, it.range.first, it.range.last + 1, it.value)) }
        url.findAll(text).forEach { m ->
            val v = m.value.trimEnd('.', ',', ')', ';', ':', '!', '?')
            if (found.none { overlaps(it, m.range.first, m.range.first + v.length) })
                found.add(Link(Kind.URL, m.range.first, m.range.first + v.length, if (v.startsWith("www.", true)) "https://$v" else v))
        }
        phone.findAll(text).forEach { m ->
            val digits = m.value.count { it.isDigit() }
            if (digits in 7..15 && found.none { overlaps(it, m.range.first, m.range.last + 1) })
                found.add(Link(Kind.PHONE, m.range.first, m.range.last + 1, m.value.filter { it.isDigit() || it == '+' }))
        }
        return found.sortedBy { it.start }
    }

    /** The link under [offset] (a tap), or null. */
    fun at(text: String, offset: Int): Link? = find(text).firstOrNull { offset in it.start..it.end }

    private fun overlaps(l: Link, s: Int, e: Int) = s < l.end && e > l.start
}
