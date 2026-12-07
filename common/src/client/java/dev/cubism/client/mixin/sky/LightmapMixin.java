package dev.cubism.client.mixin.sky;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.render.FaceLightmaps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After the lightmap of the camera, the lightmap of each face of the cube updates, see {@link FaceLightmaps}. */
@Mixin(LightTexture.class)
public abstract class LightmapMixin {
	/** True when the lightmap of the camera updated in this call. Vanilla updates it once a tick. */
	@Unique private boolean cubism$updated;

	@WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getSkyDarken(F)F"))
	private float cubism$faceDarken(ClientLevel level, float partialTicks, Operation<Float> original) {
		this.cubism$updated = true;
		return FaceLightmaps.skyDarken((LightTexture) (Object) this, original.call(level, partialTicks));
	}

	@Inject(method = "updateLightTexture", at = @At("TAIL"))
	private void cubism$faces(float partialTicks, CallbackInfo ci) {
		boolean updated = this.cubism$updated;
		this.cubism$updated = false;
		if (updated && (Object) this == Minecraft.getInstance().gameRenderer.lightTexture()) {
			FaceLightmaps.update((LightTexture) (Object) this, partialTicks);
		}
	}
}
