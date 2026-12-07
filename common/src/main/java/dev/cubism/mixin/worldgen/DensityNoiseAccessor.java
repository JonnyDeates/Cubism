package dev.cubism.mixin.worldgen;

import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The cube rewrite of {@link dev.cubism.worldgen.CubeDensityFunctions} reads the parts of the vanilla density functions,
 * whose classes are not visible outside their package. The accessors of this kind also tell the classes apart.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$Noise")
public interface DensityNoiseAccessor {
	@Accessor("noise")
	DensityFunction.NoiseHolder cubism$noise();

	@Accessor("xzScale")
	double cubism$xzScale();

	@Accessor("yScale")
	double cubism$yScale();
}
