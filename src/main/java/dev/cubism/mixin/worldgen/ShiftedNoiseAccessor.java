package dev.cubism.mixin.worldgen;

import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$ShiftedNoise")
public interface ShiftedNoiseAccessor {
	@Accessor("shiftX")
	DensityFunction cubism$shiftX();

	@Accessor("shiftY")
	DensityFunction cubism$shiftY();

	@Accessor("shiftZ")
	DensityFunction cubism$shiftZ();

	@Accessor("xzScale")
	double cubism$xzScale();

	@Accessor("yScale")
	double cubism$yScale();

	@Accessor("noise")
	DensityFunction.NoiseHolder cubism$noise();
}
