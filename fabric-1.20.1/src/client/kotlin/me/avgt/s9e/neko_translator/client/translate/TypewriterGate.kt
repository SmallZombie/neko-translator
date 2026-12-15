package me.avgt.s9e.neko_translator.client.translate

import me.avgt.s9e.neko_translator.common.config.NekoConfig

/** Per-channel debounce for typewriter bursts */
class TypewriterGate(private val config: NekoConfig) {
    private class State {
        var signature: Any? = null
        var changedAt: Long = 0
        var typing: Boolean = false
        var forced: Any? = null
    }

    private val states = object : LinkedHashMap<Any, State>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, State>): Boolean =
            size > MAX_CHANNELS
    }

    /** manual: bypass waiting */
    fun allow(channel: Any, signature: Any, manual: Boolean = false): Boolean {
        if (!config.typewriterCompat) return true

        val now = System.currentTimeMillis()
        val state = states.getOrPut(channel) { State() }
        if (state.signature != signature) {
            state.typing = state.signature != null && now - state.changedAt <= WINDOW
            state.signature = signature
            state.changedAt = now
            state.forced = null
        } else if (state.typing && now - state.changedAt > WINDOW) {
            state.typing = false
        }

        if (manual) state.forced = signature
        return !state.typing || state.forced == signature
    }

    private companion object {
        /** Burst gap; longer quiet ends it */
        const val WINDOW = 300L

        const val MAX_CHANNELS = 1024
    }
}
