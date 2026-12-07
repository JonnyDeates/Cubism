package dev.cubism.client;

import dev.cubism.gravity.InvertedNether;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * The view of the local player turns upside down above the middle of the Floor and Roof Nether. The roll about the look
 * eases over a few ticks, so a turn at the middle is not a jump. The mouse and the side keys follow the screen: they
 * turn over with it once it is more than half turned. Client thread only.
 */
public final class InvertedView {
	private static final float EASE_TICKS = 8.0F;
	/** How far the view of {@link #player} is turned over, from 0 upright to 1 upside down. */
	private static float weight;
	private static float weightO;
	private static LocalPlayer player;

	private InvertedView() {}

	public static void tick(LocalPlayer local) {
		float target = InvertedNether.inverted(local) ? 1.0F : 0.0F;
		if (local != player || !InvertedNether.active(local.level())) {
			player = local;
			weight = weightO = target;
			return;
		}
		weightO = weight;
		weight = Mth.approach(weight, target, 1.0F / EASE_TICKS);
	}

	/** How far the view of an entity is turned over, eased. Only the local player eases; other entities turn at once. */
	public static float weight(Entity entity, float partialTicks) {
		if (entity == player && InvertedNether.active(entity.level())) {
			float t = Mth.lerp(partialTicks, weightO, weight);
			return t * t * (3.0F - 2.0F * t);
		}
		return InvertedNether.inverted(entity) ? 1.0F : 0.0F;
	}

	/** The roll of the screen about the look, in radians. */
	public static float roll(Entity entity, float partialTicks) {
		return (float) Math.PI * weight(entity, partialTicks);
	}

	/** Whether the screen shows the local player upside down, so left and right and up and down of the mouse turn over. */
	public static boolean flipped(LocalPlayer local) {
		return local == player && weight > 0.5F && InvertedNether.active(local.level());
	}
}
