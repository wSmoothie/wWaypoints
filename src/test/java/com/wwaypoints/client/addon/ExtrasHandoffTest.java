package com.wwaypoints.client.addon;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wwaypoints.client.ConfigStorage;
import com.wwaypoints.client.ModPaths;
import com.wwaypoints.client.SaveMigration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

final class ExtrasHandoffTest {
    private static final String UNBOUND = "key.keyboard.unknown";
    private static final String KEYS = "key_key.sneak:" + UNBOUND + "\nkey_key.wwaypoints.toggle_sneak:key.keyboard.c:SHIFT\n"
        + "key_key.wwaypoints.sign_gui_popup_toggle:key.mouse.4\n";

    @Test void playersWithExtrasOffHaveNothingToCarryOver() {
        assertNull(resolve("{\"extrasEnabled\":false,\"nickHider\":true,\"signGuiPopup\":false}", KEYS));
        assertNull(resolve("{}", ""));
        // Old releases saved these for everyone, so they do not show that Extras were used.
        assertNull(resolve("{\"showHiddenPotionEffectsOnHud\":true,\"crawlToggleSneakIndicator\":true,\"toggleSneakImprovements\":false}", ""));
        assertNull(resolve("{\"extrasEnabled\":true,\"singleWaypointDefaults\":{}}", ""));
    }

    @Test void enabledExtrasKeepEveryChoiceAndKey() {
        var data = resolve("{\"extrasEnabled\":true,\"extrasRechecked\":true,\"signGuiPopup\":false,\"nickHider\":true,"
            + "\"showHiddenPotionEffectsOnHud\":false,\"toggleSneakStaySneakedInContainers\":false,"
            + "\"toggleSneakBetterInteractions\":true,\"sneakKeybindOverrides\":true,\"toggleSneakIndicatorMode\":\"ALWAYS\"}", KEYS);
        assertNotNull(data);
        assertEquals("key.keyboard.c:SHIFT", data.toggleSneakKey);
        assertEquals("key.mouse.4", data.signPopupKey);
        assertTrue(data.disableSignPopup && data.nickHider && data.betterSneakInteractions && data.sneakKeybindOverrides);
        assertFalse(data.showHiddenPotionEffects || data.staySneakedInContainers || data.imported);
        assertEquals("ALWAYS", data.toggleSneakIndicator);
        assertNotNull(resolve("{\"extrasEnabled\":true,\"extrasRechecked\":true,\"singleWaypointDefaults\":{}}", ""));
    }

    @Test void olderSettingsWithoutTheSwitchCountWhenAnExtraWasUsed() {
        assertNotNull(resolve("{\"nickHider\":true}", ""));
        assertNotNull(resolve("{}", KEYS));
        var legacy = resolve("{\"toggleSneakImprovements\":false,\"crawlToggleSneakIndicator\":true}", KEYS);
        assertFalse(legacy.staySneakedInContainers || legacy.betterSneakInteractions);
        assertEquals("WHEN_CRAWLING", legacy.toggleSneakIndicator);
    }

    @Test void emptySneakKeyIsRestoredOnlyFromAToggleKey() {
        assertEquals("key.keyboard.c:SHIFT", ExtrasHandoff.sneakKeyToRestore(UNBOUND + ":NONE", "key.keyboard.c:SHIFT"));
        assertNull(ExtrasHandoff.sneakKeyToRestore("key.keyboard.left.shift", "key.keyboard.c"));
        assertNull(ExtrasHandoff.sneakKeyToRestore(UNBOUND, UNBOUND));
        Map<String, String> backup = new HashMap<>(Map.of("key.sneak", UNBOUND, "key.wwaypoints.toggle_sneak", "key.keyboard.c"));
        ExtrasHandoff.repairRestoredSneak(backup);
        assertEquals("key.keyboard.c", backup.get("key.sneak"));
    }

    @Test void loadingOldSettingsSavesTheHandoffOnceBeforeTheFieldsAreDropped(@TempDir Path gameDir) throws Exception {
        ModPaths.setGameDirOverrideForTests(gameDir);
        SaveMigration.resetForTests();
        try {
            Files.createDirectories(ConfigStorage.getPath().getParent());
            Files.writeString(ConfigStorage.getPath(), "{\"extrasEnabled\":true,\"extrasRechecked\":true,\"nickHider\":true}");
            Files.writeString(gameDir.resolve("options.txt"), KEYS);
            ConfigStorage.save(ConfigStorage.load());
            assertFalse(Files.readString(ConfigStorage.getPath()).contains("nickHider"));
            var saved = ExtrasHandoff.read();
            assertTrue(saved.nickHider);
            assertEquals("key.keyboard.c:SHIFT", saved.toggleSneakKey);
            saved.imported = true;
            ExtrasHandoff.write(saved);
            Files.writeString(ConfigStorage.getPath(), "{\"extrasEnabled\":true,\"signGuiPopup\":false}");
            ConfigStorage.load();
            assertTrue(ExtrasHandoff.read().imported, "A later load must not replace settings wTrapping already imported");
        } finally {
            SaveMigration.resetForTests();
            ModPaths.setGameDirOverrideForTests(null);
        }
    }

    private static ExtrasHandoff.Data resolve(String config, String options) {
        JsonObject root = JsonParser.parseString(config).getAsJsonObject();
        return ExtrasHandoff.resolve(root, options);
    }
}
