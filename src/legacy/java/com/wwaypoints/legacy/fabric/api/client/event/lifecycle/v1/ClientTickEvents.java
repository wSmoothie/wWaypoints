package com.wwaypoints.legacy.fabric.api.client.event.lifecycle.v1;

import com.wwaypoints.legacy.client.LegacyClientEvents;
import com.wwaypoints.legacy.client.Minecraft;

/** Stand-in for Fabric API's client tick events on Ornithe, fired by the 1.8.9 tick mixin. */
public final class ClientTickEvents {
	public static final Registrar<StartTick> START_CLIENT_TICK = listener -> LegacyClientEvents.onStartTick(listener::onStartTick);
	public static final Registrar<EndTick> END_CLIENT_TICK = listener -> LegacyClientEvents.onEndTick(listener::onEndTick);

	private ClientTickEvents() {
	}

	@FunctionalInterface
	public interface Registrar<T> {
		void register(T listener);
	}

	@FunctionalInterface
	public interface StartTick {
		void onStartTick(Minecraft client);
	}

	@FunctionalInterface
	public interface EndTick {
		void onEndTick(Minecraft client);
	}
}
