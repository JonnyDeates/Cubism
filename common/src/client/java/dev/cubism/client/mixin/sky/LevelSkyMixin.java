package dev.cubism.client.mixin.sky;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import dev.cubism.client.CubeFlight;
import dev.cubism.client.SeamClient;
import dev.cubism.client.platform.ClientServices;
import dev.cubism.client.render.CubeSky;
import dev.cubism.cube.SeamLayout;
import dev.cubism.time.CubeTime;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The sky of the cube. Places the sun, moon and stars where the one sun of the cube stands in the sky of the camera
 * face. Vanilla turns them about one fixed axis; on the cube the axis is tilted and differs per face. The flat sky
 * color of vanilla gives way to space, the stars and the air of {@link CubeSky}, and the planet draws over the sun.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelSkyMixin {
	@Shadow private ClientLevel level;
	@Shadow private @Nullable VertexBuffer starBuffer;

	/** The sky frame in the camera face of this frame. Null when the level is not the cube. Render thread only. */
	@Unique
	private static @Nullable Matrix3f cubism$celestial;

	/**
	 * The frame of the cube that shader effects read, set before the sky. Vanilla draws no sky in a level without one,
	 * such as the Nether, so the frame is set here for every level.
	 */
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void cubism$setCubeFrame(
		DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f modelView,
		Matrix4f projection, CallbackInfo ci
	) {
		cubism$celestial = null;
		CubeSky.setCelestial(null);
		if (this.level == null) {
			return;
		}
		float partialTicks = deltaTracker.getGameTimeDeltaPartialTick(false);
		SeamLayout layout = SeamLayout.of(this.level);
		Entity body = camera.getEntity();
		Vec3 focus = body == null ? camera.getPosition() : CubeFlight.timeFocus(body, partialTicks);
		CubeSky.setSurfaceUp(layout, focus);
		if (layout == null) {
			CubeSky.setFlatScroll(camera.getPosition());
			return;
		}
		Vector3f viewUp = new Vector3f(0.0F, 1.0F, 0.0F);
		if (body != null) {
			CubeFlight.viewFrame(body, partialTicks).transform(viewUp);
		}
		CubeSky.setCubeFrame(layout, camera.getPosition(), viewUp);
		if (this.level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL) {
			return;
		}
		double ticks = this.level.getDayTime() + (this.level.tickRateManager().runsNormally() ? partialTicks : 0.0F);
		cubism$celestial = CubeTime.celestial(layout, layout.regionOfX(Mth.floor(camera.getPosition().x)), ticks);
		CubeSky.setCelestial(cubism$celestial);
		CubeSky.extract(this.level, camera.getPosition(), focus, ticks, partialTicks);
	}

	@Unique
	private static boolean cubism$cubeSky() {
		return cubism$celestial != null && CubeSky.active();
	}


	/** In place of the flat sky color of vanilla: space, then the stars, then the air over them. */
	@WrapOperation(
		method = "renderSky",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V", ordinal = 0)
	)
	private void cubism$renderAir(VertexBuffer sky, Matrix4f modelView, Matrix4f projection, ShaderInstance shader, Operation<Void> original) {
		// A shader pack draws its own sky.
		if (!cubism$cubeSky() || SeamClient.IRIS && ClientServices.COMPAT.irisPackInUse() || this.starBuffer == null
			|| !CubeSky.renderSky(modelView, projection, this.starBuffer)) {
			original.call(sky, modelView, projection, shader);
		}
	}

	@WrapOperation(
		method = "renderSky",
		at = {
			@At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V", ordinal = 1),
			@At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V", ordinal = 2)
		}
	)
	private void cubism$skipLateStarsAndDarkDisc(VertexBuffer buffer, Matrix4f modelView, Matrix4f projection, ShaderInstance shader, Operation<Void> original) {
		// The stars drew under the air, and the air covers the sky below the horizon.
		if (!cubism$cubeSky() || SeamClient.IRIS && ClientServices.COMPAT.irisPackInUse()) {
			original.call(buffer, modelView, projection, shader);
		}
	}

	/**
	 * Vanilla draws the glow of sunrise and sunset as a fan on the horizon of the camera face, which jumps to the next
	 * face at a crossing. The air of {@link CubeSky} draws the glow over each part of the air.
	 */
	@WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F"))
	private float @Nullable [] cubism$skipGlowFan(DimensionSpecialEffects effects, float timeOfDay, float partialTicks, Operation<float[]> original) {
		return cubism$cubeSky() && !(SeamClient.IRIS && ClientServices.COMPAT.irisPackInUse()) ? null : original.call(effects, timeOfDay, partialTicks);
	}

	@WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V", ordinal = 3))
	private void cubism$skipVanillaTurn(PoseStack poseStack, Quaternionf rotation, Operation<Void> original) {
		if (cubism$celestial == null) {
			original.call(poseStack, rotation);
		}
	}

	/** The sun at the place of the one sun of the cube, with the moon opposite it. */
	@WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;mulPose(Lorg/joml/Quaternionf;)V", ordinal = 4))
	private void cubism$sunAndMoon(PoseStack poseStack, Quaternionf rotation, Operation<Void> original) {
		Matrix3f celestial = cubism$celestial;
		original.call(poseStack, celestial == null ? rotation : new Quaternionf().setFromNormalized(celestial));
	}

	/** Vanilla never shows the moon on a full day sky. On the cube it can stand high in the day, so it fades. */
	@WrapOperation(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderTexture(ILnet/minecraft/resources/ResourceLocation;)V", ordinal = 1))
	private void cubism$fadeMoon(int unit, ResourceLocation texture, Operation<Void> original) {
		original.call(unit, texture);
		if (cubism$cubeSky()) {
			float[] color = RenderSystem.getShaderColor();
			RenderSystem.setShaderColor(color[0], color[1], color[2], color[3] * CubeSky.moonBrightness());
		}
	}

	/**
	 * The planet draws after the sun and the moon, so that it hides them when they are behind it. It also draws with a
	 * shader pack, which keeps the mesh as the color of the sky, as it writes no depth.
	 */
	@Inject(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V", ordinal = 2, shift = At.Shift.AFTER))
	private void cubism$planetOverSun(Matrix4f modelView, Matrix4f projection, float partialTicks, Camera camera, boolean thickFog, Runnable fog, CallbackInfo ci) {
		if (cubism$cubeSky()) {
			CubeSky.renderPlanet(modelView, projection);
		}
	}
}
