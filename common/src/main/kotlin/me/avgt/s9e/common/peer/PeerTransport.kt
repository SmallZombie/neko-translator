package me.avgt.s9e.common.peer

import java.util.UUID

/** Loader-specific byte transport; protocol stays in common. */
interface PeerTransport {
    fun isAvailable(): Boolean

    fun isOnline(player: UUID): Boolean

    fun playerName(player: UUID): String?

    /** Sends [message] to [target]; false when the transport refused it. */
    fun send(token: Long, target: UUID, message: ByteArray): Boolean
}
