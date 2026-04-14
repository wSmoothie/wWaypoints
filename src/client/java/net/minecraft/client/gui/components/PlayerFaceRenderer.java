package net.minecraft.client.gui.components;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Compatibility facade for older UI code that expects the static PlayerFaceRenderer helper.
 */
public final class PlayerFaceRenderer {
	private static final float FACE_U = 8.0f;
	private static final float FACE_V = 8.0f;
	private static final float HAT_U = 40.0f;
	private static final float HAT_V = 8.0f;
	private static final int SKIN_SIZE = 64;

	private PlayerFaceRenderer() {
	}

	public static void draw(GuiGraphics guiGraphics, PlayerSkin skin, int x, int y, int size, int tintArgb) {
		if (guiGraphics == null || skin == null || skin.body() == null) {
			return;
		}
		var texture = skin.body().texturePath();
		guiGraphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, FACE_U, FACE_V, size, size, SKIN_SIZE, SKIN_SIZE, tintArgb);
		guiGraphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, HAT_U, HAT_V, size, size, SKIN_SIZE, SKIN_SIZE, tintArgb);
	}
}
