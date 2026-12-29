package com.wwaypoints.client.addon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.wwaypoints.client.ModPaths;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the Extras a player used before they moved to wTrapping. The old settings and key bindings are written once to a
 * small file that wTrapping imports. This also runs before Minecraft's classes load, so it must not use them;
 * {@link ExtrasMove} handles everything that needs a running client.
 */
public final class ExtrasHandoff {
	private static final Logger LOGGER = LoggerFactory.getLogger("wwaypoints");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String UNBOUND = "key.keyboard.unknown";

	private ExtrasHandoff() {
	}

	/** Saved Extras choices. Only written for players who had Extras switched on. */
	public static final class Data {
		public int formatVersion = 1;
		public String toggleSneakKey = UNBOUND;
		public String signPopupKey = UNBOUND;
		public boolean disableSignPopup;
		public boolean nickHider;
		public boolean showHiddenPotionEffects;
		public boolean staySneakedInContainers = true;
		public boolean betterSneakInteractions = true;
		public boolean sneakKeybindOverrides;
		public String toggleSneakIndicator = "OFF";
		/** The normal sneak key has already been handed back or never needed it. */
		public boolean sneakKeyRestored;
		/** The normal sneak key was empty and now holds the old Toggle Sneak key. wTrapping undoes this on import. */
		public boolean sneakKeyReplaced;
		/** wTrapping was put in the mods folder once. It is never added again, so removing it sticks. */
		public boolean installed;
		public boolean moveNoticeShown;
		/** True once wTrapping owns these settings. */
		public boolean imported;
	}

	public static Path path() {
		return path(ModPaths.gameDir());
	}

	static Path path(Path gameDir) {
		return gameDir.resolve("wwaypoints/config/extras-for-wtrapping.json");
	}

	public static Data read() {
		return read(ModPaths.gameDir());
	}

	static Data read(Path gameDir) {
		Path path = path(gameDir);
		try {
			return Files.isRegularFile(path) ? GSON.fromJson(Files.readString(path), Data.class) : null;
		} catch (IOException | RuntimeException failure) {
			LOGGER.warn("Could not read the saved Extras settings", failure);
			return null;
		}
	}

	public static void write(Data data) throws IOException {
		write(ModPaths.gameDir(), data);
	}

	static void write(Path gameDir, Data data) throws IOException {
		Path path = path(gameDir);
		Files.createDirectories(path.getParent());
		Path temporary = Files.createTempFile(path.getParent(), ".extras-", ".tmp");
		try {
			Files.writeString(temporary, GSON.toJson(data));
			Files.move(temporary, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	/** Called with the settings file before removed fields are dropped, and before Minecraft rewrites options.txt. */
	public static void capture(JsonElement root) {
		capture(ModPaths.gameDir(), root);
	}

	static void capture(Path gameDir, JsonElement root) {
		if (root == null || !root.isJsonObject() || Files.exists(path(gameDir))) return;
		try {
			Path options = gameDir.resolve("options.txt");
			Data data = resolve(root.getAsJsonObject(), Files.isRegularFile(options) ? Files.readString(options) : "");
			if (data != null) write(gameDir, data);
		} catch (IOException | RuntimeException failure) {
			LOGGER.warn("Could not save the Extras settings for wTrapping", failure);
		}
	}

	/** Returns null when the player had Extras off, matching how wWaypoints 0.9.2 decided that. */
	static Data resolve(JsonObject config, String options) {
		Data data = new Data();
		data.toggleSneakKey = binding(options, "key.wwaypoints.toggle_sneak");
		data.signPopupKey = binding(options, "key.wwaypoints.sign_gui_popup_toggle");
		data.disableSignPopup = !bool(config, "signGuiPopup", true);
		data.nickHider = bool(config, "nickHider", false);
		data.showHiddenPotionEffects = bool(config, "showHiddenPotionEffectsOnHud", true);
		boolean legacyImprovements = bool(config, "toggleSneakImprovements", true);
		data.staySneakedInContainers = bool(config, "toggleSneakStaySneakedInContainers", legacyImprovements);
		data.betterSneakInteractions = bool(config, "toggleSneakBetterInteractions", legacyImprovements);
		data.sneakKeybindOverrides = bool(config, "sneakKeybindOverrides", false);
		String indicator = has(config, "toggleSneakIndicatorMode") ? config.get("toggleSneakIndicatorMode").getAsString() : null;
		boolean configured = data.disableSignPopup || data.nickHider || data.sneakKeybindOverrides
			|| indicator != null && !"OFF".equals(indicator);
		data.toggleSneakIndicator = indicator != null ? indicator
			: bool(config, "crawlToggleSneakIndicator", false) ? "WHEN_CRAWLING" : "OFF";
		boolean used = configured || !unbound(data.toggleSneakKey) || !unbound(data.signPopupKey);
		if (!has(config, "extrasEnabled")) return used ? data : null;
		if (!config.get("extrasEnabled").getAsBoolean()) return null;
		// An early migration switched Extras on for players who never used them.
		boolean wronglyAdopted = !used && !bool(config, "extrasRechecked", false) && has(config, "singleWaypointDefaults");
		return wronglyAdopted ? null : data;
	}

	/** Null when the normal sneak key already works or there is nothing to restore it from. */
	static String sneakKeyToRestore(String sneak, String toggle) {
		return unbound(sneak) && !unbound(toggle) ? toggle : null;
	}

	/** Backups made before the move can hold an empty sneak key that only Toggle Sneak made usable. */
	public static void repairRestoredSneak(Map<String, String> bindings) {
		if (AddonHooks.isRegistered(AddonHooks.WTRAPPING) || !bindings.containsKey("key.sneak")) return;
		String restored = sneakKeyToRestore(bindings.get("key.sneak"), bindings.get("key.wwaypoints.toggle_sneak"));
		if (restored != null) bindings.put("key.sneak", restored);
	}

	public static boolean unbound(String key) {
		return key == null || key.isBlank() || UNBOUND.equals(key.split(":", 2)[0]);
	}

	private static String binding(String options, String name) {
		String prefix = "key_" + name + ":";
		return options.lines().filter(line -> line.startsWith(prefix)).map(line -> line.substring(prefix.length()).trim())
			.findFirst().orElse(UNBOUND);
	}

	private static boolean has(JsonObject config, String name) {
		return config.has(name) && !config.get(name).isJsonNull();
	}

	private static boolean bool(JsonObject config, String name, boolean fallback) {
		return has(config, name) ? config.get(name).getAsBoolean() : fallback;
	}
}
