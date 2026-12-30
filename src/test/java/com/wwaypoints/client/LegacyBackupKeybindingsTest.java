package com.wwaypoints.client;

//? if ornithe {
/*import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 1.8.9 writes key bindings as numeric key codes; backups must still carry wWaypoints' bindings.
class LegacyBackupKeybindingsTest {
	@TempDir Path root;

	@Test
	void capturesNumericBindings() throws Exception {
		Path data = root.resolve("wwaypoints");
		Files.createDirectories(data.resolve("config"));
		Files.writeString(data.resolve("config/wwaypoints_label_presets.json"), "{\"myPresets\":[{\"id\":\"one\",\"name\":\"Text\"}]}");
		Files.writeString(root.resolve("options.txt"), String.join("\n",
			"guiScale:2", "key_key.forward:17", "key_key.sneak:42", "key_key.wwaypoints.open_menu:50",
			"key_key.wwaypoints.hide_waypoints:0", "key_Text Waypoint:36", "key_key.wwaypoints.clear_unlocked:-98", ""));
		JsonObject captured = JsonParser.parseString(new String(BackupKeybindings.capture(data, true), StandardCharsets.UTF_8)).getAsJsonObject();
		assertEquals(Set.of("key.sneak", "key.wwaypoints.open_menu", "key.wwaypoints.hide_waypoints", "Text Waypoint",
			"key.wwaypoints.clear_unlocked"), captured.keySet());
		assertEquals("36", captured.get("Text Waypoint").getAsString());
		assertEquals("-98", captured.get("key.wwaypoints.clear_unlocked").getAsString());
	}

	@Test
	void mergesNumericBindingsIntoOptions() {
		String merged = BackupKeybindings.merge("guiScale:2\nkey_key.wwaypoints.open_menu:50\nkey_key.forward:17\n",
			Map.of("key.wwaypoints.open_menu", "38", "Text Waypoint", "36"), Set.of("key.wwaypoints.open_menu", "Text Waypoint"));
		assertTrue(merged.contains("key_key.wwaypoints.open_menu:38\n"));
		assertTrue(merged.contains("key_key.forward:17\n"));
		assertTrue(merged.endsWith("key_Text Waypoint:36\n"));
	}

	@Test
	void newerBackupsConvertToKeyCodes() {
		Map<String, String> codes = BackupKeybindings.toLegacyCodes(Map.of(
			"key.wwaypoints.open_menu", "key.keyboard.m", "Text Waypoint", "key.mouse.left", "key.sneak", "42",
			"key.wwaypoints.hide_waypoints", "key.keyboard.unknown", "key.wwaypoints.clear_unlocked", "key.keyboard.nonsense"));
		assertEquals("50", codes.get("key.wwaypoints.open_menu"));
		assertEquals("-100", codes.get("Text Waypoint"));
		assertEquals("42", codes.get("key.sneak"));
		assertEquals("0", codes.get("key.wwaypoints.hide_waypoints"));
		assertFalse(codes.containsKey("key.wwaypoints.clear_unlocked"));
	}

	@Test
	void rejectsNonNumericJunk() {
		JsonObject value = new JsonObject();
		value.addProperty("key.wwaypoints.open_menu", "50\nguiScale:1");
		assertThrows(java.io.IOException.class, () -> BackupKeybindings.validate(value));
		value.addProperty("key.wwaypoints.open_menu", "123456");
		assertThrows(java.io.IOException.class, () -> BackupKeybindings.validate(value));
	}
}
*///?}
