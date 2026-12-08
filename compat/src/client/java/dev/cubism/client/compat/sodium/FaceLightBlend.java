package dev.cubism.client.compat.sodium;

import dev.cubism.client.SeamClient;
import dev.cubism.client.compat.iris.CubeShaderPatch;
import dev.cubism.client.render.FaceLightmaps;
import dev.cubism.cube.SeamLayout;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.util.TextureUtil;

/**
 * Binds what the patched terrain shader needs for one draw (see {@link TerrainShaderPatch}): the lightmaps of the four
 * neighbor faces, and the camera in the frame of the face with the blend width. The width is the one the local time
 * uses at an edge (see CubeTime.EDGE_BLEND).
 */
public final class FaceLightBlend {
	private static final float WIDTH = 32.0F;

	private FaceLightBlend() {}

	/** The lightmap of the face that Sodium draws now, where it asks for the one of the camera. */
	public static int lightmap(int requested) {
		return FaceLightmaps.view(requested);
	}

	public static void bind(ChunkShaderInterface shader, CameraTransform camera) {
		// A shader pack draws the terrain with programs of its own, which do their own light.
		if (!(shader instanceof LightBlendShader target)) {
			return;
		}
		SeamLayout layout = SeamClient.layout;
		int face = SeamFaces.currentFace();
		// The blend reads the wedge of a planet face, and the walls of the hollow cube share one time of day.
		boolean on = !(SeamClient.IRIS && CubeShaderPatch.packInUse()) && layout != null && !layout.hollow && FaceLightmaps.ready()
			&& face >= 0 && face < SeamLayout.FACES.length;
		int own = lightmap(TextureUtil.getLightTextureId());
		int[] others = on ? FaceLightmaps.neighbors(face, own) : new int[] {own, own, own, own};
		float[] blend = on
			? new float[] {(float) (camera.x - layout.offsetX(face)), (float) (camera.y - layout.centerY), (float) camera.z, WIDTH}
			: new float[4];
		target.cubism$setLightBlend(others, blend);
	}
}
