package com.wwaypoints.api;

import com.wwaypoints.client.ServerWaypointRuntime;

/**
 * Lets another client mod show waypoints that the connected server sent, for example through a server API.
 *
 * <p>Server waypoints sit in a "Server Waypoints" folder in the current world. They are never saved or shared, and
 * players can only hide them, or delete them when {@link ServerWaypoint#preventRemoval()} is false. The caller decides
 * which waypoints belong to the world the player is in. Changes can be made from any thread, and all of them
 * are cleared when the player leaves the world.
 */
public final class ServerWaypoints {
	/** Bumped when this API changes in a way callers need to check for. */
	public static final int API_VERSION = 1;

	private ServerWaypoints() {
	}

	/**
	 * Shows the waypoint, or replaces the one with the same key. Returns false if the server waypoint limit
	 * ({@value ServerWaypointRuntime#MAX_WAYPOINTS}) is reached.
	 */
	public static boolean display(ServerWaypoint waypoint) {
		return ServerWaypointRuntime.get().display(waypoint);
	}

	/**
	 * Whether the world shows this waypoint, as of the last client tick: false while the server or the player hides it,
	 * after the player deletes it, and until the tick after {@link #display} adds it. Lets a caller that draws something
	 * extra for a waypoint, such as a beam, follow it. Cheap enough to call every frame.
	 */
	public static boolean isShown(String key) {
		return ServerWaypointRuntime.get().isShown(key);
	}

	/** Removes the waypoint with this key, if there is one. */
	public static void remove(String key) {
		ServerWaypointRuntime.get().remove(key);
	}

	/** Shows or hides the waypoint with this key without removing it. */
	public static void setHidden(String key, boolean hidden) {
		ServerWaypointRuntime.get().setHidden(key, hidden);
	}

	/** Removes every server waypoint. */
	public static void clear() {
		ServerWaypointRuntime.get().clear();
	}
}
