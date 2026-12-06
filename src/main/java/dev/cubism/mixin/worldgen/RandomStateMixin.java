package dev.cubism.mixin.worldgen;

import dev.cubism.worldgen.FlatDensitySampler;
import dev.cubism.worldgen.SeamDensity;
import dev.cubism.cube.SeamLayout;
import dev.cubism.worldgen.SeamRandomState;
import net.fabricmc.fabric.impl.biome.MultiNoiseSamplerHooks;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Every density function of a level comes from the router of its {@link RandomState}: terrain, aquifers, ore veins,
 * the preliminary surface of the surface rules, and the climate of the biomes. In a seam level, the router is replaced
 * by its seam version.
 */
@Mixin(RandomState.class)
public abstract class RandomStateMixin implements SeamRandomState {
	@Shadow @Final @Mutable private NoiseRouter router;
	@Shadow @Final @Mutable private Climate.Sampler sampler;
	@Shadow @Final PositionalRandomFactory random;

	@Unique private @Nullable SeamLayout seamLayout;
	/** The router before the seam rewrite, so that a second layout rewrites the vanilla router and not the first rewrite. */
	@Unique private @Nullable NoiseRouter unseamedRouter;

	@Override
	public void cubism$enableSeams(SeamLayout layout) {
		if (this.unseamedRouter == null) {
			this.unseamedRouter = this.router;
		}
		this.seamLayout = layout;
		this.cubism$setRouter(new SeamDensity(layout, this.random).rewrite(this.unseamedRouter));
	}

	@Override
	public void cubism$enableFlat() {
		NoiseRouter r = this.router;
		this.cubism$setRouter(new NoiseRouter(
			r.barrierNoise(), r.fluidLevelFloodednessNoise(), r.fluidLevelSpreadNoise(), r.lavaNoise(), r.temperature(), r.vegetation(), r.continents(),
			r.erosion(), r.depth(), r.ridges(), r.initialDensityWithoutJaggedness(), new FlatDensitySampler(this.seamLayout), r.veinToggle(),
			r.veinRidged(), r.veinGap()
		));
	}

	/** The climate sampler reads the router without its markers, as vanilla builds it. */
	@Override
	public void cubism$setRouter(NoiseRouter router) {
		this.router = router;
		DensityFunction.Visitor unwrap = fn -> fn instanceof DensityFunctions.HolderHolder holder ? holder.function().value()
			: fn instanceof DensityFunctions.MarkerOrMarked marker ? marker.wrapped()
			: fn;
		Climate.Sampler old = this.sampler;
		this.sampler = new Climate.Sampler(
			router.temperature().mapAll(unwrap),
			router.vegetation().mapAll(unwrap),
			router.continents().mapAll(unwrap),
			router.erosion().mapAll(unwrap),
			router.depth().mapAll(unwrap),
			router.ridges().mapAll(unwrap),
			old.spawnTarget()
		);
		// The biome API of Fabric sets the seed on the sampler that the constructor builds, and reads it again in NoiseChunk.
		if ((Object) old instanceof MultiNoiseSamplerHooks oldHooks && (Object) this.sampler instanceof MultiNoiseSamplerHooks hooks) {
			hooks.fabric_setSeed(oldHooks.fabric_getSeed());
		}
	}

	@Override
	public PositionalRandomFactory cubism$random() {
		return this.random;
	}
}
