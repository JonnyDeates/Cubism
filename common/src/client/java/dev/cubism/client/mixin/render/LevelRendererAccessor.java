package dev.cubism.client.mixin.render;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
	@Invoker("setSectionDirty")
	void cubism$setSectionDirty(int sectionX, int sectionY, int sectionZ, boolean playerChanged);

	@Accessor("viewArea")
	@Nullable ViewArea cubism$viewArea();

	@Accessor("visibleSections")
	ObjectArrayList<SectionRenderDispatcher.RenderSection> cubism$visibleSections();

	@Accessor("xTransparentOld")
	double cubism$xTransparentOld();

	@Accessor("yTransparentOld")
	double cubism$yTransparentOld();

	@Accessor("zTransparentOld")
	double cubism$zTransparentOld();

	@Accessor("xTransparentOld")
	void cubism$setXTransparentOld(double x);

	@Accessor("yTransparentOld")
	void cubism$setYTransparentOld(double y);

	@Accessor("zTransparentOld")
	void cubism$setZTransparentOld(double z);
}
