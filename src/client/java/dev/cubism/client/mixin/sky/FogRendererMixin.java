package dev.cubism.client.mixin.sky;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.cubism.cube.SeamLayout;
import dev.cubism.client.render.CubeSky;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	/**
	 * Vanilla fades the fog color to black as the camera goes below the bottom of the world. A locked fall (Steadfast)
	 * keeps the storage frame of its face, so it passes that depth while it is still beside another face of the cube.
	 * The cube has no void under it, so the fade is off.
	 */
	@WrapOperation(method = "setupColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getMinBuildHeight()I"))
	private static int cubism$noVoidDarkness(ClientLevel level, Operation<Integer> original) {
		return SeamLayout.of(level) == null ? original.call(level) : Integer.MIN_VALUE / 2;
	}

	/**
	 * Vanilla tints the fog with the sunrise color when the camera looks toward the sun. On the cube the air shader of
	 * {@link CubeSky} draws that glow over each part of the air, so the fog of vanilla gets none.
	 */
	@WrapOperation(method = "setupColor", at = @At(value = "INVOKE", target = "Lorg/joml/Vector3f;dot(Lorg/joml/Vector3fc;)F"))
	private static float cubism$noSunriseTint(Vector3f look, Vector3fc toSun, Operation<Float> original) {
		return CubeSky.active() ? 0.0F : original.call(look, toSun);
	}

	/**
	 * The fog of the air at the camera has no place in orbit: the air of the planet is the air shader of {@link CubeSky}
	 * and there is none between the camera and the terrain. The fog goes out with the same turn as the sky.
	 */
	@Inject(method = "setupFog", at = @At("RETURN"))
	private static void cubism$noFogInOrbit(Camera camera, FogRenderer.FogMode mode, float renderDistance, boolean thick, float partialTicks, CallbackInfo ci) {
		float orbit = CubeSky.orbit();
		// Rain and other weather thicken the fog over the whole cube, so it clears from the top of the stratosphere, faster than the sky turns.
		float clear = Math.max(Math.min(2.0F * orbit, 1.0F), CubeSky.fogClear());
		if (clear > 0.0F && CubeSky.active()) {
			// The distances grow without bound as the orbit weight goes to 1, so the fog thins out evenly. It is gone halfway into orbit.
			float reach = 1.0F / Math.max(1.0F - clear, 1.0E-5F);
			RenderSystem.setShaderFogStart(Math.min(RenderSystem.getShaderFogStart() * reach, FAR_FOG));
			RenderSystem.setShaderFogEnd(Math.min(RenderSystem.getShaderFogEnd() * reach, FAR_FOG * 2.0F));
		}
	}

	@Unique
	private static final float FAR_FOG = 1.0E6F;
}
