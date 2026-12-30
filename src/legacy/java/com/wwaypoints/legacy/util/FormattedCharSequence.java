package com.wwaypoints.legacy.util;

import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.network.chat.Style;

/**
 * 1.8.9 stand-in for Mojang's {@code FormattedCharSequence}: styled text, one code point at a time, already laid out
 * for display.
 */
@FunctionalInterface
public interface FormattedCharSequence {
	FormattedCharSequence EMPTY = sink -> true;

	/** Feeds each character to the sink; stops early when the sink returns false. */
	boolean accept(FormattedCharSink sink);

	/** One character in one style, like Mojang's. */
	static FormattedCharSequence codepoint(int codePoint, Style style) {
		return sink -> sink.accept(0, style, codePoint);
	}

	static FormattedCharSequence forward(String text, Style style) {
		return sink -> {
			int index = 0;
			for (int i = 0; i < text.length(); ) {
				int codePoint = text.codePointAt(i);
				if (!sink.accept(index++, style, codePoint)) return false;
				i += Character.charCount(codePoint);
			}
			return true;
		};
	}

	static FormattedCharSequence of(Component component) {
		return sink -> {
			boolean[] going = {true};
			int[] index = {0};
			component.forEachRun((style, text) -> {
				for (int i = 0; going[0] && i < text.length(); ) {
					int codePoint = text.codePointAt(i);
					going[0] = sink.accept(index[0]++, style, codePoint);
					i += Character.charCount(codePoint);
				}
			}, Style.EMPTY);
			return going[0];
		};
	}

	static FormattedCharSequence composite(FormattedCharSequence first, FormattedCharSequence second) {
		return sink -> first.accept(sink) && second.accept(sink);
	}

	static FormattedCharSequence composite(java.util.List<FormattedCharSequence> parts) {
		return sink -> {
			for (FormattedCharSequence part : parts) {
				if (!part.accept(sink)) return false;
			}
			return true;
		};
	}

	/** The plain text this sequence spells. */
	default String plainText() {
		StringBuilder out = new StringBuilder();
		accept((index, style, codePoint) -> {
			out.appendCodePoint(codePoint);
			return true;
		});
		return out.toString();
	}
}
