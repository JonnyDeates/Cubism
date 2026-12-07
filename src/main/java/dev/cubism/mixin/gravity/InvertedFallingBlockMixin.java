package dev.cubism.mixin.gravity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FallingBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Above the middle of the Floor and Roof Nether, sand and gravel fall when the block over them is free. */
@Mixin(FallingBlock.class)
public abstract class InvertedFallingBlockMixin {
	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;below()Lnet/minecraft/core/BlockPos;"))
	private BlockPos cubism$fallUp(BlockPos pos, Operation<BlockPos> original, @Local(argsOnly = true) ServerLevel level) {
		return InvertedNether.inverted(level, pos) ? pos.above() : original.call(pos);
	}
}
