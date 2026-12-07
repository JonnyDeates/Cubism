package dev.cubism.client.mixin.world;

import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether a cart still eases to an update of the server, for the coast of {@code CrossingCarts}. */
@Mixin(AbstractMinecart.class)
public interface AbstractMinecartAccessor {
	@Accessor("lerpSteps")
	int cubism$lerpSteps();
}
