package com.wwaypoints.legacy.gui.components;

import com.wwaypoints.legacy.gui.GuiGraphics;

/** 1.8.9 stand-in for Mojang's {@code Renderable}. */
@FunctionalInterface
public interface Renderable {
	void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick);
}
