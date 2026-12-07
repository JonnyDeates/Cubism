package dev.cubism.client.compat.sodium.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.cubism.client.compat.sodium.MirroredSlice;
import dev.cubism.gravity.InvertedNether;
import net.caffeinemc.mods.sodium.client.model.color.ColorProvider;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadViewMutable;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkModelBuilder;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.TranslucentGeometryCollector;
import net.caffeinemc.mods.sodium.client.world.LevelSlice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Above the middle of the Floor and Roof Nether, Sodium draws a fluid against the roof, as {@code InvertedFluidRendererMixin}
 * does for vanilla: from the slice mirrored about the block (see {@link MirroredSlice}), with every quad mirrored back
 * within the block. A mirror turns a quad inside out, so it goes out in the reverse order, and a face up becomes a face down.
 */
@Mixin(value = DefaultFluidRenderer.class, remap = false)
public abstract class InvertedFluidRendererMixin {
	@Unique private boolean cubism$mirroring;

	@WrapMethod(method = "render")
	private void cubism$againstRoof(
		LevelSlice level, BlockState block, FluidState fluid, BlockPos pos, BlockPos offset, TranslucentGeometryCollector collector,
		ChunkModelBuilder builder, Material material, ColorProvider<FluidState> colors, TextureAtlasSprite[] sprites, Operation<Void> original
	) {
		ClientLevel world = Minecraft.getInstance().level;
		if (world == null || !InvertedNether.inverted(world, pos)) {
			original.call(level, block, fluid, pos, offset, collector, builder, material, colors, sprites);
			return;
		}
		MirroredSlice slice = (MirroredSlice) (Object) level;
		slice.cubism$setMirrorY(pos.getY());
		this.cubism$mirroring = true;
		try {
			original.call(level, block, fluid, pos, offset, collector, builder, material, colors, sprites);
		} finally {
			this.cubism$mirroring = false;
			slice.cubism$setMirrorY(Integer.MIN_VALUE);
		}
	}

	@WrapMethod(method = "writeQuad")
	private void cubism$mirrorQuad(
		ChunkModelBuilder builder, TranslucentGeometryCollector collector, Material material, BlockPos offset, ModelQuadView quad,
		ModelQuadFacing facing, boolean flip, Operation<Void> original
	) {
		if (!this.cubism$mirroring || !(quad instanceof ModelQuadViewMutable mutable)) {
			original.call(builder, collector, material, offset, quad, facing, flip);
			return;
		}
		// The renderer writes the same quad again turned around for the inside of a surface, so it is mirrored back after.
		mirrorY(mutable);
		try {
			ModelQuadFacing mirrored = facing == ModelQuadFacing.POS_Y ? ModelQuadFacing.NEG_Y : facing == ModelQuadFacing.NEG_Y ? ModelQuadFacing.POS_Y : facing;
			original.call(builder, collector, material, offset, quad, mirrored, !flip);
		} finally {
			mirrorY(mutable);
		}
	}

	@Unique
	private static void mirrorY(ModelQuadViewMutable quad) {
		for (int i = 0; i < 4; i++) {
			quad.setY(i, 1.0F - quad.sodium$getY(i));
		}
	}
}
