package dev.cubism;

import dev.cubism.core.CoreBlocks;
import dev.cubism.core.CoreCavern;
import dev.cubism.cube.CubePlanetMath;
import dev.cubism.gravity.GravityLock;
import dev.cubism.loot.ExtraItemSources;
import dev.cubism.network.CubeNetworking;
import dev.cubism.platform.Services;
import dev.cubism.seam.SeamCrossing;
import dev.cubism.seam.SeamLight;
import dev.cubism.seam.SeamTrackingView;
import dev.cubism.system.SpaceTravel;
import com.mojang.brigadier.CommandDispatcher;
import dev.cubism.debug.StructureAudit;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;


/** The common part of the mod. The entrypoint of each loader calls {@link #init} and the hooks below. */
public class CubismMod {
	public static final String MOD_ID = "cubism";
	private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<WorldPreset> CUBE_PRESET = ResourceKey.create(
		Registries.WORLD_PRESET,
		ResourceLocation.fromNamespaceAndPath(MOD_ID, "cube")
	);

	public static final ResourceKey<DimensionType> CUBE_OVERWORLD_TYPE = ResourceKey.create(
		Registries.DIMENSION_TYPE,
		ResourceLocation.fromNamespaceAndPath(MOD_ID, "cube_overworld")
	);

	/** The type of a cube overworld whose column reaches down to {@code minY}, see {@link CubePlanetMath#columnMinY}. */
	public static ResourceKey<DimensionType> cubeOverworldType(int minY) {
		return minY == CubePlanetMath.COLUMN_MIN_Y
			? CUBE_OVERWORLD_TYPE
			: ResourceKey.create(Registries.DIMENSION_TYPE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "cube_overworld_" + -minY));
	}

	public static boolean isCubeOverworld(Holder<DimensionType> type) {
		return type.unwrapKey().filter(key -> key.location().getNamespace().equals(MOD_ID) && key.location().getPath().startsWith("cube_overworld")).isPresent();
	}

	/** Noise settings that make a vanilla noise generator store the cube as six face regions joined by seams. */
	public static final ResourceKey<NoiseGeneratorSettings> SEAM_SETTINGS = ResourceKey.create(
		Registries.NOISE_SETTINGS,
		ResourceLocation.fromNamespaceAndPath(MOD_ID, "seam")
	);

	/** The vanilla Nether on the faces of a small core, see {@code SeamLayout#nether}. */
	public static final ResourceKey<NoiseGeneratorSettings> NETHER_SEAM_SETTINGS = ResourceKey.create(
		Registries.NOISE_SETTINGS,
		ResourceLocation.fromNamespaceAndPath(MOD_ID, "seam_nether")
	);

	/** The inside of a hollow cube whose six walls are floors, see {@code SeamLayout#hollowNether}. */
	public static final ResourceKey<NoiseGeneratorSettings> HOLLOW_NETHER_SETTINGS = ResourceKey.create(
		Registries.NOISE_SETTINGS,
		ResourceLocation.fromNamespaceAndPath(MOD_ID, "hollow_nether")
	);

	/** Keeps seam chunks loaded. It expires unless {@link SeamTrackingView#refreshTickets} runs again within its timeout. */
	public static final TicketType<ChunkPos> SEAM_TICKET = TicketType.create(
		MOD_ID + ":seam", Comparator.comparingLong(ChunkPos::toLong), 3 * SeamTrackingView.REFRESH_TICKS
	);
	/**
	 * Runs entities and block ticks in the seam chunks within simulation distance, refreshed like {@link #SEAM_TICKET}.
	 * There are no ticket flags in this version: the level of the ticket decides whether the chunks tick.
	 */
	public static final TicketType<ChunkPos> SEAM_SIMULATION_TICKET = TicketType.create(
		MOD_ID + ":seam_simulation", Comparator.comparingLong(ChunkPos::toLong), 3 * SeamTrackingView.REFRESH_TICKS
	);

	/** Added to every biome. The feature acts only in the overworld cube. */
	public static final ResourceKey<PlacedFeature> CORE_CAVERN = ResourceKey.create(
		Registries.PLACED_FEATURE,
		ResourceLocation.fromNamespaceAndPath(MOD_ID, "core_cavern")
	);

	public static void init() {
		Services.PLATFORM.register(BuiltInRegistries.FEATURE, "core_cavern", () -> CoreCavern.INSTANCE);
		CoreBlocks.register();
		Services.PLATFORM.addFeatureToAllBiomes(GenerationStep.Decoration.RAW_GENERATION, CORE_CAVERN);
		ExtraItemSources.register();
		GravityLock.register();
	}

	public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		if (StructureAudit.ENABLED) {
			dispatcher.register(
				Commands.literal("cubeaudit").requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
					.executes(command -> StructureAudit.print(command.getSource()))
					.then(Commands.literal("reset").executes(command -> {
						StructureAudit.reset();
						return 1;
					})));
		}
	}

	public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
		SeamLight.onChunkLoad(level, chunk);
	}

	/** At the end of the tick of each level. */
	public static void onLevelTickEnd(ServerLevel level) {
		CubeNetworking.sendPendingMovingBlocks(level);
		SeamCrossing.tick(level);
		SpaceTravel.tick(level);
		if (level.getGameTime() % SeamTrackingView.REFRESH_TICKS == 0) {
			SeamTrackingView.refreshTickets(level);
		}
	}
}
