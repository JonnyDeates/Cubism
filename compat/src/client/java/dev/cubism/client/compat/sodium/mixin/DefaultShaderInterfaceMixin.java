package dev.cubism.client.compat.sodium.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.GlStateManager;
import dev.cubism.client.compat.sodium.FaceLightBlend;
import dev.cubism.client.compat.sodium.LightBlendShader;
import net.caffeinemc.mods.sodium.client.gl.shader.uniform.GlUniformFloat4v;
import net.caffeinemc.mods.sodium.client.gl.shader.uniform.GlUniformInt;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderOptions;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.DefaultShaderInterface;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ShaderBindingContext;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL13C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The uniforms that the patched terrain shader adds, see TerrainShaderPatch. The program drops the ones it does not
 * use, so each is optional. The four lightmaps take the texture units after the two of Sodium.
 */
@Mixin(value = DefaultShaderInterface.class, remap = false)
public abstract class DefaultShaderInterfaceMixin implements LightBlendShader {
	@Unique private static final int FIRST_UNIT = 3;

	@Unique private final GlUniformInt[] cubism$lightTex = new GlUniformInt[4];
	@Unique private @Nullable GlUniformFloat4v cubism$lightBlend;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void cubism$bindBlend(ShaderBindingContext context, ChunkShaderOptions options, CallbackInfo ci) {
		for (int i = 0; i < 4; i++) {
			this.cubism$lightTex[i] = context.bindUniformOptional("u_LightTex" + (i + 1), GlUniformInt::new);
		}
		this.cubism$lightBlend = context.bindUniformOptional("u_CubismLightBlend", GlUniformFloat4v::new);
	}

	/** A folded face is lit by its own lightmap. */
	@WrapOperation(method = "setupState", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/util/TextureUtil;getLightTextureId()I"))
	private int cubism$faceLightmap(Operation<Integer> original) {
		return FaceLightBlend.lightmap(original.call());
	}

	@Override
	public void cubism$setLightBlend(int[] neighbors, float[] blend) {
		if (this.cubism$lightBlend == null) {
			return;
		}
		int active = GlStateManager._getActiveTexture();
		for (int i = 0; i < 4; i++) {
			if (this.cubism$lightTex[i] != null) {
				GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + FIRST_UNIT + i);
				GlStateManager._bindTexture(neighbors[i]);
				this.cubism$lightTex[i].setInt(FIRST_UNIT + i);
			}
		}
		GlStateManager._activeTexture(active);
		this.cubism$lightBlend.set(blend);
	}
}
