package dev.cubism.client.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.client.CrossingCarts;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Vanilla finds the rail points of a drawn cart and tilts it by them, else by its yaw and pitch. {@link CrossingCarts#pose}
 * fixes those points and the pose of a cart that crossed, and vanilla then draws from them.
 */
@Mixin(MinecartRenderer.class)
public abstract class AbstractMinecartRendererMixin {
	/** The pose of the cart that draws now. Render thread only. */
	@Unique
	private final CrossingCarts.RailPose cubism$pose = new CrossingCarts.RailPose();

	private static final String RENDER = "render(Lnet/minecraft/world/entity/vehicle/AbstractMinecart;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getPos(DDD)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 cubism$poseOnRail(
		AbstractMinecart cart, double x, double y, double z, Operation<Vec3> original, @Local(argsOnly = true, ordinal = 0) float yRot,
		@Local(argsOnly = true, ordinal = 1) float partialTicks
	) {
		CrossingCarts.RailPose pose = this.cubism$pose;
		pose.x = x;
		pose.y = y;
		pose.z = z;
		pose.posOnRail = original.call(cart, x, y, z);
		if (pose.posOnRail != null) {
			Vec3 front = cart.getPosOffs(x, y, z, 0.3F);
			Vec3 back = cart.getPosOffs(x, y, z, -0.3F);
			pose.frontPos = front == null ? pose.posOnRail : front;
			pose.backPos = back == null ? pose.posOnRail : back;
		} else {
			pose.frontPos = null;
			pose.backPos = null;
		}
		pose.yRot = yRot;
		pose.xRot = Mth.lerp(partialTicks, cart.xRotO, cart.getXRot());
		CrossingCarts.pose(cart, pose);
		return pose.posOnRail;
	}

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getPosOffs(DDDD)Lnet/minecraft/world/phys/Vec3;", ordinal = 0))
	private Vec3 cubism$front(AbstractMinecart cart, double x, double y, double z, double offset, Operation<Vec3> original) {
		return this.cubism$pose.frontPos;
	}

	@WrapOperation(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;getPosOffs(DDDD)Lnet/minecraft/world/phys/Vec3;", ordinal = 1))
	private Vec3 cubism$back(AbstractMinecart cart, double x, double y, double z, double offset, Operation<Vec3> original) {
		return this.cubism$pose.backPos;
	}

	/** Off a rail vanilla turns the cart by its yaw and pitch, which the pose may have changed. */
	@ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;", ordinal = 0))
	private float cubism$yaw(float degrees) {
		return this.cubism$pose.posOnRail == null ? 180.0F - this.cubism$pose.yRot : degrees;
	}

	@ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;", ordinal = 1))
	private float cubism$pitch(float degrees) {
		return this.cubism$pose.posOnRail == null ? -this.cubism$pose.xRot : degrees;
	}
}
