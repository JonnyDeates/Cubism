package dev.cubism.client.mixin.sky;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.cubism.client.SeamClient;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla lights entities and held items from two directions fixed in the level, both mostly from above. A crossing
 * turns the frame of the level by 90 degrees under the camera, which flipped that shading at once. On the cube the
 * lights turn with the up that the camera shows, see {@link SeamClient#lightFrame}.
 */
@Mixin(Lighting.class)
public abstract class LightingMixin {
	@Shadow @Final private static Vector3f DIFFUSE_LIGHT_0;
	@Shadow @Final private static Vector3f DIFFUSE_LIGHT_1;

	@Inject(method = "setupLevel", at = @At("HEAD"), cancellable = true)
	private static void cubism$turnLevelLights(CallbackInfo ci) {
		if (SeamClient.layout != null) {
			RenderSystem.setupLevelDiffuseLighting(SeamClient.lightFrame.transform(DIFFUSE_LIGHT_0, new Vector3f()), SeamClient.lightFrame.transform(DIFFUSE_LIGHT_1, new Vector3f()));
			ci.cancel();
		}
	}
}
