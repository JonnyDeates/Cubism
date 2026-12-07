package dev.cubism.worldgen;

import dev.cubism.cube.SeamLayout;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;

/** Added to {@link net.minecraft.world.level.levelgen.RandomState} so that its router works in seam storage. */
public interface SeamRandomState {
	void cubism$enableSeams(SeamLayout layout);

	/**
	 * On a flat cube, gives {@code finalDensity}, the terrain density of the router, the flat ground of the cube, so that
	 * heights, spawn and structures find the ground that the flat blocks fill.
	 */
	void cubism$enableFlat();

	/** Replaces the router, and the climate sampler that reads it. */
	void cubism$setRouter(NoiseRouter router);

	/** The random factory that the noises of the router come from. */
	PositionalRandomFactory cubism$random();

	/**
	 * Sets up a random state and biome source for a cube: climate shift, seams, flat ground and climate rules. Set the edge rounding first. The world
	 * and the structure check of the Customize screen both use it, so that they place the same structures.
	 */
	static void setUp(RandomState random, CubeSettings settings, SeamLayout layout, NoiseGeneratorSettings noise, BiomeSource biomes) {
		SeamRandomState seams = (SeamRandomState) (Object) random;
		// The shift goes in before the seam rewrite, which then moves it onto the cube with the rest of the climate.
		if (settings.shiftsClimate()) {
			seams.cubism$setRouter(CubeDensityFunctions.withClimateShift(random.router(), settings.temperature(), settings.humidity()));
		}
		seams.cubism$enableSeams(layout);
		if (layout.flat() != null) {
			seams.cubism$enableFlat();
		}
		if (biomes instanceof CubeClimate.Source source) {
			source.cubism$setClimate(CubeClimate.of(settings, source.cubism$parameters(), layout));
		}
	}
}
