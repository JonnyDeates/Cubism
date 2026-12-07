package dev.cubism.client.mixin.player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.CubeFlight;
import dev.cubism.cube.SeamLayout;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The glide and swim poses of the local player near an edge take the look and the flight in the air frame that the
 * model stands in, see {@link LivingEntityRendererMixin}. The bank of the glide compares the flight with the look
 * across the horizontal of the air frame.
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
	@Unique private static final String SETUP_ROTATIONS = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V";

	@WrapOperation(method = SETUP_ROTATIONS, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getViewXRot(F)F"))
	private float cubism$pitchInAirFrame(AbstractClientPlayer player, float partialTicks, Operation<Float> original) {
		float xRot = original.call(player, partialTicks);
		Quaternionf air = cubism$air(player, partialTicks);
		if (air == null) {
			return xRot;
		}
		Vec3 look = cubism$turn(air.conjugate(), CubeFlight.viewLook(player, partialTicks, player.getViewVector(partialTicks)));
		return (float) Math.toDegrees(Math.atan2(-look.y, look.horizontalDistance()));
	}

	@WrapOperation(method = SETUP_ROTATIONS, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getViewVector(F)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 cubism$lookInAirFrame(AbstractClientPlayer player, float partialTicks, Operation<Vec3> original) {
		Vec3 look = original.call(player, partialTicks);
		Quaternionf air = cubism$air(player, partialTicks);
		return air == null ? look : cubism$turn(air.conjugate(), CubeFlight.viewLook(player, partialTicks, look));
	}

	@WrapOperation(method = SETUP_ROTATIONS, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getDeltaMovementLerped(F)Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 cubism$flightInAirFrame(AbstractClientPlayer player, float partialTicks, Operation<Vec3> original) {
		Vec3 movement = original.call(player, partialTicks);
		Quaternionf air = cubism$air(player, partialTicks);
		return air == null ? movement : cubism$turn(air.conjugate(), movement);
	}

	/** The model frame of the local player, or null when it is upright or the player is another one. */
	@Unique
	private static @Nullable Quaternionf cubism$air(AbstractClientPlayer player, float partialTicks) {
		if (!(player instanceof LocalPlayer local) || SeamLayout.of(player.level()) == null) {
			return null;
		}
		Quaternionf air = CubeFlight.modelFrame(local, partialTicks);
		return Math.abs(air.x) < 1.0E-6F && Math.abs(air.y) < 1.0E-6F && Math.abs(air.z) < 1.0E-6F ? null : air;
	}

	@Unique
	private static Vec3 cubism$turn(Quaternionf q, Vec3 v) {
		Vector3f turned = q.transform(new Vector3f((float) v.x, (float) v.y, (float) v.z));
		return new Vec3(turned.x, turned.y, turned.z);
	}
}
