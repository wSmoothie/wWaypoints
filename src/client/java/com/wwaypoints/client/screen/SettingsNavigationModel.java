package com.wwaypoints.client.screen;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

final class SettingsNavigationModel {
	private static Identifier icon(String name) {
		return com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/" + name + ".png");
	}

	private SettingsNavigationModel() {
	}

	static List<SettingsSidebarEntry> sidebarEntries() {
		return sidebarEntries(false);
	}

	static List<SettingsSidebarEntry> sidebarEntries(boolean developerMenu) {
		List<SettingsSidebarEntry> entries = new ArrayList<>();
		entries.add(entry(SettingsScreen.Page.GENERAL, "Preferences", null, 0));
		entries.add(entry(SettingsScreen.Page.KEYBINDS, "Preferences", "Keybinds", 0));
		entries.add(entry(SettingsScreen.Page.NOTIFICATIONS, "Preferences", null, 0));
		entries.add(entry(SettingsScreen.Page.SHARING, "Preferences", "Sharing", 0));
		//? if !ornithe {
		entries.add(entry(SettingsScreen.Page.HOPLITE, "Preferences", "Hoplite", 0));
		entries.add(entry(SettingsScreen.Page.HOPLITE_EXTRAS, "Preferences", "Extras", 0));
		//?}
		entries.add(entry(SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST, "Waypoints", null, 0));
		entries.add(entry(SettingsScreen.Page.TEMPLATES, "Waypoints", null, 0));

		entries.addAll(extensionEntries(SettingsExtensions.entries()));
		entries.add(entry(SettingsScreen.Page.IMPORT, "Data", "Data", 0));
		if (developerMenu && com.wwaypoints.client.dev.DeveloperPreviewState.enabled()) {
			entries.add(entry(SettingsScreen.Page.DEV, "Developer", null, 0));
		}
		return entries;
	}

	/**
	 * Extension pages keyed by their own group, in first-registration order. Pages sharing a group are kept adjacent
	 * so the sidebar draws one heading per group however registrations interleave.
	 */
	static List<SettingsSidebarEntry> extensionEntries(List<SettingsExtensions.Entry> extensions) {
		java.util.Map<String, List<SettingsSidebarEntry>> byGroup = new java.util.LinkedHashMap<>();
		for (SettingsExtensions.Entry extension : extensions) {
			SettingsSidebarEntry entry = new SettingsSidebarEntry(extension, 0);
			entry.group = extension.group();
			byGroup.computeIfAbsent(entry.group, ignored -> new ArrayList<>()).add(entry);
		}
		List<SettingsSidebarEntry> entries = new ArrayList<>();
		byGroup.values().forEach(entries::addAll);
		return entries;
	}

	private static SettingsSidebarEntry entry(SettingsScreen.Page page, String group, String title, int subTab) {
		SettingsSidebarEntry entry = new SettingsSidebarEntry(page, 0);
		entry.group = group;
		entry.title = title;
		entry.subTab = subTab;
		return entry;
	}

	static void buildSidebarRows(
		List<SettingsSidebarRow> rows,
		int panelTop,
		int sidebarLeft,
		int sidebarWidth,
		int headerHeight,
		int headerGap,
		float uiScale,
		boolean developerMenu
	) {
		int sidebarTop = panelTop + 2;
		int sidebarRowH = 20;
		int sidebarPad = 0;
		int sidebarY = sidebarTop + sidebarPad + headerHeight + headerGap;
		int y = sidebarY;
		int indentStep = Math.max(10, Math.round(12.0F * uiScale));

		String group = "";
		for (SettingsSidebarEntry entry : sidebarEntries(developerMenu)) {
			if (!group.equals(entry.group)) { y += 16; group = entry.group; }
			SettingsScreen.Page captured = entry.page;
			int indent = entry.indentLevel * indentStep;
			int x = sidebarLeft + indent;
			int width = Math.max(1, sidebarWidth - indent);
			if (entry.extension != null) {
				rows.add(new SettingsSidebarRow(entry.extension, x, y, width, sidebarRowH, entry.indentLevel));
			} else {
				rows.add(new SettingsSidebarRow(captured, x, y, width, sidebarRowH, entry.indentLevel));
			}
			SettingsSidebarRow row = rows.get(rows.size() - 1);
			row.group = entry.group;
			row.title = entry.title;
			row.subTab = entry.subTab;
			y += sidebarRowH + 2;
		}
	}


	static int sidebarIndexAt(List<SettingsSidebarRow> rows, double mouseX, double mouseY) {
		for (int i = 0; i < rows.size(); i++) {
			SettingsSidebarRow row = rows.get(i);
			if (SettingsComposerPanelGeometry.contains(row.x, row.y, row.w, row.h, mouseX, mouseY)) {
				return i;
			}
		}

		return -1;
	}

	static int tabStripIndexAt(List<SettingsTabStripRow> rows, double mouseX, double mouseY) {
		for (int i = 0; i < rows.size(); i++) {
			SettingsTabStripRow row = rows.get(i);
			if (SettingsComposerPanelGeometry.contains(row.x, row.y, row.w, row.h, mouseX, mouseY)) {
				return i;
			}
		}

		return -1;
	}

	static String sidebarLabelFor(SettingsScreen.Page page) {
		if (page == null) {
			return "";
		}
		return switch (page) {
			case GENERAL -> "General";
			case KEYBINDS -> "Keybinds";
			case HOPLITE_EXTRAS -> "Extras";
			case SHARING -> "Sharing";
			case WAYPOINTS_LABEL_STYLIST -> "Waypoint Presets";
			default -> page.label;
			case HOPLITE -> "Hoplite";
			case IMPORT -> "Data";
		};
	}

	static Identifier sidebarIconFor(SettingsScreen.Page page) {
		return sidebarIconFor(page, 0);
	}

	static Identifier sidebarIconFor(SettingsScreen.Page page, int subTab) {
		if (page == null) return null;
		return icon(switch (page) {
			case GENERAL -> "nav_general";
			case NOTIFICATIONS -> "settings_notifications";
			case KEYBINDS, DEV -> "nav_controls";
			case SHARING -> "sharing_sent";
			case HOPLITE_EXTRAS -> "settings_utilities";
			case WAYPOINTS_LABEL_STYLIST -> "settings_presets";
			case TEMPLATES -> "block_render";
			case HOPLITE -> "settings_hoplite";
			case IMPORT -> "settings_data";
		});
	}

	static SettingsScreen.Page sidebarOf(SettingsScreen.Page page) {
		return page;
	}
}







