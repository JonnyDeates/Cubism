package dev.cubism.mixin.worldgen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$YClampedGradient")
public interface YClampedGradientAccessor {
	@Accessor("fromY")
	int cubism$fromY();

	@Accessor("toY")
	int cubism$toY();

	@Accessor("fromValue")
	double cubism$fromValue();

	@Accessor("toValue")
	double cubism$toValue();
}
