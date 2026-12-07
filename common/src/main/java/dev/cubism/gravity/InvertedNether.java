package dev.cubism.gravity;

import dev.cubism.cube.SeamLayout;
import dev.cubism.worldgen.CubeSettings;
import dev.cubism.worldgen.CubeSettings.NetherMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The Floor and Roof Nether: the vanilla Nether, whose gravity turns up above the middle of the cave. Below the middle all
 * is vanilla. Between the middle and the bedrock roof all is vanilla turned upside down: entities fall up and stand on
 * the underside of the roof, sand falls up and lava flows up. Over the roof gravity is down again, so the top of the
 * roof stays ground as in vanilla, and nothing falls up out of the world.
 *
 * <p>Gravity in the shared physics comes from {@link GravityMotion}, which gives this upward pull in place of the pull
 * of a cube face. The mixins of {@code dev.cubism.mixin.gravity} turn the rest of vanilla over: ground contact, steps,
 * fall damage, the eye, sand and fluids.
 */
public final class InvertedNether {
	/** Whether the Nether of the running server and of the joined server is inverted. */
	private static volatile boolean server;
	private static volatile boolean client;

	private InvertedNether() {}

	/** What the Nether of a server is, from the settings of the overworld cube and the generator of the Nether. */
	public static NetherMode mode(@Nullable ServerLevel overworld, ServerLevel nether) {
		if (nether.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator && SeamLayout.isSeam(generator)) {
			return SeamLayout.isHollow(generator) ? NetherMode.HOLLOW_CUBE : NetherMode.CUBE;
		}
		// The Floor and Roof Nether has the vanilla generator. A world whose settings ask for the cube but whose generator is
		// vanilla was made before the cube Nether, and keeps the vanilla Nether.
		CubeSettings settings = overworld == null ? CubeSettings.DEFAULT : CubeSettings.of(overworld.getChunkSource().getGenerator());
		return settings.nether() == NetherMode.FLOOR_AND_ROOF ? NetherMode.FLOOR_AND_ROOF : NetherMode.VANILLA;
	}

	/** The server makes the overworld before the Nether, so the settings are known when the Nether level is made. */
	public static void registerServerLevel(ServerLevel level) {
		if (level.dimension() == Level.NETHER) {
			server = mode(level.getServer().overworld(), level) == NetherMode.FLOOR_AND_ROOF;
		}
	}

	public static void clearServer() {
		server = false;
	}

	/** Set from what the server sends on join, and cleared on leave. */
	public static void setClient(boolean inverted) {
		client = inverted;
	}

	/** Whether gravity in this level turns at the middle. */
	public static boolean active(Level level) {
		return (level.isClientSide ? client : server) && level.dimension() == Level.NETHER;
	}

	/** The height where gravity turns: halfway between the floor and the roof of the logical height of the dimension. */
	public static double middle(Level level) {
		return level.getMinBuildHeight() + level.dimensionType().logicalHeight() / 2.0;
	}

	/** Whether gravity points up at this height. */
	public static boolean inverted(Level level, double y) {
		return active(level) && y > middle(level) && y < level.getMinBuildHeight() + level.dimensionType().logicalHeight();
	}

	/**
	 * Whether gravity points up for this entity. The center of its body decides, so a body turns at the same height either way.
	 * Steadfast keeps the side the body had when the lock began, as it keeps a face of the cube: a body locked to the roof
	 * stays on it below the middle, and one locked to the floor does not turn over above it. The levels 1 and 2 of the
	 * effect, down and up, force the floor and the roof. Client and server each start the lock where the body is, so they agree.
	 */
	public static boolean inverted(Entity entity) {
		Level level = entity.level();
		double y = entity.getY() + entity.getBbHeight() / 2.0;
		GravityEntityAccess access = (GravityEntityAccess) entity;
		if (!active(level) || !GravityLock.locked(entity)) {
			access.cubism$setLockSide(-1);
			return inverted(level, y);
		}
		int side = access.cubism$lockSide();
		int forced = GravityLock.forcedFace(entity);
		if (forced >= 0) {
			Direction face = SeamLayout.FACES[forced];
			side = face == Direction.UP ? 1 : face == Direction.DOWN ? 0 : side;
		}
		if (side < 0) {
			side = inverted(level, y) ? 1 : 0;
		}
		access.cubism$setLockSide(side);
		// Over the bedrock roof gravity is down again, locked or not, so nothing falls up out of the world.
		return side == 1 && y < level.getMinBuildHeight() + level.dimensionType().logicalHeight();
	}

	public static boolean inverted(Level level, BlockPos pos) {
		return inverted(level, pos.getY() + 0.5);
	}

	/** The upward pull of this strength on an entity above the middle, or null where gravity is vanilla. */
	public static @Nullable Vec3 pull(Entity entity, double gravity) {
		return inverted(entity) ? new Vec3(0.0, gravity, 0.0) : null;
	}

	/** The pos one block toward the ground: below it in vanilla, above it above the middle. */
	public static BlockPos toGround(Level level, BlockPos pos) {
		return inverted(level, pos) ? pos.above() : pos.below();
	}
}
