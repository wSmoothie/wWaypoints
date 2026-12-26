package com.wwaypoints.client;

import com.wwaypoints.protocol.WaypointsFeature;
import java.util.ArrayList;
import java.util.List;

/** Shared restriction names for the status command and local development controls. */
public final class WUtilityRestrictions {
	private WUtilityRestrictions() {}

	public static String label(WaypointsFeature feature) {
		return switch (feature) {
			case ENTIRE_MOD -> "Disable wWaypoints";
			case SNEAK_MODIFICATIONS -> "Disable non-vanilla sneak features";
			case SIGN_MODIFICATIONS -> "Disable sign-popup suppression";
			case WTRAPPING -> "Disable wTrapping";
		};
	}

	public static List<String> statusLines(int mask) {
		List<String> lines = new ArrayList<>();
		for (WaypointsFeature feature : WaypointsFeature.values()) {
			if ((mask & feature.mask()) != 0) lines.add("- " + label(feature));
		}
		lines.add(0, lines.isEmpty() ? "wWaypoints is unrestricted on this server."
			: "The following W Utilities restrictions are enabled:");
		return List.copyOf(lines);
	}

	public static String notificationText(int mask) {
		List<String> disabled = new ArrayList<>();
		if ((mask & WaypointsFeature.ENTIRE_MOD.mask()) != 0) disabled.add("wWaypoints");
		else {
			if ((mask & WaypointsFeature.WTRAPPING.mask()) != 0) disabled.add("wTrapping");
			else {
				if ((mask & WaypointsFeature.SNEAK_MODIFICATIONS.mask()) != 0) disabled.add("Non-vanilla sneak features");
				if ((mask & WaypointsFeature.SIGN_MODIFICATIONS.mask()) != 0) disabled.add("Sign-popup suppression");
			}
		}
		return disabled.isEmpty() ? "" : "Disabled on this server:\n\n- " + String.join("\n- ", disabled);
	}
}
