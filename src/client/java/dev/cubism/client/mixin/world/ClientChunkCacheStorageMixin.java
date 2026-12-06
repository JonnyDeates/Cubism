package dev.cubism.client.mixin.world;

import dev.cubism.client.SeamChunkStorageAccess;
import dev.cubism.client.SeamClient;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.atomic.AtomicReferenceArray;

@Mixin(targets = "net.minecraft.client.multiplayer.ClientChunkCache$Storage")
public abstract class ClientChunkCacheStorageMixin implements SeamChunkStorageAccess {
	@Shadow @Final AtomicReferenceArray<LevelChunk> chunks;
	@Shadow int chunkCount;

	@Shadow
	abstract int getIndex(int chunkX, int chunkZ);

	@Shadow
	protected abstract void replace(int index, @Nullable LevelChunk newChunk);

	// The cache makes a new storage when the view distance changes, and puts it in its field right after.
	@Inject(method = "<init>", at = @At("TAIL"))
	private void cubism$registerWithCache(ClientChunkCache cache, int radius, CallbackInfo ci) {
		((SeamChunkStorageAccess.Owner) cache).cubism$setStorage(this);
	}

	@Override
	public @Nullable LevelChunk cubism$detachIfSeam(int index, int centerX, int centerZ, int radius) {
		LevelChunk chunk = this.chunks.get(index);
		if (chunk == null || !SeamClient.isSeamChunk(chunk.getPos().x, chunk.getPos().z, centerX, centerZ, radius)) {
			return null;
		}
		// Vanilla drop also unloads the chunk from the level, which clears its block entities and light.
		if (this.chunks.compareAndSet(index, chunk, null)) {
			this.chunkCount--;
			return chunk;
		}
		return null;
	}

	@Override
	public void cubism$attach(LevelChunk chunk) {
		this.replace(this.getIndex(chunk.getPos().x, chunk.getPos().z), chunk);
	}

	@Override
	public int cubism$slotCount() {
		return this.chunks.length();
	}
}
