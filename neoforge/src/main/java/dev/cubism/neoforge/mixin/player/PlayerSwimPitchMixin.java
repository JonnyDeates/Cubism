package dev.cubism.neoforge.mixin.player;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.cubism.client.CubeFlight;
import dev.cubism.cube.SeamLayout;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The swim pitch of the local player in the air frame, as PlayerRendererMixin gives the glide. NeoForge reads the swim
 * pitch with getXRot and not from the getViewXRot that the common mixin turns.
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerSwimPitchMixin {
	@WrapOperation(
		method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getXRot()F")
	)
	private float cubism$swimPitchInAirFrame(AbstractClientPlayer player, Operation<Float> original, AbstractClientPlayer entity, PoseStack poseStack, float bob, float yBodyRot, float partialTicks, float scale) {
		float xRot = original.call(player);
		if (!(player instanceof LocalPlayer local) || SeamLayout.of(player.level()) == null) {
			return xRot;
		}
		Quaternionf air = CubeFlight.modelFrame(local, partialTicks);
		if (Math.abs(air.x) < 1.0E-6F && Math.abs(air.y) < 1.0E-6F && Math.abs(air.z) < 1.0E-6F) {
			return xRot;
		}
		Vec3 view = CubeFlight.viewLook(player, partialTicks, player.getViewVector(partialTicks));
		Vector3f look = air.conjugate().transform(new Vector3f((float) view.x, (float) view.y, (float) view.z));
		return (float) Math.toDegrees(Math.atan2(-look.y, Math.sqrt(look.x * look.x + look.z * look.z)));
	}
}
