package dev.cubism.mixin.worldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.Codec;
import dev.cubism.worldgen.structure.FeatureTransaction;
import dev.cubism.core.CoreCavern;
import dev.cubism.cube.SeamLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Each position of a placed feature places its feature whole or not at all. The positions are placed in a lambda, so
 * the placed feature hands it a configured feature whose feature wraps each placement. Saplings place their configured
 * feature directly and are not wrapped, as before.
 */
@Mixin(PlacedFeature.class)
public abstract class FeaturePlacerMixin {
	@WrapOperation(method = "placeWithContext", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Holder;value()Ljava/lang/Object;"))
	private Object cubism$wholeOrNothing(Holder<?> holder, Operation<Object> original, @Local(argsOnly = true) PlacementContext context) {
		ConfiguredFeature<?, ?> configured = (ConfiguredFeature<?, ?>) original.call(holder);
		SeamLayout layout = SeamLayout.of(context.getLevel().getLevel());
		// Snow and ice cover a whole chunk, one block per column: nothing of it can float.
		if (layout == null || configured.feature() instanceof SnowAndFreezeFeature) {
			return configured;
		}
		return cubism$wrapped(configured, layout);
	}

	@Unique
	private static <FC extends FeatureConfiguration, F extends Feature<FC>> ConfiguredFeature<FC, ?> cubism$wrapped(ConfiguredFeature<FC, F> configured, SeamLayout layout) {
		F feature = configured.feature();
		// A flat cube has no features, as vanilla Superflat. Cold biomes still freeze and snow, and the core keeps its cavern.
		boolean none = layout.flat() != null && !(feature instanceof CoreCavern);
		FC config = configured.config();
		return new ConfiguredFeature<>(new Feature<FC>(Codec.unit(config)) {
			@Override
			public boolean place(FeaturePlaceContext<FC> context) {
				return !none && feature.place(context);
			}

			@Override
			public boolean place(FC config, WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
				return !none && FeatureTransaction.place(layout, origin, () -> feature.place(config, level, generator, random, origin), level);
			}
		}, config);
	}
}
