package dev.cubism.client.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.client.render.CubeShade;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The flat shade of block faces over a rounded edge in the vanilla renderer. See {@link CubeShade}. */
@Mixin(ModelBlockRenderer.class)
public abstract class ModelBlockRendererMixin {
	@WrapOperation(method = "renderModelFaceFlat", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockAndTintGetter;getShade(Lnet/minecraft/core/Direction;Z)F"))
	private float cubism$shadeOverEdge(
		BlockAndTintGetter level, Direction direction, boolean shade, Operation<Float> original, @Local(argsOnly = true) BlockPos pos
	) {
		return CubeShade.at(original.call(level, direction, shade), level, direction, shade, pos);
	}
}
