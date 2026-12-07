package dev.cubism.mixin.gravity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Above the middle of the Floor and Roof Nether, water and lava flow as in vanilla turned upside down: a fluid falls up,
 * feeds the block under it as vanilla feeds the block below, and spreads toward the nearest hole in the roof. The
 * height of a cell decides, so a fluid that falls up from under the middle turns over at the middle.
 */
@Mixin(FlowingFluid.class)
public abstract class InvertedFluidMixin {
	@WrapOperation(method = {"spread", "getNewLiquid"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;below()Lnet/minecraft/core/BlockPos;"))
	private BlockPos cubism$belowIsUp(BlockPos pos, Operation<BlockPos> original, @Local(argsOnly = true) Level level) {
		return InvertedNether.inverted(level, pos) ? pos.above() : original.call(pos);
	}

	@WrapOperation(method = "getNewLiquid", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;above()Lnet/minecraft/core/BlockPos;"))
	private BlockPos cubism$aboveIsDown(BlockPos pos, Operation<BlockPos> original, @Local(argsOnly = true) Level level) {
		return InvertedNether.inverted(level, pos) ? pos.below() : original.call(pos);
	}

	@ModifyExpressionValue(method = "spread", at = @At(value = "FIELD", target = "Lnet/minecraft/core/Direction;DOWN:Lnet/minecraft/core/Direction;"))
	private Direction cubism$fallUp(Direction down, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
		return InvertedNether.inverted(level, pos) ? Direction.UP : down;
	}

	@ModifyExpressionValue(method = "getNewLiquid", at = @At(value = "FIELD", target = "Lnet/minecraft/core/Direction;UP:Lnet/minecraft/core/Direction;"))
	private Direction cubism$fedFromBelow(Direction up, @Local(argsOnly = true) Level level, @Local(argsOnly = true) BlockPos pos) {
		return InvertedNether.inverted(level, pos) ? Direction.DOWN : up;
	}

	/** Spread looks for the nearest hole to fall into. Its callers pass the block below, which above the middle is the block above. */
	@WrapMethod(method = "isWaterHole")
	private boolean cubism$holeInRoof(BlockGetter getter, Fluid fluid, BlockPos pos, BlockState state, BlockPos below, BlockState belowState, Operation<Boolean> original) {
		if (getter instanceof Level level && InvertedNether.inverted(level, pos)) {
			BlockPos above = pos.above();
			return original.call(getter, fluid, pos, state, above, getter.getBlockState(above));
		}
		return original.call(getter, fluid, pos, state, below, belowState);
	}

	@ModifyExpressionValue(method = "isWaterHole", at = @At(value = "FIELD", target = "Lnet/minecraft/core/Direction;DOWN:Lnet/minecraft/core/Direction;"))
	private Direction cubism$holeUp(Direction down, @Local(argsOnly = true) BlockGetter getter, @Local(argsOnly = true, ordinal = 0) BlockPos pos) {
		return getter instanceof Level level && InvertedNether.inverted(level, pos) ? Direction.UP : down;
	}
}
