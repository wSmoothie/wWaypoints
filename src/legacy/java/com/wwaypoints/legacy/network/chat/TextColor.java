package com.wwaypoints.legacy.network.chat;

import com.wwaypoints.legacy.ChatFormatting;

import java.util.Locale;

/** 1.8.9 stand-in for Mojang's {@code TextColor}: an RGB colour, optionally named after a formatting code. */
public final class TextColor {
	private final int value;
	private final String name;

	private TextColor(int value, String name) {
		this.value = value & 0xFFFFFF;
		this.name = name;
	}

	public static TextColor fromRgb(int rgb) {
		return new TextColor(rgb, null);
	}

	public static TextColor fromLegacyFormat(ChatFormatting formatting) {
		Integer color = formatting.getColor();
		return color == null ? null : new TextColor(color, formatting.getName());
	}

	public static TextColor parseColor(String text) {
		if (text == null) return null;
		if (text.startsWith("#")) {
			try {
				return fromRgb(Integer.parseInt(text.substring(1), 16));
			} catch (NumberFormatException e) {
				return null;
			}
		}
		ChatFormatting formatting = ChatFormatting.getByName(text);
		return formatting == null ? null : fromLegacyFormat(formatting);
	}

	public int getValue() {
		return value;
	}

	public String serialize() {
		return name != null ? name : String.format(Locale.ROOT, "#%06X", value);
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof TextColor color && color.value == value && java.util.Objects.equals(color.name, name);
	}

	@Override
	public int hashCode() {
		return value * 31 + (name == null ? 0 : name.hashCode());
	}

	@Override
	public String toString() {
		return serialize();
	}
}
