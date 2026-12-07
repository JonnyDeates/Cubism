package dev.cubism.mixin.worldgen;

import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.worldgen.SeamNoiseChunk;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * The first filler of the block state rule asks the aquifer for the block of a position with the terrain density. Its
 * lambda cannot be targeted, so the filler is replaced by one that goes through the substance of the generator.
 */
@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin implements SeamNoiseChunk {
	@Shadow @Final private Aquifer aquifer;

	@Unique private @Nullable Substance cubism$substance;

	@Override
	public void cubism$setSubstance(Substance substance) {
		this.cubism$substance = substance;
	}

	@ModifyArg(
		method = "<init>",
		at = @At(
			value = "INVOKE",
			target = "Lcom/google/common/collect/ImmutableList$Builder;add(Ljava/lang/Object;)Lcom/google/common/collect/ImmutableList$Builder;",
			ordinal = 0,
			remap = false
		)
	)
	private Object cubism$seamSubstance(Object vanilla, @Local DensityFunction density) {
		NoiseChunk.BlockStateFiller filler = (NoiseChunk.BlockStateFiller) vanilla;
		return (NoiseChunk.BlockStateFiller) context -> {
			Substance substance = this.cubism$substance;
			return substance == null ? filler.calculate(context) : substance.compute(this.aquifer, context, density.compute(context));
		};
	}
}
