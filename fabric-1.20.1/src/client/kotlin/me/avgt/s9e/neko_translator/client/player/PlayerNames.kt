package me.avgt.s9e.neko_translator.client.player

import java.util.regex.Pattern
import me.avgt.s9e.neko_translator.client.command.PlayerRefs

/** Known player names; excluded from translatability */
object PlayerNames {
    private class Snapshot(
        val generation: Int,
        val names: Set<String>,
        val pattern: Pattern?,
    )

    @Volatile
    private var snapshot = Snapshot(0, emptySet(), null)

    /** Cache revision; bumps when the roster changes */
    fun currentGeneration(): Int = snapshot.generation

    /** Strip known names not adjacent to word chars/marks */
    fun withoutNames(text: String): String {
        val regex = snapshot.pattern ?: return text
        return regex.matcher(text).replaceAll(" ")
    }

    /** Roster changed; rebuilds regex if names differ */
    @Synchronized
    fun refresh() {
        val names = HashSet<String>()

        fun add(name: String) {
            val key = name.lowercase()
            if (key.isNotEmpty()) names.add(key)
        }

        for (player in PlayerRefs.online()) add(player.name)
        PlayerRefs.self()?.let { add(it.name) }
        publish(names)
    }

    @Synchronized
    fun clear() {
        publish(emptySet())
    }

    private fun publish(names: Set<String>) {
        val previous = snapshot
        if (names == previous.names) return

        val frozen = names.toSet()
        val pattern = if (frozen.isEmpty()) {
            null
        } else {
            Pattern.compile(
                frozen.sortedByDescending { it.length }.joinToString("|") {
                    "(?<![\\p{L}\\p{N}_\\p{M}])${Pattern.quote(it)}(?![\\p{L}\\p{N}_\\p{M}])"
                },
                Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE,
            )
        }
        snapshot = Snapshot(previous.generation + 1, frozen, pattern)
    }
}
