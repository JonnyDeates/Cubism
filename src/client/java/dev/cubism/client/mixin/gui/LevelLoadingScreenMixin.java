package dev.cubism.client.mixin.gui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.debug.LoadTraceClient;
import dev.cubism.client.gui.CubeLoadingView;
import dev.cubism.worldgen.CubeSettings;
import dev.cubism.debug.LoadTrace;
import dev.cubism.worldgen.CubePregen;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * While a new cube world of this game pre-generates, the loading screen draws the cube in place of the square map
 * around the spawn. The progress comes from the integrated server, so a world on another server keeps the vanilla map.
 */
@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin {
	/** How far up the title moves, because the cube is taller than the vanilla map. */
	@Unique
	private int cubism$textShift;

	@Unique
	private static final float PREGEN_SHARE = 0.9F;

	@Shadow
	@Final
	private StoringChunkProgressListener progressListener;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void cubism$traceOpen(CallbackInfo ci) {
		LoadTrace.event("client: loading screen opened");
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void cubism$poll(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		// The screen has no tick of its own, and it draws every frame of the wait.
		LoadTraceClient.serverProgress = this.progressListener.getProgress() / 100.0F;
		CubePregen.Progress progress = CubePregen.progress();
		if (progress != null) {
			progress.poll();
		}
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LevelLoadingScreen;renderChunks(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/server/level/progress/StoringChunkProgressListener;IIII)V"))
	private void cubism$drawCube(
		GuiGraphics graphics, StoringChunkProgressListener listener, int xCenter, int yCenter, int size, int margin, Operation<Void> original
	) {
		CubePregen.Progress progress = cubism$pregen();
		if (progress == null) {
			this.cubism$textShift = 0;
			original.call(graphics, listener, xCenter, yCenter, size, margin);
			cubism$traceView("vanilla map", null, listener);
			return;
		}
		cubism$traceView("cube", progress, null);
		int halfHeight = CubeLoadingView.draw(graphics, progress, xCenter, yCenter, graphics.guiHeight() / 2 - 45);
		this.cubism$textShift = halfHeight - listener.getDiameter();
	}

	@Unique
	private static void cubism$traceView(String view, CubePregen.@Nullable Progress progress, @Nullable StoringChunkProgressListener status) {
		if (!view.equals(LoadTraceClient.view)) {
			LoadTrace.event("client: visualizer shows " + view);
		}
		LoadTraceClient.view = view;
		LoadTraceClient.viewProgress = progress;
		LoadTraceClient.viewStatus = status;
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private void cubism$raiseTitle(GuiGraphics graphics, Font font, Component text, int x, int y, int color, Operation<Void> original) {
		original.call(graphics, font, text, x, y - this.cubism$textShift, color);
	}

	/**
	 * The vanilla percentage counts the chunks of the spawn area. Pre-generation comes before them, so it has its own
	 * share of the percentage.
	 */
	@Inject(method = "getFormattedProgress", at = @At("HEAD"), cancellable = true)
	private void cubism$addPregenProgress(CallbackInfoReturnable<Component> cir) {
		float vanilla = Mth.clamp(this.progressListener.getProgress(), 0, 100) / 100.0F;
		CubePregen.Progress progress = cubism$pregen();
		if (progress == null) {
			LoadTraceClient.bar = vanilla;
			return;
		}
		int total = progress.pregenTotal;
		int done = progress.pregenDone;
		float pregen = progress.settings.pregen() == CubeSettings.Pregen.SPAWN_FACE ? CubeLoadingView.fullShare(progress) : (float) done / total;
		float bar = done < total ? PREGEN_SHARE * pregen : PREGEN_SHARE + (1.0F - PREGEN_SHARE) * vanilla;
		LoadTraceClient.bar = bar;
		cir.setReturnValue(Component.translatable("loading.progress", Mth.clamp(Math.round(bar * 100.0F), 0, 100)));
	}

	/**
	 * The pre-generation of a new cube world in this game, or null. A world without pre-generation loads only the spawn
	 * area and keeps the vanilla map.
	 */
	@Unique
	private static CubePregen.@Nullable Progress cubism$pregen() {
		CubePregen.Progress progress = CubePregen.progress();
		return progress != null && progress.pregenTotal > 0 ? progress : null;
	}

	@Inject(method = "removed", at = @At("HEAD"))
	private void cubism$traceClose(CallbackInfo ci) {
		LoadTrace.event("client: level loading screen closed, connecting");
	}
}
