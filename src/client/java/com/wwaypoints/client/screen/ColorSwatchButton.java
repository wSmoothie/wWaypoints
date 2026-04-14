package com.wwaypoints.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.IntSupplier;

public final class ColorSwatchButton extends CompatAbstractWidget {
	private final IntSupplier rgbSupplier;
	private final Runnable onPress;

	public ColorSwatchButton(int x, int y, int size, IntSupplier rgbSupplier, Runnable onPress) {
		super(x, y, size, size, Component.empty());
		this.rgbSupplier = rgbSupplier;
		this.onPress = onPress;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null && active && event.button() == 0 && isMouseOver(event.x(), event.y())) {
			if (onPress != null) {
				onPress.run();
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		int bg = active ? (isHovered ? 0x802A2A2A : 0x70202020) : 0x40202020;
		guiGraphics.fill(x, y, x + w, y + h, bg);
		guiGraphics.renderOutline(x, y, w, h, isHovered ? 0x90FFFFFF : 0x40303030);

		int rgb = rgbSupplier != null ? (rgbSupplier.getAsInt() & 0xFFFFFF) : 0xFFFFFF;
		guiGraphics.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF000000 | rgb);
		guiGraphics.renderOutline(x + 2, y + 2, w - 4, h - 4, 0x80FFFFFF);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
		narrationElementOutput.add(NarratedElementType.TITLE, Component.literal("Pick color"));
	}
}
