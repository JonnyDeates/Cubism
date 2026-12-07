package dev.cubism.mixin.worldgen;

import dev.cubism.cube.SeamLayout;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The chunks of the space region, and the chunks past every face region, stay empty: the void biome, no structures,
 * no features. The terrain and the mobs of the noise generator are skipped in {@code NoiseBasedChunkGeneratorMixin}, and
 * its biomes in {@code ChunkGeneratorBiomesMixin}.
 */
@Mixin(ChunkGenerator.class)
public abstract class SpaceChunksMixin {
	@Inject(method = "applyBiomeDecoration", at = @At("HEAD"), cancellable = true)
	private void cubism$noFeaturesInEmptyChunks(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager, CallbackInfo ci) {
		if (this.cubism$empty(chunk.getPos())) {
			ci.cancel();
		}
	}

	@Inject(method = "createStructures", at = @At("HEAD"), cancellable = true)
	private void cubism$noStructuresInEmptyChunks(
		RegistryAccess registryAccess, ChunkGeneratorStructureState state, StructureManager structureManager, ChunkAccess chunk,
		StructureTemplateManager templates, CallbackInfo ci
	) {
		if (this.cubism$empty(chunk.getPos())) {
			ci.cancel();
		}
	}

	@Inject(method = "createReferences", at = @At("HEAD"), cancellable = true)
	private void cubism$noReferencesInEmptyChunks(WorldGenLevel level, StructureManager structureManager, ChunkAccess chunk, CallbackInfo ci) {
		if (this.cubism$empty(chunk.getPos())) {
			ci.cancel();
		}
	}

	private boolean cubism$empty(ChunkPos pos) {
		SeamLayout layout = SeamLayout.of((ChunkGenerator) (Object) this);
		return layout != null && layout.emptyChunk(pos);
	}
}
