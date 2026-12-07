package dev.cubism.mixin.gravity;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Climbing and swimming above the middle of the Floor and Roof Nether go toward the floor, which is up for the body there. */
@Mixin(LivingEntity.class)
public abstract class InvertedLivingEntityMixin extends Entity {
	protected InvertedLivingEntityMixin(EntityType<?> type, Level level) {
		super(type, level);
	}

	// A vine or ladder holds the body from sliding toward the roof, as vanilla holds it from sliding down.
	@WrapMethod(method = "handleOnClimbable")
	private Vec3 cubism$climbOverhead(Vec3 movement, Operation<Vec3> original) {
		if (!InvertedNether.inverted(this)) {
			return original.call(movement);
		}
		Vec3 climbed = original.call(new Vec3(movement.x, -movement.y, movement.z));
		return new Vec3(climbed.x, -climbed.y, climbed.z);
	}

	// The climb of a body that walks into a vine or ladder.
	@ModifyConstant(method = "handleRelativeFrictionAndCalculateMovement", constant = @Constant(doubleValue = 0.2))
	private double cubism$climbAwayFromRoof(double speed) {
		return InvertedNether.inverted(this) ? -speed : speed;
	}

	@ModifyArg(method = {"jumpInLiquid", "goDownInWater"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(DDD)Lnet/minecraft/world/phys/Vec3;"), index = 1)
	private double cubism$swimOverhead(double speed) {
		return InvertedNether.inverted(this) ? -speed : speed;
	}
}
