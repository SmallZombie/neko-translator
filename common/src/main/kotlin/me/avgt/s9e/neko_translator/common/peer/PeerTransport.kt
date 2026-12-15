package me.avgt.s9e.neko_translator.common.peer

import java.util.UUID

/** Byte transport; protocol stays in common */
interface PeerTransport {
    fun isAvailable(): Boolean

    fun isOnline(player: UUID): Boolean

    fun playerName(player: UUID): String?

    /** false: transport refused */
    fun send(token: Long, target: UUID, message: ByteArray): Boolean
}
