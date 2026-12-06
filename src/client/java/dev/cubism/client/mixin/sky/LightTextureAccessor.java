package dev.cubism.client.mixin.sky;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightTexture.class)
public interface LightTextureAccessor {
	@Accessor("lightTexture")
	DynamicTexture cubism$lightTexture();

	@Accessor("blockLightRedFlicker")
	float cubism$blockLightRedFlicker();

	@Accessor("blockLightRedFlicker")
	void cubism$setBlockLightRedFlicker(float flicker);

	@Accessor("updateLightTexture")
	void cubism$setUpdateLightTexture(boolean update);
}
