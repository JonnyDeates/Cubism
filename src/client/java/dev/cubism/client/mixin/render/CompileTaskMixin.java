package dev.cubism.client.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.cubism.client.debug.LoadTraceClient;
import dev.cubism.client.render.SeamRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Records the section position that a mesh was compiled for. See {@link SeamRenderer#COMPILED_FOR}. */
@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$RebuildTask")
public abstract class CompileTaskMixin {
	@ModifyExpressionValue(method = "doTask", at = @At(value = "NEW", target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$CompiledSection;"))
	private SectionRenderDispatcher.CompiledSection cubism$recordNode(SectionRenderDispatcher.CompiledSection compiled, @Local SectionPos sectionPos) {
		SeamRenderer.COMPILED_FOR.put(compiled, sectionPos.asLong());
		LoadTraceClient.COMPILED.incrementAndGet();
		return compiled;
	}
}
