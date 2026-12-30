package com.wwaypoints.legacy;

/** 1.8.9 stand-in for Mojang's {@code SharedConstants}: the game version. */
public final class SharedConstants {
	private static final Version VERSION = new Version("1.8.9");

	private SharedConstants() {
	}

	public static Version getCurrentVersion() {
		return VERSION;
	}

	/** Mojang's {@code WorldVersion}. */
	public record Version(String name) {
		public String getName() {
			return name;
		}

		public String getId() {
			return name;
		}
	}
}
