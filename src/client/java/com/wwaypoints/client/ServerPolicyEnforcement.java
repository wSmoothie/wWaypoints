package com.wwaypoints.client;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.compat.ClientScreenCompat;
import com.wwaypoints.client.screen.SettingsScreen;
import com.wwaypoints.client.sharing.WaypointSharingService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Immediate shutdown of active state after server or development policy changes. */
public final class ServerPolicyEnforcement {
	private ServerPolicyEnforcement() {}

	public static void apply(Minecraft client) {
		if (!ServerFeaturePolicy.allowsMod() && client != null) {
			Screen screen = ClientScreenCompat.screen(client);
			boolean devControls = screen instanceof SettingsScreen settings && settings.isDeveloperPageActive();
			if (!ServerFeaturePolicy.serverAllowsMod() && !devControls && screen != null && screen.getClass().getName().startsWith("com.wwaypoints.")) {
				client.setScreen(null);
				ServerPolicyFeedback.rejectIfDisabled(client);
			}
			WaypointsClient.clearProjectedRenderWaypoints();
			WaypointSharingService.get().onServerPolicyBlocked();
		}
	}
}
