package com.wwaypoints.client.screen;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsSearchUtilTest {
	@Test
	void toggleSneakSearchUsesInlineControlsInsteadOfPopupShortcuts() {
		var entries = new java.util.ArrayList<SettingsSearchEntry>();
		SettingsSearchIndex.addSyntheticEntries(entries);
		assertFalse(entries.stream().anyMatch(e -> e.page() == SettingsScreen.Page.HOPLITE_EXTRAS));
		SettingsSearchIndex.recordEntry(entries, SettingsScreen.Page.HOPLITE_EXTRAS, "Toggle Sneak",
			"Stay Sneaked in Containers", "Keeps Toggle Sneak active while inventory and container screens are open.");
		var match = entries.get(entries.size() - 1);
		assertEquals(SettingsSearchAction.JUMP, match.action());
		assertEquals("Toggle Sneak", match.section());
		assertEquals(SettingsScreen.Page.HOPLITE_EXTRAS, match.page());
	}

	@Test
	void templateTransferSearchesOfferTemplates() {
		var entries = new java.util.ArrayList<SettingsSearchEntry>();
		SettingsSearchIndex.addSyntheticEntries(entries);
		for (String query : List.of("import template", "export template", "export templates", ".wtemplate")) {
			var results = SettingsSearchIndex.results(entries, query);
			assertFalse(results.isEmpty(), query);
			assertEquals("Open Templates", results.get(0).entry().label(), query);
		}
		for (String query : List.of("import", "export")) {
			assertEquals(SettingsScreen.Page.IMPORT, SettingsSearchIndex.results(entries, query).get(0).entry().page(), query);
		}
	}

	@Test
	void normalizeQueryTrimsAndLowercasesOnly() {
		assertEquals("label style", SettingsSearchUtil.normalizeQuery("  LaBeL Style  "));
		assertEquals("", SettingsSearchUtil.normalizeQuery(null));
	}

	@Test
	void normalizeTextCollapsesPunctuationIntoWordSpaces() {
		assertEquals("label fade 100", SettingsSearchUtil.normalizeText("Label-Fade: 100%"));
		assertEquals("abc 123", SettingsSearchUtil.normalizeText("  ABC___123  "));
		assertEquals("", SettingsSearchUtil.normalizeText(" -- "));
	}

	@Test
	void settingKeyCombinesPageSectionAndLabel() {
		assertEquals("general rendering show distance", SettingsSearchUtil.settingKey("General", "Rendering", "Show Distance"));
		assertEquals("show distance", SettingsSearchUtil.settingKey(null, null, "Show Distance"));
	}

	@Test
	void inferredKeywordsAddSearchAliasesForCommonUserTerms() {
		String transfer = SettingsSearchUtil.inferredKeywords("Import", "Waypoints", "Load Waypoints", "Open from .wwaypoint file and clipboard");
		assertTrue(transfer.contains("receive"));
		assertTrue(transfer.contains("restore"));
		assertTrue(transfer.contains("paste"));
		assertTrue(transfer.contains("browse"));
		assertTrue(transfer.contains("marker"));

		String presets = SettingsSearchUtil.inferredKeywords("Templates", "Preset Library", "Save Template", "Reusable label color keybind shortcut");
		assertTrue(presets.contains("library"));
		assertTrue(presets.contains("collection"));
		assertTrue(presets.contains("hue"));
		assertTrue(presets.contains("rebind"));
	}

	@Test
	void deleteAllUnlockedRetainsPreviousSearchTerms() {
		String keywords = SettingsSearchUtil.inferredKeywords("Keybinds", "Waypoints",
			"Delete all unlocked Waypoints", "Prompts to delete all unlocked waypoints.");
		assertTrue(keywords.contains("clear unlocked"));
		assertTrue(keywords.contains("delete unlocked"));
		assertTrue(keywords.contains("remove unlocked"));
	}

	@Test
	void shortSearchUsesWordPrefixesInsteadOfEverySubstringOrAlias() {
		var entries = List.of(
			productionEntry(SettingsScreen.Page.GENERAL, "Interface", "Animations", "Stays non-disruptive and avoids slow motion.", 0),
			productionEntry(SettingsScreen.Page.GENERAL, "Waypoints", "Sort order", "Choose ordering.", 1),
			productionEntry(SettingsScreen.Page.GENERAL, "Interface", "UI Scale", "Choose the menu size.", 2),
			productionEntry(SettingsScreen.Page.KEYBINDS, "Menus", "Open settings", "Opens settings.", 3),
			productionEntry(SettingsScreen.Page.SHARING, "Show notifications", "Invitations", "Shared content.", 4));
		var labels = SettingsSearchIndex.results(entries, "s").stream().map(r -> r.entry().label()).toList();
		assertEquals(List.of("Sort order", "UI Scale"), labels);
		assertEquals("UI Scale", SettingsSearchIndex.results(entries, "sc").get(0).entry().label());
		assertEquals("Animations", SettingsSearchIndex.results(entries, "motion").get(0).entry().label());
	}

	@Test
	void scoreRanksExactLabelAndRequiresEveryToken() {
		String query = SettingsSearchUtil.normalizeText("Show Distance");
		String[] tokens = query.split("\\s+");

		int exact = SettingsSearchUtil.score("Show Distance", "", "Rendering", "General", "", true, 0, query, tokens);
		int partial = SettingsSearchUtil.score("Distance", "Show compact distance", "Rendering", "General", "", true, 1, query, tokens);
		int missingToken = SettingsSearchUtil.score("Show Label", "", "Rendering", "General", "", true, 0, query, tokens);

		assertTrue(exact > partial);
		assertEquals(Integer.MIN_VALUE, missingToken);
	}

	@Test
	void scoreBoostsNonJumpActionsAndKeywordMatches() {
		String query = SettingsSearchUtil.normalizeText("import");
		String[] tokens = query.split("\\s+");

		int jump = SettingsSearchUtil.score("Import", "", "Files", "Settings", "", true, 0, query, tokens);
		int action = SettingsSearchUtil.score("Import", "", "Files", "Settings", "", false, 0, query, tokens);
		int keyword = SettingsSearchUtil.score("Files", "", "Advanced", "Settings", "import export", true, 0, query, tokens);

		assertTrue(action > jump);
		assertTrue(keyword > Integer.MIN_VALUE);
	}

	@Test
	void deathRelatedQueriesPreferDeathWaypointSetting() {
		List<SettingsSearchEntry> entries = List.of(
			productionEntry(SettingsScreen.Page.GENERAL, "Menus & Utility", "Open waypoint menu", "Opens the waypoint list/menu.", 0),
			productionEntry(SettingsScreen.Page.GENERAL, "General", "Death waypoints", "Create a temporary waypoint at your death location.", 1)
		);

		for (String query : List.of("die", "dead", "killed", "loot")) {
			String normalizedQuery = SettingsSearchUtil.normalizeText(query);
			String winningLabel = topMatchLabel(entries, normalizedQuery);
			assertEquals("Death waypoints", winningLabel, "Query '" + query + "' should favor Death waypoints");
		}
	}

	@Test
	void waypointListAndSortOrderQueriesMatchExpectedRows() {
		List<SettingsSearchEntry> entries = List.of(
			productionEntry(SettingsScreen.Page.GENERAL, "General", "Sort order", "Applies on new waypoints and when opening the Waypoints menu.", 0),
			productionEntry(SettingsScreen.Page.KEYBINDS, "Menus & Utility", "Open waypoint menu", "Opens the waypoint list/menu.", 1)
		);

		assertEquals("Sort order", topMatchLabel(entries, SettingsSearchUtil.normalizeText("list order")),
			"List/order phrasing should prefer Sort order.");
		assertEquals("Open waypoint menu", topMatchLabel(entries, SettingsSearchUtil.normalizeText("open waypoint menu")),
			"Waypoint menu query should prefer Open waypoint menu.");
	}

	@Test
	void uiScaleQueriesPreferUiScaleSetting() {
		List<SettingsSearchEntry> entries = List.of(
			productionEntry(SettingsScreen.Page.GENERAL, "UI", "UI Scale", "Menu size. The middle option adapts for lower resolutions.", 0),
			productionEntry(SettingsScreen.Page.GENERAL, "UI", "Menu background darkness", "How dark the backdrop around menus is.", 1)
		);

		for (String query : List.of("small", "medium", "big")) {
			assertEquals(
				"UI Scale",
				topMatchLabel(entries, SettingsSearchUtil.normalizeText(query)),
				"Query '" + query + "' should hit UI Scale."
			);
		}
	}

	@Test
	void reducedMotionQueriesPreferAnimationsSetting() {
		List<SettingsSearchEntry> entries = List.of(
			productionEntry(SettingsScreen.Page.GENERAL, "UI", "Animations", "All enables full UI motion. Reduced stays non-disruptive and avoids motion that slows you down. None snaps UI changes.", 0),
			productionEntry(SettingsScreen.Page.GENERAL, "UI", "Menu background darkness", "How dark the backdrop around menus is.", 1)
		);

		for (String query : List.of("less animations", "no motion")) {
			assertEquals(
				"Animations",
				topMatchLabel(entries, SettingsSearchUtil.normalizeText(query)),
				"Motion-reduction style query should prefer Animations."
			);
		}
	}

	@Test
	void fillerWordsDoNotBlockIntentQueries() {
		List<SettingsSearchEntry> entries = List.of(
			productionEntry(SettingsScreen.Page.GENERAL, "General", "Sort order", "Applies on new waypoints and when opening the Waypoints menu.", 0),
			productionEntry(SettingsScreen.Page.GENERAL, "UI", "UI Scale", "Menu size. The middle option adapts for lower resolutions.", 1),
			productionEntry(SettingsScreen.Page.GENERAL, "UI", "Animations", "All enables full UI motion. Reduced stays non-disruptive and avoids motion that slows you down. None snaps UI changes.", 2),
			productionEntry(SettingsScreen.Page.HOPLITE_EXTRAS, "Extras", "Disable Sign GUI popup", "When ON, placing signs will not open the sign editor. A server can turn this feature off.", 3)
		);

		assertEquals("UI Scale", topMatchLabel(entries, SettingsSearchUtil.normalizeText("make menu smaller")));
		assertEquals("Sort order", topMatchLabel(entries, SettingsSearchUtil.normalizeText("change list order")));
		assertEquals("Animations", topMatchLabel(entries, SettingsSearchUtil.normalizeText("turn off animations")));
		assertEquals("Disable Sign GUI popup", topMatchLabel(entries, SettingsSearchUtil.normalizeText("how do I stop signs popping up")));
	}

	@Test
	void signPopupAndToggleMetadataPreferSignGuiPopupAndToggleSneak() {
		List<SettingsSearchEntry> entries = List.of(
			productionEntry(SettingsScreen.Page.KEYBINDS, "Menus & Utility", "Disable Sign GUI popup", "Toggles suppressing the Sign GUI popup on or off.", 0),
			productionEntry(SettingsScreen.Page.HOPLITE_EXTRAS, "Extras", "Disable Sign GUI popup", "When ON, placing signs will not open the sign editor. A server can turn this feature off.", 1),
			productionEntry(SettingsScreen.Page.KEYBINDS, "Extras", "Toggle Sneak", "Toggles sneak on or off.", 2, SettingsSearchAction.JUMP)
		);

		assertEquals("Disable Sign GUI popup", topMatchLabel(entries, SettingsSearchUtil.normalizeText("sign")),
			"Search for sign should prefer Disable Sign GUI popup metadata.");
		assertTrue(matches(entries.get(0), SettingsSearchUtil.normalizeText("sign")),
			"Search for sign should match the keybind row.");
		assertTrue(matches(entries.get(1), SettingsSearchUtil.normalizeText("sign")),
			"Search for sign should match the Extras toggle row.");
		assertEquals("Toggle Sneak", topMatchLabel(entries, SettingsSearchUtil.normalizeText("shift")),
			"Search for shift should prefer Toggle Sneak.");
		assertEquals("Toggle Sneak", topMatchLabel(entries, SettingsSearchUtil.normalizeText("crouch")),
			"Search for crouch should prefer Toggle Sneak.");
	}

	@Test
	void importExportShareRestoreQueriesPreferCorrectActionCards() {
		SettingsSearchState searchState = new SettingsSearchState();
		searchState.addSyntheticEntries();
		List<SettingsSearchEntry> entries = searchState.entries();

		assertEquals(
			"Back up all wWaypoints data",
			topMatchLabel(entries, SettingsSearchUtil.normalizeText("backup share send")),
			"Backup query should lead to complete backup."
		);
		assertEquals(
			"Restore backup",
			topMatchLabel(entries, SettingsSearchUtil.normalizeText("restore load paste")),
			"Restore query should lead to complete restore."
		);
	}

	@Test
	void searchablePagesIncludeTabbedSettings() {
		List<SettingsScreen.Page> pages = SettingsSearchCoordinator.searchablePages();
		//? if !ornithe
		assertTrue(pages.contains(SettingsScreen.Page.HOPLITE_EXTRAS));
		assertTrue(pages.contains(SettingsScreen.Page.TEMPLATES));
		assertFalse(pages.contains(SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST));
	}

	@Test
	void presentationKeepsAllRankedSettingsAndDeduplicatesMenuActions() {
		var results = new java.util.ArrayList<SettingsSearchResult>();
		for (int i = 0; i < 20; i++) results.add(new SettingsSearchResult(
			new SettingsSearchEntry(SettingsScreen.Page.GENERAL, "Waypoints", "Setting " + i,
				"Description", i, SettingsSearchAction.JUMP, ""), 100 - i));
		results.add(new SettingsSearchResult(new SettingsSearchEntry(SettingsScreen.Page.IMPORT,
			"Waypoints", "Save waypoints", "", 21, SettingsSearchAction.OPEN_IMPORT_EXPORT, ""), 2));
		results.add(new SettingsSearchResult(new SettingsSearchEntry(SettingsScreen.Page.IMPORT,
			"Waypoints", "Load waypoints", "", 22, SettingsSearchAction.OPEN_IMPORT_EXPORT, ""), 1));
		var visible = SettingsSearchIndex.presentationResults(results);
		assertEquals(21, visible.size());
		assertEquals("Setting 0", visible.get(0).entry().label());
		assertEquals("Open Data", visible.get(visible.size() - 1).entry().label());
	}

	@Test
	void presetEditorPropertiesAndPresetLibraryAreExcludedFromTheIndex() {
		var entries = new java.util.ArrayList<SettingsSearchEntry>();
		SettingsSearchIndex.addLabelComposerEntries((label, description) ->
			SettingsSearchIndex.recordEntry(entries, SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST, "Presets", label, description));
		assertTrue(entries.isEmpty());
		SettingsSearchIndex.addSyntheticEntries(entries);
		assertTrue(entries.stream().noneMatch(e -> e.page() == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST));
		assertTrue(SettingsSearchIndex.results(entries, "hide when near").isEmpty());
		SettingsSearchIndex.recordEntry(entries, SettingsScreen.Page.GENERAL, "Interface", "UI Scale", "Change menu scale.");
		assertEquals("UI Scale", SettingsSearchIndex.results(entries, "ui scale").get(0).entry().label());
		assertTrue(SettingsSearchScope.valuesList().stream().noneMatch(scope -> scope.label().equals("Waypoint Presets")));
	}

	@Test
	void searchResultsRespectSidebarScope() {
		List<SettingsSearchEntry> entries = List.of(
			productionEntry(SettingsScreen.Page.GENERAL, "General", "Death waypoints", "Create a temporary waypoint at your death location.", 0),
			productionEntry(SettingsScreen.Page.KEYBINDS, "Extras", "Toggle Sneak Keybind", "Open Toggle Sneak options.", 1, SettingsSearchAction.JUMP),
			productionEntry(SettingsScreen.Page.HOPLITE_EXTRAS, "Extras", "Show hidden potion effects (HUD)", "When ON, effects with hideParticles=true still show on the HUD.", 2),
			productionEntry(SettingsScreen.Page.IMPORT, "Waypoints", "Export waypoints", "Save waypoint data to a file.", 3)
		);

		assertEquals(
			List.of("Death waypoints"),
			SettingsSearchIndex.results(entries, "de", SettingsSearchScope.GENERAL).stream().map(r -> r.entry().label()).toList()
		);
		assertEquals(
			List.of("Show hidden potion effects (HUD)"),
			SettingsSearchIndex.results(entries, "show", SettingsSearchScope.GENERAL).stream().map(r -> r.entry().label()).toList()
		);
	}

	@Test
	void cycleOptionsSearchResultIsRedirectAction() {
		java.util.ArrayList<SettingsSearchEntry> entries = new java.util.ArrayList<>();
		SettingsSearchIndex.recordEntry(
			entries,
			SettingsScreen.Page.KEYBINDS,
			"Hide Waypoints",
			"Cycle Options",
			"Press the keybind to cycle through these options from left to right."
		);

		List<SettingsSearchResult> results = SettingsSearchIndex.results(entries, "cycle options", SettingsSearchScope.ALL);
		List<SettingsSearchResult> plan = SettingsSearchIndex.presentationResults(results);

		assertEquals(1, plan.size());
		assertEquals("Cycle Options", plan.get(0).entry().label());
		assertEquals(SettingsSearchAction.OPEN_PAGE, plan.get(0).entry().action());
	}

	private static SettingsSearchEntry productionEntry(
		SettingsScreen.Page page,
		String section,
		String label,
		String description,
		int ordinal
	) {
		return productionEntry(page, section, label, description, ordinal, SettingsSearchAction.JUMP);
	}

	private static SettingsSearchEntry productionEntry(
		SettingsScreen.Page page,
		String section,
		String label,
		String description,
		int ordinal,
		SettingsSearchAction action
	) {
		return new SettingsSearchEntry(
			page,
			section,
			label,
			description,
			ordinal,
			action,
			SettingsSearchUtil.inferredKeywords(page != null ? page.label : "", section, label, description)
		);
	}

	private static String topMatchLabel(List<SettingsSearchEntry> entries, String normalizedQuery) {
		String[] tokens = normalizedQuery.isEmpty() ? new String[0] : normalizedQuery.split("\\s+");
		SettingsSearchEntry top = null;
		int topScore = Integer.MIN_VALUE;
		for (SettingsSearchEntry entry : entries) {
			int score = SettingsSearchIndex.score(entry, normalizedQuery, tokens);
			if (score > topScore) {
				topScore = score;
				top = entry;
			}
		}
		return top == null ? "" : top.label();
	}

	private static boolean matches(SettingsSearchEntry entry, String normalizedQuery) {
		String[] tokens = normalizedQuery.isEmpty() ? new String[0] : normalizedQuery.split("\\s+");
		return SettingsSearchIndex.score(entry, normalizedQuery, tokens) > Integer.MIN_VALUE;
	}
}
