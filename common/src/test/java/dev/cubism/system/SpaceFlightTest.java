package dev.cubism.system;

import net.minecraft.world.phys.Vec3;
import dev.cubism.GameBootstrap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(GameBootstrap.class)
class SpaceFlightTest {
	private static final double EPSILON = 1.0E-12;
	private static final Vec3 LOOK = new Vec3(0.0, 0.0, 1.0);

	@Test
	void rocketsInSpaceGoPastTheVanillaTopSpeedUpToTheSpaceTopSpeed() {
		Vec3 movement = Vec3.ZERO;
		for (int tick = 0; tick < 1000; tick++) {
			movement = SpaceFlight.thrustStep(movement, LOOK);
		}
		assertTrue(movement.length() > 1.5, "faster than a vanilla rocket");
		assertEquals(SpaceFlight.MAX_SPEED, movement.length(), 1.0E-9);
	}

	@Test
	void aRocketFiredBackwardBrakes() {
		Vec3 movement = new Vec3(0.0, 0.0, 3.0);
		Vec3 next = SpaceFlight.thrustStep(movement, new Vec3(0.0, 0.0, -1.0));
		assertTrue(next.length() < movement.length());
	}

	@Test
	void inFullAirTheRocketIsVanilla() {
		Vec3 vanilla = new Vec3(0.3, 0.2, 1.4);
		assertEquals(0.0, SpaceFlight.rocketStep(new Vec3(0.0, 0.0, 3.0), LOOK, vanilla, 1.0).distanceTo(vanilla), EPSILON);
	}

	@Test
	void inVacuumTheRocketIsTheThrustOfSpace() {
		Vec3 movement = new Vec3(0.0, 0.0, 3.0);
		Vec3 thrust = SpaceFlight.thrustStep(movement, LOOK);
		assertEquals(0.0, SpaceFlight.rocketStep(movement, LOOK, new Vec3(0.0, 0.0, 1.5), 0.0).distanceTo(thrust), EPSILON);
	}

	@Test
	void theRocketChangesSmoothlyAsTheAirThins() {
		// A vanilla rocket pulls a fast glider back to 1.5 blocks a tick. Thinner air gives more of the thrust of space.
		Vec3 movement = new Vec3(0.0, 0.0, 3.0);
		Vec3 vanilla = new Vec3(0.0, 0.0, 2.3);
		double thick = SpaceFlight.rocketStep(movement, LOOK, vanilla, 0.75).z;
		double thin = SpaceFlight.rocketStep(movement, LOOK, vanilla, 0.25).z;
		assertTrue(vanilla.z < thick && thick < thin && thin < SpaceFlight.thrustStep(movement, LOOK).z, thick + " < " + thin);
	}
}
