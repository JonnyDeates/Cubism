package dev.cubism.client.mixin.render;

import dev.cubism.client.debug.LoadTraceClient;
import dev.cubism.client.render.SeamRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A section of the vanilla view area that moves to another position gives its mesh to the seam renderer, and back. */
@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class RenderSectionMixin {
	@Shadow @Final BlockPos.MutableBlockPos origin;

	@Inject(method = "setOrigin", at = @At("HEAD"))
	private void cubism$handMeshToSeam(int x, int y, int z, CallbackInfo ci) {
		LoadTraceClient.count("vanilla.sectionMoved");
		long node = SectionPos.asLong(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(y), SectionPos.blockToSectionCoord(z));
		SeamRenderer.onVanillaSectionMoving((SectionRenderDispatcher.RenderSection) (Object) this, node);
	}

	@Inject(method = "setOrigin", at = @At("TAIL"))
	private void cubism$takeMeshFromSeam(int x, int y, int z, CallbackInfo ci) {
		SeamRenderer.onVanillaSectionMoved((SectionRenderDispatcher.RenderSection) (Object) this);
	}

	/**
	 * A compile that ends after the section moved to another position would show its mesh at the new position until
	 * the next compile. A moved seam mesh is drawn with the motion of its new face, so terrain showed turned in the sky.
	 */
	@Inject(method = "setCompiled", at = @At("HEAD"), cancellable = true)
	private void cubism$dropMovedMesh(SectionRenderDispatcher.CompiledSection compiled, CallbackInfo ci) {
		Long node = SeamRenderer.COMPILED_FOR.get(compiled);
		if (node != null && node != SectionPos.asLong(this.origin)) {
			ci.cancel();
		}
	}
}
