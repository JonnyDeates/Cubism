package dev.cubism.client.mixin.render;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.cubism.client.render.InvertedFluids;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Above the middle of the Floor and Roof Nether, a fluid is drawn against the roof, see {@link InvertedFluids}. */
@Mixin(LiquidBlockRenderer.class)
public abstract class InvertedFluidRendererMixin {
	/** Fabric API draws a vanilla fluid through its own handler, which calls this method again. That call is already mirrored. */
	@Unique private static final ThreadLocal<Boolean> cubism$mirroring = ThreadLocal.withInitial(() -> false);

	@WrapMethod(method = "tesselate")
	private void cubism$againstRoof(BlockAndTintGetter level, BlockPos pos, VertexConsumer consumer, BlockState block, FluidState fluid, Operation<Void> original) {
		ClientLevel world = Minecraft.getInstance().level;
		if (cubism$mirroring.get() || world == null || !InvertedNether.inverted(world, pos)) {
			original.call(level, pos, consumer, block, fluid);
			return;
		}
		cubism$mirroring.set(true);
		try {
			InvertedFluids.MirroredVertices mirrored = new InvertedFluids.MirroredVertices(consumer, 2 * (pos.getY() & 15) + 1);
			original.call(new InvertedFluids.MirroredView(level, pos.getY()), pos, mirrored, block, fluid);
			mirrored.flush();
		} finally {
			cubism$mirroring.set(false);
		}
	}
}
