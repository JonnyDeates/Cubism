package dev.cubism.client.render;

import dev.cubism.client.SeamClient;
import dev.cubism.client.platform.ClientServices;
import dev.cubism.client.mixin.sky.LightTextureAccessor;
import dev.cubism.cube.SeamLayout;
import dev.cubism.time.CubeTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The lightmap of vanilla is one texture for the frame, read at the local time under the camera. From orbit the faces
 * of the cube have different local times, so each face gets a lightmap of its own, read at the middle of the face, and
 * it is bound while the terrain and the levels of detail of that face draw. The lightmaps turn from the one of the camera
 * to these with {@link CubeSky#orbit()}, so there is no change on the ground.
 */
public final class FaceLightmaps {
	private static final int FACES = SeamLayout.FACES.length;
	private static final @Nullable LightTexture[] MAPS = new LightTexture[FACES];
	private static boolean ready;
	/** The lightmap of a face that updates now, or null while the lightmap of the camera updates. */
	private static @Nullable LightTexture updating;
	/** The sky darkness of the camera, from its last update. */
	private static float cameraDarken;

	private FaceLightmaps() {}

	/**
	 * The sky darkness that a lightmap reads. The camera keeps its own and remembers it; a face turns from that of the
	 * camera to its own with the orbit.
	 */
	public static float skyDarken(LightTexture lightmap, float darken) {
		if (updating == null || lightmap != updating) {
			cameraDarken = darken;
			return darken;
		}
		return Mth.lerp(CubeSky.orbit(), cameraDarken, darken);
	}

	/**
	 * Updates the lightmaps of the faces, right after the lightmap of the camera updated. Everything but the time of a
	 * face is the same as of the camera, such as the flicker of block light and the effects of the player.
	 */
	public static void update(LightTexture camera, float partialTicks) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		SeamLayout layout = level == null ? null : SeamLayout.of(level);
		if (updating != null) {
			return;
		}
		if (layout == null || CubeSky.orbit() <= 0.0F) {
			ready = false;
			return;
		}
		float flicker = ((LightTextureAccessor) camera).cubism$blockLightRedFlicker();
		for (int f = 0; f < FACES; f++) {
			LightTexture map = MAPS[f];
			if (map == null) {
				map = new LightTexture(minecraft.gameRenderer, minecraft);
				MAPS[f] = map;
			}
			LightTextureAccessor access = (LightTextureAccessor) map;
			access.cubism$setBlockLightRedFlicker(flicker);
			access.cubism$setUpdateLightTexture(true);
			LightTexture face = map;
			updating = face;
			try {
				// The middle of the top of the face: the surface there has the local time of the face.
				Vec3 middle = new Vec3(layout.offsetX(f) + 0.5, layout.centerY + layout.radius, 0.5);
				CubeTime.at(level, middle.x, middle.y, middle.z, () -> face.updateLightTexture(partialTicks));
			} finally {
				updating = null;
			}
		}
		ready = true;
	}

	/** The color of the cloud layer of a face: the color at the local time of the face, turned in from the camera color with the orbit. */
	public static Vec3 cloudColor(ClientLevel level, int face, Vec3 cameraColor, float partialTicks) {
		float orbit = CubeSky.orbit();
		SeamLayout layout = SeamLayout.of(level);
		if (orbit <= 0.0F || layout == null || face < 0 || face >= FACES) {
			return cameraColor;
		}
		Vec3 own = CubeTime.at(level, layout.offsetX(face) + 0.5, layout.centerY + layout.radius, 0.5, () -> level.getCloudColor(partialTicks));
		return cameraColor.lerp(own, orbit);
	}

	public static boolean ready() {
		return ready;
	}

	private static int id(LightTexture map) {
		return ((LightTextureAccessor) map).cubism$lightTexture().getId();
	}

	/**
	 * The GL ids of the lightmaps of the faces across the +X, -X, +Z and -Z edges of a face in its storage frame, for the
	 * terrain shader to blend toward near the diagonals. A face without a lightmap gets {@code fallback}.
	 */
	public static int[] neighbors(int face, int fallback) {
		int[] views = {fallback, fallback, fallback, fallback};
		SeamLayout layout = SeamClient.layout;
		if (layout == null || face < 0 || face >= FACES) {
			return views;
		}
		int[] m = layout.rotation(face);
		int[][] sides = {{m[0], m[3], m[6]}, {-m[0], -m[3], -m[6]}, {m[2], m[5], m[8]}, {-m[2], -m[5], -m[8]}};
		for (int side = 0; side < 4; side++) {
			for (int other = 0; other < FACES; other++) {
				int[] n = layout.rotation(other);
				LightTexture map = MAPS[other];
				if (map != null && n[1] == sides[side][0] && n[4] == sides[side][1] && n[7] == sides[side][2]) {
					views[side] = id(map);
				}
			}
		}
		return views;
	}

	/** The GL id of the lightmap of the face that Sodium draws now, where the one of the camera is asked for. */
	public static int view(int requested) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!ready || SeamClient.layout == null || !SeamClient.SODIUM || requested != id(minecraft.gameRenderer.lightTexture())) {
			return requested;
		}
		int face = ClientServices.COMPAT.sodiumCurrentFace();
		LightTexture map = face < 0 || face >= FACES ? null : MAPS[face];
		return map == null ? requested : id(map);
	}
}
