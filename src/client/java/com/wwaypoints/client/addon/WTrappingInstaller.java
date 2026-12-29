package com.wwaypoints.client.addon;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Downloads wTrapping from Modrinth into the mods folder, once, for players who had Extras on.
 * Also runs before Minecraft's classes load, so it must not use them.
 */
public final class WTrappingInstaller {
	private static final Logger LOGGER = LoggerFactory.getLogger("wwaypoints");
	private static volatile boolean installedThisSession;

	private WTrappingInstaller() {
	}

	static boolean installedThisSession() {
		return installedThisSession;
	}

	/** Waits for the download, for about ten seconds at most. Returns the new jar, or null when nothing was installed. */
	public static Path install(Path gameDir, String loader, String minecraft) {
		try {
			Path installed = install(gameDir, loader, minecraft, waypointsVersion(), new WTrappingDownload());
			if (installed != null) {
				installedThisSession = true;
				LOGGER.info("Installed {} because Extras were turned on", installed);
			}
			return installed;
		} catch (IOException | RuntimeException failure) {
			LOGGER.warn("Could not install wTrapping. It is tried again on the next start", failure);
			return null;
		}
	}

	static Path install(Path gameDir, String loader, String minecraft, String waypoints, WTrappingDownload download)
			throws IOException {
		captureOldSettings(gameDir);
		ExtrasHandoff.Data data = ExtrasHandoff.read(gameDir);
		if (data == null || data.installed || data.imported) return null;
		Path mods = gameDir.resolve("mods");
		Files.createDirectories(mods);
		Path target = null;
		if (!hasCopy(mods)) {
			WTrappingDownload.Jar jar = download.fetch(loader, minecraft, waypoints);
			if (jar == null) {
				LOGGER.info("Modrinth has no wTrapping for {} {} yet", loader, minecraft);
				return null;
			}
			target = mods.resolve(jar.name());
			// Loaders ignore the temporary name, so an interrupted copy is never read as a mod.
			Path temporary = Files.createTempFile(mods, ".wtrapping-", ".tmp");
			try {
				Files.write(temporary, jar.bytes());
				Files.move(temporary, target);
			} finally {
				Files.deleteIfExists(temporary);
			}
		}
		data.installed = true;
		ExtrasHandoff.write(gameDir, data);
		return target;
	}

	private static String waypointsVersion() throws IOException {
		try (InputStream version = WTrappingInstaller.class.getResourceAsStream("/assets/wwaypoints/release-version.txt")) {
			if (version == null) throw new IOException("The wWaypoints version is missing");
			return new String(version.readAllBytes(), StandardCharsets.UTF_8).trim();
		}
	}

	/** Includes copies a launcher switched off by renaming them. */
	private static boolean hasCopy(Path mods) throws IOException {
		try (var files = Files.list(mods)) {
			return files.map(file -> file.getFileName().toString().toLowerCase(Locale.ROOT))
				.anyMatch(name -> name.startsWith("wtrapping") && name.contains(".jar"));
		}
	}

	private static void captureOldSettings(Path gameDir) throws IOException {
		if (Files.exists(ExtrasHandoff.path(gameDir))) return;
		for (String location : new String[] {"wwaypoints/config/wwaypoints.json", "config/wwaypoints.json"}) {
			Path config = gameDir.resolve(location);
			if (!Files.isRegularFile(config)) continue;
			ExtrasHandoff.capture(gameDir, JsonParser.parseString(Files.readString(config)));
			return;
		}
	}
}
