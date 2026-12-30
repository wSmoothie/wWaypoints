package com.wwaypoints.legacy;

import java.util.Locale;

/** 1.8.9 stand-in for Mojang's {@code net.minecraft.ChatFormatting}, with the same codes and colours. */
public enum ChatFormatting {
	BLACK('0', 0x000000),
	DARK_BLUE('1', 0x0000AA),
	DARK_GREEN('2', 0x00AA00),
	DARK_AQUA('3', 0x00AAAA),
	DARK_RED('4', 0xAA0000),
	DARK_PURPLE('5', 0xAA00AA),
	GOLD('6', 0xFFAA00),
	GRAY('7', 0xAAAAAA),
	DARK_GRAY('8', 0x555555),
	BLUE('9', 0x5555FF),
	GREEN('a', 0x55FF55),
	AQUA('b', 0x55FFFF),
	RED('c', 0xFF5555),
	LIGHT_PURPLE('d', 0xFF55FF),
	YELLOW('e', 0xFFFF55),
	WHITE('f', 0xFFFFFF),
	OBFUSCATED('k', true),
	BOLD('l', true),
	STRIKETHROUGH('m', true),
	UNDERLINE('n', true),
	ITALIC('o', true),
	RESET('r', false);

	public static final char PREFIX_CODE = '§';

	private final char code;
	private final boolean format;
	private final Integer color;

	ChatFormatting(char code, int color) {
		this.code = code;
		this.format = false;
		this.color = color;
	}

	ChatFormatting(char code, boolean format) {
		this.code = code;
		this.format = format;
		this.color = null;
	}

	public char getChar() {
		return code;
	}

	public boolean isFormat() {
		return format;
	}

	public boolean isColor() {
		return !format && this != RESET;
	}

	public Integer getColor() {
		return color;
	}

	public String getName() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static ChatFormatting getByName(String name) {
		if (name == null) return null;
		try {
			return valueOf(name.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public static ChatFormatting getByCode(char code) {
		char lower = Character.toLowerCase(code);
		for (ChatFormatting formatting : values()) {
			if (formatting.code == lower) return formatting;
		}
		return null;
	}

	/** Removes {@code §x} codes. */
	public static String stripFormatting(String text) {
		return text == null ? null : text.replaceAll("(?i)§[0-9A-FK-OR]", "");
	}

	@Override
	public String toString() {
		return "" + PREFIX_CODE + code;
	}
}
