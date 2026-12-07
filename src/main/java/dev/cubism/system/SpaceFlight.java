package dev.cubism.system;

import dev.cubism.cube.SeamLayout;
import dev.cubism.gravity.GravityMotion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Rocket flight in space, the way to travel from one planet to another. The glide itself already follows the orbit
 * where the air thins (see {@code LivingEntityMixin}): its lift, steering and drag fade with the air, while the pull of
 * the planet stays. A vanilla rocket holds a glider near 1.5 blocks a tick, well under the speed that leaves the pull
 * of a planet. As the air thins, a rocket here pushes along the look instead, with no such top speed, up to
 * {@link #MAX_SPEED}, so a few rockets carry a glider to the next planet, and a rocket fired the other way brakes.
 */
public final class SpaceFlight {
	/** Blocks per tick that a rocket adds each tick along the look, in vacuum. */
	private static final double THRUST = 0.12;
	/** The top speed of a rocket in space, in blocks per tick: 80 blocks a second. */
	public static final double MAX_SPEED = 4.0;

	private SpaceFlight() {}

	/**
	 * The movement of a glider that a rocket pushes where the air is thin, or null in full air, where the vanilla
	 * rocket runs.
	 *
	 * @param vanilla the movement that the vanilla rocket gives
	 */
	public static @Nullable Vec3 boost(LivingEntity glider, Vec3 vanilla) {
		if (SeamLayout.of(glider.level()) == null) {
			return null;
		}
		double density = GravityMotion.airDensity(glider);
		return density >= 1.0 ? null : rocketStep(glider.getDeltaMovement(), glider.getLookAngle(), vanilla, density);
	}

	/**
	 * One tick of a rocket: the vanilla push in full air, the thrust of space in vacuum, and a blend of the two over the
	 * thinning air, so that the rocket does not change at once at a line.
	 */
	public static Vec3 rocketStep(Vec3 movement, Vec3 look, Vec3 vanilla, double airDensity) {
		return airDensity >= 1.0 ? vanilla : thrustStep(movement, look).lerp(vanilla, Math.max(0.0, airDensity));
	}

	/** One tick of rocket thrust in vacuum, along a look of length 1. */
	public static Vec3 thrustStep(Vec3 movement, Vec3 look) {
		Vec3 pushed = movement.add(look.scale(THRUST));
		double speed = pushed.length();
		return speed > MAX_SPEED ? pushed.scale(MAX_SPEED / speed) : pushed;
	}
}
