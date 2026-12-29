package com.wwaypoints.client.screen;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/** Search uses the same section cards, text hierarchy and controls as ordinary settings. */
final class SettingsSearchResultsPage {
	private static final Identifier OPEN_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/open_menu.png");
	private SettingsSearchResultsPage() { }

	static void build(SettingsScreen screen, int startY, int btnH, int rowGap) {
		List<SettingsSearchResult> results = SettingsSearchIndex.presentationResults(screen.currentSearchResults());
		int y = summary(screen, startY, results.size(), btnH, rowGap);
		if (results.isEmpty()) {
			y = SettingsContentRows.addHeader(screen, y, "No matching settings");
			SettingsContentRows.addRowText(screen, y, "Try another search",
				"Search by a setting name, feature, or action. Try labels, keybinds, or sharing.",
				screen.panelLeft() + 24, screen.panelWidth() - 48, btnH);
			return;
		}
		var groups = new LinkedHashMap<Object, List<SettingsSearchEntry>>();
		for (SettingsSearchResult result : results)
			groups.computeIfAbsent(result.entry().owner(), ignored -> new ArrayList<>()).add(result.entry());
		for (var group : groups.entrySet()) {
			SettingsSearchEntry first = group.getValue().get(0);
			y = SettingsContentRows.addHeader(screen, y, first.ownerLabel() + " (" + group.getValue().size() + ")");
			for (SettingsSearchEntry entry : group.getValue()) {
				Runnable open = () -> SettingsSearchCoordinator.openResult(screen, entry);
				UiTextureButton button = new UiTextureButton(0, 0, 24, btnH, Component.literal("Open " + entry.label()),
					() -> OPEN_ICON, 16, 0, open);
				String section = entry.section();
				String description = entry.description();
				if (section != null && !section.isBlank() && !section.equalsIgnoreCase(first.extension() != null ? first.ownerLabel() : first.page().label)
					&& !section.equalsIgnoreCase(first.ownerLabel())
					&& !section.equalsIgnoreCase(entry.label()))
					description = section + " - " + description;
				int rowY = y;
				y = SettingsRowControls.addActionRow(screen, y, btnH, rowGap, entry.label(), description, button, open);
				screen.addRowActionTarget(new RowActionTarget(screen.panelLeft() + 8, rowY - 4,
					screen.panelWidth() - 16, y - rowY, open));
				screen.putTip(button, "Open " + entry.ownerLabel() + " / " + entry.section());
			}
			y += 6;
		}
	}

	static void renderHoveredRow(SettingsScreen screen, GuiGraphics graphics, int mouseX, int mouseY) {
		if (!screen.isSearchActive() || mouseY < screen.contentTop || mouseY >= screen.contentBottom) return;
		for (RowActionTarget target : screen.rowActionTargets) {
			int y = target.y() - screen.contentScroll;
			if (target.w() > screen.panelWidth() / 2 && mouseX >= target.x() && mouseX < target.x() + target.w()
				&& mouseY >= y && mouseY < y + target.h()) {
				graphics.fill(target.x() + 1, y + 1, target.x() + target.w() - 1,
					y + target.h(), UiTheme.ROW_HOVER_BG);
				break;
			}
		}

	}

	private static int summary(SettingsScreen screen, int y, int count, int rowH, int rowGap) {
		UiDropdown<SettingsSearchScope> scope = new UiDropdown<>(0, 0, 10, rowH,
			SettingsSearchScope.valuesList(), screen.searchState.scope(),
			value -> value != null ? value.label() : SettingsSearchScope.ALL.label(), value -> {
				screen.searchState.setScope(value);
				screen.contentScroll = 0;
				screen.init();
			});
		y = SettingsRowControls.addFilterRow(screen, y, rowH, rowGap,
			count == 1 ? "1 result" : count + " results", "Enter to open. Esc to clear.", scope);
		return y + 10;
	}
}
