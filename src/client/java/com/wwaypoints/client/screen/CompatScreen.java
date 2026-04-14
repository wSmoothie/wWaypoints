package com.wwaypoints.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class CompatScreen extends Screen {
	protected CompatScreen(Component title) {
		super(title);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
		render(new GuiGraphics(extractor), mouseX, mouseY, partialTick);
	}

	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		for (var child : children()) {
			if (child instanceof Renderable renderable) {
				renderable.extractRenderState(guiGraphics.extractor(), mouseX, mouseY, partialTick);
			}
		}
	}
}
