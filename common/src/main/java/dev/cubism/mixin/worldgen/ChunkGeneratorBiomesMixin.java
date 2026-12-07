package dev.cubism.mixin.worldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.cube.SeamLayout;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/** The noise generator fills its biomes on its own, past the biome step of {@link ChunkGenerator}. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class ChunkGeneratorBiomesMixin {
	/** The empty chunks of {@code SpaceChunksMixin}, which the noise generator does not reach through its parent. */
	@Inject(method = "createBiomes", at = @At("HEAD"), cancellable = true)
	private void cubism$voidInEmptyChunks(
		RandomState randomState, Blender blender, StructureManager structureManager, ChunkAccess chunk, CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir
	) {
		SeamLayout layout = SeamLayout.of((ChunkGenerator) (Object) this);
		if (layout != null && layout.emptyChunk(chunk.getPos())) {
			Holder<Biome> nothing = structureManager.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.THE_VOID);
			chunk.fillBiomesFromNoise((x, y, z, sampler) -> nothing, randomState.sampler());
			cir.setReturnValue(CompletableFuture.completedFuture(chunk));
		}
	}

	/**
	 * A chunk samples its biomes from its {@link SeamLayout#generationFloor}, and the cleared part under it takes the
	 * biomes of the lowest sampled row. Past the flat square of a face, every height of a column reads the climate at
	 * another surface point, and the climate under the floor was most of the biome work of the wide face regions.
	 */
	@WrapOperation(
		method = "doCreateBiomes",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;fillBiomesFromNoise(Lnet/minecraft/world/level/biome/BiomeResolver;Lnet/minecraft/world/level/biome/Climate$Sampler;)V")
	)
	private void cubism$biomesFromGenerationFloor(ChunkAccess chunk, BiomeResolver resolver, Climate.Sampler sampler, Operation<Void> original) {
		SeamLayout layout = SeamLayout.of((ChunkGenerator) (Object) this);
		int floor = layout == null ? Integer.MIN_VALUE : layout.generationFloor(chunk.getPos());
		int from = QuartPos.fromBlock(floor);
		if (floor == Integer.MIN_VALUE || from <= QuartPos.fromBlock(chunk.getMinBuildHeight())) {
			original.call(chunk, resolver, sampler);
			return;
		}
		int top = QuartPos.fromBlock(chunk.getMaxBuildHeight()) - 1;
		int lowest = Math.min(from, top);
		// The chunk asks for each cell of the column, so the floor row is sampled once and kept for the cells under it.
		Long2ObjectOpenHashMap<Holder<Biome>> floorRow = new Long2ObjectOpenHashMap<>();
		original.call(chunk, (BiomeResolver) (x, y, z, climate) -> y >= lowest
			? resolver.getNoiseBiome(x, y, z, climate)
			: floorRow.computeIfAbsent(((long) x << 32) | (z & 0xFFFFFFFFL), key -> resolver.getNoiseBiome(x, lowest, z, climate)), sampler);
	}
}
