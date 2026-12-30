package com.wwaypoints.client;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BackupKeybindingsTest {
    @TempDir Path root;

    @Test void holdSneakRestoreLeavesOtherNativeControlsAndModeAlone() {
        String original = "toggleCrouch:true\nkey_key.sneak:key.keyboard.c\nkey_key.forward:key.keyboard.w\n";
        String restored = BackupKeybindings.merge(original, Map.of("key.sneak", "key.keyboard.unknown"), Set.of("key.sneak"));
        assertTrue(restored.contains("key_key.sneak:key.keyboard.unknown\n"));
        assertTrue(restored.contains("toggleCrouch:true\n"));
        assertTrue(restored.contains("key_key.forward:key.keyboard.w\n"));
        assertEquals(original, BackupKeybindings.merge(original, Map.of(), Set.of("key.sneak")));
    }

    @Test void capturesOwnedAndDuplicatePresetBindingsWithoutOtherMinecraftOptions() throws Exception {
        Path data = root.resolve("wwaypoints");
        Files.createDirectories(data.resolve("config"));
        Files.writeString(data.resolve("config/wwaypoints_label_presets.json"), """
            {"myPresets":[{"id":"one","name":"Small"},{"id":"two","name":"Small"}]}
            """);
        Files.writeString(root.resolve("options.txt"), """
            soundCategory_master:0.37
            guiScale:3
            key_key.forward:key.keyboard.w
            key_key.sneak:key.keyboard.left.shift
            key_key.wwaypoints.open_menu:key.keyboard.l
            key_key.wwaypoints.hide_waypoints:scancode.42
            key_Small Waypoint (one):key.mouse.left
            key_Small Waypoint (two):key.keyboard.p
            key_Unrelated action:key.keyboard.f
            """);
        JsonObject captured = JsonParser.parseString(new String(BackupKeybindings.capture(data, true), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(Set.of("key.sneak", "key.wwaypoints.open_menu", "key.wwaypoints.hide_waypoints", "Small Waypoint (one)", "Small Waypoint (two)"), captured.keySet());
        assertEquals("scancode.42", captured.get("key.wwaypoints.hide_waypoints").getAsString());
        assertEquals("key.mouse.left", captured.get("Small Waypoint (one)").getAsString());
        assertFalse(Files.exists(data.resolve(BackupKeybindings.FILE)), "Export must not create a pending restore in live data.");
    }

    @Test void mergeChangesOnlyRegisteredModKeysAndKeepsDestinationPreferences() {
        String options = "soundCategory_master:0.37\r\nguiScale:3\r\nkey_key.forward:key.keyboard.w\r\nkey_key.wwaypoints.open_menu:key.keyboard.m\r\n";
        String merged = BackupKeybindings.merge(options,
            Map.of("key.wwaypoints.open_menu", "key.keyboard.l", "Text Waypoint", "key.mouse.right", "key.forward", "key.keyboard.x"),
            Set.of("key.wwaypoints.open_menu", "Text Waypoint"));
        assertTrue(merged.contains("soundCategory_master:0.37\r\nguiScale:3\r\nkey_key.forward:key.keyboard.w\r\n"));
        assertTrue(merged.contains("key_key.wwaypoints.open_menu:key.keyboard.l\r\n"));
        assertTrue(merged.endsWith("key_Text Waypoint:key.mouse.right\r\n"));
        assertEquals(merged, BackupKeybindings.merge(merged, Map.of("key.wwaypoints.open_menu", "key.keyboard.l"), Set.of("key.wwaypoints.open_menu")));
    }

    @Test void rejectsInjectedLinesAndInvalidKeyValues() {
        JsonObject value = new JsonObject();
        value.addProperty("key.wwaypoints.open_menu", "key.keyboard.l\nguiScale:1");
        assertThrows(java.io.IOException.class, () -> BackupKeybindings.validate(value));
        value.addProperty("key.wwaypoints.open_menu", "key.keyboard.l");
        value.addProperty("bad\nname", "key.keyboard.a");
        assertThrows(java.io.IOException.class, () -> BackupKeybindings.validate(value));
    }

    //? if !ornithe {
    @Test void a189BackupsKeyCodesAreLeftOutInsteadOfFailingTheImport() throws Exception {
        JsonObject value = new JsonObject();
        value.addProperty("key.sneak", "42");
        value.addProperty("key.wwaypoints.open_menu", "key.keyboard.m");
        assertEquals(Map.of("key.wwaypoints.open_menu", "key.keyboard.m"), BackupKeybindings.validate(value));
    }
    //?}

    @Test void partialRecoveryCanCaptureNamespaceBindingsDespiteCorruptPresetLibrary() throws Exception {
        Path data = root.resolve("wwaypoints");
        Files.createDirectories(data.resolve("config"));
        Files.writeString(data.resolve("config/wwaypoints_label_presets.json"), "corrupt original");
        Files.writeString(root.resolve("options.txt"), "key_key.wwaypoints.open_menu:key.keyboard.l\n");
        assertThrows(java.io.IOException.class, () -> BackupKeybindings.capture(data, true));
        JsonObject captured = JsonParser.parseString(new String(BackupKeybindings.capture(data, false), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        assertTrue(captured.has("key.wwaypoints.open_menu"));
    }
}
