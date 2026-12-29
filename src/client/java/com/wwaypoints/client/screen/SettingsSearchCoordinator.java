package com.wwaypoints.client.screen;

import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashSet;

final class SettingsSearchCoordinator {
	private SettingsSearchCoordinator() {
	}

	static boolean matchesJumpHighlight(SettingsScreen screen, String label) {
		return SettingsSearchIndex.matchesJumpHighlight(
			screen.jumpHighlightUntilMs,
			screen.page,
			screen.currentSectionHeader,
			label,
			screen.jumpHighlightPage,
			screen.jumpHighlightSection,
			screen.jumpHighlightLabel
		);
	}

	static void onQueryChanged(SettingsScreen screen, String query) {
		SettingsSearchState.QueryChange change = screen.searchState.updateQuery(query, screen.contentScroll);
		if (change.changed()) {
			boolean wasFocused = screen.settingsSearchBox != null && screen.settingsSearchBox.isFocused();
			screen.contentScroll = change.contentScrollAfter();
			screen.init();
			if (wasFocused && screen.settingsSearchBox != null) {
				screen.settingsSearchBox.setFocused(true);
			}
		}
	}

	static List<SettingsSearchEntry> buildIndexSnapshot(SettingsScreen screen, int startY, int btnH, int rowGap) {
		SettingsScreen.Page previousPage = screen.page;
		boolean previousIndexingMode = screen.searchIndexingMode;
		SettingsScreen.Page previousIndexPage = screen.searchIndexPage;
		String previousIndexSection = screen.searchIndexSection;
		SettingsExtensions.Entry previousExtension = SettingsExtensions.active(screen);
		SettingsExtensions.clearActive(screen);
		screen.searchIndexingMode = true;

		for (SettingsScreen.Page page : searchablePages()) {
			screen.page = page;
			screen.searchIndexPage = page;
			screen.searchIndexSection = page.label;
			screen.currentSectionHeader = page.label;
			SettingsPageRouter.buildRows(screen, startY, btnH, rowGap);
		}

		for (SettingsExtensions.Entry extension : SettingsExtensions.searchableEntries()) {
			int first = screen.searchState.entries().size();
			SettingsExtensions.activate(screen, extension);
			screen.page = SettingsScreen.Page.GENERAL;
			screen.searchIndexPage = SettingsScreen.Page.GENERAL;
			screen.searchIndexSection = extension.label();
			SettingsExtensions.buildActive(screen, startY, btnH, rowGap);
			List<SettingsSearchEntry> added = screen.searchState.entries().subList(first, screen.searchState.entries().size());
			added.replaceAll(entry -> entry.withExtension(extension));
		}
		SettingsExtensions.clearActive(screen);
		if (previousExtension != null) SettingsExtensions.activate(screen, previousExtension);

		screen.searchState.addSyntheticEntries();
		List<SettingsSearchEntry> snapshot = List.copyOf(screen.searchState.entries());
		screen.searchState.clearEntries();
		screen.searchIndexingMode = previousIndexingMode;
		screen.searchIndexPage = previousIndexPage;
		screen.searchIndexSection = previousIndexSection;
		screen.page = previousPage;
		screen.clearSearchIndexBuildArtifacts();
		return snapshot;
	}

	static List<SettingsScreen.Page> searchablePages() {
		LinkedHashSet<SettingsScreen.Page> pages = new LinkedHashSet<>();
		for (SettingsSidebarEntry entry : SettingsNavigationModel.sidebarEntries()) {
			if (entry != null && entry.page != null) {
				pages.add(entry.page);
			}
		}
		// Preset properties belong to individual editors, not the settings search.
		pages.remove(SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST);
		return new ArrayList<>(pages);
	}

	static void openResult(SettingsScreen screen, SettingsSearchEntry entry) {
		if (entry != null && entry.page() != null) {
			SettingsExtensions.clearActive(screen);
			if (entry.page() == SettingsScreen.Page.IMPORT) {
				screen.importSubTab = importSubTabForSection(entry.section());
			}
			if (entry.action() == SettingsSearchAction.OPEN_IMPORT_EXPORT) {
				clearAndOpenPage(screen, SettingsScreen.Page.IMPORT);
			} else if (entry.action() == SettingsSearchAction.OPEN_PAGE && !"Cycle Options".equals(entry.label())) {
				clearAndOpenPage(screen, entry.page());
			} else {
				if (entry.extension() != null) SettingsExtensions.activate(screen, entry.extension());
				screen.page = entry.page();
				screen.jumpHighlightPage = entry.page();
				screen.jumpHighlightSection = entry.section();
				screen.jumpHighlightLabel = entry.label();
				screen.jumpHighlightUntilMs = System.currentTimeMillis() + 1000L;
				screen.searchState.clear();
				screen.contentScroll = 0;
				screen.init();
			}
		}
	}

	static int importSubTabForSection(String section) {
		return 0;
	}

	static void clearState(SettingsScreen screen) {
		screen.searchState.clear();
	}

	static void clearAndOpenPage(SettingsScreen screen, SettingsScreen.Page targetPage) {
		if (targetPage != null) {
			clearState(screen);
			screen.contentScroll = 0;
			if (targetPage == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST) {
				screen.forceComposerStylist = false;
			}
			SettingsExtensions.clearActive(screen);
			screen.page = targetPage;
			screen.init();
		}
	}
}







