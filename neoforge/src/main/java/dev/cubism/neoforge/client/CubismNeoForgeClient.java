package dev.cubism.neoforge.client;

import dev.cubism.CubismMod;
import dev.cubism.client.CubismClient;
import dev.cubism.client.render.CubeSky;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.commands.CommandSourceStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.io.IOException;
import java.io.UncheckedIOException;

@Mod(value = CubismMod.MOD_ID, dist = Dist.CLIENT)
public final class CubismNeoForgeClient {
	public CubismNeoForgeClient(IEventBus modBus) {
		CubismClient.init();
		// Vanilla turns an IOException of a shader into a RuntimeException too.
		modBus.addListener(RegisterShadersEvent.class, event -> {
			try {
				CubeSky.registerShaders((id, format, loaded) -> event.registerShader(new ShaderInstance(event.getResourceProvider(), id, format), loaded));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
		NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, event -> CubismClient.registerCommands(event.getDispatcher(), CommandSourceStack::sendSystemMessage));

		// Fabric's AFTER_CLIENT_WORLD_CHANGE. NeoForge loads a client level only when the world changes, at the end of
		// its constructor, just before the game sets it.
		NeoForge.EVENT_BUS.addListener(LevelEvent.Load.class, event -> {
			if (event.getLevel() instanceof ClientLevel level) {
				CubismClient.onLevelChanged(level);
			}
		});
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> CubismClient.onClientTickEnd(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> CubismClient.onDisconnect());
		// Fabric's INIT comes before the login packet, and this just after it. Both come before the server sends the
		// payloads of a cube world, which follow the login packet.
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, event -> CubismClient.onConnectionStart());
	}
}
