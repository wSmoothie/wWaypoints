package com.wwaypoints.client.screen;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ModConfig;

final class SettingsHoplitePage {
	private SettingsHoplitePage() {
	}

	static void build(SettingsScreen screen, int startY, int btnH, int rowGap) {
		int y = startY;
		ModConfig cfg = WaypointsClient.getConfig();
		if (cfg != null) {
			y = SettingsContentRows.addHeader(screen, y, "Hoplite");
			y = SettingsContentRows.addToggleRow(screen,
				y, btnH, rowGap, "Enable Hoplite features", "Master switch for all Hoplite integration features.", SettingsDefaults.toggle(() -> cfg.hopliteEnabled, SettingsDefaults.CONFIG.hopliteEnabled), v -> {
					applyMasterToggle(cfg, v);
					WaypointsClient.saveConfig();
					screen.refreshPage();
				}, true
			);
			y = SettingsContentRows.addToggleRowWithButton(screen,
				y, btnH, rowGap, "Auto supply drop waypoints", "Automatically creates supply drop waypoints.", SettingsDefaults.toggle(() -> cfg.hopliteAutoSupplyDropWaypoints, SettingsDefaults.CONFIG.hopliteAutoSupplyDropWaypoints), v -> {
					cfg.hopliteAutoSupplyDropWaypoints = v;
					WaypointsClient.saveConfig();
				}, () -> cfg.hopliteEnabled, "Configure", () -> screen.openSpecialLabelStylist(HopliteAppearanceScreen.Kind.SUPPLY_DROP)
			);
			y = SettingsContentRows.addToggleRowWithButton(screen,
				y, btnH, rowGap, "Auto pick waypoint", "Creates a waypoint when you auto-pick a block.", SettingsDefaults.toggle(() -> cfg.hopliteAutoPickCreatesWaypoint, SettingsDefaults.CONFIG.hopliteAutoPickCreatesWaypoint), v -> {
					cfg.hopliteAutoPickCreatesWaypoint = v;
					WaypointsClient.saveConfig();
				}, () -> cfg.hopliteEnabled, "Configure", () -> screen.openSpecialLabelStylist(HopliteAppearanceScreen.Kind.AUTO_PICK)
			);
			y = SettingsContentRows.addSectionSpacer(screen, y, 10);
			y = SettingsContentRows.addHeader(screen, y, "Party");
			y = SettingsContentRows.addToggleRow(screen, y, btnH, rowGap, "Party Management",
				"Sync parties you host with an automatically generated Party Folder.",
				SettingsDefaults.toggle(() -> cfg.hoplitePartyManagement, SettingsDefaults.CONFIG.hoplitePartyManagement), v -> {
					cfg.hoplitePartyManagement = v;
					WaypointsClient.saveConfig();
				}, () -> cfg.hopliteEnabled);
			y = SettingsContentRows.addToggleRow(screen, y, btnH, rowGap, "Add New Waypoints to Party",
				"Puts new waypoints from the menu or keybinds in your username folder inside the active Party Folder.",
				SettingsDefaults.toggle(() -> cfg.hopliteNewWaypointsToParty, SettingsDefaults.CONFIG.hopliteNewWaypointsToParty), v -> {
					cfg.hopliteNewWaypointsToParty = v;
					WaypointsClient.saveConfig();
				}, () -> cfg.hopliteEnabled && cfg.hoplitePartyManagement);
			SettingsContentRows.addToggleRow(screen, y, btnH, rowGap, "Allow Party Members to Warp for Me",
				"Let party members use /p warp through you when you lead a Patreon-powered party. Members share a 15-second cooldown. Your warps have no cooldown.",
				SettingsDefaults.toggle(() -> cfg.hopliteAllowPartyWarp, SettingsDefaults.CONFIG.hopliteAllowPartyWarp), v -> {
					cfg.hopliteAllowPartyWarp = v;
					WaypointsClient.saveConfig();
				}, () -> cfg.hopliteEnabled && cfg.hoplitePartyManagement);
		}
	}

	static void applyMasterToggle(ModConfig config, boolean enabled) {
		config.hopliteEnabled = enabled;
	}
}
