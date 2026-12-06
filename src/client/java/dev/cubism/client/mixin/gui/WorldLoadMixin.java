package dev.cubism.client.mixin.gui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.gui.CubeLoadingView;
import dev.cubism.debug.LoadTrace;
import dev.cubism.worldgen.CubePregen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The loading screen of a new world stays open until the cube on it has turned back to the spawn face. */
@Mixin(Minecraft.class)
public abstract class WorldLoadMixin {
	@Unique
	private boolean cubism$levelReady;

	@Unique
	private boolean cubism$mayClose;

	@WrapOperation(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/server/IntegratedServer;isReady()Z"))
	private boolean cubism$waitForFold(IntegratedServer server, Operation<Boolean> original) {
		CubePregen.Progress progress = CubePregen.progress();
		boolean ready = original.call(server);
		boolean mayClose = ready && (progress == null || progress.pregenTotal == 0 || !CubeLoadingView.isFolding(progress));
		if (ready && !this.cubism$levelReady) {
			LoadTrace.event("client: the server says the level is ready");
		}
		if (mayClose && !this.cubism$mayClose) {
			LoadTrace.event("client: loading screen may close");
		}
		this.cubism$levelReady = ready;
		this.cubism$mayClose = mayClose;
		return mayClose;
	}
}
