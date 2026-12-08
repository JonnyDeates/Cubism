package dev.cubism.neoforge;

import dev.cubism.CubismMod;
import dev.cubism.client.CubismClient;
import dev.cubism.network.CubeNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(CubismMod.MOD_ID)
public final class CubismNeoForge {
	public CubismNeoForge(IEventBus modBus) {
		NeoForgePlatform.listen(modBus);
		CubismMod.init();
		NeoForgePlatform.registerAll();

		modBus.addListener(RegisterPayloadHandlersEvent.class, CubismNeoForge::registerPayloads);
		NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> CubeNetworking.onServerStopped());
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				CubeNetworking.onPlayerJoin(player.connection, player.server);
			}
		});

		NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> CubismMod.registerCommands(event.getDispatcher()));
		NeoForge.EVENT_BUS.addListener(ChunkEvent.Load.class, event -> {
			if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
				CubismMod.onChunkLoad(level, chunk);
			}
		});
		NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, event -> {
			if (event.getLevel() instanceof ServerLevel level) {
				CubismMod.onLevelTickEnd(level);
			}
		});
	}

	// Optional, so that a client with the mod can join a server without it, as on Fabric. The client handlers load the
	// client classes only when a payload comes, which never happens on a dedicated server.
	private static void registerPayloads(RegisterPayloadHandlersEvent event) {
		PayloadRegistrar registrar = event.registrar("1").optional();
		registrar.playToServer(CubeNetworking.ItemEyePayload.TYPE, CubeNetworking.ItemEyePayload.CODEC, (payload, context) -> CubeNetworking.receiveItemEye((ServerPlayer) context.player(), payload));
		registrar.playToClient(CubeNetworking.SeamPayload.TYPE, CubeNetworking.SeamPayload.CODEC, (payload, context) -> CubismClient.receiveSeam(payload));
		registrar.playToClient(CubeNetworking.MovingBlockPayload.TYPE, CubeNetworking.MovingBlockPayload.CODEC, (payload, context) -> CubismClient.receiveMovingBlock(payload));
		registrar.playToClient(CubeNetworking.PlanetPayload.TYPE, CubeNetworking.PlanetPayload.CODEC, (payload, context) -> CubismClient.receivePlanet(payload));
	}
}
