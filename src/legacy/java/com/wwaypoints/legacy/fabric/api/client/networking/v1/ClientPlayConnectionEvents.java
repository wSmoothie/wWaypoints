package com.wwaypoints.legacy.fabric.api.client.networking.v1;

import com.wwaypoints.legacy.client.ClientPacketListener;
import com.wwaypoints.legacy.client.LegacyDeathTracker;
import com.wwaypoints.legacy.client.Minecraft;
import com.wwaypoints.legacy.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import com.wwaypoints.legacy.gui.ItemOpacity;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Stand-in for Fabric API's join/disconnect events on Ornithe. 1.8.9 has no single join hook that fires after the
 * player exists, so the tick events watch the connection and fire these when it changes.
 */
public final class ClientPlayConnectionEvents {
	private static final List<Join> JOINS = new CopyOnWriteArrayList<>();
	private static final List<Disconnect> DISCONNECTS = new CopyOnWriteArrayList<>();
	private static Object current;

	public static final ClientTickEvents.Registrar<Join> JOIN = JOINS::add;
	public static final ClientTickEvents.Registrar<Disconnect> DISCONNECT = DISCONNECTS::add;

	private ClientPlayConnectionEvents() {
	}

	/** Called every tick: fires DISCONNECT and JOIN when the play connection changes. */
	public static void check(Minecraft client) {
		ClientPacketListener connection = client.getConnection();
		Object handler = connection == null ? null : connection.unwrap();
		if (handler == current) return;
		if (current != null) leave(client);
		current = handler;
		if (handler != null) {
			ClientPlayNetworking.sendRegistrations(connection);
			for (Join listener : JOINS) listener.onPlayReady(connection, null, client);
		}
	}

	private static void leave(Minecraft client) {
		for (Disconnect listener : DISCONNECTS) listener.onPlayDisconnect(null, client);
		ItemOpacity.close();
		LegacyDeathTracker.reset();
	}

	/**
	 * A repeated login is another server behind the same connection: leaves the old one, which keeps unsent edits, and
	 * joins before the new server's own packets. The first login is left to {@link #check}.
	 */
	public static void loggedIn(Object handler, Minecraft client) {
		if (handler != current) return;
		client.sync();
		ClientPacketListener connection = client.getConnection();
		if (connection == null) return;
		leave(client);
		ClientPlayNetworking.sendRegistrations(connection);
		for (Join listener : JOINS) listener.onPlayReady(connection, null, client);
	}

	@FunctionalInterface
	public interface Join {
		void onPlayReady(ClientPacketListener handler, Object sender, Minecraft client);
	}

	@FunctionalInterface
	public interface Disconnect {
		void onPlayDisconnect(ClientPacketListener handler, Minecraft client);
	}
}
