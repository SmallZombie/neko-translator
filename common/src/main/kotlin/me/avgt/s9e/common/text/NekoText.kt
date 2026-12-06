package me.avgt.s9e.common.text

/** Key + args, resolved by the platform; common has no MC dependency. */
data class NekoText(val key: String, val args: List<Any> = emptyList()) {
    companion object {
        fun of(key: String, vararg args: Any): NekoText = NekoText(key, args.toList())
    }
}
