package com.wwaypoints.legacy.util;

import com.wwaypoints.legacy.ChatFormatting;
import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.network.chat.FormattedText;
import com.wwaypoints.legacy.network.chat.Style;

/** 1.8.9 stand-in for Mojang's {@code StringDecomposer}: reads {@code §} codes as styles. */
public final class StringDecomposer {
	private StringDecomposer() {
	}

	public static String getPlainText(FormattedText text) {
		return plain(text.getString());
	}

	public static String getPlainText(Component text) {
		StringBuilder out = new StringBuilder();
		text.forEachRun((style, run) -> out.append(plain(run)), Style.EMPTY);
		return out.toString();
	}

	/** Feeds {@code text} to the sink, applying each {@code §} code to the style like Mojang's: a colour clears formats, reset returns to {@code base}. */
	public static boolean iterateFormatted(String text, Style base, FormattedCharSink sink) {
		Style style = base;
		int index = 0;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == ChatFormatting.PREFIX_CODE) {
				if (i + 1 >= text.length()) break;
				ChatFormatting formatting = ChatFormatting.getByCode(text.charAt(++i));
				if (formatting == ChatFormatting.RESET) style = base;
				else if (formatting != null && formatting.isColor()) style = Style.EMPTY.withColor(formatting)
					.withClickEvent(style.getClickEvent()).withHoverEvent(style.getHoverEvent());
				else if (formatting != null) style = style.applyFormat(formatting);
				continue;
			}
			int codePoint = Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))
				? Character.toCodePoint(c, text.charAt(++i)) : c;
			if (!sink.accept(index++, style, codePoint)) return false;
		}
		return true;
	}

	/** Each run of {@code text} in its own style, with {@code §} codes applied within it. */
	public static boolean iterateFormatted(Component text, Style base, FormattedCharSink sink) {
		boolean[] going = {true};
		text.forEachRun((style, run) -> {
			if (going[0]) going[0] = iterateFormatted(run, style, sink);
		}, base);
		return going[0];
	}

	private static String plain(String text) {
		if (text.indexOf(ChatFormatting.PREFIX_CODE) < 0) return text;
		StringBuilder out = new StringBuilder();
		iterateFormatted(text, Style.EMPTY, (index, style, codePoint) -> {
			out.appendCodePoint(codePoint);
			return true;
		});
		return out.toString();
	}
}
