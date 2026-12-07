package dev.cubism.mixin.gravity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A block that fell up lands under the roof. Vanilla places it only if it would not fall on at once from where it
 * lands, which above the middle is when the block over it is free.
 */
@Mixin(FallingBlockEntity.class)
public abstract class InvertedFallingBlockEntityMixin extends Entity {
	protected InvertedFallingBlockEntityMixin(EntityType<?> type, Level level) {
		super(type, level);
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;below()Lnet/minecraft/core/BlockPos;"))
	private BlockPos cubism$landUnderRoof(BlockPos pos, Operation<BlockPos> original) {
		return InvertedNether.inverted(this) ? pos.above() : original.call(pos);
	}
}
