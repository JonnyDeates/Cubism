package dev.cubism.mixin.entity;

import dev.cubism.gravity.GravityMotion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * The air drag of items, XP orbs, arrows and thrown projectiles fades in vacuum, so they keep an orbit. These ticks
 * hold the drag as a float literal; {@link AirDragDoubleMixin} takes the ones that hold it as a double.
 */
@Mixin({ItemEntity.class, ExperienceOrb.class, AbstractArrow.class, ThrowableProjectile.class})
public abstract class AirDragMixin {
	@ModifyConstant(method = "tick", constant = {@Constant(floatValue = 0.98F), @Constant(floatValue = 0.99F)})
	private float cubism$atmosphericDrag(float drag) {
		return GravityMotion.airDrag((Entity) (Object) this, drag);
	}
}
