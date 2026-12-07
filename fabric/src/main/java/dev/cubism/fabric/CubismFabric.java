package dev.cubism.fabric;

import dev.cubism.CubismMod;
import dev.cubism.network.CubeNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public class CubismFabric implements ModInitializer {
	@Override
	public void onInitialize() {
		CubismMod.init();

		PayloadTypeRegistry.playC2S().register(CubeNetworking.ItemEyePayload.TYPE, CubeNetworking.ItemEyePayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(CubeNetworking.ItemEyePayload.TYPE, (payload, context) -> CubeNetworking.receiveItemEye(context.player(), payload));
		PayloadTypeRegistry.playS2C().register(CubeNetworking.SeamPayload.TYPE, CubeNetworking.SeamPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CubeNetworking.MovingBlockPayload.TYPE, CubeNetworking.MovingBlockPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CubeNetworking.PlanetPayload.TYPE, CubeNetworking.PlanetPayload.CODEC);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> CubeNetworking.onServerStopped());
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> CubeNetworking.onPlayerJoin(handler, server));

		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> CubismMod.registerCommands(dispatcher));
		ServerChunkEvents.CHUNK_LOAD.register(CubismMod::onChunkLoad);
		ServerTickEvents.END_WORLD_TICK.register(CubismMod::onLevelTickEnd);	}
}
