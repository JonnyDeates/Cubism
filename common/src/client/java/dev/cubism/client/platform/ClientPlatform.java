package dev.cubism.client.platform;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the client code needs from the mod loader, see {@link dev.cubism.platform.Platform}. */
public interface ClientPlatform {
	/** False on a server without the mod. */
	boolean canSendToServer(CustomPacketPayload.Type<?> type);

	void sendToServer(CustomPacketPayload payload);
}
