package com.wwaypoints.legacy.fabric.api.client.event.lifecycle.v1;

import com.wwaypoints.legacy.client.Minecraft;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stand-in for Fabric API's client lifecycle events on Ornithe; OSL's stop event fires CLIENT_STOPPING. */
public final class ClientLifecycleEvents {
	private static final List<ClientStopping> STOPPING = new CopyOnWriteArrayList<>();

	public static final ClientTickEvents.Registrar<ClientStopping> CLIENT_STOPPING = STOPPING::add;

	private ClientLifecycleEvents() {
	}

	public static void fireStopping() {
		Minecraft client = Minecraft.getInstance();
		for (ClientStopping listener : STOPPING) listener.onClientStopping(client);
	}

	@FunctionalInterface
	public interface ClientStopping {
		void onClientStopping(Minecraft client);
	}
}
