package dev.cubism.client.compat.sodium;

import dev.cubism.client.compat.iris.IrisFaceUniforms;
import dev.cubism.client.compat.iris.IrisLink;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.cubism.client.SeamClient;
import dev.cubism.client.compat.sodium.mixin.ViewportAccessor;
import dev.cubism.cube.SeamLayout;
import java.util.function.Consumer;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.gl.device.RenderDevice;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.SortBehavior;
import net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting.trigger.CameraMovement;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.caffeinemc.mods.sodium.client.render.viewport.frustum.Frustum;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator;
import dev.cubism.client.render.SeamRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.jetbrains.annotations.Nullable;

/**
 * One Sodium section manager per face region. Sodium draws the sections around one camera, and the face regions lie
 * far apart in storage. The manager of the face that holds the camera is Sodium's own. Every other manager draws
 * from the position that the camera would have in its face, with the fold that turns its face to the camera face.
 */
public final class SeamFaces {
	/** The faces and space, whose chunks are empty but hold the entities and blocks around a camera there. */
	private static final int FACES = SeamLayout.SPACE + 1;
	private static final RenderSectionManager[] managers = new RenderSectionManager[FACES];
	private static final Vector3d[] position = new Vector3d[FACES];
	private static final int[][] motion = new int[FACES][];
	private static final boolean[] drawn = new boolean[FACES];
	// Index 1 is the Iris shadow pass, which draws with another frustum than the main pass.
	private static final Vector3d[][] seen = new Vector3d[2][FACES];
	private static final Matrix4f[][] lastView = new Matrix4f[2][FACES];
	private static final float[][] lastFog = new float[2][FACES];
	private static final float[] lastSun = new float[FACES];
	private static final FoldedCamera blockEntityCamera = new FoldedCamera();

	private static @Nullable ClientLevel level;
	private static int renderDistance;
	private static SortBehavior sortBehavior = SortBehavior.OFF;
	private static int primary = -1;
	/** The face whose manager runs or draws right now, or -1 while Sodium's own manager does. */
	private static int working = -1;

	private SeamFaces() {}

	public static void setWorking(int face) {
		working = face;
	}

	public static boolean active() {
		return primary >= 0;
	}

	public static int primary() {
		return primary;
	}

	public static void start(ClientLevel newLevel, int distance, SortBehavior sort, int face) {
		level = newLevel;
		renderDistance = distance;
		sortBehavior = sort;
		primary = face;
	}

	/** The face whose sections Sodium handles right now: a folded face inside {@link #drive} and {@link #draw}, else the camera face. */
	public static int currentFace() {
		return working >= 0 ? working : primary;
	}

	public static void setPrimary(int face) {
		primary = face;
	}

	public static int faceOfChunk(int chunkX) {
		SeamLayout layout = SeamClient.layout;
		return layout == null ? 0 : layout.regionOfX((chunkX << 4) + 8);
	}

	public static int faceOfCamera(Camera camera) {
		SeamLayout layout = SeamClient.layout;
		return layout == null ? 0 : layout.regionOfX((int) Math.floor(camera.getPosition().x));
	}

	/** Creates the manager on first use. Sodium allows that only inside its managed render code, as for its own manager. */
	public static RenderSectionManager manager(int face) {
		if (managers[face] == null) {
			try (CommandList commandList = RenderDevice.INSTANCE.createCommandList()) {
				managers[face] = new RenderSectionManager(level, renderDistance, sortBehavior, commandList);
			}
		}
		return managers[face];
	}

	public static @Nullable RenderSectionManager existing(int face) {
		return managers[face];
	}

	/** Destroys every manager but the one that Sodium destroys itself, and forgets all of them. */
	public static void destroyAllBut(@Nullable RenderSectionManager keep) {
		for (int f = 0; f < FACES; f++) {
			if (managers[f] != null && managers[f] != keep) {
				managers[f].destroy();
			}
			managers[f] = null;
			drawn[f] = false;
			position[f] = null;
			for (int s = 0; s < 2; s++) {
				seen[s][f] = null;
				lastView[s][f] = null;
			}
		}
		primary = -1;
		level = null;
	}

	public static void forEachManager(Consumer<RenderSectionManager> action) {
		for (RenderSectionManager manager : managers) {
			if (manager != null) {
				action.accept(manager);
			}
		}
	}

	/** The camera as it would stand in face {@code face}: the inverse of the motion that carries the face to the camera face. */
	private static Vector3d foldedCamera(int[] m, Vec3 camera) {
		double cx = camera.x - m[9], cy = camera.y - m[10], cz = camera.z - m[11];
		return new Vector3d(
			m[0] * cx + m[3] * cy + m[6] * cz,
			m[1] * cx + m[4] * cy + m[7] * cz,
			m[2] * cx + m[5] * cy + m[8] * cz);
	}

	/**
	 * Runs the frame of Sodium for every face but the primary one, from the position that the camera has there. Sodium
	 * redoes the visible sections when the camera moves or turns, or the projection or the fog changes, and so does each
	 * face. In the shadow pass Iris redoes them when the sun moves, and forbids a second pass over them.
	 */
	public static void drive(Camera camera, Viewport viewport, boolean spectator, boolean immediately, int maxUpdates) {
		SeamLayout layout = SeamClient.layout;
		boolean shadow = SeamClient.IRIS && IrisLink.shadowsActive();
		int s = shadow ? 1 : 0;
		Vec3 cameraPos = camera.getPosition();
		Matrix4f view = new Matrix4f(RenderSystem.getProjectionMatrix())
			.rotateX((float) Math.toRadians(camera.getXRot())).rotateY((float) Math.toRadians(camera.getYRot()));
		float fog = RenderSystem.getShaderFogEnd();
		for (int f = 0; f < FACES; f++) {
			drawn[f] = false;
			RenderSectionManager manager = managers[f];
			if (layout == null || manager == null || f == primary) {
				continue;
			}
			int[] m = layout.motion(f, primary);
			if (m[4] == -1 && !SeamClient.seesOpposite(layout, cameraPos, renderDistance * 16.0) || SeamClient.faceHidden(layout, cameraPos, f)) {
				continue;
			}
			Vector3d p = foldedCamera(m, cameraPos);
			double reach = (f == SeamLayout.SPACE ? SeamLayout.SPACE_HALF : layout.spacing / 2.0) + renderDistance * 16.0;
			if (Math.abs(p.x - layout.offsetX(f)) > reach || Math.abs(p.z) > reach) {
				continue;
			}
			working = f;
			Frustum frustum = new FoldedFrustum(((ViewportAccessor) (Object) viewport).cubism$frustum(), m);
			Viewport folded = new Viewport(frustum, p);

			Vector3d last = seen[s][f];
			boolean moved = last == null || !last.equals(p);
			if (moved || lastView[s][f] == null || !view.equals(lastView[s][f], 1.0E-4F) || fog != lastFog[s][f]) {
				manager.markGraphDirty();
			}
			if (lastView[s][f] == null) {
				lastView[s][f] = new Matrix4f();
			}
			lastView[s][f].set(view);
			lastFog[s][f] = fog;

			manager.prepareFrame(p);
			if (moved && last != null) {
				manager.processGFNIMovement(new CameraMovement(last, p));
			}
			seen[s][f] = p;
			position[f] = p;
			motion[f] = m;

			boolean sunMoved = false;
			if (shadow) {
				float sun = IrisLink.sunAngle();
				sunMoved = sun != lastSun[f];
				lastSun[f] = sun;
			}
			for (int i = 0; i < maxUpdates; i++) {
				if (manager.needsUpdate() || i == 0 && sunMoved) {
					manager.update(camera, folded, spectator);
				}
				manager.cleanupAndFlip();
				manager.updateChunks(immediately);
				manager.uploadChunks();
				if (shadow || !manager.needsUpdate()) {
					break;
				}
			}
			manager.finalizeRenderLists(folded);
			manager.tickVisibleRenders();
			drawn[f] = true;
		}
		working = -1;
	}

	private static ChunkRenderMatrices folded(ChunkRenderMatrices matrices, int[] m) {
		Matrix4f turn = new Matrix4f(m[0], m[3], m[6], 0, m[1], m[4], m[7], 0, m[2], m[5], m[8], 0, 0, 0, 0, 1);
		return new ChunkRenderMatrices(matrices.projection(), new Matrix4f(matrices.modelView()).mul(turn));
	}

	/** Sodium draws the solid and cutout terrain with the solid layer, and the translucent terrain with its own layer. */
	public static void draw(RenderType layer, ChunkRenderMatrices matrices) {
		boolean translucent = layer == RenderType.translucent();
		if (!translucent && layer != RenderType.solid()) {
			return;
		}
		// The shadow pass needs them too: the pack lays the water caustics out on the world x and z of each shadow vertex.
		boolean faceUniforms = SeamClient.IRIS;
		for (int f : translucent ? farthestFirst() : ALL_FACES) {
			if (!drawn[f]) {
				continue;
			}
			if (faceUniforms) {
				IrisFaceUniforms.beginFace(motion[f]);
			}
			working = f;
			ChunkRenderMatrices turned = folded(matrices, motion[f]);
			Vector3d p = position[f];
			RenderSectionManager manager = managers[f];
			if (translucent) {
				manager.renderLayer(turned, DefaultTerrainRenderPasses.TRANSLUCENT, p.x, p.y, p.z);
			} else {
				manager.renderLayer(turned, DefaultTerrainRenderPasses.SOLID, p.x, p.y, p.z);
				manager.renderLayer(turned, DefaultTerrainRenderPasses.CUTOUT, p.x, p.y, p.z);
			}
		}
		working = -1;
		if (faceUniforms) {
			IrisFaceUniforms.endFaces();
		}
	}

	private static final int[] ALL_FACES = java.util.stream.IntStream.range(0, FACES).toArray();

	/**
	 * The drawn faces, the face farthest from the camera first. Water writes depth, so water drawn first hides the water
	 * of a farther face behind it.
	 */
	private static int[] farthestFirst() {
		SeamLayout layout = SeamClient.layout;
		double[] distance = new double[FACES];
		for (int f = 0; f < FACES; f++) {
			if (drawn[f] && layout != null && f != SeamLayout.SPACE) {
				Vector3d p = position[f];
				distance[f] = Vector3d.length(p.x - layout.offsetX(f), p.y - layout.wedgeBoundaryY(layout.radius), p.z);
			}
		}
		int[] order = new int[FACES];
		for (int f = 0; f < FACES; f++) {
			int i = f;
			for (; i > 0 && distance[order[i - 1]] < distance[f]; i--) {
				order[i] = order[i - 1];
			}
			order[i] = f;
		}
		return order;
	}

	/**
	 * Draws the block entities of the faces that were drawn this frame, moved into the frame of the camera face. The
	 * dispatcher checks the distance of each to its camera, which stands in the frame of its face for that.
	 */
	public static void renderBlockEntities(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float tickDelta) {
		BlockEntityRenderDispatcher dispatcher = Minecraft.getInstance().getBlockEntityRenderDispatcher();
		Camera dispatcherCamera = dispatcher.camera;
		Vec3 cameraPos = camera.getPosition();
		try {
			for (int f = 0; f < FACES; f++) {
				if (!drawn[f]) {
					continue;
				}
				Vector3d p = position[f];
				blockEntityCamera.moveTo(new Vec3(p.x, p.y, p.z), camera);
				dispatcher.camera = blockEntityCamera;
				RenderSectionManager manager = managers[f];
				var lists = manager.getRenderLists().iterator(false);
				while (lists.hasNext()) {
					ChunkRenderList renderList = lists.next();
					RenderRegion region = renderList.getRegion();
					ByteIterator ids = renderList.sectionsWithEntitiesIterator();
					while (ids != null && ids.hasNext()) {
						RenderSection section = region.getSection(ids.nextByteAsInt());
						BlockEntity[] blockEntities = section == null ? null : section.getCulledBlockEntities();
						if (blockEntities != null) {
							for (BlockEntity blockEntity : blockEntities) {
								renderBlockEntity(dispatcher, blockEntity, poseStack, buffers, tickDelta, motion[f], cameraPos);
							}
						}
					}
				}
				for (RenderSection section : manager.getSectionsWithGlobalEntities()) {
					BlockEntity[] blockEntities = section.getGlobalBlockEntities();
					if (blockEntities != null) {
						for (BlockEntity blockEntity : blockEntities) {
							renderBlockEntity(dispatcher, blockEntity, poseStack, buffers, tickDelta, motion[f], cameraPos);
						}
					}
				}
			}
		} finally {
			dispatcher.camera = dispatcherCamera;
		}
	}

	private static void renderBlockEntity(BlockEntityRenderDispatcher dispatcher, BlockEntity blockEntity, PoseStack poseStack,
		MultiBufferSource buffers, float tickDelta, int[] toCamera, Vec3 camera) {
		BlockPos pos = blockEntity.getBlockPos();
		poseStack.pushPose();
		SeamRenderer.applyMotion(poseStack, toCamera, camera, true);
		poseStack.translate(pos.getX(), pos.getY(), pos.getZ());
		SeamRenderer.keepOwnLight(poseStack, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
		dispatcher.render(blockEntity, tickDelta, poseStack, buffers);
		poseStack.popPose();
	}

	/** A camera that only stands somewhere, for the distance checks of the block entity renderers. */
	private static final class FoldedCamera extends Camera {
		void moveTo(Vec3 pos, Camera real) {
			this.setPosition(pos);
			this.setRotation(real.getYRot(), real.getXRot());
		}
	}
}
