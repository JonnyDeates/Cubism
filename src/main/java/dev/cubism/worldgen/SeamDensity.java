package dev.cubism.worldgen;

import dev.cubism.cube.SeamLayout;
import dev.cubism.mixin.worldgen.DensityNoiseAccessor;

import net.minecraft.core.Direction;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;

/**
 * Makes the density functions of a router work in storage coordinates. The cube rewrite of {@link CubeDensityFunctions}
 * runs first. Then every node that reads coordinates (noises and gradients) gets the storage-to-cube remap of
 * {@link SeamLayout}. All other nodes stay in storage coordinates, so interpolation cells, the top-surface search
 * and structure terrain adaptation work in the upright face frame, the same as in a vanilla world.
 */
public final class SeamDensity {
	private final SeamLayout layout;
	private final DensityFunction.Visitor cubeRule;

	/**
	 * The remap, as the visitor of {@link DensityFunction#mapAll}, which visits the children of a node before the node.
	 * A node that reads coordinates gets them already remapped, so the remap of its children is taken off again.
	 */
	private final DensityFunction.Visitor remapRule = new DensityFunction.Visitor() {
		@Override
		public DensityFunction apply(DensityFunction fn) {
			SeamLayout layout = SeamDensity.this.layout;
			if ((layout.nether && fn instanceof BlendedNoise) || stretchedNoise(fn)) {
				return new FaceBlend(fn, layout);
			}
			if (fn instanceof CubeDensityFunctions.CubeWeirdFunction weird) {
				return new CubeDensityFunctions.CubeWeirdFunction(weird.input(), weird.noise(), weird.spaghetti2d(), layout);
			}
			return readsCoordinates(fn) ? new ToCube(fn.mapAll(UNMAP), layout) : fn;
		}
	};

	/** Takes the remap off a node that is already read in cube coordinates. */
	private static final DensityFunction.Visitor UNMAP = fn -> {
		if (fn instanceof ToCube cube) {
			return cube.input();
		}
		if (fn instanceof FaceBlend blend) {
			return blend.input();
		}
		if (fn instanceof CubeDensityFunctions.CubeWeirdFunction weird && weird.layout() != null) {
			return new CubeDensityFunctions.CubeWeirdFunction(weird.input(), weird.noise(), weird.spaghetti2d(), null);
		}
		return fn;
	};

	public SeamDensity(SeamLayout layout, PositionalRandomFactory random) {
		this.layout = layout;
		// The floor of the Nether is a cube 128 blocks across at the smallest size, while the climate of vanilla changes
		// over hundreds of blocks: read at the floor, all six faces got one or two biomes. Halfway up the cave, a block of
		// the cube is a block of the climate map, as in vanilla.
		// The walls of the hollow cube read it 32 blocks behind the wall, as far from the center as the middle of the cave of
		// the cube Nether of the same size, so both get the same spread of biomes.
		int surfaceNoiseRadius = layout.nether ? (layout.hollow ? layout.radius + 32 : layout.radius + layout.openHeight / 2) : layout.radius;
		this.cubeRule = CubeDensityFunctions.cubeRule(
			layout.centerY, layout.radius, surfaceNoiseRadius, layout.surfaceY, layout.innerBedrockRadius, layout.deepslateDepth, layout.edgeRounding(),
			layout.land(), layout.nether && !layout.hollow, layout.hollow, random
		);
	}

	public NoiseRouter rewrite(NoiseRouter router) {
		return router.mapAll(this.cubeRule).mapAll(this.remapRule);
	}

	/**
	 * A 3D noise that is stretched along Y, such as the noises of the caves, the aquifers and the ore veins. Read in cube
	 * coordinates, its Y axis is horizontal on the four side faces and upside down on the bottom face, so caves would lie
	 * along the up of the planet and not along the up of the face. It needs the face frame, as {@link FaceBlend} gives it.
	 * A noise with equal scales has no direction, and one with shifts that read the position is not remapped by this rule.
	 */
	private static boolean stretchedNoise(DensityFunction fn) {
		if (fn instanceof DensityNoiseAccessor noise) {
			return noise.cubism$yScale() != 0.0 && noise.cubism$yScale() != noise.cubism$xzScale();
		}
		return fn instanceof CubeDensityFunctions.ShiftedNoiseFunction noise
			&& noise.yScale() != 0.0
			&& noise.yScale() != noise.xzScale()
			&& CubeDensityFunctions.isConstant(noise.shiftX())
			&& CubeDensityFunctions.isConstant(noise.shiftY())
			&& CubeDensityFunctions.isConstant(noise.shiftZ());
	}

	/** Nodes that sample their position directly. Their children get the same, already remapped, position. */
	private static boolean readsCoordinates(DensityFunction fn) {
		return fn instanceof DensityNoiseAccessor
			|| fn instanceof CubeDensityFunctions.ShiftedNoiseFunction
			|| fn instanceof BlendedNoise
			|| CubeDensityFunctions.isType(fn, CubeDensityFunctions.END_ISLANDS)
			|| fn instanceof CubeDensityFunctions.CubeSurfaceNoiseFunction
			|| fn instanceof CubeDensityFunctions.CubeShiftNoiseFunction
			|| fn instanceof CubeDensityFunctions.CubeRadialGradientFunction
			|| fn instanceof CubeDensityFunctions.CubeCoreFloorFunction;
	}

	record ToCube(DensityFunction input, SeamLayout layout) implements DensityFunction {
		@Override
		public double compute(FunctionContext context) {
			int[] cube = new int[3];
			this.layout.toCube(this.layout.faceIndexAt(context.blockX()), context.blockX(), context.blockY(), context.blockZ(), cube);
			return this.input.compute(new SinglePointContext(cube[0], cube[1], cube[2]));
		}

		@Override
		public void fillArray(double[] values, ContextProvider provider) {
			provider.fillAllDirectly(values, this);
		}

		@Override
		public DensityFunction mapAll(Visitor visitor) {
			return visitor.apply(new ToCube(this.input.mapAll(visitor), this.layout));
		}

		@Override
		public double minValue() {
			return this.input.minValue();
		}

		@Override
		public double maxValue() {
			return this.input.maxValue();
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return CubeDensityFunctions.unitCodec(this);
		}
	}

	/**
	 * A stretched 3D noise, read in the storage frame of each face,
	 * where its vertical axis is the up of the face. In cube coordinates, the noise is stretched along the cube Y axis, which is horizontal on four faces. Within
	 * {@link #BLEND} of a diagonal, the noise of the faces on both sides is mixed, so terrain goes on across the edge.
	 */
	record FaceBlend(DensityFunction input, SeamLayout layout) implements DensityFunction {
		/** The blend ends where one axis of the cube position is this much larger than the next. */
		static final int BLEND = 16;

		@Override
		public double compute(FunctionContext context) {
			int x = context.blockX();
			int face = this.layout.faceIndexAt(x);
			int across = Math.max(Math.abs(x - this.layout.offsetX(face)), Math.abs(context.blockZ()));
			// A position of one face that is out of reach of every diagonal reads the noise of its face only.
			if (this.layout.wedgeHeight(context.blockY()) - across >= BLEND) {
				return this.input.compute(context);
			}
			int[] cube = new int[3];
			this.layout.toCube(face, x, context.blockY(), context.blockZ(), cube);
			int[] relative = {cube[0], cube[1] - this.layout.centerY, cube[2]};
			int largest = Math.max(Math.abs(relative[0]), Math.max(Math.abs(relative[1]), Math.abs(relative[2])));
			int[] storage = new int[3];
			double sum = 0.0;
			int weights = 0;
			for (int axis = 0; axis < 3; axis++) {
				int weight = BLEND - (largest - Math.abs(relative[axis]));
				if (weight <= 0) {
					continue;
				}
				Direction side = Direction.fromAxisAndDirection(
					Direction.Axis.VALUES[axis], relative[axis] >= 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE
				);
				this.layout.toStorage(SeamLayout.indexOf(side), cube[0], cube[1], cube[2], storage);
				sum += weight * this.input.compute(new SinglePointContext(storage[0], storage[1], storage[2]));
				weights += weight;
			}
			return sum / weights;
		}

		@Override
		public void fillArray(double[] values, ContextProvider provider) {
			provider.fillAllDirectly(values, this);
		}

		@Override
		public DensityFunction mapAll(Visitor visitor) {
			return visitor.apply(new FaceBlend(this.input.mapAll(visitor), this.layout));
		}

		@Override
		public double minValue() {
			return this.input.minValue();
		}

		@Override
		public double maxValue() {
			return this.input.maxValue();
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return CubeDensityFunctions.unitCodec(this);
		}
	}
}
