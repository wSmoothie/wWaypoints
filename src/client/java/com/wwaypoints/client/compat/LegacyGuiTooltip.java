//? if <1.21.6 && !ornithe {
/*package com.wwaypoints.client.compat;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.network.chat.Component;

// Callers supply screen mouse coordinates separately from logical hover coordinates.
final class LegacyGuiTooltip {
	private LegacyGuiTooltip() {}

	static void queue(List<Component> lines, int screenMouseX, int screenMouseY) {
		var screen = ClientScreenCompat.screen(Minecraft.getInstance());
		if (screen == null) return;
		// The active screen owns the final pass, including when a popup renders a child screen.
		screen.setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList(),
			positioner(screenMouseX, screenMouseY), true);
	}

	static ClientTooltipPositioner positioner(int screenMouseX, int screenMouseY) {
		return (width, height, ignoredX, ignoredY, tooltipWidth, tooltipHeight) ->
				DefaultTooltipPositioner.INSTANCE.positionTooltip(width, height, screenMouseX, screenMouseY,
					tooltipWidth, tooltipHeight);
	}
}
*///?} elif ornithe {
/*package com.wwaypoints.client.compat;

import java.util.List;
import net.minecraft.network.chat.Component;

// 1.8.9: the tooltip is drawn by the screen host at the end of the frame
final class LegacyGuiTooltip {
	private LegacyGuiTooltip() {}

	static void queue(List<Component> lines, int screenMouseX, int screenMouseY) {
		com.wwaypoints.legacy.gui.screens.LegacyScreenHost.queueTooltip(
			lines.stream().map(Component::getVisualOrderText).toList(), screenMouseX, screenMouseY);
	}
}
*///?}
