package com.wwaypoints.legacy;

/**
 * Where the 1.8.9 development tooling ({@code com.wwaypoints.legacy.dev}) plugs in. That package is left out of the
 * release jar, so outside a dev run with {@code -Dwwaypoints.devWorld} every hook here does nothing.
 */
public final class LegacyDevHooks {
	private static final Hooks HOOKS = load();

	private LegacyDevHooks() {
	}

	public interface Hooks {
		void tick();

		String glState();

		void glCompare(String hook, String before);
	}

	private static Hooks load() {
		if (System.getProperty("wwaypoints.devWorld") == null) return null;
		try {
			return (Hooks) Class.forName("com.wwaypoints.legacy.dev.LegacyDevTools").getDeclaredConstructor().newInstance();
		} catch (ReflectiveOperationException | LinkageError e) {
			return null;
		}
	}

	public static void tick() {
		if (HOOKS != null) HOOKS.tick();
	}

	/** The GL state a render hook must leave as it found it, or null outside dev. */
	public static String glState() {
		return HOOKS == null ? null : HOOKS.glState();
	}

	public static void glCompare(String hook, String before) {
		if (HOOKS != null && before != null) HOOKS.glCompare(hook, before);
	}
}
