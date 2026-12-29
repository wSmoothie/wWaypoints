package com.wwaypoints.client;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.screen.ScreenPopupHost;
import com.wwaypoints.client.screen.StyledConfirmPopupScreen;
import com.wwaypoints.client.screen.WaypointUndoHistoryStore;
import com.wwaypoints.client.sharing.WaypointSharingService;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import com.wwaypoints.protocol.WaypointsFeature;

/** Handles non-menu waypoint keybind actions and their transient hide-cycle state. */
public final class WaypointKeybindHandler {
	public interface Context {
		ModKeybindings keybindings();
		ModConfig config();
		WaypointManager waypointManager();
		WaypointMenuNavigation.State navigation();
		void saveConfig();
		void saveWaypoints();
		void notifyNavigationChanged();
		Logger logger();
	}

	private final Context context;
	private int hideCycleIndex;

	public WaypointKeybindHandler(Context context) {
		this.context = context;
	}

	public void tick(Minecraft client) {
		handleOpenSettings(client);
		handleHideWaypoints(client);
		handleFolderNavigation(client);
		handleClearUnlocked(client);
	}

	public void resetHideCycle() {
		hideCycleIndex = 0;
	}

	public void tickBlockedByServer(Minecraft client) {
		if (ServerFeaturePolicy.serverAllowsMod()) handleOpenSettings(client);
		ModKeybindings keys = context.keybindings();
		boolean attempted = false;
		for (net.minecraft.client.KeyMapping key : new net.minecraft.client.KeyMapping[] {
			keys.openWaypointMenu(), keys.openWaypointSettings(), keys.createWaypoint(),
			keys.hideWaypoints(), keys.clearUnlocked()
		}) {
			if (key != null) attempted |= KeybindModifierGuard.drainClicks(key);
		}
		for (var entry : keys.presetCreateKeys()) {
			if (entry.getValue() != null) attempted |= KeybindModifierGuard.drainClicks(entry.getValue());
		}
		if (attempted) ServerPolicyFeedback.rejectIfDisabled(client);
		handleFolderNavigation(client);
	}

	public int currentHideThreshold() {
		return HideWaypointCycle.activeThreshold(context.config(), hideCycleIndex);
	}

	private void handleOpenSettings(Minecraft client) {
		while (KeybindModifierGuard.consumeClick(context.keybindings().openWaypointSettings())) {
			if (client.player == null || client.level == null) {
				showJoinWorldFirst(client);
				continue;
			}
			try {
				if (com.wwaypoints.client.screen.OneConfigSettingsEntry.openNativeSettings(null)) continue;
				Screen parent = com.wwaypoints.client.compat.ClientScreenCompat.screen(client);
				client.setScreen(new com.wwaypoints.client.screen.SettingsScreen(parent));
			} catch (Exception e) {
				context.logger().error("Exception opening settings screen", e);
			}
		}
	}

	private void handleHideWaypoints(Minecraft client) {
		while (KeybindModifierGuard.consumeClick(context.keybindings().hideWaypoints())) {
			ModConfig config = context.config();
			hideCycleIndex = HideWaypointCycle.nextIndex(config, hideCycleIndex);
			if (client.gui == null) {
				continue;
			}
			int threshold = HideWaypointCycle.activeThreshold(config, hideCycleIndex);
			Component message = threshold == HideWaypointCycle.SHOW_ALL
				? Component.literal("Showing waypoints")
				: (threshold == HideWaypointCycle.HIDE_ALL
					? Component.literal("Hiding all waypoints")
					: Component.literal("Showing waypoints within " + threshold + " blocks"));
			showActionbarFeedback(client, message);
		}
	}

	private void handleFolderNavigation(Minecraft client) {
		FolderNavigationKeybindService.tick(
			client,
			context.waypointManager(),
			context.navigation(),
			context::saveWaypoints,
			context::notifyNavigationChanged,
			message -> showActionbarFeedback(client, message)
		);
	}

	private void handleClearUnlocked(Minecraft client) {
		while (KeybindModifierGuard.consumeClick(context.keybindings().clearUnlocked())) {
			if (client.player == null || client.level == null) {
				showJoinWorldFirst(client);
				continue;
			}
			Screen previous = com.wwaypoints.client.compat.ClientScreenCompat.screen(client);
			Component title = Component.literal("Delete all unlocked waypoints?");
			Component description = Component.literal("This cannot be undone.");
			var originalSave = WaypointUndoHistoryStore.currentSaveGuard();
			ScreenPopupHost.open(previous, new StyledConfirmPopupScreen(previous, title, description, confirmed -> {
				Minecraft minecraft = Minecraft.getInstance();
				if (confirmed && originalSave.getAsBoolean() && minecraft != null && minecraft.level != null
					&& minecraft.player != null && ServerFeaturePolicy.allowsMod()) {
					int before = context.waypointManager().getWaypoints().size();
					context.waypointManager().clearUnlocked(WaypointSharingService.get()::canEditWaypoint);
					if (context.waypointManager().getWaypoints().size() != before) {
						WaypointUndoHistoryStore.invalidateDimension(WaypointsClient.getActiveDimensionId());
					}
					context.saveWaypoints();
					if (minecraft.gui != null && minecraft.gui.getChat() != null) {
						com.wwaypoints.client.compat.ClientMessageCompat.chat(minecraft, Component.literal("wWaypoints: Deleted all unlocked waypoints."));
					}
				}
			}));
		}
	}

	private static void showActionbarFeedback(Minecraft client, Component message) {
		Component styled = message.copy().withStyle(ChatFormatting.GRAY).withStyle(ChatFormatting.ITALIC);
		if (client.player != null) {
			com.wwaypoints.client.compat.ClientMessageCompat.overlay(client, styled);
		} else {
			client.gui.setOverlayMessage(styled, false);
		}
	}

	private static void showJoinWorldFirst(Minecraft client) {
		if (client.gui != null && client.gui.getChat() != null) {
			com.wwaypoints.client.compat.ClientMessageCompat.chat(client, Component.literal("wWaypoints: Join a world first."));
		}
	}
}
