package dev.cubism.client.mixin.sky;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.CubeFlight;
import dev.cubism.time.CubeTime;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The lightmap and the level, with its sky, fog, clouds and sun, draw at the local time of the camera. Vanilla reads
 * the time of the level for them without a position. The time comes from the middle of the body, as the edge camera
 * turns about it.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererLightmapMixin {
	@Shadow @Final Minecraft minecraft;

	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LightTexture;updateLightTexture(F)V"))
	private void cubism$lightmapAtLocalTime(LightTexture lightTexture, float partialTicks, Operation<Void> original) {
		this.cubism$atLocalTime(partialTicks, () -> original.call(lightTexture, partialTicks));
	}

	@WrapOperation(
		method = "renderLevel",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"
		)
	)
	private void cubism$levelAtLocalTime(
		LevelRenderer renderer, DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture,
		Matrix4f modelView, Matrix4f projection, Operation<Void> original
	) {
		this.cubism$atLocalTime(
			deltaTracker.getGameTimeDeltaPartialTick(true),
			() -> original.call(renderer, deltaTracker, renderBlockOutline, camera, gameRenderer, lightTexture, modelView, projection)
		);
	}

	@Unique
	private void cubism$atLocalTime(float partialTicks, Runnable action) {
		ClientLevel level = this.minecraft.level;
		Entity body = this.minecraft.getCameraEntity() != null ? this.minecraft.getCameraEntity() : this.minecraft.player;
		if (level == null || body == null) {
			action.run();
			return;
		}
		Vec3 focus = CubeFlight.timeFocus(body, partialTicks);
		CubeTime.at(level, focus.x, focus.y, focus.z, action);
	}
}
