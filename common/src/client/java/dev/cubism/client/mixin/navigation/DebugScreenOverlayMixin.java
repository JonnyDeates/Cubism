package dev.cubism.client.mixin.navigation;

import dev.cubism.client.ClientConfig;
import dev.cubism.client.SeamClient;
import dev.cubism.seam.SeamInteraction;
import dev.cubism.cube.SeamLayout;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * On the cube the position lines show cube coordinates: 0 0 0 is the block at the center of the cube, and X, Y and Z
 * are the same axes on every face. The storage position follows on its own line when the client option showStorageLine is on.
 */
@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayMixin {
	@ModifyReturnValue(method = "getGameInformation", at = @At("RETURN"))
	private List<String> cubism$cubeCoordinates(List<String> lines) {
		SeamLayout layout = SeamClient.layout;
		Entity camera = Minecraft.getInstance().getCameraEntity();
		// The reduced debug info has no position lines.
		int xyz = cubism$find(lines, "XYZ: ");
		int blockLine = cubism$find(lines, "Block: ");
		int facingLine = cubism$find(lines, "Facing: ");
		if (layout == null || camera == null || xyz < 0 || blockLine < 0 || facingLine < 0) {
			return lines;
		}
		int face = SeamInteraction.regionFace(layout, camera.getX(), camera.getZ());
		// Past the diagonal of its region, as under Steadfast, the camera is over the face that owns its position.
		int owner = face < 0 ? -1 : layout.crossingFace(camera.getX(), camera.getY(), camera.getZ(), 0.0);
		int shownFace = owner < 0 ? face : owner;
		if (face >= 0) {
			int[] m = layout.rotation(face);
			// The center of the cube is the center of a block, so positions turn about it and floor to the block position.
			double x = camera.getX() - layout.offsetX(face) - 0.5;
			double y = camera.getY() - layout.centerY - 0.5;
			double z = camera.getZ() - 0.5;
			BlockPos feet = camera.blockPosition();
			int[] block = new int[3];
			layout.toCube(face, feet.getX(), feet.getY(), feet.getZ(), block);
			Direction facing = camera.getDirection();
			Direction cubeFacing = Direction.getNearest(
				m[0] * facing.getStepX() + m[2] * facing.getStepZ(),
				m[3] * facing.getStepX() + m[5] * facing.getStepZ(),
				m[6] * facing.getStepX() + m[8] * facing.getStepZ()
			);
			lines.set(xyz, String.format(Locale.ROOT, "XYZ: %.3f / %.5f / %.3f",
				m[0] * x + m[1] * y + m[2] * z + 0.5, m[3] * x + m[4] * y + m[5] * z + 0.5, m[6] * x + m[7] * y + m[8] * z + 0.5));
			lines.set(blockLine, String.format(Locale.ROOT, "Block: %d %d %d", block[0], block[1] - layout.centerY, block[2]));
			lines.set(facingLine, String.format(Locale.ROOT, "Facing: %s (Towards %s %s) (%.1f / %.1f)", cubeFacing,
				cubeFacing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? "positive" : "negative",
				cubeFacing.getAxis().getName().toUpperCase(Locale.ROOT), Mth.wrapDegrees(camera.getYRot()), Mth.wrapDegrees(camera.getXRot())));
			if (ClientConfig.showStorageLine) {
				lines.add(blockLine + 1, String.format(Locale.ROOT, "Storage: %.3f / %.5f / %.3f (block %d %d %d)",
					camera.getX(), camera.getY(), camera.getZ(), feet.getX(), feet.getY(), feet.getZ()));
				facingLine++;
			}
		}
		int at = facingLine + 1;
		lines.add(at++, "Cube face: " + (shownFace < 0 ? "none" : shownFace == SeamLayout.SPACE ? "space" : SeamLayout.FACES[shownFace].name()));
		if (ClientConfig.showStorageLine && Minecraft.getInstance().level instanceof net.minecraft.client.multiplayer.ClientLevel clientLevel) {
			// Both lines walk every chunk near the camera: each frame, that was 13% of the render thread (#19).
			long now = net.minecraft.Util.getMillis();
			if (now - cubism$holesTime >= 500 || cubism$holesLines == null) {
				cubism$holesTime = now;
				cubism$holesLines = new String[] {cubism$holes(layout, clientLevel, camera), cubism$seamHoles(layout, clientLevel, camera)};
			}
			lines.add(at++, cubism$holesLines[0]);
			lines.add(at, cubism$holesLines[1]);
		}
		return lines;
	}

	@org.spongepowered.asm.mixin.Unique private static long cubism$holesTime;
	@org.spongepowered.asm.mixin.Unique private static String @Nullable [] cubism$holesLines;

	@org.spongepowered.asm.mixin.Unique
	private static int cubism$find(List<String> lines, String prefix) {
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).startsWith(prefix)) {
				return i;
			}
		}
		return -1;
	}

	/** The chunks within 10 of the camera that the client lacks, and with Sodium those it has but does not draw. */
	@org.spongepowered.asm.mixin.Unique
	private static String cubism$holes(SeamLayout layout, net.minecraft.client.multiplayer.ClientLevel level, Entity camera) {
		int cx = camera.getBlockX() >> 4;
		int cz = camera.getBlockZ() >> 4;
		StringBuilder missing = new StringBuilder();
		StringBuilder waiting = new StringBuilder();
		int missingCount = 0;
		int waitingCount = 0;
		for (int x = cx - 10; x <= cx + 10; x++) {
			for (int z = cz - 10; z <= cz + 10; z++) {
				if (!layout.inRegion(x * 16 + 8, z * 16 + 8)) {
					continue;
				}
				if (level.getChunkSource().getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null) {
					if (missingCount++ < 4) {
						missing.append(' ').append(x).append(',').append(z);
					}
				} else if (SeamClient.SODIUM && !dev.cubism.client.platform.ClientServices.COMPAT.sodiumChunkReady(level, x, z)) {
					if (waitingCount++ < 4) {
						waiting.append(' ').append(x).append(',').append(z);
					}
				}
			}
		}
		return "Chunks missing: " + missingCount + missing + " | not drawn: " + waitingCount + waiting;
	}

	/**
	 * The same for the whole set of neighbor-face chunks that the server sends, out to the full view distance. Each
	 * chunk shows as the face it is on and its distance from the camera in chunks, so a gap far off can be placed.
	 */
	@org.spongepowered.asm.mixin.Unique
	private static String cubism$seamHoles(SeamLayout layout, net.minecraft.client.multiplayer.ClientLevel level, Entity camera) {
		it.unimi.dsi.fastutil.longs.LongOpenHashSet chunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
		// The server sends one chunk past the view distance, see ChunkMapMixin.
		layout.collectNeighborChunks(camera.getBlockX(), camera.getBlockY(), camera.getBlockZ(), SeamClient.serverViewRadius + 1, chunks);
		int cameraFace = layout.regionOfX(camera.getBlockX());
		int[] missing = new int[SeamLayout.SPACE + 1];
		int[] waiting = new int[SeamLayout.SPACE + 1];
		int[] far = new int[SeamLayout.SPACE + 1];
		int[] cube = new int[3];
		int[] seen = new int[3];
		layout.toCube(cameraFace, camera.getBlockX(), camera.getBlockY(), camera.getBlockZ(), cube);
		for (long packed : chunks) {
			int x = net.minecraft.world.level.ChunkPos.getX(packed);
			int z = net.minecraft.world.level.ChunkPos.getZ(packed);
			int face = layout.regionOfX(x * 16 + 8);
			if (face == cameraFace) {
				continue;
			}
			boolean absent = level.getChunkSource().getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null;
			boolean notReady = !absent && SeamClient.SODIUM && !dev.cubism.client.platform.ClientServices.COMPAT.sodiumChunkReady(level, x, z);
			if (absent || notReady) {
				(absent ? missing : waiting)[face]++;
				layout.toStorage(face, cube[0], cube[1], cube[2], seen);
				int distance = (int) Math.sqrt(Math.pow((x * 16 + 8 - seen[0]) / 16.0, 2) + Math.pow((z * 16 + 8 - seen[2]) / 16.0, 2));
				far[face] = Math.max(far[face], distance);
			}
		}
		StringBuilder line = new StringBuilder("Seam chunks ").append(chunks.size()).append(':');
		for (int face = 0; face <= SeamLayout.SPACE; face++) {
			if (missing[face] + waiting[face] > 0) {
				line.append(' ').append(face == SeamLayout.SPACE ? "SPACE" : SeamLayout.FACES[face].name()).append(" missing ").append(missing[face])
					.append(" not drawn ").append(waiting[face]).append(" (to ").append(far[face]).append(')');
			}
		}
		return line.toString();
	}
}
