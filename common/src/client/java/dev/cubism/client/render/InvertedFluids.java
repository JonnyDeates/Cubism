package dev.cubism.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Above the middle of the Floor and Roof Nether a fluid rests against the roof. Vanilla draws it upside down there: from a
 * view of the world mirrored about the block, with every vertex mirrored back within the block. A mirror turns the
 * faces inside out, so each quad goes out in the reverse order.
 */
public final class InvertedFluids {
	private InvertedFluids() {}

	/** The world mirrored about the height of one block: the block above reads as the block below. */
	public record MirroredView(BlockAndTintGetter level, int y) implements BlockAndTintGetter {
		private BlockPos mirror(BlockPos pos) {
			return pos.getY() == this.y ? pos : new BlockPos(pos.getX(), 2 * this.y - pos.getY(), pos.getZ());
		}

		@Override
		public float getShade(Direction direction, boolean shade) {
			return this.level.getShade(direction.getAxis() == Direction.Axis.Y ? direction.getOpposite() : direction, shade);
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return this.level.getLightEngine();
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			return this.level.getBlockTint(this.mirror(pos), resolver);
		}

		@Override
		public int getBrightness(LightLayer layer, BlockPos pos) {
			return this.level.getBrightness(layer, this.mirror(pos));
		}

		@Override
		public int getRawBrightness(BlockPos pos, int darkening) {
			return this.level.getRawBrightness(this.mirror(pos), darkening);
		}

		@Override
		public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
			return this.level.getBlockEntity(this.mirror(pos));
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return this.level.getBlockState(this.mirror(pos));
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return this.level.getFluidState(this.mirror(pos));
		}

		@Override
		public int getHeight() {
			return this.level.getHeight();
		}

		@Override
		public int getMinBuildHeight() {
			return this.level.getMinBuildHeight();
		}
	}

	/** Mirrors each vertex about the middle of the block, at {@code sum / 2} in the coordinates of the section. */
	public static final class MirroredVertices implements VertexConsumer {
		private final VertexConsumer out;
		private final float sum;
		private final List<float[]> quad = new ArrayList<>(4);
		private float[] vertex;

		public MirroredVertices(VertexConsumer out, float sum) {
			this.out = out;
			this.sum = sum;
		}

		// x, y, z, r, g, b, a, u, v, light u, light v, normal x, y, z
		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			if (this.quad.size() == 4) {
				this.flush();
			}
			this.vertex = new float[] {x, this.sum - y, z, 255, 255, 255, 255, 0, 0, 0, 0, 0, 1, 0};
			this.quad.add(this.vertex);
			return this;
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			this.vertex[3] = r;
			this.vertex[4] = g;
			this.vertex[5] = b;
			this.vertex[6] = a;
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			this.vertex[7] = u;
			this.vertex[8] = v;
			return this;
		}

		// Fluids have no overlay.
		@Override
		public VertexConsumer setUv1(int u, int v) {
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			this.vertex[9] = u;
			this.vertex[10] = v;
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			this.vertex[11] = x;
			this.vertex[12] = -y;
			this.vertex[13] = z;
			return this;
		}

		/** Sends the vertices of the last quad, last first. */
		public void flush() {
			for (int i = this.quad.size() - 1; i >= 0; i--) {
				float[] v = this.quad.get(i);
				this.out.addVertex(v[0], v[1], v[2]).setColor((int) v[3], (int) v[4], (int) v[5], (int) v[6]).setUv(v[7], v[8])
					.setUv2((int) v[9], (int) v[10]).setNormal(v[11], v[12], v[13]);
			}
			this.quad.clear();
		}
	}
}
