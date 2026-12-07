package dev.cubism.worldgen;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.jetbrains.annotations.Nullable;

/**
 * Added to {@link net.minecraft.world.level.levelgen.NoiseChunk}. The noise chunk asks its aquifer for the block of
 * each position, with the terrain density there. A seam generator gives the chunk its own rule for that block.
 */
public interface SeamNoiseChunk {
	void cubism$setSubstance(Substance substance);

	@FunctionalInterface
	interface Substance {
		/** The block for a position, or null for the default block, as {@link Aquifer#computeSubstance} gives it. */
		@Nullable BlockState compute(Aquifer aquifer, DensityFunction.FunctionContext context, double density);
	}
}
