package dev.cubism.neoforge.client;

import dev.cubism.client.platform.ClientPlatform;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NeoForgeClientPlatform implements ClientPlatform {
	@Override
	public boolean canSendToServer(CustomPacketPayload.Type<?> type) {
		// TODO(neoforge): check that this is false on a server without the mod.
		return Minecraft.getInstance().getConnection() != null && Minecraft.getInstance().getConnection().hasChannel(type);
	}

	@Override
	public void sendToServer(CustomPacketPayload payload) {
		PacketDistributor.sendToServer(payload);
	}
}
