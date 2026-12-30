package com.wwaypoints.legacy.network.chat.contents;

import com.wwaypoints.legacy.network.chat.ComponentContents;
import com.wwaypoints.legacy.network.chat.Style;

import java.util.function.BiConsumer;

/** 1.8.9 stand-in for Mojang's {@code KeybindContents}: shows a key binding's name. */
public record KeybindContents(String name) implements ComponentContents {
	public String getName() {
		return name;
	}

	@Override
	public void visit(BiConsumer<Style, String> visitor, Style style) {
		visitor.accept(style, name);
	}
}
