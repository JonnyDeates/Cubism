package dev.cubism.neoforge.client;

import dev.cubism.client.compat.CompatLinks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/**
 * TODO(neoforge): the integrations with Sodium, Iris and EntityCulling are in the Fabric project. Until they are built
 * for NeoForge, these calls do what the game does without those mods.
 */
public final class NeoForgeCompatLinks implements CompatLinks {
	@Override
	public int sodiumCurrentFace() {
		return -1;
	}

	@Override
	public void sodiumBlockData(ClientLevel level, int chunkX, int chunkZ) {
	}

	@Override
	public boolean sodiumChunkReady(ClientLevel level, int chunkX, int chunkZ) {
		return true;
	}

	@Override
	public boolean irisPackInUse() {
		return false;
	}

	@Override
	public void entityCullingShown(Entity entity) {
	}

	@Override
	public void entityCullingWithoutFrustum(Runnable extract) {
		extract.run();
	}
}
