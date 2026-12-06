package dev.cubism.client.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.client.SeamClient;
import dev.cubism.seam.SeamInteraction;
import dev.cubism.cube.SeamLayout;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
	@Shadow public Camera camera;

	@org.spongepowered.asm.mixin.injection.Inject(
		method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
		at = @At("HEAD")
	)
	private void cubism$traceEntity(Entity entity, double x, double y, double z, float yRot, float partialTicks, com.mojang.blaze3d.vertex.PoseStack poseStack,
		net.minecraft.client.renderer.MultiBufferSource buffers, int light, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		dev.cubism.client.debug.DebugTrace.entity(entity, partialTicks);
	}

	// Name tags show only near the camera. An entity of another face region shows next to it, not where it is stored.
	@ModifyReturnValue(method = "distanceToSqr(Lnet/minecraft/world/entity/Entity;)D", at = @At("RETURN"))
	private double cubism$distanceAcrossSeam(double distance, @Local(argsOnly = true) Entity entity) {
		SeamLayout layout = SeamClient.layout;
		if (layout == null) {
			return distance;
		}
		Vec3 camera = this.camera.getPosition();
		return camera.distanceToSqr(SeamInteraction.intoRegionOf(layout, entity.position(), camera.x, camera.z));
	}

	// The shadow of an entity fades with its distance to the camera, which across a seam is where it shows.
	@ModifyReturnValue(method = "distanceToSqr(DDD)D", at = @At("RETURN"))
	private double cubism$shadowDistanceAcrossSeam(double distance, double x, double y, double z) {
		SeamLayout layout = SeamClient.layout;
		if (layout == null) {
			return distance;
		}
		Vec3 camera = this.camera.getPosition();
		return camera.distanceToSqr(SeamInteraction.intoRegionOf(layout, new Vec3(x, y, z), camera.x, camera.z));
	}
}
