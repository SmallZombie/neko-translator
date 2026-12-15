package me.avgt.s9e.neko_translator.net;

import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class ServerRelay {
	/** Offline, self, or mod missing */
	public static final int REASON_UNREACHABLE = 0;
	/** Validation failed */
	public static final int REASON_REJECTED = 1;

	private ServerRelay() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(RelayChannels.TO_SERVER, (server, sender, handler, buf, responseSender) -> {
			long token = buf.readLong();
			UUID target = buf.readUUID();
			byte[] data = buf.readByteArray(RelayChannels.MAX_DATA);

			// handler runs on the network thread; routing is moved to the server thread
			server.execute(() -> forward(server, sender, token, target, data));
		});
	}

	private static void forward(
			final MinecraftServer server,
			final ServerPlayer sender,
			final long token,
			final UUID targetId,
			final byte[] data) {
		if (data.length == 0) {
			fail(sender, token, REASON_REJECTED);
			return;
		}

		ServerPlayer target = null;

		for (ServerPlayer candidate : server.getPlayerList().getPlayers()) {
			if (candidate.getUUID().equals(targetId)) {
				target = candidate;
				break;
			}
		}

		if (target == null || target.getUUID().equals(sender.getUUID())) {
			fail(sender, token, REASON_UNREACHABLE);
			return;
		}

		if (!ServerPlayNetworking.canSend(target, RelayChannels.TO_CLIENT)) {
			// online but no channel (mod missing there)
			fail(sender, token, REASON_UNREACHABLE);
			return;
		}

		FriendlyByteBuf out = PacketByteBufs.create();
		out.writeUUID(sender.getUUID());
		out.writeByteArray(data);
		ServerPlayNetworking.send(target, RelayChannels.TO_CLIENT, out);
	}

	private static void fail(final ServerPlayer sender, final long token, final int reason) {
		if (!ServerPlayNetworking.canSend(sender, RelayChannels.STATUS)) {
			return;
		}

		FriendlyByteBuf buf = PacketByteBufs.create();
		buf.writeLong(token);
		buf.writeByte(reason);
		ServerPlayNetworking.send(sender, RelayChannels.STATUS, buf);
	}
}
