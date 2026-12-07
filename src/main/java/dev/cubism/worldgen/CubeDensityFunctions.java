package dev.cubism.worldgen;

import com.mojang.serialization.MapCodec;
import dev.cubism.core.CoreCavern;
import dev.cubism.cube.CubePlanetMath;
import dev.cubism.cube.SeamLayout;
import dev.cubism.mixin.worldgen.Ap2Accessor;
import dev.cubism.mixin.worldgen.DensityNoiseAccessor;
import dev.cubism.mixin.worldgen.MulOrAddAccessor;
import dev.cubism.mixin.worldgen.ShiftAAccessor;
import dev.cubism.mixin.worldgen.ShiftAccessor;
import dev.cubism.mixin.worldgen.ShiftBAccessor;
import dev.cubism.mixin.worldgen.ShiftedNoiseAccessor;
import dev.cubism.mixin.worldgen.WeirdScaledSamplerAccessor;
import dev.cubism.mixin.worldgen.YClampedGradientAccessor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class CubeDensityFunctions {
	private CubeDensityFunctions() {}

	/**
	 * The router with a shift added to the temperature and to the humidity, which the router calls vegetation. The shifts
	 * are in hundredths of the climate range. The biome search takes the nearest biome, so a climate beyond the range
	 * gives the most extreme biomes.
	 */
	public static NoiseRouter withClimateShift(NoiseRouter router, int temperature, int humidity) {
		if (temperature == 0 && humidity == 0) {
			return router;
		}
		return new NoiseRouter(
			router.barrierNoise(),
			router.fluidLevelFloodednessNoise(),
			router.fluidLevelSpreadNoise(),
			router.lavaNoise(),
			shifted(router.temperature(), temperature),
			shifted(router.vegetation(), humidity),
			router.continents(),
			router.erosion(),
			router.depth(),
			router.ridges(),
			router.initialDensityWithoutJaggedness(),
			router.finalDensity(),
			router.veinToggle(),
			router.veinRidged(),
			router.veinGap()
		);
	}

	private static DensityFunction shifted(DensityFunction function, int hundredths) {
		return hundredths == 0 ? function : DensityFunctions.add(function, DensityFunctions.constant(hundredths / 100.0F));
	}

	/** The router of a random state, whose noises are made, rewritten to work on the cube in world coordinates. */
	public static NoiseRouter rewriteRouter(
		NoiseRouter router, int centerY, int radiusBlocks, int surfaceY, int innerBedrockRadius, int deepslateDepth, int rounding, int land,
		PositionalRandomFactory random
	) {
		return router.mapAll(cubeRule(centerY, radiusBlocks, radiusBlocks, surfaceY, innerBedrockRadius, deepslateDepth, rounding, land, false, false, random));
	}

	/**
	 * Rewrites a density function to work on the cube in world coordinates, as the visitor of {@link DensityFunction#mapAll},
	 * which visits the children of a node before the node. 2D noise, such as the climate, is read on the surface of the
	 * cube at {@code surfaceNoiseRadius}. With {@code squareFloor}, gradients that end below {@link #SQUARE_FLOOR_TOP}
	 * measure height from the unrounded cube. {@code random} is the random factory of the random state.
	 */
	public static DensityFunction.Visitor cubeRule(
		int centerY, int radiusBlocks, int surfaceNoiseRadius, int surfaceY, int innerBedrockRadius, int deepslateDepth, int rounding,
		int land, boolean squareFloor, boolean hollow, PositionalRandomFactory random
	) {
		NormalNoise patches = NormalNoise.create(random.fromHashOf(CORE_PATCHES), new NormalNoise.NoiseParameters(PATCH_OCTAVE, 1.0, 1.0, 1.0));
		return fn -> {
			if (fn instanceof DensityFunctions.HolderHolder holder) {
				return holder.function().value();
			}

			// Vanilla reads these caches once per column at Y 0. On the cube a storage column crosses many points of the
			// climate map and many heights, so the caches go and the 3D cube functions under them see the real Y.
			if (fn instanceof DensityFunctions.MarkerOrMarked marker && (isType(fn, FLAT_CACHE) || isType(fn, CACHE_2D))) {
				return marker.wrapped();
			}

			if (fn.getClass().getName().equals(TECTONIC_NOISE)) {
				return tectonicNoise(fn, centerY, surfaceNoiseRadius, rounding, land);
			}

			if (fn instanceof DensityNoiseAccessor noise && noise.cubism$yScale() == 0.0) {
				return surfaceNoise(
					noise.cubism$noise(), noise.cubism$xzScale(), DensityFunctions.zero(), DensityFunctions.zero(), DensityFunctions.zero(),
					centerY, surfaceNoiseRadius, rounding, land
				);
			}

			if (fn instanceof ShiftedNoiseAccessor noise) {
				return noise.cubism$yScale() == 0.0
					? surfaceNoise(
						noise.cubism$noise(), noise.cubism$xzScale(), noise.cubism$shiftX(), noise.cubism$shiftY(), noise.cubism$shiftZ(),
						centerY, surfaceNoiseRadius, rounding, land
					)
					: new ShiftedNoiseFunction(
						noise.cubism$noise(), noise.cubism$xzScale(), noise.cubism$yScale(), noise.cubism$shiftX(), noise.cubism$shiftY(), noise.cubism$shiftZ()
					);
			}

			if (fn instanceof ShiftBAccessor shift) {
				return new CubeShiftNoiseFunction(shift.cubism$offsetNoise(), ShiftAxis.Z, centerY, surfaceNoiseRadius, rounding);
			}
			if (fn instanceof ShiftAAccessor shift) {
				return new CubeShiftNoiseFunction(shift.cubism$offsetNoise(), ShiftAxis.X, centerY, surfaceNoiseRadius, rounding);
			}
			if (fn instanceof ShiftAccessor shift) {
				return new CubeShiftNoiseFunction(shift.cubism$offsetNoise(), ShiftAxis.X, centerY, surfaceNoiseRadius, rounding);
			}

			if (fn instanceof WeirdScaledSamplerAccessor weird) {
				DensityFunction.NoiseHolder noise = weird.cubism$noise();
				// The rarity mapper is not visible here. The largest rarity tells the two apart: 2 for the 3D one, 3 for the 2D one.
				return new CubeWeirdFunction(weird.cubism$input(), noise, fn.maxValue() > 2.5 * noise.maxValue(), null);
			}

			if (fn instanceof YClampedGradientAccessor gradient) {
				return new CubeRadialGradientFunction(
					gradient.cubism$fromY(),
					gradient.cubism$toY(),
					(float) gradient.cubism$fromValue(),
					(float) gradient.cubism$toValue(),
					centerY,
					radiusBlocks,
					surfaceY,
					innerBedrockRadius,
					deepslateDepth,
					rounding,
					squareFloor && Math.max(gradient.cubism$fromY(), gradient.cubism$toY()) <= SQUARE_FLOOR_TOP,
					hollow
				);
			}

			// The slide over the world bottom, solid + gradient * (density - solid), fades the density to a solid constant.
			// Over a patch it fades to air instead. This node is the product, and the add of the solid sits over it.
			if (fn instanceof Ap2Accessor product && isType(fn, MUL) && product.cubism$argument1() instanceof CubeRadialGradientFunction slide
				&& slide.fromCoordinate() == -64 && slide.toCoordinate() == -40
				&& product.cubism$argument2() instanceof MulOrAddAccessor offset && isType(product.cubism$argument2(), ADD)) {
				float solid = (float) -offset.cubism$argument();
				DensityFunction floor = new CubeCoreFloorFunction(solid, centerY, innerBedrockRadius + CoreCavern.BEDROCK_TOP, patches);
				return new LerpFunction(slide, DensityFunctions.add(floor, DensityFunctions.constant(-solid)), product.cubism$argument2());
			}

			return fn;
		};
	}

	private static final ResourceLocation CORE_PATCHES = ResourceLocation.fromNamespaceAndPath("cubism", "core_patches");
	private static final MapCodec<? extends DensityFunction> FLAT_CACHE = vanillaType("flat_cache");
	private static final MapCodec<? extends DensityFunction> CACHE_2D = vanillaType("cache_2d");
	private static final MapCodec<? extends DensityFunction> CONSTANT = vanillaType("constant");
	private static final MapCodec<? extends DensityFunction> ADD = vanillaType("add");
	private static final MapCodec<? extends DensityFunction> MUL = vanillaType("mul");
	static final MapCodec<? extends DensityFunction> END_ISLANDS = vanillaType("end_islands");

	private static MapCodec<? extends DensityFunction> vanillaType(String name) {
		return BuiltInRegistries.DENSITY_FUNCTION_TYPE.get(ResourceLocation.withDefaultNamespace(name));
	}

	/** The type of a vanilla function whose class is not visible here, such as a marker or an add. */
	static boolean isType(DensityFunction fn, MapCodec<? extends DensityFunction> type) {
		return fn.codec().codec() == type;
	}

	static boolean isConstant(DensityFunction fn) {
		return isType(fn, CONSTANT);
	}

	/** These functions are made only by the rewrite and are never written to disk. */
	static <T extends DensityFunction> KeyDispatchDataCodec<T> unitCodec(T fn) {
		return KeyDispatchDataCodec.of(MapCodec.unit(fn));
	}

	/**
	 * The 2D noise of Tectonic: {@code noise(x * scale + shiftX, 0, z * scale + shiftZ) * multiplier + offset}. It is
	 * not a vanilla noise, so the cube rule did not read it on the cube surface. Each face read it at its own storage
	 * X and Z, the faces did not meet, and on the side faces it ran in stripes.
	 */
	private static final String TECTONIC_NOISE = "dev.worldgen.tectonic.worldgen.densityfunction.ConfigNoise";

	/** The cube surface noise that does what a Tectonic noise does. Its shifts are already rewritten. */
	private static DensityFunction tectonicNoise(DensityFunction fn, int centerY, int surfaceNoiseRadius, int rounding, int land) {
		try {
			Map<String, Object> parts = new HashMap<>();
			for (RecordComponent component : fn.getClass().getRecordComponents()) {
				parts.put(component.getName(), component.getAccessor().invoke(fn));
			}
			DensityFunction noise = surfaceNoise(
				(DensityFunction.NoiseHolder) parts.get("noise"), ((Number) parts.get("scale")).doubleValue(),
				(DensityFunction) parts.get("shiftX"), DensityFunctions.zero(), (DensityFunction) parts.get("shiftZ"),
				centerY, surfaceNoiseRadius, rounding, land
			);
			return DensityFunctions.add(
				DensityFunctions.mul(noise, DensityFunctions.constant(((Number) parts.get("multiplier")).doubleValue())),
				DensityFunctions.constant(((Number) parts.get("offset")).doubleValue())
			);
		} catch (ReflectiveOperationException | ClassCastException | NullPointerException e) {
			throw new IllegalStateException("Unknown shape of the Tectonic noise " + fn, e);
		}
	}

	/** The function under any markers, such as caches and interpolation. */
	static DensityFunction unwrapMarkers(DensityFunction fn) {
		DensityFunction f = fn;
		while (f instanceof DensityFunctions.MarkerOrMarked marker) {
			f = marker.wrapped();
		}
		return f;
	}

	/**
	 * A 2D noise read on the cube surface. Vanilla shifts a 2D noise along X and Z only. A shift noise along X with a
	 * constant Y shift gets a Y shift from the same noise, because a side face spans the cube Y axis.
	 */
	private static DensityFunction surfaceNoise(
		DensityFunction.NoiseHolder noise, double scale, DensityFunction shiftX, DensityFunction shiftY, DensityFunction shiftZ,
		int centerY, int surfaceNoiseRadius, int rounding, int land
	) {
		DensityFunction y = unwrapMarkers(shiftX) instanceof CubeShiftNoiseFunction shift && isConstant(unwrapMarkers(shiftY))
			? new CubeShiftNoiseFunction(shift.offsetNoise(), ShiftAxis.Y, centerY, surfaceNoiseRadius, rounding)
			: shiftY;
		return new CubeSurfaceNoiseFunction(
			noise, scale, shiftX, y, shiftZ, centerY, surfaceNoiseRadius, rounding, land, surfaceOnly(shiftX) && surfaceOnly(y) && surfaceOnly(shiftZ)
		);
	}

	/** The height above the square cube along the axis of the face, which is the height in storage. */
	private static double squareCubeDistance(int x, int y, int z, int r) {
		return Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) - r;
	}

	/**
	 * The highest vanilla Y of the floor gradient of the Nether. The rounded cube lies outside the square one, so on a
	 * rounded floor the ground near an edge sinks under storage Y 0, and lava floods the bedrock there. A square floor
	 * keeps the ground at the bedrock, and the roof still bends over each edge.
	 */
	private static final int SQUARE_FLOOR_TOP = 64;

	public enum ShiftAxis {
		X, Y, Z
	}

	public record CubeSurfaceNoiseFunction(
		DensityFunction.NoiseHolder noise,
		double scale,
		DensityFunction shiftX,
		DensityFunction shiftY,
		DensityFunction shiftZ,
		int centerY,
		int radiusBlocks,
		int rounding,
		int land,
		/** True when the shifts also depend only on the surface point, so that the whole value does. */
		boolean surfaceShifts,
		ThreadLocal<SurfaceCache> cache
	) implements DensityFunction {
		public CubeSurfaceNoiseFunction(
			DensityFunction.NoiseHolder noise, double scale, DensityFunction shiftX, DensityFunction shiftY, DensityFunction shiftZ,
			int centerY, int radiusBlocks, int rounding, int land, boolean surfaceShifts
		) {
			this(noise, scale, shiftX, shiftY, shiftZ, centerY, radiusBlocks, rounding, land, surfaceShifts, ThreadLocal.withInitial(SurfaceCache::new));
		}

		private boolean continentalness() {
			return this.noise.noiseData().is(Noises.CONTINENTALNESS) || this.noise.noiseData().is(Noises.CONTINENTALNESS_LARGE);
		}

		@Override
		public double compute(FunctionContext context) {
			double[] surface = new double[3];
			CubePlanetMath.roundedCubeSurfacePoint(context.blockX(), context.blockY() - this.centerY, context.blockZ(), this.radiusBlocks, this.rounding, surface);
			return this.surfaceShifts ? this.cache.get().get(context, surface, this::value) : this.value(context, surface);
		}

		private float value(FunctionContext context, double[] surface) {
			double nx = surface[0] * this.scale + this.shiftX.compute(context);
			double ny = surface[1] * this.scale + this.shiftY.compute(context);
			double nz = surface[2] * this.scale + this.shiftZ.compute(context);
			float value = (float) this.noise.getValue(nx, ny, nz);
			return this.continentalness() ? CubeDensityFunctions.land(value, this.land) + edgeLandBias(surface, this.radiusBlocks, this.rounding) : value;
		}

		@Override
		public void fillArray(double[] values, ContextProvider provider) {
			provider.fillAllDirectly(values, this);
		}

		@Override
		public DensityFunction mapAll(Visitor visitor) {
			return visitor.apply(new CubeSurfaceNoiseFunction(
				visitor.visitNoise(this.noise), this.scale, this.shiftX.mapAll(visitor), this.shiftY.mapAll(visitor), this.shiftZ.mapAll(visitor),
				this.centerY, this.radiusBlocks, this.rounding, this.land, this.surfaceShifts, this.cache
			));
		}

		/** The land setting moves continentalness past the range of its noise. */
		private double reach() {
			double range = this.noise.maxValue();
			return this.continentalness() && this.land != 0 ? Math.max(range, range * END_VARIATION - ALL_SEA_CENTER) : range;
		}

		@Override
		public double minValue() {
			return -this.reach();
		}

		@Override
		public double maxValue() {
			return this.reach() + EDGE_LAND_BIAS;
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return unitCodec(this);
		}
	}

	/** A shift that is a cube shift noise or a constant, under any caches, depends only on the surface point. */
	private static boolean surfaceOnly(DensityFunction fn) {
		DensityFunction f = unwrapMarkers(fn);
		return f instanceof CubeShiftNoiseFunction || isConstant(f);
	}

	private interface SurfaceValue {
		float get(DensityFunction.FunctionContext context, double[] surface);
	}

	/**
	 * Values of one function by surface point, for one thread. A face column has one surface point outside the rounding
	 * of an edge, and vanilla reads its 2D noise once per column. Sampled per position, as for each 4-block section
	 * of the biomes, these noises took a quarter of the generation time. Each slot keeps the last point that hashed to it.
	 */
	static final class SurfaceCache {
		private static final int SLOTS = 2048;
		/** Surface points closer than this share a value. Along a face column they differ only by rounding errors. */
		private static final double SAME_POINT = 1.0e-6;
		private final double[] points = new double[SLOTS * 3];
		private final float[] values = new float[SLOTS];

		SurfaceCache() {
			Arrays.fill(this.points, Double.NaN);
		}

		float get(DensityFunction.FunctionContext context, double[] surface, SurfaceValue value) {
			long hash = Math.round(surface[0] * 4.0) * 0x9E3779B97F4A7C15L
				^ Math.round(surface[1] * 4.0) * 0xC2B2AE3D27D4EB4FL
				^ Math.round(surface[2] * 4.0) * 0x165667B19E3779F9L;
			int slot = (int) (hash >>> 40) & (SLOTS - 1);
			int at = slot * 3;
			if (Math.abs(this.points[at] - surface[0]) < SAME_POINT && Math.abs(this.points[at + 1] - surface[1]) < SAME_POINT
				&& Math.abs(this.points[at + 2] - surface[2]) < SAME_POINT) {
				return this.values[slot];
			}
			float result = value.get(context, surface);
			this.points[at] = surface[0];
			this.points[at + 1] = surface[1];
			this.points[at + 2] = surface[2];
			this.values[slot] = result;
			return result;
		}
	}

	/** Continentalness under -0.19 is sea, and over -0.11 is land. */
	private static final float ALL_SEA_CENTER = -0.62F;
	private static final float ALL_SEA_TOP = -0.22F;
	private static final float ALL_LAND_CENTER = 0.5F;
	private static final float ALL_LAND_BOTTOM = 0.05F;
	/** How much of the variation of the noise stays at the ends of the setting, so that the floor and the hills are not flat. */
	private static final float END_VARIATION = 0.4F;

	/**
	 * Continentalness for the land setting, from -100 to 100. At an end every value is sea or land, with some of the
	 * variation of the noise, which also keeps deep and shallow sea. Between, the noise moves toward that end by the
	 * share of the setting, so that only the most inland ground stays land on a mostly sea cube.
	 */
	public static float land(float value, int land) {
		if (land == 0) {
			return value;
		}
		float end = land < 0
			? Math.min(ALL_SEA_TOP, value * END_VARIATION + ALL_SEA_CENTER)
			: Math.max(ALL_LAND_BOTTOM, value * END_VARIATION + ALL_LAND_CENTER);
		return Mth.lerp(Math.abs(land) / 100.0F, value, end);
	}

	/**
	 * How far continentalness rises at an edge. Inland starts near 0.03 and oceans are under -0.19. Off for now, so
	 * that the seed alone decides the terrain. A setting for edge gravity can bring it back.
	 */
	private static final float EDGE_LAND_BIAS = 0.0f;
	/** How far the edge bias reaches into a face beyond the rounded shoulder, in blocks. */
	private static final int EDGE_LAND_WIDTH = 48;

	/**
	 * Raises continentalness near the cube edges. The ground of the rounded shoulder sinks below the face plane, and
	 * a sea there coats the slope as a thin sheet that bends over the edge. With the bias, shoulders are land, and
	 * the sea gathers toward the face centers, a mild version of the bowl that real cube gravity would make.
	 */
	private static float edgeLandBias(double[] surface, double r, int rounding) {
		double ax = Math.abs(surface[0]);
		double ay = Math.abs(surface[1]);
		double az = Math.abs(surface[2]);
		// The distance to the nearest edge, along the face: the largest coordinate is the face axis, the next is the edge.
		double second = Math.max(Math.min(ax, ay), Math.min(Math.max(ax, ay), az));
		double width = rounding + EDGE_LAND_WIDTH;
		double t = Mth.clamp(1.0 - (r - second) / width, 0.0, 1.0);
		return (float) (EDGE_LAND_BIAS * t * t * (3.0 - 2.0 * t));
	}

	public record CubeShiftNoiseFunction(
		DensityFunction.NoiseHolder offsetNoise,
		ShiftAxis axis,
		int centerY,
		int radiusBlocks,
		int rounding,
		ThreadLocal<SurfaceCache> cache
	) implements DensityFunction {
		public CubeShiftNoiseFunction(DensityFunction.NoiseHolder offsetNoise, ShiftAxis axis, int centerY, int radiusBlocks, int rounding) {
			this(offsetNoise, axis, centerY, radiusBlocks, rounding, ThreadLocal.withInitial(SurfaceCache::new));
		}

		@Override
		public double compute(FunctionContext context) {
			double[] surface = new double[3];
			CubePlanetMath.roundedCubeSurfacePoint(context.blockX(), context.blockY() - this.centerY, context.blockZ(), this.radiusBlocks, this.rounding, surface);
			return this.cache.get().get(context, surface, (c, s) -> this.value(s));
		}

		private float value(double[] surface) {
			double sx = surface[0] * 0.25;
			double sy = surface[1] * 0.25;
			double sz = surface[2] * 0.25;

			double raw = switch (this.axis) {
				case X -> this.offsetNoise.getValue(sx, sy, sz);
				case Y -> this.offsetNoise.getValue(sy, sz, sx);
				case Z -> this.offsetNoise.getValue(sz, sx, sy);
			};
			return (float) (raw * 4.0);
		}

		@Override
		public void fillArray(double[] values, ContextProvider provider) {
			provider.fillAllDirectly(values, this);
		}

		@Override
		public DensityFunction mapAll(Visitor visitor) {
			return visitor.apply(new CubeShiftNoiseFunction(
				visitor.visitNoise(this.offsetNoise), this.axis, this.centerY, this.radiusBlocks, this.rounding, this.cache
			));
		}

		@Override
		public double minValue() {
			return -this.maxValue();
		}

		@Override
		public double maxValue() {
			return this.offsetNoise.maxValue() * 4.0;
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return unitCodec(this);
		}
	}

	/** A 3D noise with shifts, as vanilla reads it. Vanilla has no such noise, but mods can. */
	public record ShiftedNoiseFunction(
		DensityFunction.NoiseHolder noise, double xzScale, double yScale, DensityFunction shiftX, DensityFunction shiftY, DensityFunction shiftZ
	) implements DensityFunction {
		@Override
		public double compute(FunctionContext context) {
			double x = context.blockX() * this.xzScale + this.shiftX.compute(context);
			double y = context.blockY() * this.yScale + this.shiftY.compute(context);
			double z = context.blockZ() * this.xzScale + this.shiftZ.compute(context);
			return this.noise.getValue(x, y, z);
		}

		@Override
		public void fillArray(double[] values, ContextProvider provider) {
			provider.fillAllDirectly(values, this);
		}

		@Override
		public DensityFunction mapAll(Visitor visitor) {
			return visitor.apply(new ShiftedNoiseFunction(
				visitor.visitNoise(this.noise), this.xzScale, this.yScale, this.shiftX.mapAll(visitor), this.shiftY.mapAll(visitor), this.shiftZ.mapAll(visitor)
			));
		}

		@Override
		public double minValue() {
			return -this.maxValue();
		}

		@Override
		public double maxValue() {
			return this.noise.maxValue();
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return unitCodec(this);
		}
	}

	/**
	 * The noise of the spaghetti caves, read at a scale that its input picks. The input is a stretched noise, which in a
	 * seam level reads the frame of each face. With a layout, the input reads the storage position and the noise reads
	 * the cube position, so that the caves continue across a diagonal.
	 */
	public record CubeWeirdFunction(DensityFunction input, DensityFunction.NoiseHolder noise, boolean spaghetti2d, @Nullable SeamLayout layout)
		implements DensityFunction {
		@Override
		public double compute(FunctionContext context) {
			double input = this.input.compute(context);
			double rarity = this.spaghetti2d ? rarity2d(input) : rarity3d(input);
			int x = context.blockX();
			int y = context.blockY();
			int z = context.blockZ();
			if (this.layout != null) {
				int[] cube = new int[3];
				this.layout.toCube(this.layout.faceIndexAt(x), x, y, z, cube);
				x = cube[0];
				y = cube[1];
				z = cube[2];
			}
			return rarity * Math.abs(this.noise.getValue(x / rarity, y / rarity, z / rarity));
		}

		/** The rarity of the vanilla 3D spaghetti caves. */
		private static double rarity3d(double value) {
			return value < -0.5 ? 0.75 : value < 0.0 ? 1.0 : value < 0.5 ? 1.5 : 2.0;
		}

		/** The rarity of the vanilla 2D spaghetti caves. */
		private static double rarity2d(double value) {
			return value < -0.75 ? 0.5 : value < -0.5 ? 0.75 : value < 0.5 ? 1.0 : value < 0.75 ? 2.0 : 3.0;
		}

		@Override
		public void fillArray(double[] values, ContextProvider provider) {
			provider.fillAllDirectly(values, this);
		}

		@Override
		public DensityFunction mapAll(Visitor visitor) {
			return visitor.apply(new CubeWeirdFunction(this.input.mapAll(visitor), visitor.visitNoise(this.noise), this.spaghetti2d, this.layout));
		}

		@Override
		public double minValue() {
			return 0.0;
		}

		@Override
		public double maxValue() {
			return (this.spaghetti2d ? 3.0 : 2.0) * this.noise.maxValue();
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return unitCodec(this);
		}
	}

	/** {@code first + alpha * (second - first)}, for an alpha from 0 to 1. */
	public record LerpFunction(DensityFunction alpha, DensityFunction first, DensityFunction second) implements DensityFunction {
		@Override
		public double compute(FunctionContext context) {
			double alpha = this.alpha.compute(context);
			double first = this.first.compute(context);
			return first + alpha * (this.second.compute(context) - first);
		}

		@Override
		public void fillArray(double[] values, ContextProvider provider) {
			this.alpha.fillArray(values, provider);
			double[] first = new double[values.length];
			double[] second = new double[values.length];
			this.first.fillArray(first, provider);
			this.second.fillArray(second, provider);
			for (int i = 0; i < values.length; i++) {
				values[i] = first[i] + values[i] * (second[i] - first[i]);
			}
		}

		@Override
		public DensityFunction mapAll(Visitor visitor) {
			return visitor.apply(new LerpFunction(this.alpha.mapAll(visitor), this.first.mapAll(visitor), this.second.mapAll(visitor)));
		}

		@Override
		public double minValue() {
			return Math.min(this.first.minValue(), this.second.minValue());
		}

		@Override
		public double maxValue() {
			return Math.max(this.first.maxValue(), this.second.maxValue());
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return unitCodec(this);
		}
	}

	/** Where this noise is above {@link #PATCH_THRESHOLD}, the bottom slide fades to air, and the bedrock cube is open to the caves. */
	private static final double PATCH_THRESHOLD = 0.22;
	private static final double PATCH_FADE = 0.1;
	private static final int PATCH_OCTAVE = -7;
	/** A bedrock face narrower than this gets finer patches, so that a small cube has some of each. */
	private static final double PATCH_MIN_FACE_WIDTH = 256.0;
	/** The density that the slide fades to in a patch. Positive is solid. */
	private static final float PATCH_DENSITY = -0.4f;

	/**
	 * The density that the bottom slide fades to. It is the solid constant of vanilla, and in the patches of a noise it
	 * is {@link #PATCH_DENSITY}. The noise is read at the point of the bedrock cube under the position, in cube coordinates,
	 * so it is the same on every face, whole across a diagonal, and does not change with the height.
	 */
	public record CubeCoreFloorFunction(float solid, int centerY, int bedrockHalf, NormalNoise noise) implements DensityFunction.SimpleFunction {
		@Override
		public double compute(FunctionContext context) {
			int x = context.blockX();
			int dy = context.blockY() - this.centerY;
			int z = context.blockZ();
			double half = this.bedrockHalf;
			double scale = Math.max(1.0, PATCH_MIN_FACE_WIDTH / (2.0 * half));
			double k = scale * half / Math.max(1, Math.max(Math.abs(x), Math.max(Math.abs(dy), Math.abs(z))));
			float patch = Mth.clamp((float) ((this.noise.getValue(x * k, dy * k, z * k) - PATCH_THRESHOLD) / PATCH_FADE), 0.0f, 1.0f);
			return this.solid + patch * (PATCH_DENSITY - this.solid);
		}

		@Override
		public double minValue() {
			return Math.min(PATCH_DENSITY, this.solid);
		}

		@Override
		public double maxValue() {
			return Math.max(PATCH_DENSITY, this.solid);
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return unitCodec(this);
		}
	}

	public record CubeRadialGradientFunction(
		int fromCoordinate,
		int toCoordinate,
		float fromValue,
		float toValue,
		int centerY,
		int radiusBlocks,
		int surfaceY,
		int innerBedrockRadius,
		int deepslateDepth,
		int rounding,
		boolean squareFloor,
		/** True on the walls of a hollow cube, whose ground lies outward of the wall and whose up points to the center. */
		boolean hollow
	) implements DensityFunction.SimpleFunction {
		@Override
		public double compute(FunctionContext context) {
			int x = context.blockX();
			int y = context.blockY();
			int z = context.blockZ();
			int r = this.radiusBlocks;
			int core = r - this.innerBedrockRadius;
			float height = (float) (this.squareFloor
				? squareCubeDistance(x, y - this.centerY, z, r)
				: CubePlanetMath.roundedCubeDistance(x, y - this.centerY, z, r, this.rounding));
			// On a wall of a hollow cube, the vanilla height goes up toward the center, one for one.
			if (this.hollow) {
				float t = Mth.clamp((this.surfaceY - height - this.fromCoordinate) / (float) (this.toCoordinate - this.fromCoordinate), 0.0f, 1.0f);
				return this.fromValue + t * (this.toValue - this.fromValue);
			}
			// The crust down to the inner bedrock takes the 128 vanilla heights below the surface, band by band.
			float vanillaY = height >= 0.0f ? this.surfaceY + height
				: height <= -core ? this.surfaceY - 128.0f
				: this.surfaceY - CubePlanetMath.vanillaDepth(-height, this.deepslateDepth, core);

			float t = Mth.clamp((vanillaY - this.fromCoordinate) / (float) (this.toCoordinate - this.fromCoordinate), 0.0f, 1.0f);
			return this.fromValue + t * (this.toValue - this.fromValue);
		}

		@Override
		public double minValue() {
			return Math.min(this.fromValue, this.toValue);
		}

		@Override
		public double maxValue() {
			return Math.max(this.fromValue, this.toValue);
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return unitCodec(this);
		}
	}
}
