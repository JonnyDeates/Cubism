package dev.cubism.client.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.render.CubeShade;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.BlockRenderInfo;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The smooth shade of block faces over a rounded edge in the Indigo renderer of Fabric. See {@link CubeShade}. */
@Mixin(targets = "net.fabricmc.fabric.impl.client.indigo.renderer.aocalc.AoCalculator", remap = false)
public abstract class IndigoAoCalculatorMixin {
	@Shadow @Final protected BlockRenderInfo blockInfo;

	// computeFace has an overload without the shade read. The descriptor names a Minecraft class, so it is remapped.
	@WrapOperation(
		method = "computeFace(Lnet/fabricmc/fabric/impl/client/indigo/renderer/aocalc/AoFaceData;Lnet/minecraft/core/Direction;ZZ)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockAndTintGetter;getShade(Lnet/minecraft/core/Direction;Z)F"),
		remap = true
	)
	private float cubism$shadeOverEdge(BlockAndTintGetter level, Direction direction, boolean shade, Operation<Float> original) {
		return CubeShade.at(original.call(level, direction, shade), level, direction, shade, this.blockInfo.blockPos);
	}
}
