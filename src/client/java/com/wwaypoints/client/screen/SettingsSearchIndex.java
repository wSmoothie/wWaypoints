package com.wwaypoints.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class SettingsSearchIndex {
	private SettingsSearchIndex() {
	}

	static void recordEntry(List<SettingsSearchEntry> entries, SettingsScreen.Page page, String section, String label, String description) {
		if (entries == null || page == null || page == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST) {
			return;
		}

		String cleanLabel = label != null ? label.trim() : "";
		String cleanDescription = description != null ? description.trim() : "";
		if (cleanLabel.isEmpty() && cleanDescription.isEmpty()) {
			return;
		}

		SettingsSearchAction action = cycleOptionsRedirect(page, cleanLabel) ? SettingsSearchAction.OPEN_PAGE : SettingsSearchAction.JUMP;
		String keywords = SettingsSearchUtil.inferredKeywords(page.label, section, cleanLabel, cleanDescription);
		entries.add(new SettingsSearchEntry(page, section, cleanLabel, cleanDescription, entries.size(), action, keywords));
	}

	private static boolean cycleOptionsRedirect(SettingsScreen.Page page, String label) {
		return page == SettingsScreen.Page.KEYBINDS && label != null && label.equalsIgnoreCase("Cycle Options");
	}

	static void addSyntheticEntries(List<SettingsSearchEntry> entries) {
		recordSyntheticEntry(
			entries,
			SettingsScreen.Page.IMPORT,
			"Waypoints",
			"Back up all wWaypoints data",
			"Save all worlds, settings, presets, templates and custom icons in one complete backup ZIP.",
			"save saved saving send share export backup copy copied clipboard file download transfer give upload waypoint waypoints data",
			SettingsSearchAction.OPEN_IMPORT_EXPORT
		);
		recordSyntheticEntry(
			entries,
			SettingsScreen.Page.IMPORT,
			"Waypoints",
			"Restore backup",
			"Restore your full setup from a backup with automatic recovery protection. Import from saved worlds or Xaero separately.",
			"receive received load loaded open import restore bring copy paste clipboard file upload transfer move migrate world xaero waypoint waypoints data",
			SettingsSearchAction.OPEN_IMPORT_EXPORT
		);
		recordSyntheticEntry(
			entries,
			SettingsScreen.Page.TEMPLATES,
			"Templates",
			"Open Templates",
			"Opens saved waypoint templates so you can apply, rename, edit, delete, and reorder them.",
			"templates template groups saved layouts apply use rename edit delete remove reorder drag organize import export file wtemplate",
			SettingsSearchAction.OPEN_PAGE
		);
		recordSyntheticEntry(
			entries,
			SettingsScreen.Page.TEMPLATES,
			"Templates",
			"Rename or Edit Templates",
			"Open Templates to rename a saved template or edit its group settings.",
			"template templates rename edit group settings saved layout change name",
			SettingsSearchAction.OPEN_PAGE
		);
		recordSyntheticEntry(
			entries,
			SettingsScreen.Page.TEMPLATES,
			"Templates",
			"Delete Templates",
			"Open Templates to remove saved waypoint templates.",
			"template templates delete remove erase saved layout group",
			SettingsSearchAction.OPEN_PAGE
		);
	}

	static void addLabelComposerEntries(BiConsumer<String, String> recorder) {
		if (recorder == null) {
			return;
		}
		recorder.accept("Add icon", "Restore the icon element to the composition.");
		recorder.accept("Add text", "Restore the text element to the composition.");
		recorder.accept("Add distance", "Restore the distance element to the composition.");
		recorder.accept("Add shape", "Show the shape element in the composition.");
		recorder.accept("Shape type", "Pick the shape primitive (square, circle, diamond, triangle).");
		recorder.accept("Uniform Scale", "Keep shape width and height scaling together.");
		recorder.accept("Scale X", "Change the selected shape width.");
		recorder.accept("Scale Y", "Change the selected shape height.");
		recorder.accept("Colored Fill", "Use the waypoint color for this element's fill.");
		recorder.accept("Colored Outline", "Use the waypoint color for this element's outline.");
		recorder.accept("Outline", "Toggle, color, and width of the shape outline.");
		recorder.accept("Rotate", "Rotate the shape 90\u00b0 clockwise.");
		recorder.accept("Color", "Chooses Random or Fixed waypoint colors for this preset.");
		recorder.accept("Label height", "How high above the waypoint the label appears.");
		recorder.accept("Fade Range (Blocks)", "Fade labels when close.");
		recorder.accept("Always Center X", "Keep elements centered on the X axis while editing.");
		recorder.accept("Center When Done", "Center the full composition when closing the stylist.");
		recorder.accept("Scale", "Scales the selected element.");
		recorder.accept("Hide when near", "Hide the selected layer within 20 blocks.");
		recorder.accept("Show only when facing", "Only show the selected layer while facing the waypoint.");
		recorder.accept("Background", "Show or hide the selected element background.");
		recorder.accept("BG Opacity", "Background opacity for the selected element.");
		recorder.accept("Padding", "Background padding for the selected element.");
		recorder.accept("Text Shadow", "Enable a shadow for the selected element.");
		recorder.accept("Icon source", "Switch between initial and block icon.");
		recorder.accept("Block icon", "Pick the block or item icon used by the icon layer.");
		recorder.accept("Custom icon", "Pick a custom image file used by the icon layer.");
		recorder.accept("Capitalize", "Capitalize the first-letter initial.");
		recorder.accept("Square BG", "Use a square background for the initial icon.");
		recorder.accept("Shorten Distance", "Show long distances in a compact format.");
		recorder.accept("Default Text", "Text shown by the global text layer.");
		recorder.accept("Waypoint Name", "Edit this waypoint's label text.");
		recorder.accept("Max limit", "Maximum number of special waypoints to keep.");
		recorder.accept("Delete on arrival", "Delete special waypoints after reaching them.");
	}

	static int score(SettingsSearchEntry entry, String normalizedQuery, String[] tokens) {
		if (entry == null) {
			return Integer.MIN_VALUE;
		}

		return SettingsSearchUtil.score(
			entry.label(),
			entry.description(),
			entry.section(),
			entry.extension() != null ? entry.extension().label() : entry.page() != null ? entry.page().label : "",
			entry.keywords(),
			entry.action() == SettingsSearchAction.JUMP,
			entry.ordinal(),
			normalizedQuery,
			tokens
		);
	}

	static boolean isActive(String query) {
		return !SettingsSearchUtil.normalizeQuery(query).isEmpty();
	}

	static String settingKey(SettingsScreen.Page page, String section, String label) {
		return SettingsSearchUtil.settingKey(page != null ? page.label : "", section, label);
	}

	static boolean matchesJumpHighlight(
		long jumpHighlightUntilMs,
		SettingsScreen.Page page,
		String currentSectionHeader,
		String label,
		SettingsScreen.Page jumpHighlightPage,
		String jumpHighlightSection,
		String jumpHighlightLabel
	) {
		return jumpHighlightUntilMs > 0L && System.currentTimeMillis() <= jumpHighlightUntilMs
			&& page == jumpHighlightPage
			&& settingKey(page, currentSectionHeader, label).equals(settingKey(jumpHighlightPage, jumpHighlightSection, jumpHighlightLabel));
	}

	static List<SettingsSearchResult> results(List<SettingsSearchEntry> entries, String query) {
		return results(entries, query, SettingsSearchScope.ALL);
	}

	static List<SettingsSearchResult> results(List<SettingsSearchEntry> entries, String query, SettingsSearchScope scope) {
		String normalizedQuery = SettingsSearchUtil.normalizeText(query);
		if (normalizedQuery.isEmpty()) {
			return List.of();
		}

		String[] tokens = normalizedQuery.split("\\s+");
		List<SettingsSearchResult> results = new ArrayList<>();
		for (SettingsSearchEntry entry : entries) {
			if (scope != null && !scope.includes(entry)) {
				continue;
			}
			int score = score(entry, normalizedQuery, tokens);
			if (score > Integer.MIN_VALUE) {
				results.add(new SettingsSearchResult(entry, score));
			}
		}

		results.sort(
			Comparator.comparingInt(SettingsSearchResult::score)
				.reversed()
				.thenComparing(r -> r.entry().label(), String.CASE_INSENSITIVE_ORDER)
				.thenComparingInt(r -> r.entry().ordinal())
		);
		return List.copyOf(results);
	}

	static List<SettingsSearchResult> presentationResults(List<SettingsSearchResult> results) {
		List<SettingsSearchResult> visible = new ArrayList<>();
		LinkedHashSet<String> keys = new LinkedHashSet<>();
		LinkedHashSet<String> labels = new LinkedHashSet<>();
		for (SettingsSearchResult result : results) {
			SettingsSearchEntry entry = result.entry();
			String key = entry.action() == SettingsSearchAction.JUMP
				? entry.owner() + ":" + settingKey(entry.page(), entry.section(), entry.label()) : actionResultKey(entry);
			if (keys.add(key) && labels.add(entry.owner() + ":" + SettingsSearchUtil.normalizeText(entry.label()))) visible.add(entry.action() == SettingsSearchAction.JUMP ? result : canonicalActionResult(result));
		}
		return List.copyOf(visible);
	}

	private static String actionResultKey(SettingsSearchEntry entry) {
		if (entry == null) {
			return "";
		}
		SettingsScreen.Page page = entry.page();
		return entry.action() + ":" + (page != null ? page.name() : "");
	}

	private static SettingsSearchResult canonicalActionResult(SettingsSearchResult result) {
		SettingsSearchEntry entry = result != null ? result.entry() : null;
		if (entry == null) {
			return result;
		}
		SettingsSearchEntry canonical = switch (entry.action()) {
			case OPEN_IMPORT_EXPORT -> new SettingsSearchEntry(
				SettingsScreen.Page.IMPORT,
				"Data",
				"Open Data",
				"Opens complete backups and restore for your own devices, saved-world copying and Xaero import.",
				entry.ordinal(),
				SettingsSearchAction.OPEN_IMPORT_EXPORT,
				entry.keywords()
			);
			default -> entry;
		};
		return new SettingsSearchResult(canonical, result.score());
	}

	private static void recordSyntheticEntry(
		List<SettingsSearchEntry> entries,
		SettingsScreen.Page page,
		String section,
		String label,
		String description,
		String keywords,
		SettingsSearchAction action
	) {
		if (entries != null && page != null && label != null && !label.isBlank()) {
			entries.add(new SettingsSearchEntry(page, section, label, description, entries.size(), action, keywords));
		}
	}
}







