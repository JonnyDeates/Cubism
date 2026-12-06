package dev.cubism.mixin.worldgen;

import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$ShiftB")
public interface ShiftBAccessor {
	@Accessor("offsetNoise")
	DensityFunction.NoiseHolder cubism$offsetNoise();
}
