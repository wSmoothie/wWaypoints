package com.wwaypoints.api;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ServerFeaturePolicy;

/**
 * Lets another client mod apply what the connected server asked for through its own server API, for example a server
 * switching waypoint mods off.
 *
 * <p>Restrictions last until the player leaves the server and are never saved. Switching the mod off works like the
 * server's own {@code wwaypoints:policy}: waypoints stop showing, wWaypoints' screens close and its settings lock. It
 * adds to that policy and can't lift it. Every method can be called from any thread.
 */
public final class ServerRestrictions {
	/** Bumped when this API changes in a way callers need to check for. */
	public static final int API_VERSION = 1;

	private ServerRestrictions() {
	}

	/** Switches wWaypoints off for the current server, or back on (a server's own policy still applies). */
	public static void setModEnabled(boolean enabled) {
		ServerFeaturePolicy.setIntegrationModDisabled(!enabled);
	}

	/** Whether wWaypoints is on: false when this API or the server's own policy switched it off. */
	public static boolean isModEnabled() {
		return ServerFeaturePolicy.allowsMod();
	}

	/**
	 * Whether a death creates a waypoint while the player is on this server. {@code null} goes back to the player's own
	 * setting. Existing death waypoints are left as they are.
	 */
	public static void setDeathWaypoints(Boolean enabled) {
		ServerFeaturePolicy.setDeathWaypointsOverride(enabled);
	}

	/** Whether a death creates a waypoint right now: never while the mod is off, else the server's choice or the player's setting. */
	public static boolean deathWaypointsEnabled() {
		return isModEnabled() && ServerFeaturePolicy.createsDeathWaypoints(WaypointsClient.getConfig());
	}

	/** Whether coordinates in chat become links that create a waypoint on this server. {@code null} leaves them on. */
	public static void setChatCoordinates(Boolean enabled) {
		ServerFeaturePolicy.setChatCoordinatesOverride(enabled);
	}

	public static boolean chatCoordinatesEnabled() {
		return ServerFeaturePolicy.allowsChatCoordinates();
	}

	/**
	 * The most death waypoints from this visit to keep per dimension when a death on this server creates one;
	 * {@code null} goes back to the player's limit. It can only lower the player's limit, never raise it, and never removes deaths the player
	 * saved before joining.
	 */
	public static void setDeathWaypointLimit(Integer limit) {
		ServerFeaturePolicy.setDeathWaypointLimitOverride(limit);
	}

	/** The limit a death on this server trims this visit's deaths to right now. */
	public static int deathWaypointLimit() {
		return ServerFeaturePolicy.deathWaypointLimitOnCreate(WaypointsClient.getConfig());
	}
}
