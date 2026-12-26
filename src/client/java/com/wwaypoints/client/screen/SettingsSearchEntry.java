package com.wwaypoints.client.screen;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
record SettingsSearchEntry(
	SettingsScreen.Page page,
	String section,
	String label,
	String description,
	int ordinal,
	SettingsSearchAction action,
	String keywords,
	SettingsExtensions.Entry extension
) {
	SettingsSearchEntry(SettingsScreen.Page page, String section, String label, String description, int ordinal) {
		this(page, section, label, description, ordinal, SettingsSearchAction.JUMP, "");
	}

	SettingsSearchEntry(SettingsScreen.Page page, String section, String label, String description, int ordinal,
		SettingsSearchAction action, String keywords) {
		this(page, section, label, description, ordinal, action, keywords, null);
	}

	SettingsSearchEntry withExtension(SettingsExtensions.Entry owner) {
		return new SettingsSearchEntry(page, section, label, description, ordinal, action,
			SettingsSearchUtil.inferredKeywords(owner.label(), section, label, description), owner);
	}

	/** Extension pages have no built-in page of their own, so results are grouped and compared by this. */
	Object owner() {
		return extension != null ? extension.id() : page;
	}

	String ownerLabel() {
		return extension != null ? extension.label() : SettingsNavigationModel.sidebarLabelFor(page);
	}

	SettingsSearchEntry {
		action = action != null ? action : SettingsSearchAction.JUMP;
		keywords = keywords != null ? keywords : "";
	}
}
