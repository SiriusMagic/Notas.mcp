package com.zirakusa.notas.data

/** «Historial de búsqueda»: the last searches, newest first, only on this phone (pure, tested in NotesRulesTest). */
object SearchHistory {
    const val MAX = 10

    /** [query] goes first (once, same words ignoring case and accents), keeping at most [MAX]. */
    fun add(history: List<String>, query: String): List<String> {
        val q = query.trim().take(QUERY_MAX)
        if (q.isEmpty()) return history
        return (listOf(q) + history.filter { NotesRules.fold(it) != NotesRules.fold(q) }).take(MAX)
    }

    /** One search per line (a search never holds a new line). */
    fun encode(history: List<String>) = history.joinToString("\n") { it.replace('\n', ' ') }
    fun decode(text: String?) = text.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }.take(MAX)

    private const val QUERY_MAX = 200
}
