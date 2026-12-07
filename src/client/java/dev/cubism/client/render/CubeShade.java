package dev.cubism.client.render;

import dev.cubism.client.SeamClient;
import dev.cubism.cube.SeamLayout;
import dev.cubism.cube.CubeSurface;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Shades block faces over a rounded edge by their direction to the surface there, not to the face. Vanilla shades each
 * face by its direction in its own face frame, so near the diagonal a top face of one face sits in the same plane as a
 * side face of the next, and the two get different shades. Here the frame of the shade turns with the surface, and the
 * two side shades meet at their mean on the diagonal, where the two faces then agree. On the flat part of a face the
 * shade is the one of vanilla.
 *
 * <p>Vanilla and the Indigo renderer of Fabric both read the shade of a face from {@link BlockAndTintGetter#getShade},
 * so the shade of a face of a block comes from the shades of the level for the six directions.
 */
public final class CubeShade {
	private CubeShade() {}

	/** The shade of the face of the block at a position that points in {@code direction}, for a renderer that asks the level for none. */
	public static float shade(BlockAndTintGetter level, BlockPos pos, Direction direction, boolean shade) {
		return at(level.getShade(direction, shade), level, direction, shade, pos);
	}

	/** The shade of the face of the block at a position that points in {@code direction}, where the level gave {@code original}. */
	public static float at(float original, BlockAndTintGetter level, Direction direction, boolean shade, BlockPos pos) {
		SeamLayout layout = SeamClient.layout;
		// An unshaded face has the same shade in every direction.
		if (layout == null || !shade) {
			return original;
		}
		// The blocks turn with the rounding of the terrain, which is tighter than the turn of the pull.
		Vec3 gravity = CubeSurface.down(layout, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, layout.edgeRounding());
		if (gravity == null) {
			return original;
		}
		Vector3f up = new Vector3f((float) -gravity.x, (float) -gravity.y, (float) -gravity.z);
		// Turns a normal into a frame whose up is the surface, the shortest way from the face frame.
		Quaternionf toSurface = new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, up.x, up.y, up.z).conjugate();
		// The tilt is 45 degrees on the diagonal of an edge and more toward a corner.
		float tilt = Mth.clamp((float) Math.acos(Mth.clamp(up.y, -1.0F, 1.0F)) / Mth.HALF_PI * 2.0F, 0.0F, 1.0F);
		float east = level.getShade(Direction.EAST, true);
		float north = level.getShade(Direction.NORTH, true);
		float side = (east + north) / 2.0F;
		float sideX = Mth.lerp(tilt, east, side);
		float sideZ = Mth.lerp(tilt, north, side);
		Vector3f normal = toSurface.transform(new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ()));
		float above = Math.max(normal.y, 0.0F);
		float below = Math.max(-normal.y, 0.0F);
		return above * above * level.getShade(Direction.UP, true) + below * below * level.getShade(Direction.DOWN, true)
			+ normal.x * normal.x * sideX + normal.z * normal.z * sideZ;
	}
}
