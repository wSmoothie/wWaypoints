package com.wwaypoints.legacy.network.chat;

import java.util.function.BinaryOperator;

/**
 * Looks translation keys up for {@link Component#translatable}. The 1.8.9 glue installs the game's own lookup (and
 * wWaypoints' language files) at startup; until then, and in tests, keys show as themselves.
 */
public final class Translations {
	/** (key, fallback) to text. */
	private static volatile BinaryOperator<String> lookup = (key, fallback) -> fallback != null ? fallback : key;

	private Translations() {
	}

	public static void install(BinaryOperator<String> lookup) {
		Translations.lookup = lookup;
	}

	public static String get(String key, String fallback) {
		String text = lookup.apply(key, fallback);
		return text != null ? text : key;
	}
}
