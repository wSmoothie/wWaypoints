package com.wwaypoints.client.compat;

import net.minecraft.client.gui.components.EditBox;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** Optional EditBox presentation features added by newer Minecraft releases. */
public final class EditBoxCompat {
	private EditBoxCompat() {
	}

	public static void setCentered(EditBox editBox, boolean centered) {
		if (editBox == null) return;
		//? if >=1.21.6 || ornithe {
		editBox.setCentered(centered);
		//?}
	}

	/** A responder set afterwards replaces this filter on 26.x; use {@link #setFilteredResponder} for both. */
	public static void setFilter(EditBox editBox, Predicate<String> filter) {
		if (editBox == null || filter == null) return;
		//? if <26.1 {
		editBox.setFilter(filter);
		//?} else {
		/*String[] lastAccepted = {editBox.getValue()};
		editBox.setResponder(value -> {
			if (filter.test(value)) {
				lastAccepted[0] = value;
			} else {
				editBox.setValue(lastAccepted[0] != null ? lastAccepted[0] : "");
			}
		});
		*///?}
	}

	/** Refuses edits the filter rejects and reports only accepted ones, as the vanilla filter did before 26.1. */
	public static void setFilteredResponder(EditBox editBox, Predicate<String> filter, Consumer<String> responder) {
		//? if <26.1 {
		editBox.setFilter(filter);
		editBox.setResponder(responder);
		//?} else {
		/*String[] lastAccepted = {editBox.getValue()};
		boolean[] restoring = {false};
		editBox.setResponder(value -> {
			if (restoring[0]) return;
			if (filter.test(value)) {
				lastAccepted[0] = value;
				responder.accept(value);
				return;
			}
			// The edit already happened, so work out which part of the accepted text it replaced.
			String accepted = lastAccepted[0];
			int caret = editBox.getCursorPosition();
			int end = Math.max(0, accepted.length() - (value.length() - caret));
			int start = 0;
			while (start < Math.min(end, caret) && accepted.charAt(start) == value.charAt(start)) start++;
			restoring[0] = true;
			try {
				editBox.setValue(accepted);
			} finally {
				restoring[0] = false;
			}
			editBox.setCursorPosition(end);
			editBox.setHighlightPos(start);
		});
		*///?}
	}
}
