package dev.cubism.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.cube.SeamLayout;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * On the server, the fluid test reads each block with a chunk load, which waits on the server thread while the chunk
 * is still loading or generating. Vanilla skips the test only next to a chunk without a ticket, and never meets such a
 * chunk next to an entity, but a cube level does: a profile of a server showed 7% of the tick in that wait (issue #38).
 * A chunk that is not ready yet now skips the test, as an absent chunk does in vanilla.
 */
@Mixin(Entity.class)
public abstract class EntityFluidInteractionMixin {
	// NeoForge moves the test of vanilla's method into an overload without arguments, which the vanilla one calls.
	@WrapOperation(
		method = {
			"updateFluidHeightAndDoFluidPushing(Lnet/minecraft/tags/TagKey;D)Z", "updateFluidHeightAndDoFluidPushing()V"
		},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;touchingUnloadedChunk()Z")
	)
	private boolean cubism$skipChunkNotReady(Entity entity, Operation<Boolean> original) {
		if (original.call(entity)) {
			return true;
		}
		Level level = entity.level();
		if (level.isClientSide() || SeamLayout.of(level) == null) {
			return false;
		}
		AABB box = entity.getBoundingBox();
		return !cubism$chunksReady(level, Mth.floor(box.minX), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxZ));
	}

	private static boolean cubism$chunksReady(Level level, int x0, int z0, int x1, int z1) {
		for (int chunkZ = SectionPos.blockToSectionCoord(z0); chunkZ <= SectionPos.blockToSectionCoord(z1); chunkZ++) {
			for (int chunkX = SectionPos.blockToSectionCoord(x0); chunkX <= SectionPos.blockToSectionCoord(x1); chunkX++) {
				if (level.getChunkSource().getChunkNow(chunkX, chunkZ) == null) {
					return false;
				}
			}
		}
		return true;
	}
}
