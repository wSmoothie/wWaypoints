package com.wwaypoints.client;

import com.wwaypoints.WaypointsMod;
import com.wwaypoints.protocol.WaypointsFeature;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;

/** Connection-scoped policy received from the current multiplayer server. */
public final class ServerFeaturePolicy {
	private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
	private static volatile int disabledMask;
	private static volatile int developerDisabledMask;
	// set through com.wwaypoints.api.ServerRestrictions by another client mod speaking for the server
	private static volatile int integrationDisabledMask;
	private static volatile Boolean deathWaypointsOverride;
	private static volatile Boolean chatCoordinatesOverride;
	private static volatile Integer deathWaypointLimitOverride;
	static Supplier<Object> connections = ServerWaypointRuntime::liveConnection;
	/** Whether anything was sent since the last reset, and the connection it came from (null until one is known). */
	private static boolean received;
	private static Object owner;
	private static Object joined;

	private ServerFeaturePolicy() {}

	public static synchronized boolean apply(WaypointsPolicyPayload payload) {
		if (payload == null || !payload.valid()) {
			WaypointsMod.LOGGER.warn("Ignoring malformed wwaypoints:policy payload");
			return false;
		}
		if (payload.protocolVersion() != WaypointsPolicyPayload.PROTOCOL_VERSION) {
			WaypointsMod.LOGGER.warn(
				"Ignoring unsupported wwaypoints:policy protocol version {} (supported={})",
				payload.protocolVersion(), WaypointsPolicyPayload.PROTOCOL_VERSION);
			return false;
		}
		if (!claim()) return false;
		int previous = disabledMask();
		disabledMask = payload.disabledMask();
		ServerPolicyFeedback.policyChanged(previous, disabledMask());
		WaypointsMod.LOGGER.info("Applied server wWaypoints policy: disabledMask={}", disabledMask);
		notifyListeners();
		return true;
	}

	/**
	 * Ties the restrictions to the calling server, dropping what an earlier connection left. False if the player left
	 * that server. Callers hold the lock until they have written the restriction, so a server switch can't come between.
	 */
	private static boolean claim() {
		Object connection = connections.get();
		if (ServerWaypointRuntime.isLate(connection)) return false;
		if (connection != null) {
			if (owner != null && !owner.equals(connection)) reset();
			owner = connection;
		}
		received = true;
		return true;
	}

	/**
	 * Join: starts unrestricted, except for what this connection already sent. On 1.8.9 a server's packets can arrive
	 * before the tick that sees the join. A repeated join on one connection is a proxy switching servers, so it clears; 1.8.9 only joins once per connection.
	 */
	public static synchronized void onJoin() {
		Object connection = connections.get();
		boolean early = received && (owner == null || owner.equals(connection) && !owner.equals(joined));
		joined = connection;
		if (early) owner = connection;
		else reset();
	}

	/** The world reloads on the same connection: the join that follows keeps its restrictions. */
	public static synchronized void onWorldReload() {
		joined = null;
	}

	/** Disconnect: clears the restrictions unless they came from a connection other than {@code departing}. */
	public static synchronized void onDisconnect(Object departing) {
		joined = null;
		if (owner == null || departing == null || owner.equals(departing)) reset();
	}

	public static synchronized void reset() {
		received = false;
		owner = null;
		int previous = disabledMask();
		boolean changed = previous != 0;
		disabledMask = 0;
		developerDisabledMask = 0;
		integrationDisabledMask = 0;
		deathWaypointsOverride = null;
		chatCoordinatesOverride = null;
		deathWaypointLimitOverride = null;
		if (changed) announce(previous);
	}

	/** Shows the notice and tells listeners on the client thread, as {@link #disabledMask} stands by then. */
	private static void announce(int previous) {
		Minecraft client = Minecraft.getInstance();
		if (client != null && !client.isSameThread()) {
			client.execute(() -> announce(previous));
			return;
		}
		ServerPolicyFeedback.policyChanged(previous, disabledMask());
		notifyListeners();
	}

	public static boolean allows(WaypointsFeature feature) {
		if (feature == null || !com.wwaypoints.client.screen.OneConfigSettingsEntry.enabled()) return false;
		int mask = disabledMask();
		return (mask & WaypointsFeature.ENTIRE_MOD.mask()) == 0 && (mask & feature.mask()) == 0;
	}

	public static boolean allowsMod() {
		return allows(WaypointsFeature.ENTIRE_MOD);
	}

	/** Ignores the player's own OneClient switch, which turns features off but must leave settings reachable. */
	public static boolean serverAllowsMod() {
		return (disabledMask() & WaypointsFeature.ENTIRE_MOD.mask()) == 0;
	}

	public static boolean suppressesSignEditor(ModConfig config) {
		return allows(WaypointsFeature.SIGN_MODIFICATIONS) && ExtraFeatures.enabled(config) && !config.signGuiPopup;
	}

	public static int disabledMask() {
		return disabledMask | integrationDisabledMask | developerDisabledMask();
	}

	/**
	 * Switches the whole mod off (or back on) for the current server on another client mod's behalf. It adds to the
	 * server's own policy and can't lift it; {@link #onDisconnect} clears it when the player leaves.
	 */
	public static synchronized void setIntegrationModDisabled(boolean disabled) {
		if (!claim()) return;
		int previous = disabledMask();
		int mask = WaypointsFeature.ENTIRE_MOD.mask();
		integrationDisabledMask = disabled ? integrationDisabledMask | mask : integrationDisabledMask & ~mask;
		if (previous != disabledMask()) announce(previous);
	}

	public static boolean integrationDisablesMod() {
		return (integrationDisabledMask & WaypointsFeature.ENTIRE_MOD.mask()) != 0;
	}

	/** Death waypoints for the current server: null follows the player's setting. Only creation of new ones follows it. */
	public static synchronized void setDeathWaypointsOverride(Boolean enabled) {
		if (!claim()) return;
		deathWaypointsOverride = enabled;
	}

	public static Boolean deathWaypointsOverride() {
		return deathWaypointsOverride;
	}

	/** Whether a death creates a waypoint: the server's override when there is one, else the player's setting. */
	public static boolean createsDeathWaypoints(ModConfig config) {
		if (config == null) return false;
		Boolean override = deathWaypointsOverride;
		return override != null ? override : config.deathWaypoints;
	}

	/** Clickable chat coordinates for the current server: null (or true) leaves them on. */
	public static synchronized void setChatCoordinatesOverride(Boolean enabled) {
		if (!claim()) return;
		chatCoordinatesOverride = enabled;
	}

	/** Whether coordinates in chat become links that create a waypoint. */
	public static boolean allowsChatCoordinates() {
		return allowsMod() && !Boolean.FALSE.equals(chatCoordinatesOverride);
	}

	/**
	 * The most death waypoints from this visit the current server wants kept when a death there creates one, or null for
	 * the player's limit. It only lowers the limit, and never removes deaths saved before the visit.
	 */
	public static synchronized void setDeathWaypointLimitOverride(Integer limit) {
		if (!claim()) return;
		deathWaypointLimitOverride = limit;
	}

	/** The limit a death on this server trims this visit's deaths to: the lower of the server's and the player's. */
	public static int deathWaypointLimitOnCreate(ModConfig config) {
		int own = DeathWaypointService.limit(config);
		Integer override = deathWaypointLimitOverride;
		return override == null ? own : Math.min(own, Math.max(1, override));
	}

	public static int developerDisabledMask() {
		return com.wwaypoints.client.dev.DeveloperPreviewState.enabled() ? developerDisabledMask : 0;
	}

	/** Additive local restrictions cannot lift a policy sent by the server. */
	public static void setDeveloperRestriction(WaypointsFeature feature, boolean restricted) {
		if (!com.wwaypoints.client.dev.DeveloperPreviewState.enabled() || feature == null) return;
		int previous = disabledMask();
		developerDisabledMask = restricted ? developerDisabledMask | feature.mask() : developerDisabledMask & ~feature.mask();
		ServerPolicyFeedback.policyChanged(previous, disabledMask());
		notifyListeners();
	}

	public static void resetDeveloperRestrictions() {
		int previous = disabledMask();
		boolean changed = developerDisabledMask != 0;
		developerDisabledMask = 0;
		ServerPolicyFeedback.policyChanged(previous, disabledMask());
		if (changed) notifyListeners();
	}

	public static void addListener(Runnable listener) {
		if (listener != null) LISTENERS.addIfAbsent(listener);
	}

	private static void notifyListeners() {
		for (Runnable listener : LISTENERS) {
			try {
				listener.run();
			} catch (RuntimeException exception) {
				WaypointsMod.LOGGER.warn("wWaypoints policy listener failed", exception);
			}
		}
	}
}
