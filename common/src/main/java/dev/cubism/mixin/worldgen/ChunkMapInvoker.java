package dev.cubism.mixin.worldgen;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface ChunkMapInvoker {
	@Invoker("getUpdatingChunkIfPresent")
	@Nullable ChunkHolder cubism$getUpdatingChunkIfPresent(long pos);

	@Invoker("getVisibleChunkIfPresent")
	@Nullable ChunkHolder cubism$getVisibleChunkIfPresent(long pos);
}
