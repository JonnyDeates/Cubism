package dev.cubism.client;

import dev.cubism.client.mixin.world.AbstractMinecartAccessor;
import dev.cubism.cube.SeamLayout;
import dev.cubism.cube.CubeSurface;
import dev.cubism.seam.SeamInteraction;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Minecarts that go from the rail before an edge to the rail across it, where no rail is under them. Such a cart eases
 * there and points along its way, as on a slope: vanilla drew it flat in the frame of the new face.
 */
public final class CrossingCarts {
	/**
	 * An entity that crossed on the server, carried into the new region: where it was, its old position, and for a
	 * cart the way along the rail it left, turned (see {@link #easing}).
	 */
	public record Carried(Vec3 position, Vec3 old, @Nullable Vec3 railWay) {}

	/**
	 * The pose of a drawn cart, as {@code MinecartRenderer.render} finds it: the drawn position, the rail position of
	 * vanilla and the points 0.3 blocks ahead and behind (each the rail position where vanilla finds none), and the yaw
	 * and pitch. The rail fields are null where vanilla finds no rail.
	 */
	public static final class RailPose {
		public double x;
		public double y;
		public double z;
		public @Nullable Vec3 posOnRail;
		public @Nullable Vec3 frontPos;
		public @Nullable Vec3 backPos;
		public float yRot;
		public float xRot;
	}

	/** The carts that crossed, with the tick of the crossing and the last pose, yaw and pitch. */
	private static final Map<AbstractMinecart, Easing> EASING = new WeakHashMap<>();
	/**
	 * A crossing cart that finds no rail in this many ticks is off the track, and is drawn as vanilla draws it. It coasts
	 * for as long. A slow cart takes about 3 s over the gap at an edge, and at 2 s it went flat on the way.
	 */
	private static final int MAX_TICKS = 200;
	/** A crossing cart moves on by its last step for at most this many ticks without an update of the server. */
	private static final int MAX_COAST = 2;
	/** The steps over which vanilla eases a cart to an update of the server. */
	private static final int LERP_STEPS = 3;

	private CrossingCarts() {}

	private static final class Easing {
		private final int since;
		private float yRot = Float.NaN;
		private float xRot;
		private Vec3 step = Vec3.ZERO;
		private int coasted;
		private Vec3 beforeCoast = Vec3.ZERO;
		/** The cart went back to where it stopped, and coasts again only after an update of the server. */
		private boolean stopped;
		private boolean onRail;
		/** The unit way that the pose points along, or null before the first. */
		private @Nullable Vec3 way;

		private Easing(int since) {
			this.since = since;
		}

		/** Vanilla points a cart on a rail the same, by its unit way. */
		private void point(Vec3 way) {
			this.way = way;
			this.yRot = (float) Math.toDegrees(Math.atan2(way.z, way.x));
			// Vanilla takes atan(y) * 73, which is close to the true angle up to the 45 degrees of a rail and stops at 57.
			// Over the curve the way gets upright, and a cart there lay 33 degrees off the face it was on.
			this.xRot = (float) Math.toDegrees(Math.asin(Mth.clamp(way.y, -1.0, 1.0)));
		}
	}

	/** Starts the pose of a crossing cart along {@code way}, the rail it left turned into the new region, if known. */
	public static void easing(AbstractMinecart cart, @Nullable Vec3 way) {
		Easing easing = new Easing(cart.tickCount);
		way = way == null ? null : acrossEdge(cart, way);
		if (way != null && way.lengthSqr() >= 1.0E-6) {
			easing.point(way.normalize());
		}
		EASING.put(cart, easing);
	}

	/**
	 * Runs after the interpolation of a tick. The crossing reaches the client between two updates of the server, so
	 * the cart eased to it and then stood still until the next update, and it stood still again when the server lagged.
	 * A crossing cart without a move moves on by its last step. If no update comes, it goes back to where it stopped:
	 * the server sends nothing for a cart that stands still.
	 */
	public static void coast(AbstractMinecart cart) {
		Easing easing = EASING.get(cart);
		if (easing == null) {
			return;
		}
		if (cart.tickCount - easing.since > MAX_TICKS) {
			EASING.remove(cart);
			return;
		}
		boolean easesToUpdate = ((AbstractMinecartAccessor) cart).cubism$lerpSteps() > 0;
		if (easing.stopped) {
			if (!easesToUpdate || new Vec3(cart.lerpTargetX(), cart.lerpTargetY(), cart.lerpTargetZ()).equals(easing.beforeCoast)) {
				return;
			}
			easing.stopped = false;
		}
		Vec3 moved = cart.position().subtract(cart.xo, cart.yo, cart.zo);
		if (moved.lengthSqr() >= 1.0E-6 && easing.coasted == 0) {
			easing.step = moved;
		} else if (easesToUpdate) {
			// An update came while the cart coasted.
			easing.coasted = 0;
		} else if (easing.coasted < MAX_COAST && easing.step.lengthSqr() >= 1.0E-6) {
			if (easing.coasted++ == 0) {
				easing.beforeCoast = cart.position();
			}
			cart.setPos(cart.position().add(easing.step));
		} else if (easing.coasted == MAX_COAST) {
			easing.coasted = 0;
			easing.step = Vec3.ZERO;
			easing.stopped = true;
			cart.lerpTo(easing.beforeCoast.x, easing.beforeCoast.y, easing.beforeCoast.z, cart.getYRot(), cart.getXRot(), LERP_STEPS);
		}
	}

	/**
	 * Vanilla draws a cart on a rail at the middle of the rail 0.3 blocks ahead and behind, and takes the cart itself
	 * for a side with no rail. On the last rail before the gap at an edge the cart then floated or sank by 0.15 blocks
	 * and tilted half as much. The missing side goes on in a straight line instead.
	 */
	private static void endOfRail(RailPose state) {
		if (state.posOnRail == null || state.frontPos == null || state.backPos == null || state.frontPos == state.backPos) {
			return;
		}
		if (state.frontPos == state.posOnRail) {
			state.frontPos = state.posOnRail.scale(2.0).subtract(state.backPos);
		} else if (state.backPos == state.posOnRail) {
			state.backPos = state.posOnRail.scale(2.0).subtract(state.frontPos);
		}
	}

	/**
	 * The way of a cart over the curve of an edge: straight across the edge and along the curve, to the side the cart
	 * goes. A pose has a yaw and a pitch but no roll, so it lies on the curve only while it points straight across the
	 * edge. A cart that came off a corner rail at the edge also went along the edge, and it was drawn on its side. The
	 * server also moves the cart steeper than the curve there, and a pose along that move stood the cart on its end.
	 */
	private static Vec3 acrossEdge(AbstractMinecart cart, Vec3 way) {
		SeamLayout layout = SeamLayout.of(cart.level());
		Vec3 middle = cart.getBoundingBox().getCenter();
		int region = layout == null ? -1 : SeamInteraction.regionFace(layout, middle.x, middle.z);
		Vec3 gravity = region < 0 || region == SeamLayout.SPACE ? null : CubeSurface.down(layout, middle.x, middle.y, middle.z, layout.edgeRounding());
		Vec3 along = gravity == null ? Vec3.ZERO : gravity.cross(new Vec3(0.0, 1.0, 0.0));
		if (along.lengthSqr() < 1.0E-4) {
			return way;
		}
		Vec3 across = along.cross(gravity).normalize();
		double side = way.dot(across);
		if (Math.abs(side) < 1.0E-4) {
			return way;
		}
		across = across.scale(Math.signum(side));
		// Past the diagonal the curve stands upright in this region, and a yaw from a way straight up or down is noise:
		// the cart turned along the edge, onto its side. It leans the way the curve comes from, down the way gravity pulls.
		Vec3 lean = new Vec3(gravity.x, 0.0, gravity.z).normalize().scale(-Math.signum(across.y));
		return across.add(lean.scale(1.0E-3));
	}

	/**
	 * Vanilla finds the rail of a drawn cart in the block of the cart and the block below. A cart that came up the
	 * curve of an edge onto a slope is drawn a little below the rail at the top of the slope, in the block below
	 * that rail, and for a frame it was drawn with no rail: flat and turned around.
	 */
	private static void railBelowTop(AbstractMinecart cart, RailPose state) {
		if (state.posOnRail != null || SeamLayout.of(cart.level()) == null) {
			return;
		}
		double y = state.y + 0.125;
		Vec3 pos = cart.getPos(state.x, y, state.z);
		if (pos != null) {
			Vec3 front = cart.getPosOffs(state.x, y, state.z, 0.3F);
			Vec3 back = cart.getPosOffs(state.x, y, state.z, -0.3F);
			state.posOnRail = pos;
			state.frontPos = front == null ? pos : front;
			state.backPos = back == null ? pos : back;
		}
	}

	/**
	 * Fixes the rail of a drawn cart, and points a cart that crossed, until it is on a rail again, along its way;
	 * vanilla tilts it on a rail the same. The caller fills {@code state} as vanilla finds it, before the tilt by the
	 * rail points, and draws from it afterwards: tilted by the rail points where they are found, else by the yaw and pitch.
	 */
	public static void pose(AbstractMinecart cart, RailPose state) {
		railBelowTop(cart, state);
		endOfRail(state);
		Easing easing = EASING.get(cart);
		if (easing == null) {
			return;
		}
		// The interpolation of vanilla stops between the updates of the server, so it does not tell when the way ends.
		// The cart stays listed after it finds a rail, for coast().
		easing.onRail |= state.posOnRail != null;
		if (easing.onRail || cart.tickCount - easing.since > MAX_TICKS) {
			return;
		}
		Vec3 way = acrossEdge(cart, cart.position().subtract(cart.xo, cart.yo, cart.zo));
		// A tick without a move, while the client waits for the server, keeps the last pose. Vanilla drew it flat.
		if (way.lengthSqr() >= 1.0E-6) {
			way = way.normalize();
			// Vanilla points a cart along its rail, at times against the way it goes. The pose keeps the end it had,
			// or the cart turned around on the way into the gap and again on the rail across, and its shading flipped.
			if (easing.way != null && way.dot(easing.way) < 0.0) {
				way = way.scale(-1.0);
			}
			easing.point(way);
		}
		if (!Float.isNaN(easing.yRot)) {
			state.yRot = easing.yRot;
			state.xRot = easing.xRot;
		}
	}
}
