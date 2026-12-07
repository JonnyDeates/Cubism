package dev.cubism.client;

import dev.cubism.client.debug.DebugLight;
import dev.cubism.client.debug.LoadTraceClient;
import dev.cubism.client.render.SeamRenderer;
import dev.cubism.cube.SeamLayout;
import dev.cubism.debug.LoadTrace;
import dev.cubism.gravity.InvertedNether;
import dev.cubism.network.CubeNetworking;
import dev.cubism.platform.Services;
import dev.cubism.worldgen.CubeSettings;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The common part of the client. The client entrypoint of each loader calls {@link #init} and the hooks below, and
 * {@link dev.cubism.client.render.CubeSky#registerShaders} when the shaders load.
 */
public class CubismClient {
	public static void init() {
		LoadTrace.enabled |= ClientConfig.traceLoads;
	}

	/** Client commands. The command source differs between loaders, so the loader gives the way to send feedback. */
	public static <S> void registerCommands(CommandDispatcher<S> dispatcher, BiConsumer<S, Component> feedback) {
		// Debug: writes a trace of the next seconds to logs/cubism-load-<time>.log, with the lines of DebugTrace.
		dispatcher.register(
			LiteralArgumentBuilder.<S>literal("cubetrace").then(RequiredArgumentBuilder.<S, Integer>argument("seconds", IntegerArgumentType.integer(1, 600)).executes(context -> {
				LoadTrace.enabled = true;
				LoadTraceClient.begin("/cubetrace");
				LoadTrace.endAfter(IntegerArgumentType.getInteger(context, "seconds") * 1000L);
				feedback.accept(context.getSource(), Component.literal("Tracing to logs/cubism-load-*.log"));
				return 1;
			})));
		if (ClientConfig.debugCommands) {
			dispatcher.register(
				LiteralArgumentBuilder.<S>literal("cubelight").executes(context -> DebugLight.print()));
			dispatcher.register(
				LiteralArgumentBuilder.<S>literal("cubevoxy").then(LiteralArgumentBuilder.<S>literal("hide").then(
					RequiredArgumentBuilder.<S, Integer>argument("mode", IntegerArgumentType.integer(0, 2)).executes(context -> {
						ClientConfig.voxyHide = IntegerArgumentType.getInteger(context, "mode");
						return 1;
					}))).then(LiteralArgumentBuilder.<S>literal("only").then(
					RequiredArgumentBuilder.<S, Integer>argument("face", IntegerArgumentType.integer(-1, 6)).executes(context -> {
						ClientConfig.voxyOnly = IntegerArgumentType.getInteger(context, "face");
						return 1;
					}))));
		}
	}

	public static void receiveSeam(CubeNetworking.SeamPayload payload) {
		Map<ResourceKey<Level>, SeamLayout> levels = new HashMap<>();
		payload.levels().forEach((dimension, spec) -> levels.put(dimension, SeamLayout.of(spec)));
		SeamLayout.setClient(levels);
		dev.cubism.system.SolarSystem.setClient(payload.system());
		InvertedNether.setClient(payload.floorAndRoofNether());
		if (SeamClient.stabilizedCamera != payload.stabilizedCamera()) {
			SeamClient.stabilizedCamera = payload.stabilizedCamera();
			CubeFlight.cameraModeChanged();
		}
		ClientLevel level = Minecraft.getInstance().level;
		SeamClient.layout = level == null ? null : SeamLayout.of(level);
	}

	public static void receivePlanet(CubeNetworking.PlanetPayload payload) {
		Minecraft.getInstance().execute(() -> dev.cubism.client.render.PlanetView.load(payload.dimension(), payload.data()));
	}

	public static void receiveMovingBlock(CubeNetworking.MovingBlockPayload payload) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return;
		}
		BlockPos pos = payload.pos();
		// A move that the client ran itself already has its moving block. A new one would restart the animation.
		if (level.getBlockEntity(pos) instanceof PistonMovingBlockEntity own && own.getMovedState() == payload.movedState()
			&& own.getDirection() == payload.direction() && own.isExtending() == payload.extending()) {
			return;
		}
		// The payload comes before the block update of the same tick.
		level.setBlock(pos, payload.pistonState(), Block.UPDATE_CLIENTS);
		level.setBlockEntity(MovingPistonBlock.newMovingBlockEntity(
			pos, payload.pistonState(), payload.movedState(), payload.direction(), payload.extending(), payload.source()
		));
	}

	/** The seam chunks of the old level are of another cube, or of none. */
	public static void onLevelChanged(ClientLevel level) {
		SeamRenderer.clear();
		SeamClient.layout = SeamLayout.of(level);
	}

	public static void onClientTickEnd(Minecraft client) {
		if (Services.PLATFORM.isDevelopmentEnvironment()) {
			// Lets test scripts take a screenshot of the game without a keypress: create screenshot.request in the game directory.
			File request = new File(client.gameDirectory, "screenshot.request");
			if (request.delete()) {
				Screenshot.grab(client.gameDirectory, client.getMainRenderTarget(), message -> {});
			}
		}
	}

	public static void onDisconnect() {
		dev.cubism.client.render.PlanetView.clear();
		LoadTrace.end("disconnected");
		CubeFlight.reset();
		SeamClient.layout = null;
		SeamLayout.setClient(null);
		dev.cubism.system.SolarSystem.setClient(null);
		InvertedNether.setClient(false);
		SeamClient.stabilizedCamera = false;
		SeamRenderer.clear();
	}

	/**
	 * A vanilla world once opened with the cube of the world before it, so the disconnect alone is not enough. The start
	 * of a connection comes before the server can send the layout of a cube world.
	 */
	public static void onConnectionStart() {
		SeamClient.layout = null;
		SeamLayout.setClient(null);
		dev.cubism.system.SolarSystem.setClient(null);
		InvertedNether.setClient(false);
		SeamClient.stabilizedCamera = false;
		SeamRenderer.clear();
		dev.cubism.client.render.PlanetView.clear();
	}
}
