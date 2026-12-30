package com.wwaypoints.legacy.fabric.api.client.rendering.v1;

import com.wwaypoints.legacy.gui.GuiGraphics;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stand-in for Fabric API's HUD render callback on Ornithe; the 1.8.9 in-game GUI mixin fires it after the HUD. */
@FunctionalInterface
public interface HudRenderCallback {
	Event EVENT = new Event();

	void onHudRender(GuiGraphics graphics, float tickDelta);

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
