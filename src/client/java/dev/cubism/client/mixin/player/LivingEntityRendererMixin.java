package dev.cubism.client.mixin.player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.cubism.client.CubeFlight;
import dev.cubism.cube.SeamLayout;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The local avatar settles onto its supporting ground, while its head follows the precise interpolated gaze.
 * Flight and retained seam transitions turn about the collision center. The camera's separately smoothed eye
 * reference must not leave the model leaning on a flat face or carry a storage-yaw offset into its model frame.
 * The bank of the glide is in {@link PlayerRendererMixin}.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	/** The frame that the model of the local player stands in, or null. Render thread only. */
	@Unique private static @Nullable Quaternionf cubism$frame;
	/** The head yaw and pitch in the frame, and the body yaw in the frame. */
	@Unique private static float cubism$headRot;
	@Unique private static float cubism$headPitch;
	@Unique private static float cubism$bodyRot;

	@Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
	private void cubism$poseInAirFrame(LivingEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
		cubism$frame = null;
		if (!(entity instanceof LocalPlayer player) || SeamLayout.of(entity.level()) == null) {
			return;
		}
		Quaternionf air = CubeFlight.modelFrame(player, partialTicks);
		if (Math.abs(air.x) > 1.0E-6F || Math.abs(air.y) > 1.0E-6F || Math.abs(air.z) > 1.0E-6F) {
			cubism$frame = air;
		}
	}

	@Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("TAIL"))
	private void cubism$endPose(CallbackInfo ci) {
		cubism$frame = null;
	}

	/** Vanilla passes the body yaw of this frame, after the turn toward a vehicle, which the torso lags behind the look by. */
	@WrapOperation(
		method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V")
	)
	private void cubism$turnIntoAirFrame(LivingEntityRenderer<?, ?> renderer, LivingEntity entity, PoseStack poseStack, float bob, float bodyRot, float partialTicks, float scale, Operation<Void> original) {
		Quaternionf frame = cubism$frame;
		if (frame == null || !(entity instanceof LocalPlayer player)) {
			original.call(renderer, entity, poseStack, bob, bodyRot, partialTicks, scale);
			return;
		}
		// The pose is already scaled, so the collision body's center is expressed in model units.
		float center = entity.getBbHeight() / 2.0F / scale;
		poseStack.rotateAround(frame, 0.0F, center, 0.0F);
		boolean fallFlying = entity.isFallFlying();
		Quaternionf toAir = new Quaternionf(frame).conjugate();
		Vec3 worldLook = CubeFlight.viewLook(player, partialTicks, entity.getViewVector(partialTicks));
		Vec3 look = cubism$turn(toAir, worldLook);
		float headRot = look.horizontalDistanceSqr() > 1.0E-10
			? (float) Math.toDegrees(Math.atan2(-look.x, look.z)) : bodyRot;
		float headPitch = (float) Math.toDegrees(Math.atan2(-look.y, look.horizontalDistance()));
		float heading = headRot;
		if (!fallFlying) {
			Vector3f screenUp = toAir.transform(CubeFlight.screenUp(player, partialTicks));
			Vec3 forward = look.scale(screenUp.y).subtract(new Vec3(screenUp).scale(look.y));
			if (forward.horizontalDistanceSqr() > 1.0E-10) {
				heading = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
				// The smoothed model up can pass through an upward gaze. Use the equivalent over-the-pole head
				// pose instead of turning the entire torso by 180 degrees when the look's projection reverses.
				if (look.x * forward.x + look.z * forward.z < 0.0) {
					headRot = Mth.wrapDegrees(headRot + 180.0F);
					headPitch = Math.copySign(180.0F, headPitch) - headPitch;
				}
			}
		}
		float worldYaw = worldLook.horizontalDistanceSqr() > 1.0E-10
			? (float) Math.toDegrees(Math.atan2(-worldLook.x, worldLook.z))
			: Mth.rotLerp(partialTicks, player.yRotO, player.getYRot());
		// A storage handoff carries the torso's yaw lag with the look. Apply that lag about model up: projecting a
		// storage-horizontal torso discarded its turned vertical component and flipped it when crossing looking up.
		float lag = fallFlying ? 0.0F : Mth.wrapDegrees(worldYaw - bodyRot);
		float turnedBody = heading - Mth.clamp(lag, -85.0F, 85.0F);
		if (!fallFlying && !player.isPassenger()) {
			// Near a viewing pole the screen's projected heading can swing back and forth between tick endpoints,
			// even while model up and gaze move smoothly. Interpolate the endpoint torso poses instead; the head
			// still follows the exact interpolated gaze below.
			turnedBody = Mth.rotLerp(partialTicks, cubism$torsoAt(player, 0.0F), cubism$torsoAt(player, 1.0F));
		}
		cubism$headRot = headRot;
		cubism$headPitch = headPitch;
		cubism$bodyRot = turnedBody;
		original.call(renderer, entity, poseStack, bob, turnedBody, partialTicks, scale);
	}

	@WrapOperation(
		method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V")
	)
	private void cubism$headInAirFrame(EntityModel<?> model, Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, Operation<Void> original) {
		if (cubism$frame == null || !(entity instanceof LocalPlayer)) {
			original.call(model, entity, limbSwing, limbSwingAmount, age, headYaw, headPitch);
			return;
		}
		float yaw = Mth.wrapDegrees(cubism$headRot - cubism$bodyRot);
		float pitch = cubism$headPitch;
		if (LivingEntityRenderer.isEntityUpsideDown((LivingEntity) entity)) {
			yaw = -yaw;
			pitch = -pitch;
		}
		original.call(model, entity, limbSwing, limbSwingAmount, age, yaw, pitch);
	}

	@Unique
	private static float cubism$torsoAt(LocalPlayer player, float partialTicks) {
		float body = Mth.rotLerp(partialTicks, player.yBodyRotO, player.yBodyRot);
		Quaternionf toAir = CubeFlight.modelFrame(player, partialTicks).conjugate();
		Vec3 worldLook = CubeFlight.viewLook(player, partialTicks, player.getViewVector(partialTicks));
		Vec3 look = cubism$turn(toAir, worldLook);
		float heading = look.horizontalDistanceSqr() > 1.0E-10
			? (float) Math.toDegrees(Math.atan2(-look.x, look.z)) : body;
		Vector3f screenUp = toAir.transform(CubeFlight.screenUp(player, partialTicks));
		Vec3 forward = look.scale(screenUp.y).subtract(new Vec3(screenUp).scale(look.y));
		if (forward.horizontalDistanceSqr() > 1.0E-10) {
			heading = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
		}
		float yaw = worldLook.horizontalDistanceSqr() > 1.0E-10
			? (float) Math.toDegrees(Math.atan2(-worldLook.x, worldLook.z))
			: Mth.rotLerp(partialTicks, player.yRotO, player.getYRot());
		return heading - Mth.clamp(Mth.wrapDegrees(yaw - body), -85.0F, 85.0F);
	}

	@Unique
	private static Vec3 cubism$turn(Quaternionf q, Vec3 v) {
		Vector3f turned = q.transform(new Vector3f((float) v.x, (float) v.y, (float) v.z));
		return new Vec3(turned.x, turned.y, turned.z);
	}
}
