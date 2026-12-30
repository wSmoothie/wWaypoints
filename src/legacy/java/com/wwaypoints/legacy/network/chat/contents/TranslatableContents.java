package com.wwaypoints.legacy.network.chat.contents;

import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.network.chat.ComponentContents;
import com.wwaypoints.legacy.network.chat.Style;
import com.wwaypoints.legacy.network.chat.Translations;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.BiConsumer;

/** 1.8.9 stand-in for Mojang's {@code TranslatableContents}: a translation key with arguments. */
public final class TranslatableContents implements ComponentContents {
	private final String key;
	private final String fallback;
	private final Object[] args;

	public TranslatableContents(String key, String fallback, Object[] args) {
		this.key = key;
		this.fallback = fallback;
		this.args = args == null ? new Object[0] : args;
	}

	public String getKey() {
		return key;
	}

	public String getFallback() {
		return fallback;
	}

	public Object[] getArgs() {
		return args;
	}

	/** Fills {@code %s} and {@code %1$s} with the arguments; component arguments keep their own styles. */
	@Override
	public void visit(BiConsumer<Style, String> visitor, Style style) {
		String pattern = Translations.get(key, fallback);
		int argument = 0;
		int start = 0;
		int index;
		while ((index = pattern.indexOf('%', start)) >= 0 && index + 1 < pattern.length()) {
			char next = pattern.charAt(index + 1);
			int skip;
			int which;
			if (next == 's') {
				which = argument++;
				skip = 2;
			} else if (Character.isDigit(next) && pattern.startsWith("$s", index + 2)) {
				which = next - '1';
				skip = 4;
			} else if (next == '%') {
				visitor.accept(style, pattern.substring(start, index + 1));
				start = index + 2;
				continue;
			} else {
				start = index + 1;
				continue;
			}
			visitor.accept(style, pattern.substring(start, index));
			Object value = which >= 0 && which < args.length ? args[which] : "";
			if (value instanceof Component component) {
				component.forEachRun(visitor, style);
			} else {
				visitor.accept(style, String.valueOf(value));
			}
			start = index + skip;
		}
		visitor.accept(style, pattern.substring(start));
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof TranslatableContents that && that.key.equals(key) && Objects.equals(that.fallback, fallback)
			&& Arrays.equals(that.args, args);
	}

	@Override
	public int hashCode() {
		return Objects.hash(key, fallback, Arrays.hashCode(args));
	}
}
