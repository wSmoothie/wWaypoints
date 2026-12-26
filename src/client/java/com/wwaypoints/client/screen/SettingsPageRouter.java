package com.wwaypoints.client.screen;

final class SettingsPageRouter {
	private SettingsPageRouter() {
	}

	static void buildContent(SettingsScreen screen, int startY, int btnH, int rowGap) {
		if (!screen.searchIndexingMode && screen.isSearchActive()) {
			SettingsSearchResultsPage.build(screen, startY, btnH, rowGap);
			return;
		}
		if (SettingsShellRenderer.pageUsesCards(screen.page, screen.isSearchActive())) {
			startY += 6;
		}
		buildRows(screen, startY, btnH, rowGap);
	}

	static boolean showingEmbeddedPresetLibrary(SettingsScreen screen) {
		return !screen.searchIndexingMode
			&& !screen.isSearchActive()
			&& !screen.detachedStylistActive()
			&& !screen.specialStylistActive()
			&& screen.page == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST
			&& !screen.forceComposerStylist;
	}

	static boolean embeddedPresetLibraryHit(SettingsScreen screen, double x, double y) {
		if (!showingEmbeddedPresetLibrary(screen) || screen.embeddedPresetLibrary == null) {
			return false;
		}
		if (screen.embeddedPresetLibrary.hasOpenModal()) {
			return x >= screen.frameLeft && x <= screen.frameRight && y >= screen.frameTop && y <= screen.frameBottom;
		}
		return x >= screen.panelLeft && x <= screen.panelRight && y >= screen.contentTop && y <= screen.contentBottom;
	}

	static void buildRows(SettingsScreen screen, int startY, int btnH, int rowGap) {
		// Search collects the built-in pages, so an open extension page must not stand in for them.
		if (!screen.searchIndexingMode && SettingsExtensions.active(screen) != null) {
			SettingsExtensions.buildActive(screen, startY, btnH, rowGap);
			return;
		}
		screen.currentSectionHeader = screen.page != null ? screen.page.label : null;
		switch (screen.page) {
			case DEV:
				SettingsDevPage.build(screen, startY, btnH, rowGap);
				break;
			case GENERAL:
				SettingsGeneralPage.build(screen, startY, btnH, rowGap);
				break;
			case KEYBINDS:
				SettingsKeybindsPage.build(screen, startY, btnH, rowGap);
				break;
			case NOTIFICATIONS:
				SettingsNotificationsPage.build(screen, startY, btnH, rowGap);
				break;
			case SHARING:
				SettingsSharingPage.build(screen, startY, btnH, rowGap);
				break;
			case WAYPOINTS_LABEL_STYLIST:
				if (showingEmbeddedPresetLibrary(screen)) {
					buildEmbeddedPresetLibraryPage(screen, startY);
				} else {
					screen.buildWaypointLabelStylistPage(startY, btnH, rowGap);
				}
				break;
			case TEMPLATES:
				SettingsTemplatesPage.build(screen, startY, btnH, rowGap);
				break;
			case HOPLITE:
				SettingsHoplitePage.build(screen, startY, btnH, rowGap);
				break;
			case IMPORT:
				SettingsImportPage.build(screen, startY, btnH, rowGap);
				break;
		}
	}

	private static void buildEmbeddedPresetLibraryPage(SettingsScreen screen, int startY) {
		int x = screen.panelLeft + 8;
		int y = startY;
		int w = Math.max(320, screen.panelWidth - 16);
		int h = Math.max(260, screen.contentBottom - y);
		screen.embeddedPresetLibrary = new PresetLibraryScreen(screen, true);
		screen.embeddedPresetLibrary.initEmbedded(
			x,
			y,
			w,
			h,
			screen.frameLeft,
			screen.frameTop,
			Math.max(1, screen.frameRight - screen.frameLeft),
			Math.max(1, screen.frameBottom - screen.frameTop)
		);
	}
}







