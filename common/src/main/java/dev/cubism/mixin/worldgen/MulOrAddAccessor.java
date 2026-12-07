package dev.cubism.mixin.worldgen;

import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** An add or a mul of a function and a constant. Its {@code codec()} tells which of the two. */
@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$MulOrAdd")
public interface MulOrAddAccessor {
	@Accessor("input")
	DensityFunction cubism$input();

	@Accessor("argument")
	double cubism$argument();
}
