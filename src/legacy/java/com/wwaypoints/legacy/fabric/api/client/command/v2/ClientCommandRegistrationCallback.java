package com.wwaypoints.legacy.fabric.api.client.command.v2;

import com.mojang.brigadier.CommandDispatcher;
import com.wwaypoints.legacy.commands.LegacyClientCommands;
import com.wwaypoints.legacy.commands.SharedSuggestionProvider;

/** Stand-in for Fabric API's client command registration on Ornithe: registers straight into wWaypoints' dispatcher. */
@FunctionalInterface
public interface ClientCommandRegistrationCallback {
	Event EVENT = new Event();

	void register(CommandDispatcher<SharedSuggestionProvider> dispatcher, Object registryAccess);

	/** Mojang's event shape; callbacks run at once against the one client dispatcher. */
	final class Event {
		private Event() {
		}

		public void register(ClientCommandRegistrationCallback callback) {
			callback.register(LegacyClientCommands.dispatcher(), null);
		}
	}
}
