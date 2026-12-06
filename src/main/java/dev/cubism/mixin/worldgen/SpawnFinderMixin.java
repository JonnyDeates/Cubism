package dev.cubism.mixin.worldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.cube.SeamLayout;
import dev.cubism.worldgen.CubeSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla searches up to 2048 blocks from the origin for land, which leads into other face regions and the space
 * between wedges. Here the search stays near the center of the spawn face, away from the mountain rims of the
 * edges. The fitness is the vanilla one.
 */
@Mixin(MinecraftServer.class)
public abstract class SpawnFinderMixin {
	@WrapOperation(
		method = "setInitialSpawn",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Climate$Sampler;findSpawnPosition()Lnet/minecraft/core/BlockPos;")
	)
	private static BlockPos cubism$spawnOnSpawnFace(Climate.Sampler sampler, Operation<BlockPos> original, @Local(argsOnly = true) ServerLevel level) {
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		SeamLayout layout = SeamLayout.of(generator);
		if (layout == null || sampler.spawnTarget().isEmpty()) {
			return original.call(sampler);
		}
		// Past Huge, the search stays near the face center: a Planetary face has a billion candidate columns.
		int limit = Math.min(layout.radius / 2, 1024);
		int offset = layout.offsetX(CubeSettings.of(generator).spawnFaceIndex());
		BlockPos best = new BlockPos(offset, 0, 0);
		long bestFitness = Long.MAX_VALUE;
		for (int x = -limit; x <= limit; x += 16) {
			for (int z = -limit; z <= limit; z += 16) {
				Climate.TargetPoint climate = sampler.sample(QuartPos.fromBlock(offset + x), 0, QuartPos.fromBlock(z));
				long fitness = Long.MAX_VALUE;
				for (Climate.ParameterPoint target : sampler.spawnTarget()) {
					fitness = Math.min(fitness, cubism$fitness(target, climate));
				}
				fitness = fitness * 2048L * 2048L + (long) x * x + (long) z * z;
				if (fitness < bestFitness) {
					bestFitness = fitness;
					best = new BlockPos(offset + x, 0, z);
				}
			}
		}
		return best;
	}

	/** The vanilla fitness at the surface, where the depth is 0. Vanilla keeps its own method package-private. */
	@Unique
	private static long cubism$fitness(Climate.ParameterPoint target, Climate.TargetPoint climate) {
		return Mth.square(target.temperature().distance(climate.temperature()))
			+ Mth.square(target.humidity().distance(climate.humidity()))
			+ Mth.square(target.continentalness().distance(climate.continentalness()))
			+ Mth.square(target.erosion().distance(climate.erosion()))
			+ Mth.square(target.depth().distance(0L))
			+ Mth.square(target.weirdness().distance(climate.weirdness()))
			+ Mth.square(target.offset());
	}
}
