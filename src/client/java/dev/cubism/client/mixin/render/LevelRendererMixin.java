package dev.cubism.client.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.cubism.client.debug.LoadTraceClient;
import dev.cubism.client.SeamClient;
import dev.cubism.client.render.CubeClouds;
import dev.cubism.client.render.CubeWeather;
import dev.cubism.client.render.SeamRenderer;
import dev.cubism.seam.SeamInteraction;
import dev.cubism.cube.SeamLayout;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.SortedSet;

/** Gathers the seam terrain next to the vanilla terrain, draws it with each vanilla terrain layer, and draws the rest of the seams. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private EntityRenderDispatcher entityRenderDispatcher;
	@Shadow @Final private BlockEntityRenderDispatcher blockEntityRenderDispatcher;
	@Shadow @Final private RenderBuffers renderBuffers;
	@Shadow @Final private Long2ObjectMap<SortedSet<BlockDestructionProgress>> destructionProgress;
	@Shadow private ClientLevel level;
	@Shadow private ViewArea viewArea;
	@Shadow private int ticks;

	/**
	 * True while a block change marks sections dirty. Seam sections rebuild those first, because a light update can
	 * wait but a changed block shows at once. A piston block that moves onto the next face is a block entity there,
	 * and it showed only after the rebuild, when its move was over.
	 */
	@Unique private boolean cubism$blockChanging;

	@Inject(method = {"blockChanged", "setBlocksDirty"}, at = @At("HEAD"))
	private void cubism$startBlockChange(CallbackInfo ci) {
		this.cubism$blockChanging = true;
	}

	@Inject(method = {"blockChanged", "setBlocksDirty"}, at = @At("RETURN"))
	private void cubism$endBlockChange(CallbackInfo ci) {
		this.cubism$blockChanging = false;
	}

	/**
	 * Block and light changes in seam sections reach this method too, but vanilla only knows its own view area. The
	 * view area of vanilla wraps around, so a section outside it would mark the section that holds its slot, which
	 * then compiled again for nothing.
	 */
	@Inject(method = "setSectionDirty(IIIZ)V", at = @At("HEAD"), cancellable = true)
	private void cubism$markSeamDirty(int sectionX, int sectionY, int sectionZ, boolean playerChanged, CallbackInfo ci) {
		boolean urgent = playerChanged || this.cubism$blockChanging;
		LoadTraceClient.count("dirty.sections");
		SeamRenderer.markDirty(sectionX, sectionY, sectionZ, urgent);
		SeamRenderer.markAcrossSeamDirty(sectionX, sectionY, sectionZ, urgent);
		if (SeamClient.layout != null && this.viewArea != null) {
			BlockPos origin = SectionPos.of(sectionX, sectionY, sectionZ).origin();
			SectionRenderDispatcher.RenderSection section = ((ViewAreaAccessor) this.viewArea).cubism$getRenderSectionAt(origin);
			if (section != null && !section.getOrigin().equals(origin)) {
				ci.cancel();
			}
		}
	}

	@Inject(method = "allChanged", at = @At("HEAD"))
	private void cubism$resetSeams(CallbackInfo ci) {
		SeamRenderer.reset();
	}

	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;compileSections(Lnet/minecraft/client/Camera;)V"))
	private void cubism$prepareSeams(
		DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f modelView,
		Matrix4f projection, CallbackInfo ci, @Local Frustum frustum
	) {
		if (SeamClient.SODIUM) {
			return;
		}
		LevelRenderer self = (LevelRenderer) (Object) this;
		Vec3 cameraPos = camera.getPosition();
		SeamRenderer.hideOtherFacesFromVanilla(self, cameraPos);
		SeamRenderer.prepareFrame(self, BlockPos.containing(cameraPos), cameraPos, frustum);
	}

	@WrapOperation(
		method = "renderLevel",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V")
	)
	private void cubism$renderSeamLayer(
		LevelRenderer self, RenderType renderType, double cameraX, double cameraY, double cameraZ, Matrix4f modelView, Matrix4f projection,
		Operation<Void> original
	) {
		original.call(self, renderType, cameraX, cameraY, cameraZ, modelView, projection);
		if (!SeamClient.SODIUM) {
			SeamRenderer.renderLayer(self, modelView, (x, y, z, matrix) -> original.call(self, renderType, x, y, z, matrix, projection));
		}
	}

	@WrapOperation(
		method = "renderLevel",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z")
	)
	private boolean cubism$skipOtherRegion(
		EntityRenderDispatcher dispatcher, Entity entity, Frustum frustum, double camX, double camY, double camZ, Operation<Boolean> original
	) {
		if (SeamRenderer.inOtherRegion(entity, camX, camZ) || SeamRenderer.torn(entity)) {
			return false;
		}
		return original.call(dispatcher, entity, frustum, camX, camY, camZ);
	}

	/**
	 * The thick fog of the Nether ends 64 blocks away, and the walls of the hollow cube face each other from twice its
	 * radius, so it hid every wall but the one under the player. The fog of the render distance stays.
	 */
	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;isFoggyAt(II)Z"))
	private boolean cubism$seeOtherWalls(DimensionSpecialEffects effects, int x, int z, Operation<Boolean> original) {
		SeamLayout layout = SeamClient.layout;
		return original.call(effects, x, z) && (layout == null || !layout.hollow);
	}

	/**
	 * Vanilla hides an entity until the section it stands in is compiled. After a crossing, the section of the player
	 * waits for a compile in the new region, and the player would vanish for those frames.
	 */
	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean cubism$showPlayerWhileCompiling(LevelRenderer renderer, BlockPos pos, Operation<Boolean> original) {
		Entity player = this.minecraft.player;
		return original.call(renderer, pos) || SeamClient.layout != null && player != null && pos.equals(player.blockPosition());
	}

	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endLastBatch()V", ordinal = 0))
	private void cubism$renderSeamEntities(
		DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f modelView,
		Matrix4f projection, CallbackInfo ci, @Local PoseStack poseStack, @Local MultiBufferSource.BufferSource bufferSource
	) {
		SeamRenderer.renderEntities(this.level, this.entityRenderDispatcher, camera.getPosition(), deltaTracker, poseStack, bufferSource);
	}

	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V", ordinal = 1))
	private void cubism$renderSeamBlockEntities(
		DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f modelView,
		Matrix4f projection, CallbackInfo ci, @Local PoseStack poseStack, @Local MultiBufferSource.BufferSource bufferSource
	) {
		SeamRenderer.renderBlockEntities(this.blockEntityRenderDispatcher, camera.getPosition(), deltaTracker.getGameTimeDeltaPartialTick(false), poseStack, bufferSource);
	}

	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;checkPoseStack(Lcom/mojang/blaze3d/vertex/PoseStack;)V", ordinal = 2))
	private void cubism$renderSeamCracks(
		DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f modelView,
		Matrix4f projection, CallbackInfo ci, @Local PoseStack poseStack
	) {
		SeamRenderer.renderBlockCracks(this.level, this.destructionProgress, this.renderBuffers, camera.getPosition(), poseStack);
	}

	/** A targeted block across a seam is stored in another face region. Its outline goes where the block shows. */
	@WrapOperation(
		method = "renderLevel",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;renderHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"
		)
	)
	private void cubism$outlineAcrossSeam(
		LevelRenderer self, PoseStack poseStack, VertexConsumer consumer, Entity entity, double camX, double camY, double camZ, BlockPos pos, BlockState state,
		Operation<Void> original
	) {
		SeamLayout layout = SeamClient.layout;
		int cameraFace = layout == null ? -1 : SeamInteraction.regionFace(layout, camX, camZ);
		int blockFace = layout == null ? -1 : SeamInteraction.regionFace(layout, pos.getX(), pos.getZ());
		if (cameraFace < 0 || blockFace < 0 || cameraFace == blockFace) {
			original.call(self, poseStack, consumer, entity, camX, camY, camZ, pos, state);
			return;
		}
		poseStack.pushPose();
		SeamRenderer.applyMotion(poseStack, layout.motion(blockFace, cameraFace), new Vec3(camX, camY, camZ), false);
		original.call(self, poseStack, consumer, entity, 0.0, 0.0, 0.0, pos, state);
		poseStack.popPose();
	}

	/** In the cube, one cloud layer per face, which fold over the edges, in place of the one flat layer of vanilla. */
	@Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
	private void cubism$renderCubeClouds(
		PoseStack poseStack, Matrix4f modelView, Matrix4f projection, float partialTicks, double camX, double camY, double camZ, CallbackInfo ci
	) {
		if (CubeClouds.render(this.level, SeamClient.layout, modelView, projection, partialTicks, new Vec3(camX, camY, camZ))) {
			ci.cancel();
		}
	}

	@Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
	private void cubism$renderCubeWeather(LightTexture lightTexture, float partialTicks, double camX, double camY, double camZ, CallbackInfo ci) {
		SeamLayout layout = SeamClient.layout;
		if (layout != null) {
			CubeWeather.render(this.level, layout, lightTexture, this.ticks, partialTicks, new Vec3(camX, camY, camZ));
			ci.cancel();
		}
	}

	@Inject(method = "close", at = @At("TAIL"))
	private void cubism$closeCubeClouds(CallbackInfo ci) {
		CubeClouds.close();
	}
}
