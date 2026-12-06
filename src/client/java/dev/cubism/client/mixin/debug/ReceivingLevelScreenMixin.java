package dev.cubism.client.mixin.debug;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.client.debug.LoadTraceClient;
import dev.cubism.debug.LoadTrace;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Logs the client part of a world load to the {@link LoadTrace}: the wait for the chunk of the player after the join. */
@Mixin(ReceivingLevelScreen.class)
public abstract class ReceivingLevelScreenMixin {
	@Shadow
	@Final
	private ReceivingLevelScreen.Reason reason;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void cubism$traceOpen(CallbackInfo ci) {
		LoadTrace.event("client: receiving level screen opened, reason " + this.reason + ", waiting for the chunk of the player");
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/function/BooleanSupplier;getAsBoolean()Z"))
	private boolean cubism$tracePlayerChunk(BooleanSupplier levelReceived, Operation<Boolean> original) {
		boolean received = original.call(levelReceived);
		if (received) {
			LoadTraceClient.playerSectionReady();
		}
		return received;
	}

	@Inject(method = "onClose", at = @At("HEAD"))
	private void cubism$traceClose(CallbackInfo ci) {
		LoadTraceClient.loadingScreenClosed();
	}
}
