package dev.cubism.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.cubism.CubismMod;
import dev.cubism.cube.CubePlanetMath;
import dev.cubism.gravity.InvertedNether;
import dev.cubism.cube.SeamLayout;
import dev.cubism.system.PlanetPlace;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Settings of one cube world, set in the Customize screen. The overworld generator keeps them, so they are saved in
 * {@code level.dat} with the world. Every field is written, so a change to the preset does not change old worlds.
 *
 * @param pregen what to generate before the first player joins
 * @param temperature a shift of the temperature of the climate, in hundredths of its range: 100 is a full range hotter
 * @param humidity a shift of the humidity of the climate, in hundredths of its range
 * @param land how far the land takes over the sea, from -100, all sea, to 100, all land, see {@link CubeDensityFunctions#land}
 * @param extraItemSources whether trades, gifts and drops give the items that a finite cube may lack, see {@code DESIGN.md}
 * @param deepslateDepth blocks from the surface down to the top of the deepslate, see {@link #layerDepths}
 * @param coreDepth blocks from the surface down to the top of the bedrock core, see {@link #layerDepths}
 * @param climate how the temperature changes over the cube, see {@link CubeClimate}
 * @param faceBiomes the biomes that each face may pick from. A face without biomes picks as vanilla does
 * @param flat the blocks of a flat cube, or empty for the terrain of the noise
 * @param stabilizedCamera whether the camera of every player levels the horizon over an edge, or follows the full tilt of the rounded edge
 * @param nether what the Nether of the world is, see {@link NetherMode}
 */
public record CubeSettings(
	int diameterChunks, int edgeRounding, Direction spawnFace, Pregen pregen, int temperature, int humidity, int land, boolean extraItemSources,
	int deepslateDepth, int coreDepth, ClimateMode climate, Map<Direction, List<ResourceKey<Biome>>> faceBiomes,
	Optional<FlatLayers> flat, boolean stabilizedCamera, NetherMode nether
) {
	public static final int MIN_CLIMATE_SHIFT = -100;
	public static final int MAX_CLIMATE_SHIFT = 100;

	/** The cube of worlds made before these settings existed. New worlds take their values from the world preset. */
	public static final CubeSettings DEFAULT = new CubeSettings(
		CubePlanetMath.TINY_DIAMETER_CHUNKS, CubePlanetMath.DEFAULT_EDGE_ROUNDING, Direction.UP, Pregen.OFF, 0, 0, 0, false,
		CubePlanetMath.DEFAULT_DEEPSLATE_DEPTH, CubePlanetMath.DEFAULT_CORE_DEPTH, ClimateMode.EVEN, Map.of(), Optional.empty(), false, NetherMode.CUBE
	);

	/** A climate shift in hundredths of its range. Presets share it. */
	public static final Codec<Integer> CLIMATE_SHIFT_CODEC = Codec.intRange(MIN_CLIMATE_SHIFT, MAX_CLIMATE_SHIFT);
	public static final Codec<Map<Direction, List<ResourceKey<Biome>>>> FACE_BIOMES_CODEC =
		Codec.unboundedMap(Direction.CODEC, ResourceKey.codec(Registries.BIOME).listOf());

	public static final Codec<CubeSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.intRange(CubePlanetMath.MIN_DIAMETER_CHUNKS, CubePlanetMath.MAX_DIAMETER_CHUNKS)
			.fieldOf("diameter_chunks").forGetter(CubeSettings::diameterChunks),
		Codec.intRange(CubePlanetMath.MIN_EDGE_ROUNDING, CubePlanetMath.MAX_EDGE_ROUNDING)
			.fieldOf("edge_rounding").forGetter(CubeSettings::edgeRounding),
		Direction.CODEC.fieldOf("spawn_face").forGetter(CubeSettings::spawnFace),
		// Pre-generation runs only when the world is created, so a world without the field loses nothing.
		Pregen.CODEC.optionalFieldOf("pregen", Pregen.OFF).forGetter(CubeSettings::pregen),
		// A world without the fields has the climate of the vanilla noise.
		CLIMATE_SHIFT_CODEC.optionalFieldOf("temperature", 0).forGetter(CubeSettings::temperature),
		CLIMATE_SHIFT_CODEC.optionalFieldOf("humidity", 0).forGetter(CubeSettings::humidity),
		CLIMATE_SHIFT_CODEC.optionalFieldOf("land", 0).forGetter(CubeSettings::land),
		// A world without the field keeps the vanilla trades, gifts and drops.
		Codec.BOOL.optionalFieldOf("extra_item_sources", false).forGetter(CubeSettings::extraItemSources),
		Codec.intRange(1, CubePlanetMath.MAX_CRUST_DEPTH)
			.optionalFieldOf("deepslate_depth", CubePlanetMath.DEFAULT_DEEPSLATE_DEPTH).forGetter(CubeSettings::deepslateDepth),
		Codec.intRange(1, CubePlanetMath.MAX_CRUST_DEPTH)
			.optionalFieldOf("core_depth", CubePlanetMath.DEFAULT_CORE_DEPTH).forGetter(CubeSettings::coreDepth),
		ClimateMode.CODEC.optionalFieldOf("climate", ClimateMode.EVEN).forGetter(CubeSettings::climate),
		FACE_BIOMES_CODEC.optionalFieldOf("face_biomes", Map.of()).forGetter(CubeSettings::faceBiomes),
		// A world without the field has the terrain of the noise.
		FlatLayers.CODEC.optionalFieldOf("flat").forGetter(CubeSettings::flat),
		// A world without the field keeps the camera it was made with, which follows the full tilt of the rounded edge.
		Codec.BOOL.optionalFieldOf("stabilized_camera", false).forGetter(CubeSettings::stabilizedCamera),
		// A world without the field keeps the Nether of its generator: the cube, or the vanilla Nether of a world made
		// before the cube Nether.
		NetherMode.CODEC.optionalFieldOf("nether", NetherMode.CUBE).forGetter(CubeSettings::nether)
	).apply(i, CubeSettings::new));

	public CubeSettings {
		faceBiomes = Map.copyOf(faceBiomes);
	}

	/**
	 * The rounding of the edges, at most the radius. The rounded cube keeps a core of radius minus rounding, and a
	 * rounding past the radius, such as the largest rounding on Pocket Edition, gave a negative core and crashed the
	 * generator. The setting keeps its own value, so a larger size gets the full rounding back.
	 */
	@Override
	public int edgeRounding() {
		return Math.min(this.edgeRounding, CubePlanetMath.getRadiusBlocks(this.diameterChunks));
	}

	public enum ClimateMode implements StringRepresentable {
		/** The climate of the noise, as in vanilla. */
		EVEN("even"),
		/** Cold at the two corners that the sun turns about, warm around the middle between them. */
		POLES("poles");

		public static final Codec<ClimateMode> CODEC = StringRepresentable.fromEnum(ClimateMode::values);
		private final String name;

		ClimateMode(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum NetherMode implements StringRepresentable {
		/** The vanilla Nether, with the vanilla terrain, gravity and portals. */
		VANILLA("vanilla"),
		/** A smaller cube of the same type as the overworld, see {@link SeamLayout#nether}. */
		CUBE("cube"),
		/** The vanilla Nether, with a gravity that turns up above the middle of the cave, so the roof is a floor too, see {@link InvertedNether}. */
		FLOOR_AND_ROOF("floor_and_roof"),
		/** The inside of a hollow cube, whose six walls are floors that gravity holds you to, see {@link SeamLayout#hollowNether}. */
		HOLLOW_CUBE("hollow_cube");

		/** The first worlds of this mode saved it as "inverted", which still reads as {@link #FLOOR_AND_ROOF}. */
		public static final Codec<NetherMode> CODEC = Codec.withAlternative(
			StringRepresentable.fromEnum(NetherMode::values),
			Codec.STRING.comapFlatMap(
				name -> name.equals("inverted") ? DataResult.success(FLOOR_AND_ROOF) : DataResult.error(() -> "Unknown Nether mode: " + name),
				NetherMode::getSerializedName
			)
		);
		private final String name;

		NetherMode(String name) {
			this.name = name;
		}

		/** The noise settings of the Nether generator. The mod finds the cube Nether by its settings. */
		public ResourceKey<NoiseGeneratorSettings> noiseSettings() {
			return this == CUBE ? CubismMod.NETHER_SEAM_SETTINGS : this == HOLLOW_CUBE ? CubismMod.HOLLOW_NETHER_SETTINGS : NoiseGeneratorSettings.NETHER;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public enum Pregen implements StringRepresentable {
		OFF("off"),
		/** The spawn face and {@link CubePregen#SPAWN_FACE_MARGIN} chunks over each of its edges. */
		SPAWN_FACE("spawn_face"),
		WHOLE_CUBE("whole_cube");

		public static final Codec<Pregen> CODEC = StringRepresentable.fromEnum(Pregen::values);
		private final String name;

		Pregen(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	public CubeSettings withDiameterChunks(int diameterChunks) {
		return new CubeSettings(diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth, this.coreDepth, this.climate, this.faceBiomes, this.flat, this.stabilizedCamera, this.nether);
	}

	public CubeSettings withEdgeRounding(int edgeRounding) {
		return new CubeSettings(this.diameterChunks, edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth, this.coreDepth, this.climate, this.faceBiomes, this.flat, this.stabilizedCamera, this.nether);
	}

	public CubeSettings withPregen(Pregen pregen) {
		return new CubeSettings(this.diameterChunks, this.edgeRounding, this.spawnFace, pregen, this.temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth, this.coreDepth, this.climate, this.faceBiomes, this.flat, this.stabilizedCamera, this.nether);
	}

	public CubeSettings withTemperature(int temperature) {
		return new CubeSettings(this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth, this.coreDepth, this.climate, this.faceBiomes, this.flat, this.stabilizedCamera, this.nether);
	}

	public CubeSettings withHumidity(int humidity) {
		return new CubeSettings(this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, humidity, this.land, this.extraItemSources, this.deepslateDepth, this.coreDepth, this.climate, this.faceBiomes, this.flat, this.stabilizedCamera, this.nether);
	}

	public CubeSettings withLand(int land) {
		return new CubeSettings(this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, land, this.extraItemSources, this.deepslateDepth, this.coreDepth, this.climate, this.faceBiomes, this.flat, this.stabilizedCamera, this.nether);
	}

	public CubeSettings withExtraItemSources(boolean extraItemSources) {
		return new CubeSettings(this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, extraItemSources, this.deepslateDepth, this.coreDepth, this.climate, this.faceBiomes, this.flat, this.stabilizedCamera, this.nether);
	}

	public CubeSettings withLayerDepths(int deepslateDepth, int coreDepth) {
		return new CubeSettings(
			this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, this.extraItemSources, deepslateDepth, coreDepth, this.climate,
			this.faceBiomes, this.flat, this.stabilizedCamera, this.nether
		);
	}

	public CubeSettings withClimate(ClimateMode climate) {
		return new CubeSettings(
			this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth,
			this.coreDepth, climate, this.faceBiomes, this.flat, this.stabilizedCamera, this.nether
		);
	}

	public CubeSettings withFlat(Optional<FlatLayers> flat) {
		return new CubeSettings(
			this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth,
			this.coreDepth, this.climate, this.faceBiomes, flat, this.stabilizedCamera, this.nether
		);
	}

	public CubeSettings withFaceBiomes(Map<Direction, List<ResourceKey<Biome>>> faceBiomes) {
		return new CubeSettings(
			this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth,
			this.coreDepth, this.climate, faceBiomes, this.flat, this.stabilizedCamera, this.nether
		);
	}

	public CubeSettings withStabilizedCamera(boolean stabilizedCamera) {
		return new CubeSettings(
			this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth,
			this.coreDepth, this.climate, this.faceBiomes, this.flat, stabilizedCamera, this.nether
		);
	}

	public CubeSettings withNether(NetherMode nether) {
		return new CubeSettings(
			this.diameterChunks, this.edgeRounding, this.spawnFace, this.pregen, this.temperature, this.humidity, this.land, this.extraItemSources, this.deepslateDepth,
			this.coreDepth, this.climate, this.faceBiomes, this.flat, this.stabilizedCamera, nether
		);
	}

	/**
	 * The depths of the deepslate and of the bedrock core that fit this cube, as {deepslate, core}. The core keeps a radius
	 * of at least 1, so it is at least 3 blocks across, and at least one block of stone and of deepslate lies over it.
	 * The default layers do not fit a cube smaller than Tiny. There they take the same shares of the radius as on Tiny.
	 */
	public int[] layerDepths() {
		int r = CubePlanetMath.getRadiusBlocks(this.diameterChunks);
		int tinyR = CubePlanetMath.getRadiusBlocks(CubePlanetMath.TINY_DIAMETER_CHUNKS);
		int deepslateDepth = this.deepslateDepth;
		int coreDepth = this.coreDepth;
		if (r < tinyR && deepslateDepth == CubePlanetMath.DEFAULT_DEEPSLATE_DEPTH && coreDepth == CubePlanetMath.DEFAULT_CORE_DEPTH) {
			deepslateDepth = Math.max(1, deepslateDepth * r / tinyR);
			coreDepth = coreDepth * r / tinyR;
		}
		int core = Math.clamp(coreDepth, 2, r - 1);
		return new int[] {Math.clamp(deepslateDepth, 1, core - 1), core};
	}

	/** The storage Y of the bottom of the overworld column, which reaches under the core of these layers. */
	public int columnMinY() {
		return CubePlanetMath.columnMinY(this.layerDepths()[1]);
	}

	/** True when the climate differs from the vanilla noise. */
	public boolean shiftsClimate() {
		return this.temperature != 0 || this.humidity != 0;
	}

	/** Index of the spawn face in {@link SeamLayout#FACES}. */
	public int spawnFaceIndex() {
		return Arrays.asList(SeamLayout.FACES).indexOf(this.spawnFace);
	}

	/** The settings of a seam world generator. Other generators return the defaults. */
	public static CubeSettings of(ChunkGenerator generator) {
		CubeSettings settings = generator instanceof Holder holder ? holder.cubism$settings() : null;
		return settings != null ? settings : DEFAULT;
	}

	/** Implemented on the noise generator by a mixin. */
	public interface Holder {
		@Nullable CubeSettings cubism$settings();

		void cubism$setSettings(@Nullable CubeSettings settings);

		/** Where the planet of this generator is in the solar system, or null for the home planet of an older world. */
		@Nullable PlanetPlace cubism$planet();

		void cubism$setPlanet(@Nullable PlanetPlace planet);

		/** The cube of this generator, set when its level makes the random state. Null before that and for other generators. */
		@Nullable SeamLayout cubism$layout();

		void cubism$setLayout(@Nullable SeamLayout layout);
	}
}
