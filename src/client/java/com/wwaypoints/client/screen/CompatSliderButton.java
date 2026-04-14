package com.wwaypoints.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

public abstract class CompatSliderButton extends AbstractSliderButton {
	private GuiGraphicsExtractor currentExtractor;
	private int currentMouseX;
	private int currentMouseY;
	private float currentPartialTick;

	protected CompatSliderButton(int x, int y, int width, int height, Component message, double value) {
		super(x, y, width, height, message, value);
	}

	@Override
	public void extractWidgetRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
		currentExtractor = extractor;
		currentMouseX = mouseX;
		currentMouseY = mouseY;
		currentPartialTick = partialTick;
		try {
			renderWidget(new GuiGraphics(extractor), mouseX, mouseY, partialTick);
		} finally {
			currentExtractor = null;
		}
	}

	public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		if (currentExtractor != null) {
			super.extractWidgetRenderState(currentExtractor, currentMouseX, currentMouseY, currentPartialTick);
		}
	}
}
