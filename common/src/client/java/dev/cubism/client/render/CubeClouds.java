package dev.cubism.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.cubism.seam.SeamInteraction;
import dev.cubism.cube.SeamLayout;
import dev.cubism.time.CubeTime;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * Cloud layers, one per face, that fold over the edges of the cube. Each layer stops at the wedge of its face. Each
 * layer is turned into the frame of the camera face like the chunks of the seam.
 *
 * <p>As in vanilla, one pattern of cells pans across the sky and never changes shape. It runs like a belt around the X
 * axis of the cube: cut the cloud shell with a plane of constant X, and on the faces UP, SOUTH, DOWN and NORTH the cut
 * is a square loop that the clouds slide along. The pattern is the belt unrolled: its rows go along X, and its columns
 * go along the loop, which wraps. The belt lines up across its four edges. EAST continues the pattern of UP over their
 * edge, and WEST continues DOWN, so the two move in opposite directions. Each lines up with the belt on that one edge
 * only. On every face the cell grid slides with the pattern, as vanilla slides its grid.
 *
 * <p>All state is used on the render thread only.
 */
public final class CubeClouds {
	private static final int CELL = 12;
	private static final float THICKNESS = 4.0F;
	/** Cells per side of the grid of a layer. A face at the cloud height is about 54 cells wide. */
	private static final int SIZE = 64;
	/** Vanilla clouds move this many blocks per tick. */
	private static final double SPEED = 0.03;
	/** The part of the pattern that is cloud, as in the vanilla cloud texture. */
	private static final double COVERAGE = 0.27;
	private static final long PATTERN_SEED = 0x636C6F7564L;
	/** The alpha of vanilla clouds. */
	private static final float ALPHA = 0.8F;
	/**
	 * The faces turn into each other about the center of the local block (0, 0, 0), not about its corner, as the seam
	 * motion does. Cube positions here are measured from that center.
	 */
	private static final double CENTER = 0.5;

	private static final @Nullable VertexBuffer[] LAYERS = new VertexBuffer[SeamLayout.FACES.length];
	/** What the mesh of each layer shows, to rebuild it only when that changes. */
	private static final long[] MESH_KEYS = new long[SeamLayout.FACES.length];
	private static final @Nullable CloudStatus[] MESH_STATUS = new CloudStatus[SeamLayout.FACES.length];

	/** The cloud cells of the unrolled belt: rows along X from {@link #firstRow}, columns along the loop. */
	private static boolean @Nullable [][] pattern;
	private static int firstRow;

	static {
		Arrays.fill(MESH_KEYS, Long.MIN_VALUE);
	}

	private CubeClouds() {}

	/**
	 * Draws the layers of the cube. Returns false outside the cube, where the vanilla layer draws. The camera and the
	 * matrices are those that vanilla draws its clouds with.
	 */
	public static boolean render(
		@Nullable ClientLevel level, @Nullable SeamLayout layout, Matrix4f modelView, Matrix4f projection, float partialTicks, Vec3 cameraPos
	) {
		ShaderInstance shader = CubeSky.cloudShader;
		if (layout == null || level == null) {
			return false;
		}
		float bottomY = level.effects().getCloudHeight();
		CloudStatus status = Minecraft.getInstance().options.getCloudsType();
		if (shader == null || Float.isNaN(bottomY) || status == CloudStatus.OFF) {
			return true;
		}
		// The loop at the cloud height must be a whole number of cells long, so that the pattern wraps on itself.
		// That needs a height in steps of 1.5 blocks over the center.
		double height = Math.round((bottomY - layout.centerY - CENTER) / 1.5) * 1.5;
		int loopCells = (int) Math.round(8.0 * height / CELL);
		// EAST and WEST continue the rows past the belt, as far as three times the height.
		int rows = 2 * Mth.ceil(3.0 * height / CELL) + 2;
		boolean[][] cells = pattern;
		if (cells == null || cells.length != rows || cells[0].length != loopCells) {
			cells = buildPattern(rows, loopCells);
			pattern = cells;
			firstRow = -rows / 2;
			Arrays.fill(MESH_KEYS, Long.MIN_VALUE);
		}
		int cameraFace = layout.regionOfX(Mth.floor(cameraPos.x));
		long loopTicks = Math.round(8.0 * height / SPEED);
		double drift = (Math.floorMod(level.getGameTime(), loopTicks) + partialTicks) * SPEED;
		double layerY = layout.centerY + CENTER + height;
		Vec3 cameraColor = level.getCloudColor(partialTicks);
		float orbit = CubeSky.orbit();
		float inner = layout.radius - CubeTime.EDGE_BLEND;

		FogRenderer.levelFogColor();
		for (int pass = status == CloudStatus.FANCY ? 0 : 1; pass < 2; pass++) {
			RenderType renderType = pass == 0 ? RenderType.cloudsDepthOnly() : RenderType.clouds();
			renderType.setupRenderState();
			// The cells of a layer are drawn from both sides, and the depth of the first pass hides the far ones.
			RenderSystem.disableCull();
			for (int face = 0; face < LAYERS.length; face++) {
				int[] toCamera = layout.motion(face, cameraFace);
				Vec3 camera = SeamInteraction.move(layout.motion(cameraFace, face), cameraPos);
				double localX = camera.x - layout.offsetX(face);
				double localZ = camera.z;
				int[] m = layout.rotation(face);
				// Each local axis runs along one pattern axis. The grid shifts so that its cell borders fall on the cell
				// borders of the pattern, which slide with the drift along the loop.
				double[] origin = patternAt(m, height, 0.0, 0.0);
				double[] alongX = patternAt(m, height, 1.0, 0.0);
				double[] alongZ = patternAt(m, height, 0.0, 1.0);
				double shiftX = gridShift(origin, alongX, drift);
				double shiftZ = gridShift(origin, alongZ, drift);
				int firstX = Mth.floor((-height - CELL - shiftX) / CELL);
				int firstZ = Mth.floor((-height - CELL - shiftZ) / CELL);
				long key = ((long) firstX << 32) ^ (firstZ & 0xFFFFFFFFL);
				if (pass == (status == CloudStatus.FANCY ? 0 : 1) && (MESH_KEYS[face] != key || MESH_STATUS[face] != status || LAYERS[face] == null)) {
					MESH_KEYS[face] = key;
					MESH_STATUS[face] = status;
					rebuild(face, m, height, drift, shiftX, shiftZ, firstX, firstZ, cells, status == CloudStatus.FANCY);
				}
				VertexBuffer mesh = LAYERS[face];
				if (mesh == null) {
					continue;
				}
				Matrix4f rotation = new Matrix4f(
					toCamera[0], toCamera[3], toCamera[6], 0,
					toCamera[1], toCamera[4], toCamera[7], 0,
					toCamera[2], toCamera[5], toCamera[8], 0,
					0, 0, 0, 1
				);
				// The texture matrix turns the face frame into the cube frame, and its column 3 is the direction toward the sun.
				Matrix4f toCube = new Matrix4f();
				for (int row = 0; row < 3; row++) {
					for (int column = 0; column < 3; column++) {
						toCube.setRowColumn(row, column, m[row * 3 + column]);
					}
				}
				toCube.setColumn(3, new Vector4f(CubeSky.sun(), 1.0F));
				Vec3 color = FaceLightmaps.cloudColor(level, face, cameraColor, partialTicks);
				shader.safeGetUniform("CloudOffset").set(
					(float) (firstX * CELL + shiftX - localX), (float) (layerY - camera.y), (float) (firstZ * CELL + shiftZ - localZ)
				);
				shader.safeGetUniform("CameraInFace").set((float) (localX - CENTER), (float) (camera.y - layout.centerY - CENTER), (float) (localZ - CENTER));
				shader.safeGetUniform("ToCube").set(toCube);
				shader.safeGetUniform("CubeParams").set(0.0F, 0.0F, orbit, inner);
				RenderSystem.setShaderColor((float) color.x, (float) color.y, (float) color.z, 1.0F);
				mesh.bind();
				mesh.drawWithShader(new Matrix4f(modelView).mul(rotation), projection, shader);
			}
			VertexBuffer.unbind();
			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			RenderSystem.enableCull();
			renderType.clearRenderState();
		}
		return true;
	}

	/**
	 * Builds the mesh of a layer. Cell (a, b) of a face spans local X from 12a + shiftX and local Z from 12b + shiftZ.
	 * The shifts put the cell borders on the pattern borders, so the pattern cell of each grid cell stays the same as
	 * the grid slides. The mesh is placed from the corner of cell (firstX, firstZ).
	 */
	private static void rebuild(
		int face, int[] m, double height, double drift, double shiftX, double shiftZ, int firstX, int firstZ, boolean[][] cells, boolean fancy
	) {
		boolean[] cloud = new boolean[SIZE * SIZE];
		for (int b = firstZ; b < firstZ + SIZE; b++) {
			for (int a = firstX; a < firstX + SIZE; a++) {
				double[] center = patternAt(m, height, a * CELL + CELL / 2.0 + shiftX, b * CELL + CELL / 2.0 + shiftZ);
				cloud[index(a, b)] = cell(cells, Mth.floor(center[0] / CELL), Mth.floor((center[1] - drift) / CELL));
			}
		}
		BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
		boolean any = false;
		for (int b = 0; b < SIZE; b++) {
			for (int a = 0; a < SIZE; a++) {
				if (!cloud[index(firstX + a, firstZ + b)]) {
					continue;
				}
				any = true;
				float x0 = a * CELL;
				float x1 = x0 + CELL;
				float z0 = b * CELL;
				float z1 = z0 + CELL;
				if (!fancy) {
					quad(builder, 1.0F, x0, 0.0F, z0, x1, 0.0F, z0, x1, 0.0F, z1, x0, 0.0F, z1);
					continue;
				}
				float top = THICKNESS;
				// The shades of vanilla: the bottom, the top, along Z and along X.
				quad(builder, 0.7F, x0, 0.0F, z0, x1, 0.0F, z0, x1, 0.0F, z1, x0, 0.0F, z1);
				quad(builder, 1.0F, x0, top, z0, x0, top, z1, x1, top, z1, x1, top, z0);
				if (a == 0 || !cloud[index(firstX + a - 1, firstZ + b)]) {
					quad(builder, 0.9F, x0, 0.0F, z0, x0, 0.0F, z1, x0, top, z1, x0, top, z0);
				}
				if (a == SIZE - 1 || !cloud[index(firstX + a + 1, firstZ + b)]) {
					quad(builder, 0.9F, x1, 0.0F, z0, x1, top, z0, x1, top, z1, x1, 0.0F, z1);
				}
				if (b == 0 || !cloud[index(firstX + a, firstZ + b - 1)]) {
					quad(builder, 0.8F, x0, 0.0F, z0, x0, top, z0, x1, top, z0, x1, 0.0F, z0);
				}
				if (b == SIZE - 1 || !cloud[index(firstX + a, firstZ + b + 1)]) {
					quad(builder, 0.8F, x0, 0.0F, z1, x1, 0.0F, z1, x1, top, z1, x0, top, z1);
				}
			}
		}
		if (LAYERS[face] != null) {
			LAYERS[face].close();
			LAYERS[face] = null;
		}
		MeshData mesh = builder.build();
		if (!any || mesh == null) {
			if (mesh != null) {
				mesh.close();
			}
			return;
		}
		VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
		buffer.bind();
		buffer.upload(mesh);
		VertexBuffer.unbind();
		LAYERS[face] = buffer;
	}

	private static void quad(
		BufferBuilder builder, float shade, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3
	) {
		builder.addVertex(x0, y0, z0).setColor(shade, shade, shade, ALPHA);
		builder.addVertex(x1, y1, z1).setColor(shade, shade, shade, ALPHA);
		builder.addVertex(x2, y2, z2).setColor(shade, shade, shade, ALPHA);
		builder.addVertex(x3, y3, z3).setColor(shade, shade, shade, ALPHA);
	}

	/**
	 * The pattern position of a point of the cloud layer of a face, from its local X and Z: the row coordinate, then
	 * the distance along the loop. On the belt the row coordinate is cube X, and the loop distance is zero at the center
	 * of UP and grows by twice the height per face, in the direction of X cross the face normal. A cap continues the
	 * rows of its belt face past their shared edge, with the same loop distance.
	 */
	private static double[] patternAt(int[] m, double height, double localX, double localZ) {
		double x = localX - CENTER;
		double z = localZ - CENTER;
		double cubeX = m[0] * x + m[1] * height + m[2] * z;
		double cubeY = m[3] * x + m[4] * height + m[5] * z;
		double cubeZ = m[6] * x + m[7] * height + m[8] * z;
		if (m[1] == 1) {
			return new double[] {2.0 * height - cubeY, cubeZ};
		}
		if (m[1] == -1) {
			return new double[] {-2.0 * height - cubeY, 4.0 * height - cubeZ};
		}
		double loopCenter = m[4] == 1 ? 0.0 : m[7] == 1 ? 2.0 * height : m[4] == -1 ? 4.0 * height : 6.0 * height;
		return new double[] {cubeX, loopCenter - m[7] * cubeY + m[4] * cubeZ};
	}

	/** The shift of the grid along one local axis, which runs along either the rows or the loop of the pattern. */
	private static double gridShift(double[] origin, double[] step, double drift) {
		double loop = step[1] - origin[1];
		return loop != 0.0 ? loop * (drift - origin[1]) : -(step[0] - origin[0]) * origin[0];
	}


	private static boolean cell(boolean[][] cells, int row, int column) {
		int i = row - firstRow;
		return i >= 0 && i < cells.length && cells[i][Math.floorMod(column, cells[i].length)];
	}


	private static int index(int x, int z) {
		return Math.floorMod(x, SIZE) + Math.floorMod(z, SIZE) * SIZE;
	}

	/**
	 * Clumps of short bars, longer along the loop than across it, like the clouds of the vanilla texture, which are
	 * longer along their motion.
	 */
	private static boolean[][] buildPattern(int rows, int columns) {
		RandomSource random = RandomSource.create(PATTERN_SEED);
		boolean[][] cells = new boolean[rows][columns];
		int filled = 0;
		int target = (int) (COVERAGE * rows * columns);
		while (filled < target) {
			int centerRow = random.nextInt(rows);
			int centerColumn = random.nextInt(columns);
			double spreadRow = 0.7 + random.nextDouble() * 1.5;
			double spreadColumn = spreadRow * (1.8 + random.nextDouble() * 0.8);
			int bars = 4 + random.nextInt(13);
			for (int bar = 0; bar < bars; bar++) {
				int row0 = (int) Math.round(centerRow + random.nextGaussian() * spreadRow);
				int column0 = (int) Math.round(centerColumn + random.nextGaussian() * spreadColumn);
				int thickness = 2 + random.nextInt(2);
				int length = 3 + random.nextInt(5);
				for (int row = row0; row < row0 + thickness; row++) {
					if (row < 0 || row >= rows) {
						continue;
					}
					for (int column = column0 - length / 2; column < column0 - length / 2 + length; column++) {
						int wrapped = Math.floorMod(column, columns);
						if (!cells[row][wrapped]) {
							cells[row][wrapped] = true;
							filled++;
						}
					}
				}
			}
		}
		return cells;
	}


	public static void close() {
		for (int face = 0; face < LAYERS.length; face++) {
			if (LAYERS[face] != null) {
				LAYERS[face].close();
				LAYERS[face] = null;
			}
		}
		Arrays.fill(MESH_KEYS, Long.MIN_VALUE);
	}
}
