package dev.cubism.client.mixin.player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.cubism.client.CubeFlight;
import dev.cubism.cube.SeamLayout;
import dev.cubism.seam.SeamInteraction;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The camera of the local player shows the air frame of {@link CubeFlight} near an edge, in flight and on the ground.
 * The model stood upright in the face frame instead, so it tilted against the view near an edge, and at a crossing it
 * jumped from the frame of one face to the frame of the next. The model now stands in the air frame, which turns with
 * the surface and has no step at an edge. The angles of the pose are taken in the air frame, and the model turns into
 * it about its center in flight and about its feet on the ground. The bank of the glide is in {@link PlayerRendererMixin}.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	/** The frame that the model of the local player stands in near an edge, or null. Render thread only. */
	@Unique private static @Nullable Quaternionf cubism$frame;
	/** How far the body is in flight, which puts the pivot at the center. */
	@Unique private static float cubism$flight;
	/** The yaw and pitch of the look in the frame, the head yaw of vanilla, and the body yaw in the frame. */
	@Unique private static float[] cubism$head;
	@Unique private static float cubism$headRot;
	@Unique private static float cubism$bodyRot;

	@Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"))
	private void cubism$poseInAirFrame(LivingEntity entity, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int light, CallbackInfo ci) {
		cubism$frame = null;
		if (!(entity instanceof LocalPlayer player)) {
			return;
		}
		Quaternionf air = CubeFlight.viewFrame(player, partialTicks);
		if (Math.abs(air.x) < 1.0E-6F && Math.abs(air.y) < 1.0E-6F && Math.abs(air.z) < 1.0E-6F) {
			return;
		}
		// In space the body floats, and its box stays upright in the cube frame while the view frame turns with the
		// planet, so it turns about its center, as in flight, or the feet would swing off the box.
		SeamLayout layout = SeamLayout.of(player.level());
		boolean floating = layout != null && SeamInteraction.regionFace(layout, player.getX(), player.getZ()) == SeamLayout.SPACE;
		cubism$frame = air;
		cubism$flight = floating ? 1.0F : CubeFlight.flightWeight(partialTicks);
		cubism$headRot = Mth.rotLerp(partialTicks, entity.yHeadRotO, entity.yHeadRot);
		// The look of this frame. The head yaw follows it a tick late, and close to straight down in a tilted frame the
		// yaw turns far for a small turn of the look, so the late yaw with the pitch of this frame jerked the model.
		cubism$head = CubeFlight.anglesIn(air, player.getViewYRot(partialTicks), player.getViewXRot(partialTicks));
	}

	@Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("TAIL"))
	private void cubism$endPose(CallbackInfo ci) {
		cubism$frame = null;
	}

	@WrapOperation(
		method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V")
	)
	private void cubism$turnIntoAirFrame(LivingEntityRenderer<?, ?> renderer, LivingEntity entity, PoseStack poseStack, float bob, float bodyRot, float partialTicks, float scale, Operation<Void> original) {
		Quaternionf frame = cubism$frame;
		if (frame == null) {
			original.call(renderer, entity, poseStack, bob, bodyRot, partialTicks, scale);
			return;
		}
		// The pose is already scaled, so the center is in model units. In flight the body turns about its center. On
		// the ground it turns about the feet, which stand on the surface.
		float center = entity.getBbHeight() / 2.0F / scale;
		poseStack.rotateAround(frame, 0.0F, center * cubism$flight, 0.0F);
		// The body keeps its yaw relative to the head. Its own direction turned into the air frame would point off the
		// look, because the horizontal of the face is not the horizontal of the air frame. In a glide, vanilla turns the
		// body toward the horizontal flight of the face frame, which next to an edge points away from the look, and
		// after a crossing the body takes seconds to turn back. The bank of the glide already shows the flight, so the
		// body follows the head there.
		cubism$bodyRot = entity.isFallFlying() ? cubism$head[0] : cubism$head[0] + Mth.wrapDegrees(bodyRot - cubism$headRot);
		original.call(renderer, entity, poseStack, bob, cubism$bodyRot, partialTicks, scale);
	}

	@WrapOperation(
		method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V")
	)
	private void cubism$headInAirFrame(EntityModel<?> model, Entity entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, Operation<Void> original) {
		if (cubism$frame == null) {
			original.call(model, entity, limbSwing, limbSwingAmount, age, headYaw, headPitch);
			return;
		}
		original.call(model, entity, limbSwing, limbSwingAmount, age, Mth.wrapDegrees(cubism$head[0] - cubism$bodyRot), cubism$head[1]);
	}
}
