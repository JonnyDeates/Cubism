package dev.cubism.fabric.client;

import dev.cubism.client.CubismClient;
import dev.cubism.client.render.CubeSky;
import dev.cubism.network.CubeNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;

public class CubismFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		CubismClient.init();
		CoreShaderRegistrationCallback.EVENT.register(context -> CubeSky.registerShaders(context::register));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> CubismClient.registerCommands(dispatcher, FabricClientCommandSource::sendFeedback));

		ClientPlayNetworking.registerGlobalReceiver(CubeNetworking.SeamPayload.TYPE, (payload, context) -> CubismClient.receiveSeam(payload));
		ClientPlayNetworking.registerGlobalReceiver(CubeNetworking.PlanetPayload.TYPE, (payload, context) -> CubismClient.receivePlanet(payload));
		ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, level) -> CubismClient.onLevelChanged(level));
		ClientPlayNetworking.registerGlobalReceiver(CubeNetworking.MovingBlockPayload.TYPE, (payload, context) -> CubismClient.receiveMovingBlock(payload));
		ClientTickEvents.END_CLIENT_TICK.register(CubismClient::onClientTickEnd);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> CubismClient.onDisconnect());
		ClientPlayConnectionEvents.INIT.register((handler, client) -> CubismClient.onConnectionStart());
	}
}
