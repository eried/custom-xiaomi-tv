package no.ried.riedtv.data.search

/** Recent searches, newest first, no case-insensitive duplicates, at most [max]. */
fun addToHistory(history: List<String>, query: String, max: Int = 8): List<String> {
    val q = query.trim()
    if (q.isEmpty()) return history
    return (listOf(q) + history.filterNot { it.equals(q, ignoreCase = true) }).take(max)
}

/** One query per line (queries never contain newlines: the field is single-line). */
fun encodeHistory(list: List<String>): String = list.joinToString("\n") { it.replace('\n', ' ') }
fun decodeHistory(raw: String?): List<String> = raw?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
