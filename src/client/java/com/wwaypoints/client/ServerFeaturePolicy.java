package com.wwaypoints.client;

import com.wwaypoints.WaypointsMod;
import com.wwaypoints.protocol.WaypointsFeature;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import java.util.concurrent.CopyOnWriteArrayList;

/** Connection-scoped policy received from the current multiplayer server. */
public final class ServerFeaturePolicy {
	private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
	private static volatile int disabledMask;
	private static volatile int developerDisabledMask;

	private ServerFeaturePolicy() {}

	public static boolean apply(WaypointsPolicyPayload payload) {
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
		int previous = disabledMask();
		disabledMask = payload.disabledMask();
		ServerPolicyFeedback.policyChanged(previous, disabledMask());
		WaypointsMod.LOGGER.info("Applied server wWaypoints policy: disabledMask={}", disabledMask);
		notifyListeners();
		return true;
	}

	public static void reset() {
		int previous = disabledMask();
		boolean changed = previous != 0;
		disabledMask = 0;
		developerDisabledMask = 0;
		ServerPolicyFeedback.policyChanged(previous, 0);
		if (changed) notifyListeners();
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

	public static int disabledMask() {
		return disabledMask | developerDisabledMask();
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
