package dev.cubism.neoforge.mixin.gravity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The swim of InvertedLivingEntityMixin on NeoForge, which calls jumpInFluid and sinkInFluid of its fluid types in place
 * of jumpInLiquid and goDownInWater. These are default methods of an interface, so the calls are wrapped instead.
 */
@Mixin(LivingEntity.class)
public abstract class InvertedFluidSwimMixin {
	@WrapOperation(
		method = {"aiStep", "goDownInWater"},
		at = {
			@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;jumpInFluid(Lnet/neoforged/neoforge/fluids/FluidType;)V"),
			@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;sinkInFluid(Lnet/neoforged/neoforge/fluids/FluidType;)V")
		}
	)
	private void cubism$swimOverhead(LivingEntity entity, FluidType type, Operation<Void> original) {
		if (!InvertedNether.inverted(entity)) {
			original.call(entity, type);
			return;
		}
		Vec3 before = entity.getDeltaMovement();
		original.call(entity, type);
		Vec3 after = entity.getDeltaMovement();
		entity.setDeltaMovement(after.x, before.y - (after.y - before.y), after.z);
	}
}
