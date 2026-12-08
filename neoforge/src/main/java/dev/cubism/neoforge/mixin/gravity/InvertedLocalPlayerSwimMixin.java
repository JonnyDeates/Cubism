package dev.cubism.neoforge.mixin.gravity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cubism.gravity.InvertedNether;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The sneak down in water of the local player, which NeoForge calls apart, see {@link InvertedFluidSwimMixin}. */
@Mixin(LocalPlayer.class)
public abstract class InvertedLocalPlayerSwimMixin {
	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;sinkInFluid(Lnet/neoforged/neoforge/fluids/FluidType;)V"))
	private void cubism$sinkOverhead(LocalPlayer player, FluidType type, Operation<Void> original) {
		if (!InvertedNether.inverted(player)) {
			original.call(player, type);
			return;
		}
		Vec3 before = player.getDeltaMovement();
		original.call(player, type);
		Vec3 after = player.getDeltaMovement();
		player.setDeltaMovement(after.x, before.y - (after.y - before.y), after.z);
	}
}
