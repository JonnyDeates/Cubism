package dev.cubism.mixin.worldgen;

import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** An add, mul, min or max of two functions. Its {@code codec()} tells which. */
@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$Ap2")
public interface Ap2Accessor {
	@Accessor("argument1")
	DensityFunction cubism$argument1();

	@Accessor("argument2")
	DensityFunction cubism$argument2();
}
