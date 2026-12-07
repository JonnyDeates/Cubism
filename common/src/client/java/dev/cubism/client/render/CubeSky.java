package dev.cubism.client.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.cubism.time.CubeTime;
import dev.cubism.time.CubeTimeLevel;
import dev.cubism.cube.SeamLayout;
import dev.cubism.system.SolarSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.CubicSampler;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * The air of the cube: a shell around the rounded cube, thick at the ground and thin at the build limit. The shader
 * walks each view ray through the shell. Every bit of air on the ray has the vanilla sky and fog color of the time
 * that the sun gives it there, so the sky over a neighbor face shows the day or night of that face. Where the ray
 * leaves the shell, space with its stars shows through.
 *
 * <p>Vanilla tints the fog with the sunrise and sunset glow when the camera looks toward the sun. That look changes
 * with the face the camera is on, so here each bit of air gets the glow toward the sun on its own horizon.
 *
 * <p>The colors come from a table of the vanilla timeline over one day, sampled each tick at the camera, so biome
 * and weather change them as in vanilla. All state here is used on the render thread only.
 */
public final class CubeSky {
	private static final int TABLE_SIZE = 96;

	/** The air over the stars. Its alpha is how much of the starlight the air hides. */
	private static @Nullable ShaderInstance airShader;
	/** The coarse planet, see {@link PlanetView}. */
	static @Nullable ShaderInstance planetShader;
	/** The cloud layers, see {@link CubeClouds}. */
	static @Nullable ShaderInstance cloudShader;

	private static @Nullable VertexBuffer box;
	private static @Nullable DynamicTexture table;
	// The colors of the table change at most once a tick. 96 times 4 attribute samples each frame were 7% of the
	// render thread (#19).
	private static long tableTick = Long.MIN_VALUE;
	private static float tableOrbit;
	private static @Nullable ClientLevel tableLevel;
	private static boolean active;
	private static final Matrix4f FRAME = new Matrix4f();
	private static final Vector3f SUN = new Vector3f();
	private static float radius;
	/** The air turns from the one of the face under the camera to the one of the whole planet over this height range. */
	private static final double ORBIT_START = 64.0;
	private static final double ORBIT_SPAN = 400.0;
	/** 0 on the ground, 1 well above the air: how much the sky is that of the planet seen from afar. */
	private static float orbit;
	/** The sky fog distance read at the middle of a face, the same wherever the camera is. */
	private static float planetSkyEnd = 1.0F;
	/** 0 below the top of the stratosphere, 1 {@link #FOG_CLEAR_SPAN} blocks above it or near the side limit to space: how far the weather is cleared. */
	private static float fogClear;
	/** Less than the height over the stratosphere where the camera goes to space (SeamLayout), which has no weather. */
	private static final double FOG_CLEAR_SPAN = 20.0;
	private static double sq(double v) {
		return v * v;
	}
	private static float starMax;
	private static float moonBrightness;

	private static @Nullable Matrix3f celestial;
	private static final Matrix3f TILT = new Matrix3f();
	private static final Vector3f SURFACE_UP = new Vector3f(0.0F, 1.0F, 0.0F);
	private static final Matrix4f CUBE_FROM_FEET = new Matrix4f();
	private static final Vector3f LAST_CUBE_CAMERA = new Vector3f();
	private static final Vector2f PLANE_SCROLL = new Vector2f();
	private static final Vector3f VIEW_UP = new Vector3f(0.0F, 1.0F, 0.0F);
	private static boolean cubeLevel;
	private static float core;
	/** The sky color of the full day at the camera, the brightest of the day. */
	private static final Vector3f DAY_SKY = new Vector3f();
	/** The brightest channel of {@link #DAY_SKY}. */
	private static float daySkyMax = 1.0E-4F;
	private static float centerY;

	private CubeSky() {}

	/** The sky frame in the camera face from the last extract, whose columns are the side, the sun and the axis of the sun. */
	public static @Nullable Matrix3f celestial() {
		return celestial;
	}

	/**
	 * The sky frame for shader packs that place the sun around +Y of the face frame. That up turns a quarter turn at an
	 * edge, so the frame is tilted until the surface normal under the camera is +Y. The elevation of the sun then agrees
	 * with the local time, but the sun turns in view where the camera crosses an edge.
	 */
	public static @Nullable Matrix3f tiltedCelestial() {
		return celestial == null ? null : new Matrix3f(TILT).mul(celestial);
	}

	/** How far along the ground the shadow map of a pack reaches at most, past the farthest shadow distance of the presets. */
	private static final float SHADOW_REACH = 256.0F;
	private static final float REACH_STEP = 8.0F;
	private static final int REACH_DIRECTIONS = 8;

	/**
	 * Which light a patched shader pack casts its one shadow map from: +1 for the sun, -1 for the moon opposite it. The pack
	 * lights each point by its own time of day, and a point lit by the other light than the map reads no shadows. Sunlight
	 * without shadows is a harsh glare, while moonlight without them hardly shows. So the map stays with the sun while any
	 * ground within its reach is lit by the sun. Near an edge that is ground on the next face, which can have day while
	 * the camera has night.
	 */
	public static float shadowLightSign() {
		if (celestial == null) {
			return 1.0F;
		}
		Vector3f sun = celestial.getColumn(1, new Vector3f());
		Vector3f axis = celestial.getColumn(2, new Vector3f());
		if (packLightIsSun(sun, axis, SURFACE_UP)) {
			return 1.0F;
		}
		// Walk away from the camera over the rounded shell at the height of the camera, in the directions around it.
		Matrix3f cubeFromFace = CUBE_FROM_FEET.get3x3(new Matrix3f());
		Matrix3f faceFromCube = new Matrix3f(cubeFromFace).transpose();
		Vector3f camera = CUBE_FROM_FEET.getTranslation(new Vector3f());
		Vector3f up = cubeFromFace.transform(new Vector3f(SURFACE_UP));
		float height = Math.max(camera.distance(clampToCore(camera)), 1.0F);
		Vector3f first = up.cross(Math.abs(up.y) < 0.9F ? new Vector3f(0.0F, 1.0F, 0.0F) : new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f()).normalize();
		Vector3f second = up.cross(first, new Vector3f());
		Vector3f point = new Vector3f();
		Vector3f direction = new Vector3f();
		Vector3f normal = new Vector3f();
		Vector3f faceNormal = new Vector3f();
		for (int i = 0; i < REACH_DIRECTIONS; i++) {
			double angle = i * 2.0 * Math.PI / REACH_DIRECTIONS;
			point.set(camera);
			direction.set(first).mul((float) Math.cos(angle)).fma((float) Math.sin(angle), second);
			for (float walked = REACH_STEP; walked <= SHADOW_REACH; walked += REACH_STEP) {
				point.fma(REACH_STEP, direction);
				Vector3f base = clampToCore(point);
				normal.set(point).sub(base).normalize();
				point.set(base).fma(height, normal);
				direction.fma(-direction.dot(normal), normal).normalize();
				if (packLightIsSun(sun, axis, faceFromCube.transform(normal, faceNormal))) {
					return 1.0F;
				}
			}
		}
		return -1.0F;
	}

	private static Vector3f clampToCore(Vector3f point) {
		return new Vector3f(Mth.clamp(point.x, -core, core), Mth.clamp(point.y, -core, core), Mth.clamp(point.z, -core, core));
	}

	/**
	 * Whether the pack lights ground with this up by the sun rather than the moon, in the face frame of the camera. It
	 * takes the time of day as cubismSunAngle and the timeAngle of the pack do. The pack turns its light over about 12
	 * degrees past sunset and before sunrise, not at the horizon.
	 */
	private static boolean packLightIsSun(Vector3f sun, Vector3f axis, Vector3f up) {
		double local = Math.acos(Mth.clamp(sun.dot(up) / 0.81649658, -1.0, 1.0));
		if (sun.dot(axis.cross(up, new Vector3f())) < 0.0F) {
			local = -local;
		}
		double d = Mth.frac(local / (2.0 * Math.PI));
		double sunAngle = Mth.frac((2.0 * d + 0.5 - Math.cos(d * Math.PI) * 0.5) / 3.0 + 0.25);
		double tAmin = Mth.frac(sunAngle - 0.033333333);
		double tAlin = tAmin < 0.433333333 ? tAmin * 1.15384615385 : tAmin * 0.882352941176 + 0.117647058824;
		double hA = tAlin > 0.5 ? 1.0 : 0.0;
		double tAfrc = Mth.frac(tAlin * 2.0);
		double tAfrs = tAfrc * tAfrc * (3.0 - 2.0 * tAfrc);
		double tAmix = hA < 0.5 ? 0.3 : -0.1;
		double timeAngle = (tAfrc * (1.0 - tAmix) + tAfrs * tAmix + hA) * 0.5;
		return timeAngle < 0.5325 || timeAngle > 0.9675;
	}

	public static void setCelestial(@Nullable Matrix3f frame) {
		celestial = frame;
	}

	/** The unit surface normal under the camera, in the face frame of the camera. */
	public static Vector3f surfaceUp() {
		return SURFACE_UP;
	}

	/**
	 * Sets the surface normal at a point of the camera face. It is set in every level, also where the cube has no sun,
	 * as the Nether shaders read it. Off the cube it is straight up.
	 */
	public static void setSurfaceUp(@Nullable SeamLayout layout, Vec3 body) {
		if (layout == null) {
			SURFACE_UP.set(0.0F, 1.0F, 0.0F);
			return;
		}
		double[] up = CubeTime.surfaceNormal(layout, body.x, body.y, body.z);
		SURFACE_UP.set((float) up[0], (float) up[1], (float) up[2]).normalize();
	}

	/**
	 * Sets the turn from the frame of the camera face to the one of the cube, the camera in the cube frame, and the up of
	 * the view. It is set in every cube level, as the Nether shaders read it.
	 */
	public static void setCubeFrame(SeamLayout layout, Vec3 camera, Vector3fc viewUp) {
		cubeLevel = true;
		VIEW_UP.set(viewUp);
		int face = layout.regionOfX(Mth.floor(camera.x));
		int[] m = layout.rotation(face);
		FRAME.identity();
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 3; column++) {
				FRAME.setRowColumn(row, column, m[row * 3 + column]);
			}
		}
		// About the center of the cube, which is the center of a block (see CubeTime.surfaceNormal).
		double x = camera.x - layout.offsetX(face) - 0.5;
		double y = camera.y - layout.centerY - 0.5;
		double z = camera.z - 0.5;
		Vector3f cube = new Vector3f((float) (m[0] * x + m[1] * y + m[2] * z), (float) (m[3] * x + m[4] * y + m[5] * z), (float) (m[6] * x + m[7] * y + m[8] * z));
		FRAME.setColumn(3, new Vector4f(cube, 1.0F));
		CUBE_FROM_FEET.set(FRAME);
		// The step of the camera, in the frame turned so that the up of the view is y. That frame turns smoothly over an
		// edge, while the frame of the camera face turns at once at a crossing. A jump of a teleport does not count.
		Vector3f step = cube.sub(LAST_CUBE_CAMERA, new Vector3f());
		if (step.lengthSquared() < 16.0F * 16.0F) {
			FRAME.get3x3(new Matrix3f()).transpose().transform(step);
			new Quaternionf().rotationTo(VIEW_UP, new Vector3f(0.0F, 1.0F, 0.0F)).transform(step);
			PLANE_SCROLL.add(step.x, step.z);
		}
		LAST_CUBE_CAMERA.set(cube);
	}

	/**
	 * How far the camera went over the ground, in the frame turned so that the up of the view is y. Effects of a shader
	 * pack that lie on a plane over the camera scroll with it in place of the x and z of the camera, which jump at a
	 * crossing.
	 */
	public static Vector2fc planeScroll() {
		return PLANE_SCROLL;
	}

	/**
	 * The up of the view in the face frame of the camera, as the edge camera turns it over an edge. The plane effects lie
	 * under it, so that they turn with the ground the view shows. The up of the time of day turns over a much wider band.
	 */
	public static Vector3fc viewUp() {
		return VIEW_UP;
	}

	/** True in every level of the cube, the Nether too, from the last frame. */
	public static boolean cubeLevel() {
		return cubeLevel;
	}

	/** Off the cube the plane is the flat ground, and the scroll is the x and z of the camera, as the pack has them. */
	public static void setFlatScroll(Vec3 camera) {
		cubeLevel = false;
		VIEW_UP.set(0.0F, 1.0F, 0.0F);
		PLANE_SCROLL.set((float) camera.x, (float) camera.z);
		// The next cube level starts from a jump, which does not count.
		LAST_CUBE_CAMERA.set(Float.MAX_VALUE);
	}

	/** Takes a position relative to the camera in the face frame of the camera to cube coordinates about the center. */
	public static Matrix4f cubeFromFeet() {
		return CUBE_FROM_FEET;
	}

	/** Half the size of the box whose rounded shells are the levels of equal height over the cube. */
	public static float core() {
		return core;
	}

	public static float centerY() {
		return centerY;
	}

	/** The way a loader adds a core shader, which loads with the shaders of vanilla. */
	@FunctionalInterface
	public interface ShaderRegistry {
		void register(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> loaded) throws IOException;
	}

	/** Registers the shaders of the cube sky, the planet and the clouds. The loader calls it when the shaders load. */
	public static void registerShaders(ShaderRegistry registry) throws IOException {
		registry.register(ResourceLocation.fromNamespaceAndPath("cubism", "air"), DefaultVertexFormat.POSITION, shader -> airShader = shader);
		registry.register(ResourceLocation.fromNamespaceAndPath("cubism", "planet"), DefaultVertexFormat.POSITION_COLOR, shader -> planetShader = shader);
		registry.register(ResourceLocation.fromNamespaceAndPath("cubism", "clouds"), DefaultVertexFormat.POSITION_COLOR, shader -> cloudShader = shader);
	}

	public static boolean active() {
		return active;
	}

	/** Brightness of the moon: full at night, faint on a day sky. */
	public static float moonBrightness() {
		return moonBrightness;
	}

	public static Vector3fc daySky() {
		return DAY_SKY;
	}

	/** 0 on the ground, 1 well above the air: how far the camera is into orbit. */
	public static float orbit() {
		return orbit;
	}

	public static float fogClear() {
		return fogClear;
	}

	/** The direction toward the sun in the cube frame. */
	public static Vector3fc sun() {
		return SUN;
	}

	public static float starMax() {
		return starMax;
	}


	/** The colors of the biomes around a position, blended as vanilla blends them for the sky or the fog. */
	private static Vec3 biomeColor(ClientLevel level, Vec3 pos, boolean sky) {
		BiomeManager biomes = level.getBiomeManager();
		return CubicSampler.gaussianSampleVec3(pos.subtract(2.0, 2.0, 2.0).scale(0.25), (x, y, z) -> {
			Biome biome = biomes.getNoiseBiomeAtQuart(x, y, z).value();
			return Vec3.fromRGB24(sky ? biome.getSkyColor() : biome.getFogColor());
		});
	}

	/** The sky color of vanilla (ClientLevel.getSkyColor) for blended biome colors at a time of day. */
	private static Vector3f skyAt(ClientLevel level, Vec3 biome, float timeOfDay, float partialTicks) {
		float brightness = Mth.clamp(Mth.cos(timeOfDay * Mth.TWO_PI) * 2.0F + 0.5F, 0.0F, 1.0F);
		Vector3f color = new Vector3f((float) biome.x, (float) biome.y, (float) biome.z).mul(brightness);
		float rain = level.getRainLevel(partialTicks);
		if (rain > 0.0F) {
			float gray = (color.x * 0.3F + color.y * 0.59F + color.z * 0.11F) * 0.6F;
			float keep = 1.0F - rain * 0.75F;
			color.mul(keep).add(gray * (1.0F - keep), gray * (1.0F - keep), gray * (1.0F - keep));
		}
		float thunder = level.getThunderLevel(partialTicks);
		if (thunder > 0.0F) {
			float gray = (color.x * 0.3F + color.y * 0.59F + color.z * 0.11F) * 0.2F;
			float keep = 1.0F - thunder * 0.75F;
			color.mul(keep).add(gray * (1.0F - keep), gray * (1.0F - keep), gray * (1.0F - keep));
		}
		int flash = level.getSkyFlashTime();
		if (flash > 0) {
			float f = Math.min(flash - partialTicks, 1.0F) * 0.45F;
			color.mul(1.0F - f).add(0.8F * f, 0.8F * f, f);
		}
		return color;
	}

	/** The fog color of vanilla (FogRenderer.setupColor) for blended biome colors at a time of day, before the tints of the camera. */
	private static Vector3f fogAt(ClientLevel level, Vec3 biome, float timeOfDay, float partialTicks) {
		float brightness = Mth.clamp(Mth.cos(timeOfDay * Mth.TWO_PI) * 2.0F + 0.5F, 0.0F, 1.0F);
		Vec3 fog = level.effects().getBrightnessDependentFogColor(biome, brightness);
		Vector3f color = new Vector3f((float) fog.x, (float) fog.y, (float) fog.z);
		float rain = level.getRainLevel(partialTicks);
		if (rain > 0.0F) {
			color.mul(1.0F - rain * 0.5F, 1.0F - rain * 0.5F, 1.0F - rain * 0.4F);
		}
		float thunder = level.getThunderLevel(partialTicks);
		if (thunder > 0.0F) {
			color.mul(1.0F - thunder * 0.5F);
		}
		return color;
	}

	/** The star brightness of vanilla (ClientLevel.getStarBrightness) at a time of day. */
	private static float starsAt(float timeOfDay) {
		float stars = Mth.clamp(1.0F - (Mth.cos(timeOfDay * Mth.TWO_PI) * 2.0F + 0.25F), 0.0F, 1.0F);
		return stars * stars * 0.5F;
	}

	/** The sunrise and sunset glow of vanilla at a time of day, with its strength in w. */
	private static Vector4f glowAt(ClientLevel level, float timeOfDay, float partialTicks) {
		float[] glow = level.effects().getSunriseColor(timeOfDay, partialTicks);
		return glow == null ? new Vector4f() : new Vector4f(glow[0], glow[1], glow[2], glow[3]);
	}

	private static void setPixel(DynamicTexture texture, int x, int y, float a, float r, float g, float b) {
		texture.getPixels().setPixelRGBA(x, y, FastColor.ABGR32.fromArgb32(FastColor.ARGB32.colorFromFloat(
			Mth.clamp(a, 0.0F, 1.0F), Mth.clamp(r, 0.0F, 1.0F), Mth.clamp(g, 0.0F, 1.0F), Mth.clamp(b, 0.0F, 1.0F))));
	}

	/**
	 * Fills the table with the colors of one day. The biome colors do not change with the time, so they are blended once,
	 * and the colors of each time follow from them as vanilla works them out.
	 */
	private static void fillTable(ClientLevel level, DynamicTexture texture, Vec3 sample, Vec3 planet, float partialTicks) {
		float maxStars = 0.0F;
		float maxSky = 1.0E-4F;
		Vec3 sampleSky = biomeColor(level, sample, true);
		Vec3 sampleFog = biomeColor(level, sample, false);
		cameraBiomeSky = sampleSky;
		// The colors of a biome belong to the ground under the camera. The planet seen from afar has one set, read at the
		// same place whatever the camera is over, or the whole sky changes where the camera crosses a biome.
		Vec3 planetSky = orbit > 0.0F ? biomeColor(level, planet, true) : sampleSky;
		Vec3 planetFog = orbit > 0.0F ? biomeColor(level, planet, false) : sampleFog;
		Vec3 skyBiome = sampleSky.lerp(planetSky, orbit);
		Vec3 fogBiome = sampleFog.lerp(planetFog, orbit);
		for (int i = 0; i < TABLE_SIZE; i++) {
			float timeOfDay = level.dimensionType().timeOfDay((long) i * CubeTime.DAY_TICKS / TABLE_SIZE);
			Vector3f sky = skyAt(level, skyBiome, timeOfDay, partialTicks);
			Vector3f fog = fogAt(level, fogBiome, timeOfDay, partialTicks);
			float stars = starsAt(timeOfDay);
			Vector4f glow = glowAt(level, timeOfDay, partialTicks);
			setPixel(texture, i, 0, stars, sky.x, sky.y, sky.z);
			setPixel(texture, i, 1, 1.0F, fog.x, fog.y, fog.z);
			setPixel(texture, i, 2, glow.w, glow.x, glow.y, glow.z);
			maxStars = Math.max(maxStars, stars);
			float brightest = Math.max(sky.x, Math.max(sky.y, sky.z));
			if (brightest > maxSky) {
				maxSky = brightest;
				DAY_SKY.set(sky);
			}
		}
		texture.upload();
		// The upload sets the texture to nearest and repeat. The shader reads the times between the samples.
		texture.setFilter(true, false);
		starMax = Math.max(maxStars, 0.01F);
		daySkyMax = maxSky;
	}

	/** The biome sky color under the camera, from the last fill of the table. */
	private static Vec3 cameraBiomeSky = Vec3.ZERO;

	/**
	 * Samples the colors of the day and the position of the camera and the sun for the next frame. The local time and
	 * the up come from the body center, the same point the rest of the frame reads its local time at.
	 */
	public static void extract(ClientLevel level, Vec3 camera, Vec3 body, double ticks, float partialTicks) {
		SeamLayout layout = SeamLayout.of(level);
		CubeTime.State time = ((CubeTimeLevel) level).cubism$cubeTime();
		active = layout != null && time != null;
		if (!active) {
			return;
		}
		// A shader pack reads the texture of the planet on the ground too, for its auroras.
		PlanetView.prepare();
		Vec3 sample = layout.ownerStorage(camera);
		Vec3 planet = new Vec3(layout.offsetX(0) + 0.5, layout.centerY + layout.radius, 0.5);
		DynamicTexture texture = table;
		if (texture == null) {
			texture = new DynamicTexture(TABLE_SIZE, 3, false);
			table = texture;
		}
		if (level.getGameTime() != tableTick || orbit != tableOrbit || level != tableLevel) {
			tableTick = level.getGameTime();
			tableOrbit = orbit;
			tableLevel = level;
			fillTable(level, texture, sample, planet, partialTicks);
		}
		radius = layout.radius;
		// The cube frame and the surface up of the camera are set for this frame already.
		TILT.rotation(new Quaternionf().rotationTo(SURFACE_UP, new Vector3f(0.0F, 1.0F, 0.0F)));
		core = layout.radius - CubeTime.EDGE_BLEND;
		centerY = layout.centerY;

		// The fog of vanilla at the camera follows the local time there, which the shader needs to match the horizon.
		long cameraTicks = Math.floorMod((long) ticks + CubeTime.offsetTicks(layout, body.x, body.y, body.z), CubeTime.DAY_TICKS);
		double cubeX = FRAME.m30();
		double cubeY = FRAME.m31();
		double cubeZ = FRAME.m32();
		FRAME.m33(cameraTicks);
		// How high the camera is over the rounded cube, from cloud height to well past the top of the air.
		double over = Math.sqrt(sq(cubeX - Math.clamp(cubeX, -core, core)) + sq(cubeY - Math.clamp(cubeY, -core, core))
			+ sq(cubeZ - Math.clamp(cubeZ, -core, core))) - CubeTime.EDGE_BLEND - ORBIT_START;
		orbit = (float) Mth.smoothstep(Mth.clamp((float) (over / ORBIT_SPAN), 0.0F, 1.0F));
		double aboveAir = over + ORBIT_START - (layout.stratosphereTop() - layout.radius);
		// Near an edge an entity moves to space by its side distance, before it is over the stratosphere.
		double ax = Math.abs(cubeX);
		double ay = Math.abs(cubeY);
		double az = Math.abs(cubeZ);
		double side = Math.max(Math.min(ax, ay), Math.min(Math.max(ax, ay), az));
		double toSide = side - layout.sideSpaceLevel() + 4.0 + FOG_CLEAR_SPAN;
		fogClear = (float) Mth.smoothstep(Mth.clamp((float) (Math.max(aboveAir, toSide) / FOG_CLEAR_SPAN), 0.0F, 1.0F));
		double[] sun = CubeTime.sunDirection(ticks);
		SUN.set(sun[0], sun[1], sun[2]);

		Vector3f cameraSky = skyAt(level, cameraBiomeSky, level.dimensionType().timeOfDay(cameraTicks), partialTicks);
		float daylight = Math.max(cameraSky.x, Math.max(cameraSky.y, cameraSky.z)) / daySkyMax;
		// The sky fog of vanilla ends at the render distance, wherever the camera is.
		planetSkyEnd = Minecraft.getInstance().gameRenderer.getRenderDistance();
		// From orbit the moon is lit by the sun whatever the local time under the camera is.
		moonBrightness = Mth.lerp(orbit, 1.0F - 0.85F * Mth.clamp(daylight, 0.0F, 1.0F), 1.0F);
		extractOtherPlanets(level, new Vector3d(cubeX, cubeY, cubeZ), ticks);
	}

	/**
	 * A planet to draw in the sky: its mesh, the frame that turns the camera face frame into its cube frame with the
	 * camera in that frame, and its {@code CubeParams}.
	 */
	private record SkyPlanet(PlanetView.Mesh mesh, Matrix4f frame, Vector4f params, double distance) {}

	/** The least half width of another planet in the sky, in radians: about a third of a degree. */
	private static final double MIN_PLANET_ANGLE = 0.006;

	/** The other planets of the solar system, where the system puts them for the camera. Render thread only. */
	private static final List<SkyPlanet> OTHER_PLANETS = new ArrayList<>();

	/**
	 * Places the other planets of the solar system around the camera. Each one draws with the planet shader as the
	 * planet of the camera does, in its own cube frame, and its sun is in the same direction of its frame, as
	 * {@link SolarSystem#toCube} has it. Like the moon, they are faint on the day sky and clear at night and in space.
	 */
	private static void extractOtherPlanets(ClientLevel level, Vector3d camera, double ticks) {
		OTHER_PLANETS.clear();
		SolarSystem system = SolarSystem.client();
		SolarSystem.Orbit here = system == null ? null : system.orbit(level.dimension());
		if (here == null) {
			return;
		}
		float cameraTicks = FRAME.m33();
		for (SolarSystem.Orbit other : system.orbits()) {
			if (other == here) {
				continue;
			}
			PlanetView.Mesh mesh = PlanetView.mesh(other.dimension());
			if (mesh == null) {
				continue;
			}
			Vector3d at = SolarSystem.between(here, other, camera, ticks);
			Matrix3d turn = SolarSystem.turn(here, other, ticks);
			Matrix4f frame = new Matrix4f();
			// Columns 0-2: the camera face frame into the cube frame of this planet, the face rotation and then the turn.
			for (int row = 0; row < 3; row++) {
				for (int column = 0; column < 3; column++) {
					double value = 0.0;
					for (int k = 0; k < 3; k++) {
						value += turn.get(k, row) * FRAME.getRowColumn(k, column);
					}
					frame.setRowColumn(row, column, (float) value);
				}
			}
			// A far planet draws at least this wide, as if the camera were nearer along the same line, so it shows as a
			// bright point and not as less than a pixel.
			double distance = at.length();
			double shown = Math.min(distance, other.planetRadius() / MIN_PLANET_ANGLE);
			Vector3d eye = new Vector3d(at).mul(shown / distance);
			frame.setColumn(3, new Vector4f((float) eye.x, (float) eye.y, (float) eye.z, cameraTicks));
			OTHER_PLANETS.add(new SkyPlanet(mesh, frame, new Vector4f(other.planetRadius(), starMax, moonBrightness, planetSkyEnd), distance));
		}
	}

	private static void setUniforms(ShaderInstance shader) {
		shader.safeGetUniform("CubeFrame").set(FRAME);
		shader.safeGetUniform("CubeParams").set(radius, starMax, orbit, planetSkyEnd);
		shader.safeGetUniform("SunDirection").set(SUN.x, SUN.y, SUN.z);
	}

	/**
	 * Draws black space, the stars over it at the brightest of the day, and the air over them, in place of the sky
	 * disc of vanilla. Returns false when the air cannot draw yet.
	 */
	public static boolean renderSky(Matrix4f modelView, Matrix4f projection, VertexBuffer stars) {
		DynamicTexture texture = table;
		ShaderInstance shader = airShader;
		Matrix3f frame = celestial;
		if (texture == null || shader == null || frame == null) {
			return false;
		}
		VertexBuffer vertices = box;
		if (vertices == null) {
			vertices = buildBox();
			box = vertices;
		}
		// The camera is inside the box, so the faces it sees turn their backs to it.
		RenderSystem.disableCull();
		float fogStart = RenderSystem.getShaderFogStart();
		// Space and the stars are past the air, which brings the fog of the sky.
		RenderSystem.setShaderFogStart(Float.MAX_VALUE);
		RenderSystem.setShaderColor(0.0F, 0.0F, 0.0F, 1.0F);
		vertices.bind();
		vertices.drawWithShader(modelView, projection, GameRenderer.getPositionShader());
		RenderSystem.enableBlend();
		RenderSystem.blendFuncSeparate(
			GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
		);
		RenderSystem.setShaderColor(starMax, starMax, starMax, starMax);
		stars.bind();
		stars.drawWithShader(new Matrix4f(modelView).rotate(new Quaternionf().setFromNormalized(frame)), projection, GameRenderer.getPositionShader());
		RenderSystem.setShaderFogStart(fogStart);
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		// The air color is premultiplied by its alpha.
		RenderSystem.blendFuncSeparate(
			GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
			GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
		);
		RenderSystem.setShaderTexture(0, texture.getId());
		setUniforms(shader);
		vertices.bind();
		vertices.drawWithShader(modelView, projection, shader);
		VertexBuffer.unbind();
		RenderSystem.defaultBlendFunc();
		RenderSystem.enableCull();
		return true;
	}

	/**
	 * Draws the other planets of the solar system, and the coarse planet of the camera when the camera is in orbit, over
	 * the sun and the moon. The pass has no depth, so the planets draw from the farthest to the nearest.
	 */
	public static void renderPlanet(Matrix4f modelView, Matrix4f projection) {
		ShaderInstance shader = planetShader;
		if (shader == null) {
			return;
		}
		List<SkyPlanet> planets = new ArrayList<>(OTHER_PLANETS);
		PlanetView.Mesh own = orbit > 0.0F ? PlanetView.mesh() : null;
		if (own != null) {
			Vector3f camera = FRAME.getTranslation(new Vector3f());
			planets.add(new SkyPlanet(own, new Matrix4f(FRAME), new Vector4f(radius, starMax, orbit, planetSkyEnd), camera.length()));
		}
		if (planets.isEmpty()) {
			return;
		}
		planets.sort(Comparator.comparingDouble(SkyPlanet::distance).reversed());
		float[] color = RenderSystem.getShaderColor().clone();
		RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		for (SkyPlanet planet : planets) {
			drawPlanet(shader, planet, modelView, projection);
		}
		VertexBuffer.unbind();
		// The sun and the moon of vanilla draw added to the sky.
		RenderSystem.blendFuncSeparate(
			GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO
		);
		RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
	}

	private static void drawPlanet(ShaderInstance shader, SkyPlanet planet, Matrix4f modelView, Matrix4f projection) {
		shader.safeGetUniform("CubeFrame").set(planet.frame());
		shader.safeGetUniform("CubeParams").set(planet.params().x, planet.params().y, planet.params().z, planet.params().w);
		shader.safeGetUniform("SunDirection").set(SUN.x, SUN.y, SUN.z);
		// The pass has no depth, so the faces draw from the farthest to the nearest.
		SeamLayout layout = planet.mesh().layout;
		Vector3f camera = planet.frame().getTranslation(new Vector3f());
		Integer[] order = new Integer[SeamLayout.FACES.length];
		double[] distance = new double[order.length];
		for (int face = 0; face < order.length; face++) {
			int[] m = layout.rotation(face);
			double dx = m[1] * layout.radius - camera.x;
			double dy = m[4] * layout.radius - camera.y;
			double dz = m[7] * layout.radius - camera.z;
			distance[face] = dx * dx + dy * dy + dz * dz;
			order[face] = face;
		}
		java.util.Arrays.sort(order, (a, b) -> Double.compare(distance[b], distance[a]));
		for (int face : order) {
			VertexBuffer mesh = planet.mesh().face(face);
			if (mesh != null) {
				mesh.bind();
				mesh.drawWithShader(modelView, projection, shader);
			}
		}
	}

	/** A box around the camera. The shader turns each pixel of it into a view ray. */
	private static VertexBuffer buildBox() {
		BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
		float s = 50.0F;
		for (int axis = 0; axis < 3; axis++) {
			for (int sign = -1; sign <= 1; sign += 2) {
				Vector3f[] corners = new Vector3f[4];
				for (int c = 0; c < 4; c++) {
					float u = (c == 1 || c == 2) ? s : -s;
					float v = c >= 2 ? s : -s;
					float[] p = new float[3];
					p[axis] = sign * s;
					p[(axis + 1) % 3] = u;
					p[(axis + 2) % 3] = v;
					corners[c] = new Vector3f(p[0], p[1], p[2]);
				}
				for (int index : new int[] {0, 1, 2, 0, 2, 3}) {
					builder.addVertex(corners[index].x, corners[index].y, corners[index].z);
				}
			}
		}
		VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
		buffer.bind();
		buffer.upload(builder.buildOrThrow());
		VertexBuffer.unbind();
		return buffer;
	}
}
