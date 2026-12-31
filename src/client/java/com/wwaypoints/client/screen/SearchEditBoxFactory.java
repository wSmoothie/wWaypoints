package com.wwaypoints.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class SearchEditBoxFactory {
	static final Identifier SEARCH_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/search.png");

	private static final int DEFAULT_LEFT_PAD = 24;
	private static final int DEFAULT_RIGHT_PAD = 6;

	private SearchEditBoxFactory() {
	}

	static EditBox create(Font font, int x, int y, int width, int height, Component message) {
		return create(font, x, y, width, height, message, DEFAULT_LEFT_PAD, DEFAULT_RIGHT_PAD);
	}

	static EditBox create(Font font, int x, int y, int width, int height, Component message, int leftPad, int rightPad) {
		return decorate(new OffsetEditBox(
			font,
			x,
			y,
			Math.max(1, width),
			height,
			message,
			Math.max(0, (height - font.lineHeight) / 2) + 1
		), leftPad, rightPad);
	}

	private static EditBox decorate(OffsetEditBox searchBox, int leftPad, int rightPad) {
		searchBox.withUiChrome(leftPad, rightPad)
			.withCompactChrome()
			.withLeadingIcon(SEARCH_ICON, Math.min(16, Math.max(10, searchBox.getHeight())));
		searchBox.setBordered(false);
		return searchBox;
	}

	static WaypointSearch forWaypointList(Font font, int x, int y, int width, int height, boolean compact) {
		Component hint = CompatEditBox.hint(compact ? "Search" : "Search...");
		return new WaypointSearch(font, x, y, width, height, hint, font.width(hint));
	}

	static void restore(EditBox current, EditBox previous) {
		if (previous == null) return;
		current.setValue(previous.getValue());
		int cursor = previous.getCursorPosition();
		current.setCursorPosition(cursor);
		if (previous instanceof WaypointSearch field) {
			current.setHighlightPos(field.anchor);
		} else {
			current.setHighlightPos(previous.getHighlighted().equals(previous.getValue())
				? previous.getValue().length() - cursor : cursor);
		}
	}

	/** The editor and embedded map rebuild this field before its final width is known. */
	static final class WaypointSearch extends OffsetEditBox {
		private final Component hint;
		private final int hintWidth;
		private int anchor;

		WaypointSearch(Font font, int x, int y, int width, int height, Component hint, int hintWidth) {
			super(font, x, y, width, height, Component.literal("Search"), 0);
			this.hint = hint;
			this.hintWidth = hintWidth;
			fit(width);
		}

		@Override
		public void setHighlightPos(int position) {
			super.setHighlightPos(position);
			// The selected substring alone cannot identify which end the cursor is at.
			anchor = Math.max(0, Math.min(position, getValue().length()));
		}

		@Override
		void setUiChromeBounds(int x, int y, int width, int height) {
			boolean resized = getWidth() != width;
			super.setUiChromeBounds(x, y, width, height);
			if (resized) fit(width);
			if (narrow(width)) {
				int size = Math.min(16, Math.min(height, width - 8));
				withLeadingIcon(isFocused() || !getValue().isEmpty() ? null : SEARCH_ICON, size);
			}
		}

		private static boolean narrow(int width) {
			return width < DEFAULT_LEFT_PAD + DEFAULT_RIGHT_PAD + 16;
		}

		private void fit(int width) {
			// Keep the end-of-text caret and its shadow inside the right border.
			decorate(this, narrow(width) ? 2 : 22, 8);
			setHint(!narrow(width) && hintWidth <= getInnerWidth() ? hint : Component.empty());
			if (getValue().isEmpty()) return;
			// Vanilla keeps the old scroll offset after a resize. Older clients scroll only on
			// highlight changes. Refit both ends without moving the caret or firing a search.
			super.setHighlightPos(0);
			super.setHighlightPos(getCursorPosition());
			super.setHighlightPos(anchor);
		}
	}

	static void setBounds(AbstractWidget searchBox, int x, int y, int width, int height) {
		if (searchBox instanceof OffsetEditBox offset) {
			offset.setUiChromeBounds(x, y, width, height);
		} else if (searchBox != null) {
			searchBox.setX(x);
			searchBox.setY(y);
			searchBox.setWidth(width);
			CompatWidget.setHeight(searchBox, height);
		}
	}
}
