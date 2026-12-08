package dev.cubism.client.compat;

import dev.cubism.client.compat.entityculling.EntityCullingLink;
import dev.cubism.client.compat.iris.CubeShaderPatch;
import dev.cubism.client.compat.sodium.SeamFaces;
import dev.cubism.client.compat.sodium.SodiumLink;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/** Each loader compiles this with the integrations against its own builds of the mods. */
public final class LoadedCompatLinks implements CompatLinks {
	@Override
	public int sodiumCurrentFace() {
		return SeamFaces.currentFace();
	}

	@Override
	public void sodiumBlockData(ClientLevel level, int chunkX, int chunkZ) {
		SodiumLink.blockData(level, chunkX, chunkZ);
	}

	@Override
	public boolean sodiumChunkReady(ClientLevel level, int chunkX, int chunkZ) {
		return SodiumLink.isReady(level, chunkX, chunkZ);
	}

	@Override
	public boolean irisPackInUse() {
		return CubeShaderPatch.packInUse();
	}

	@Override
	public void entityCullingShown(Entity entity) {
		EntityCullingLink.shown(entity);
	}

	@Override
	public void entityCullingWithoutFrustum(Runnable extract) {
		EntityCullingLink.withoutFrustum(extract);
	}
}
