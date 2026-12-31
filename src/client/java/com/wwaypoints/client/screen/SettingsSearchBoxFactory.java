package com.wwaypoints.client.screen;

import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.network.chat.Component;

final class SettingsSearchBoxFactory {
	private SettingsSearchBoxFactory() {
	}

	/** Results rebuild the field on every keystroke; keep typing where the player left the caret. */
	static void carryOver(ContainerEventHandler screen, EditBox current, EditBox previous) {
		// Keys go to the screen's focused widget, which is still the removed field after a rebuild.
		if (previous != null && screen.getFocused() == previous) screen.setFocused(current);
		if (previous != null && previous.getValue().equals(current.getValue())) {
			SearchEditBoxFactory.restore(current, previous);
		}
	}

	static EditBox create(Font font, int panelLeft, int panelTop, int panelWidth, String query, Consumer<String> responder) {
		int searchW = Math.max(60, panelWidth - 20);
		int searchX = panelLeft + 10;
		EditBox searchBox = SearchEditBoxFactory.create(font, searchX, panelTop - 1, searchW, 18, Component.literal("Settings search"), 30, 26);
		if (searchBox instanceof OffsetEditBox offset) {
			offset.withClearButton();
		}
		searchBox.setMaxLength(80);
		searchBox.setValue(query != null ? query : "");
		var hint = CompatEditBox.hint("Search...");
		searchBox.setHint(hint);
		searchBox.setTextColor(-1381654);
		searchBox.setTextColorUneditable(-7364429);
		searchBox.setResponder(responder);
		return searchBox;
	}
}







