package com.wwaypoints.legacy;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.nio.file.Path;
import java.util.Locale;

/** 1.8.9 stand-in for Mojang's {@code Util}: time and opening links and folders in the system's apps. */
public final class Util {
	private Util() {
	}

	public static long getMillis() {
		return System.nanoTime() / 1_000_000L;
	}

	public static long getNanos() {
		return System.nanoTime();
	}

	public static OS getPlatform() {
		return OS.CURRENT;
	}

	/** Mojang's {@code Util.OS}: opening a URI with the platform's handler. */
	public enum OS {
		WINDOWS,
		OSX,
		LINUX,
		UNKNOWN;

		static final OS CURRENT = detect();

		private static OS detect() {
			String name = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
			if (name.contains("win")) return WINDOWS;
			if (name.contains("mac")) return OSX;
			if (name.contains("linux") || name.contains("unix")) return LINUX;
			return UNKNOWN;
		}

		public void openUri(String uri) {
			openUri(URI.create(uri));
		}

		public void openUri(URI uri) {
			String target = uri.toString();
			String[] command = switch (this) {
				case WINDOWS -> new String[] {"rundll32", "url.dll,FileProtocolHandler", target};
				case OSX -> new String[] {"open", target};
				default -> new String[] {"xdg-open", target};
			};
			try {
				new ProcessBuilder(command).start();
			} catch (Exception e) {
				try {
					if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(uri);
				} catch (Exception ignored) {
				}
			}
		}

		public void openFile(File file) {
			openUri(file.toURI());
		}

		public void openPath(Path path) {
			openUri(path.toUri());
		}
	}
}
