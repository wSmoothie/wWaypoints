package com.wwaypoints.client;

import com.wwaypoints.client.addon.AddonHooks;
import com.wwaypoints.client.screen.UiToast;
import com.wwaypoints.protocol.WaypointsFeature;
import net.minecraft.client.Minecraft;

/** Restriction notices remain visible while the rest of the mod is disabled. */
public final class ServerPolicyFeedback {
	private static final String TOPIC = "restrictions";
	private ServerPolicyFeedback() {}

	public static void policyChanged(int previousMask, int mask) {
		String message = notice(mask);
		if (message.equals(notice(previousMask))) return;
		long now = System.currentTimeMillis();
		if (!message.isEmpty()) show(message, now);
		else UiToast.clear(TOPIC);
	}

	/** Players without wTrapping have nothing to lose from its restrictions. */
	private static String notice(int mask) {
		return WUtilityRestrictions.notificationText(AddonHooks.isRegistered(AddonHooks.WTRAPPING)
			? mask : mask & WaypointsFeature.ENTIRE_MOD.mask());
	}

	private static void show(String message, long now) {
		UiToast.post(TOPIC, "wUtilities", message,
			UiToast.Level.WARN, UiToast.Icon.RESTRICTION, now);
	}

	public static boolean rejectIfDisabled(Minecraft client) {
		if (ServerFeaturePolicy.allowsMod()) return false;
		String message = WUtilityRestrictions.notificationText(ServerFeaturePolicy.disabledMask());
		if (!message.isEmpty()) show(message, System.currentTimeMillis());
		return true;
	}
}
