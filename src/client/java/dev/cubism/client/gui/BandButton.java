package dev.cubism.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A button for one band of a flat cube, with the icon and name of its block. */
final class BandButton extends AbstractButton {
	/** The sprites of the vanilla button, which keeps them private. */
	private static final WidgetSprites SPRITES = new WidgetSprites(
		ResourceLocation.withDefaultNamespace("widget/button"),
		ResourceLocation.withDefaultNamespace("widget/button_disabled"),
		ResourceLocation.withDefaultNamespace("widget/button_highlighted")
	);
	private final Runnable onPress;
	private Block block = Blocks.AIR;

	BandButton(Component band, Runnable onPress) {
		super(0, 0, 100, 20, Component.empty());
		this.onPress = onPress;
		this.setTooltip(Tooltip.create(band));
	}

	void show(Block block) {
		this.block = block;
		this.setMessage(BlockPickerScreen.name(block));
	}

	@Override
	public void onPress() {
		this.onPress.run();
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float a) {
		graphics.setColor(1.0F, 1.0F, 1.0F, this.alpha);
		RenderSystem.enableBlend();
		RenderSystem.enableDepthTest();
		graphics.blitSprite(SPRITES.get(this.active, this.isHoveredOrFocused()), this.getX(), this.getY(), this.getWidth(), this.getHeight());
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
		graphics.renderFakeItem(BlockPickerScreen.icon(this.block), this.getX() + 2, this.getY() + 2);
		int color = (this.active ? 0xFFFFFF : 0xA0A0A0) | Mth.ceil(this.alpha * 255.0F) << 24;
		renderScrollingString(graphics, Minecraft.getInstance().font, this.getMessage(), this.getX() + 20, this.getY(), this.getX() + this.getWidth() - 2, this.getY() + this.getHeight(), color);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		this.defaultButtonNarrationText(output);
	}
}
