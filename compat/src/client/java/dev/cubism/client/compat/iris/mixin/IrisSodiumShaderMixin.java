package dev.cubism.client.compat.iris.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.SeamClient;
import dev.cubism.client.compat.iris.IrisFaceUniforms;
import dev.cubism.client.render.FaceLightmaps;
import net.irisshaders.iris.pipeline.programs.SodiumShader;
import org.lwjgl.opengl.GL20C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The program of the pack that draws the terrain of Sodium. Sodium binds it before Iris sets it up for each draw, so the
 * bound program is the one set up.
 */
@Mixin(value = SodiumShader.class, remap = false)
public abstract class IrisSodiumShaderMixin {
	/** Gives a folded face the frame of its own face in the program of the pack, see {@link IrisFaceUniforms}. */
	@Inject(method = "setupState", at = @At("RETURN"))
	private void cubism$faceFrame(CallbackInfo ci) {
		if (SeamClient.layout != null) {
			IrisFaceUniforms.onSetup(GL20C.glGetInteger(GL20C.GL_CURRENT_PROGRAM));
		}
	}

	/** A folded face is lit by its own lightmap, which the pack reads from unit 2. */
	@WrapOperation(method = "bindTextures", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getShaderTexture(I)I", remap = true))
	private int cubism$faceLightmap(int unit, Operation<Integer> original) {
		int texture = original.call(unit);
		return unit == 2 ? FaceLightmaps.view(texture) : texture;
	}
}
