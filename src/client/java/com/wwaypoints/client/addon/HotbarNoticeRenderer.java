package com.wwaypoints.client.addon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Draws add-on text in the space above the hotbar. */
public final class HotbarNoticeRenderer {
	private HotbarNoticeRenderer() {
	}

	public static void render(GuiGraphics graphics) {
		Minecraft client = Minecraft.getInstance();
		if (graphics == null || client == null || client.player == null || client.font == null) return;
		int y = client.getWindow().getGuiScaledHeight() - 59;
		for (Component notice : AddonHooks.hotbarNotices()) {
			int x = (client.getWindow().getGuiScaledWidth() - client.font.width(notice)) / 2;
			graphics.drawString(client.font, notice, x, y, 0xFF9A9A9A, false);
			y -= client.font.lineHeight + 1;
		}
	}
}
