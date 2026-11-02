package nl.julian.aerial.data

import java.text.Normalizer

/** Finding things by name, the way you'd type them on a remote: no case, no accents, from any word. */
object Search {
    /** "Pokémon GO" → "pokemon go". */
    fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim()

    /**
     * How well [name] matches [query]: 3 when it starts with it, 2 when one of
     * its words does, 1 when it appears anywhere, 0 not at all.
     */
    fun score(name: String, query: String): Int {
        val q = fold(query)
        if (q.isEmpty()) return 0
        val n = fold(name)
        return when {
            n.startsWith(q) -> 3
            n.split(Regex("[^\\p{L}\\p{N}]+")).any { it.startsWith(q) } -> 2
            q in n -> 1
            else -> 0
        }
    }

    /** The items whose [name] matches [query], best first, then alphabetically. */
    fun <T> rank(items: List<T>, query: String, name: (T) -> String): List<T> =
        items.map { it to score(name(it), query) }.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<T, Int>> { it.second }.thenBy { fold(name(it.first)) })
            .map { it.first }
}
