package com.wwaypoints.legacy.network.chat;

import java.util.function.BiConsumer;

/** What a text node holds: a literal string or a translation key. */
public interface ComponentContents {
	void visit(BiConsumer<Style, String> visitor, Style style);

	record Literal(String text) implements ComponentContents {
		@Override
		public void visit(BiConsumer<Style, String> visitor, Style style) {
			visitor.accept(style, text);
		}
	}

}
