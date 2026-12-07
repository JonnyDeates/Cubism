package dev.cubism.mixin.mob;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.seam.SeamInteraction;
import dev.cubism.cube.SeamLayout;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A mob hits a target across a seam where the target shows. Despawning needs no change here: it reads the nearest
 * player and its distance through the seam-aware distances of {@link EntityMixin}.
 */
@Mixin(Mob.class)
public abstract class MobMixin {
	@ModifyExpressionValue(method = "isWithinMeleeAttackRange", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getHitbox()Lnet/minecraft/world/phys/AABB;"))
	private AABB cubism$targetHitboxAcrossSeam(AABB hitbox) {
		Mob self = (Mob) (Object) this;
		SeamLayout layout = SeamLayout.of(self.level());
		return layout == null ? hitbox : SeamInteraction.intoRegionOf(layout, hitbox, self.getX(), self.getZ());
	}

	// The extra knockback follows the look of the attacker, a direction of its own region.
	@WrapOperation(method = "doHurtTarget", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
	private void cubism$extraKnockbackAcrossSeam(LivingEntity target, double power, double xd, double zd, Operation<Void> original) {
		Mob self = (Mob) (Object) this;
		SeamLayout layout = SeamLayout.of(self.level());
		Vec3 direction = layout == null ? new Vec3(xd, 0.0, zd)
			: SeamInteraction.turnIntoRegionOf(layout, new Vec3(xd, 0.0, zd), self.getX(), self.getZ(), target.getX(), target.getZ());
		original.call(target, power, direction.x, direction.z);
	}
}
