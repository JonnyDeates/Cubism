package dev.cubism.client.compat.sodium.mixin;

import dev.cubism.client.compat.sodium.MirroredSlice;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * While Sodium draws a fluid above the middle of the Floor and Roof Nether, its slice reads the world mirrored about the
 * fluid block, see {@link MirroredSlice}. A field of the slice, and not a thread local, holds the height, as every block
 * of every mesh reads through these methods. The level interfaces of Minecraft are remapped, the methods of Sodium are not.
 */
@Mixin(LevelSlice.class)
public abstract class InvertedLevelSliceMixin implements MirroredSlice {
	@Unique private int cubism$mirrorY = Integer.MIN_VALUE;

	@Override
	public void cubism$setMirrorY(int y) {
		this.cubism$mirrorY = y;
	}

	@Unique
	private BlockPos cubism$mirror(BlockPos pos) {
		int y = this.cubism$mirrorY;
		return y == Integer.MIN_VALUE || pos.getY() == y ? pos : new BlockPos(pos.getX(), 2 * y - pos.getY(), pos.getZ());
	}

	@ModifyVariable(method = "getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"), argsOnly = true)
	private BlockPos cubism$mirrorState(BlockPos pos) {
		return this.cubism$mirror(pos);
	}

	@ModifyVariable(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int cubism$mirrorStateY(int y) {
		return this.cubism$mirrorY == Integer.MIN_VALUE ? y : 2 * this.cubism$mirrorY - y;
	}

	@ModifyVariable(method = "getFluidState", at = @At("HEAD"), argsOnly = true)
	private BlockPos cubism$mirrorFluid(BlockPos pos) {
		return this.cubism$mirror(pos);
	}

	@ModifyVariable(method = "getBrightness", at = @At("HEAD"), argsOnly = true)
	private BlockPos cubism$mirrorBrightness(BlockPos pos) {
		return this.cubism$mirror(pos);
	}

	@ModifyVariable(method = "getRawBrightness", at = @At("HEAD"), argsOnly = true)
	private BlockPos cubism$mirrorRawBrightness(BlockPos pos) {
		return this.cubism$mirror(pos);
	}

	@ModifyVariable(method = "getBlockTint", at = @At("HEAD"), argsOnly = true)
	private BlockPos cubism$mirrorTint(BlockPos pos) {
		return this.cubism$mirror(pos);
	}

	// The top of a mirrored fluid faces down, so it takes the shade of a face that looks down, and the bottom that of the top.
	@ModifyVariable(method = "getShade", at = @At("HEAD"), argsOnly = true)
	private Direction cubism$mirrorShade(Direction direction) {
		return this.cubism$mirrorY != Integer.MIN_VALUE && direction.getAxis() == Direction.Axis.Y ? direction.getOpposite() : direction;
	}
}
