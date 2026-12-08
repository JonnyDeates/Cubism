package dev.cubism.client.compat.iris;

import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Minecraft;

/**
 * Calls into Iris. Iris keeps a shadow set of render lists in every Sodium section manager and picks it while it renders
 * shadows, so the managers of the other faces keep their own lists apart without help. Only load this class when Iris
 * is present.
 */
public final class IrisLink {
	private IrisLink() {}

	public static boolean shadowsActive() {
		return ShadowRenderingState.areShadowsCurrentlyBeingRendered();
	}

	/** The angle of the sun that Iris redoes the visible sections of the shadow pass for when it changes. */
	public static float sunAngle() {
		return Minecraft.getInstance().level.getSunAngle(CapturedRenderingState.INSTANCE.getTickDelta());
	}
}
