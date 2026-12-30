package com.wwaypoints.legacy.gui.components;

import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.resources.ResourceLocation;

/** 1.8.9 stand-in for Mojang's {@code PlayerFaceRenderer}: the face and hat layer from a 64x64 skin. */
public final class PlayerFaceRenderer {
	private PlayerFaceRenderer() {
	}

	public static void draw(GuiGraphics graphics, ResourceLocation skin, int x, int y, int size) {
		draw(graphics, skin, x, y, size, true, false);
	}

	public static void draw(GuiGraphics graphics, ResourceLocation skin, int x, int y, int size, boolean hat, boolean upsideDown) {
		graphics.blit(skin, x, y, size, size, 8.0F, 8.0F, 8, 8, 64, 64);
		if (hat) graphics.blit(skin, x, y, size, size, 40.0F, 8.0F, 8, 8, 64, 64);
	}
}
