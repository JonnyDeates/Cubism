package dev.cubism.client.compat.sodium;

/** Implemented by the terrain shader interface of Sodium, see {@link FaceLightBlend}. */
public interface LightBlendShader {
	/** Binds the lightmaps of the four neighbor faces, and the camera in the frame of the face with the blend width, or zeros. */
	void cubism$setLightBlend(int[] neighbors, float[] blend);
}
