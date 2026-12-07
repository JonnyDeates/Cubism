package dev.cubism.client.compat.sodium;

/**
 * A level slice of Sodium that reads the world mirrored about the height of one block, so that its fluid renderer draws a
 * fluid against the roof of the Floor and Roof Nether, as {@code InvertedFluidRendererMixin} does for vanilla.
 */
public interface MirroredSlice {
	/** The height to mirror about, or {@link Integer#MIN_VALUE} to read the world as it is. */
	void cubism$setMirrorY(int y);
}
