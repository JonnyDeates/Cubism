package dev.cubism.client.compat;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/**
 * The calls of the common client code into the integrations with other mods. The integrations compile against the jars
 * of each loader, so they are in {@code compat/}, which each loader compiles apart from common. Call each method only
 * when its mod is loaded, see
 * {@link dev.cubism.client.SeamClient}.
 */
public interface CompatLinks {
	/** The face whose sections Sodium handles right now, or -1. Safe to call without Sodium. */
	int sodiumCurrentFace();

	void sodiumBlockData(ClientLevel level, int chunkX, int chunkZ);

	boolean sodiumChunkReady(ClientLevel level, int chunkX, int chunkZ);

	boolean irisPackInUse();

	void entityCullingShown(Entity entity);

	void entityCullingWithoutFrustum(Runnable extract);
}
