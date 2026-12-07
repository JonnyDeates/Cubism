package dev.cubism.client.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Above the middle of the Floor and Roof Nether a body stands upside down under the roof. Vanilla already draws a body
 * upside down, with its head turned to match, for the names Dinnerbone and Grumm; such a body under the roof stands upright.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class InvertedModelMixin {
	@ModifyReturnValue(method = "isEntityUpsideDown", at = @At("RETURN"))
	private static boolean cubism$upsideDownUnderRoof(boolean upsideDown, LivingEntity entity) {
		return upsideDown != InvertedNether.inverted(entity);
	}

	// Vanilla lifts the turned body a little over its box. Under the roof its feet must touch the roof.
	@ModifyArg(
		method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
		at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"), index = 1
	)
	private float cubism$feetAtRoof(float lift, @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true, ordinal = 3) float scale) {
		return InvertedNether.inverted(entity) ? entity.getBbHeight() / scale : lift;
	}
}
