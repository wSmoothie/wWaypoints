package com.wwaypoints.legacy.fabric.api.client.rendering.v1;

import com.wwaypoints.legacy.gui.GuiGraphics;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stand-in for Fabric API's HUD render callback on Ornithe; the 1.8.9 in-game GUI mixin fires it after the HUD, or in its place when F1 hides it. */
@FunctionalInterface
public interface HudRenderCallback {
	Event EVENT = new Event();

	void onHudRender(GuiGraphics graphics, float tickDelta);

	/** Fires the event and hands the drawing state back as it was. */
	static void draw(float tickDelta) {
		String before = com.wwaypoints.legacy.LegacyDevHooks.glState();
		GuiGraphics graphics = new GuiGraphics(net.minecraft.client.Minecraft.getInstance(), true);
		try {
			EVENT.fire(graphics, tickDelta);
		} finally {
			graphics.finish();
		}
		com.wwaypoints.legacy.LegacyDevHooks.glCompare("HUD", before);
	}

	final class Event {
		private final List<HudRenderCallback> listeners = new CopyOnWriteArrayList<>();

		private Event() {
		}

		public void register(HudRenderCallback listener) {
			listeners.add(listener);
		}

		public void fire(GuiGraphics graphics, float tickDelta) {
			for (HudRenderCallback listener : listeners) listener.onHudRender(graphics, tickDelta);
		}
	}
}
