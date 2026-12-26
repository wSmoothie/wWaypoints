package com.wwaypoints.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class KeybindCategoryNamesTest {
	@Test
	void everyControlsHeadingHasANameOnEveryMinecraftVersion() throws Exception {
		String source = Files.readString(Path.of("src/client/java/com/wwaypoints/client/ModKeybindings.java"));
		var names = JsonParser.parseString(Files.readString(
			Path.of("src/main/resources/assets/wwaypoints/lang/en_us.json"))).getAsJsonObject();
		// Read the source, so one run covers the headings of both the older and the 1.21.9+ versions.
		var older = Pattern.compile("KEY_CATEGORY\\w* = \"(key\\.categories\\.[\\w.]+)\"").matcher(source);
		int found = 0;
		while (older.find()) {
			found++;
			assertTrue(names.has(older.group(1)), older.group(1));
		}
		assertEquals(2, found);
		var newer = Pattern.compile("fromNamespaceAndPath\\(\"wwaypoints\", \"(\\w+)\"\\)").matcher(source);
		found = 0;
		while (newer.find()) {
			found++;
			String key = "key.category.wwaypoints." + newer.group(1);
			assertTrue(names.has(key), key);
		}
		assertEquals(2, found);
	}
}
