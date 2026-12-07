package dev.cubism.mixin.entity;

import dev.cubism.gravity.GravityMotion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.LlamaSpit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * The air drag that these ticks hold as a double literal, see {@link AirDragMixin}. The llama spit scales by the float
 * 0.99F, which the compiler widens to this double.
 */
@Mixin({ItemEntity.class, ExperienceOrb.class, FallingBlockEntity.class, PrimedTnt.class, LlamaSpit.class})
public abstract class AirDragDoubleMixin {
	@ModifyConstant(method = "tick", constant = {@Constant(doubleValue = 0.98), @Constant(doubleValue = (double) 0.99F)})
	private double cubism$atmosphericDrag(double drag) {
		return GravityMotion.airDrag((Entity) (Object) this, drag);
	}
}
