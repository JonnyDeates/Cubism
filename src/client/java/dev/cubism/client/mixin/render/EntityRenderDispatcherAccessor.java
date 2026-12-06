package dev.cubism.client.mixin.render;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntityRenderDispatcher.class)
public interface EntityRenderDispatcherAccessor {
	@Accessor("cameraOrientation")
	Quaternionf cubism$cameraOrientation();

	@Accessor("cameraOrientation")
	void cubism$setCameraOrientation(Quaternionf orientation);
}
