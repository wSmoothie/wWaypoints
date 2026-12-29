package com.wwaypoints.client.screen;

import java.util.List;

enum SettingsSearchScope {
	ALL("All Settings", null),
	GENERAL("Preferences", SettingsScreen.Page.GENERAL),
	CONTROLS("Controls", SettingsScreen.Page.KEYBINDS),
	DATA("Data", SettingsScreen.Page.IMPORT);

	private static final List<SettingsSearchScope> VALUES = List.of(values());

	private final String label;
	private final SettingsScreen.Page sidebarPage;

	SettingsSearchScope(String label, SettingsScreen.Page sidebarPage) {
		this.label = label;
		this.sidebarPage = sidebarPage;
	}

	static List<SettingsSearchScope> valuesList() {
		return VALUES;
	}

	String label() {
		return label;
	}

	boolean includes(SettingsSearchEntry entry) {
		if (this == ALL) {
			return true;
		}
		SettingsScreen.Page page = entry != null ? entry.page() : null;
		return page != null && switch (this) {
			case GENERAL -> page == SettingsScreen.Page.GENERAL
				|| page == SettingsScreen.Page.NOTIFICATIONS
				|| page == SettingsScreen.Page.KEYBINDS || page == SettingsScreen.Page.HOPLITE
				|| page == SettingsScreen.Page.SHARING;
			default -> SettingsNavigationModel.sidebarOf(page) == sidebarPage;
		};
	}
}
