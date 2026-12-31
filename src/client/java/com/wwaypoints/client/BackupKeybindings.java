package com.wwaypoints.client;

import com.google.gson.*;
import com.wwaypoints.client.label.preset.LabelPreset;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Transfers mod bindings and its hold-sneak control, never a replacement Minecraft options file. */
public final class BackupKeybindings {
    static final String FILE = "config/backup-keybindings.json";
    private static final Gson JSON = new Gson();
    private static boolean checked;
    private static Map<String, String> pending;
    private BackupKeybindings() {}

    public static void reloadSnapshot() { checked = false; pending = null; }

    public static boolean needsRestore() { return !checked || pending != null; }

    static byte[] capture(Path data, boolean complete) throws IOException {
        Set<String> presetNames = new HashSet<>();
        Path library = data.resolve("config/wwaypoints_label_presets.json");
        if (Files.isRegularFile(library)) {
            try {
                JsonObject root = JsonParser.parseString(Files.readString(library)).getAsJsonObject();
                List<LabelPreset> presets = new ArrayList<>();
                if (root.has("myPresets")) for (JsonElement value : root.getAsJsonArray("myPresets")) {
                    JsonObject item = value.getAsJsonObject();
                    if (!item.has("id") || item.get("id").getAsString().isBlank()) continue;
                    LabelPreset preset = new LabelPreset();
                    preset.id = item.get("id").getAsString();
                    preset.name = item.has("name") ? item.get("name").getAsString() : null;
                    presets.add(preset);
                }
                Map<String, Integer> counts = PresetKeyNames.counts(presets);
                Set<String> used = new HashSet<>();
                for (LabelPreset preset : presets) {
                    presetNames.add(PresetKeyNames.description(preset, counts, used));
                    String legacy = "Create " + PresetKeyNames.displayName(preset) + " Waypoint";
                    if (counts.get(PresetKeyNames.displayName(preset)) > 1) legacy += " (" + PresetKeyNames.shortId(preset.id) + ")";
                    presetNames.add(legacy);
                }
            } catch (RuntimeException invalid) {
                if (complete) throw new IOException("Cannot capture preset key bindings from an invalid library.", invalid);
            }
        }
        Path options = data.getParent().resolve("options.txt");
        JsonObject bindings = new JsonObject();
        if (Files.isRegularFile(options)) {
            if (Files.size(options) > 1024 * 1024) throw new IOException("Minecraft options file exceeds the key-binding capture limit.");
            for (String line : Files.readAllLines(options)) {
                int split = inputSeparator(line);
                if (!line.startsWith("key_") || split < 4) continue;
                String name = line.substring(4, split);
                if (name.equals("key.sneak") || name.startsWith("key.wwaypoints.") || presetNames.contains(name))
                    bindings.addProperty(name, line.substring(split + 1));
            }
        }
        validate(bindings);
        return JSON.toJson(bindings).getBytes(StandardCharsets.UTF_8);
    }

    static Map<String, String> validate(JsonObject bindings) throws IOException {
        if (bindings == null || bindings.size() > 4096) throw new IOException("Invalid key-binding snapshot.");
        Map<String, String> result = new LinkedHashMap<>();
        for (var entry : bindings.entrySet()) {
            String name = entry.getKey();
            if (name.isBlank() || name.length() > 512 || name.chars().anyMatch(c -> c < 32 || c == 127)
                || !entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString())
                throw new IOException("Invalid key-binding name or value.");
            String key = entry.getValue().getAsString();
            if (key.length() > 160) throw new IOException("Invalid key-binding input.");
            if (!validInput(key)) {
                // a 1.8.9 backup's key code: this version can't read it, so that binding is left out, not the backup
                if (key.matches("-?[0-9]{1,4}")) continue;
                throw new IOException("Invalid key-binding input.");
            }
            result.put(name, key);
        }
        return result;
    }

    static String merge(String original, Map<String, String> bindings, Set<String> ownedNames) {
        String newline = original.contains("\r\n") ? "\r\n" : "\n";
        List<String> lines = new ArrayList<>(Arrays.asList(original.split("\\R", -1)));
        Map<String, String> remaining = new LinkedHashMap<>();
        bindings.forEach((name, key) -> { if (ownedNames.contains(name)) remaining.put("key_" + name, key); });
        Map<String, String> selected = Map.copyOf(remaining);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int split = inputSeparator(line);
            if (split < 0) continue;
            String key = line.substring(0, split);
            if (selected.containsKey(key)) {
                lines.set(i, key + ":" + selected.get(key));
                remaining.remove(key);
            }
        }
        if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) lines.remove(lines.size() - 1);
        remaining.forEach((name, key) -> lines.add(name + ":" + key));
        return String.join(newline, lines) + newline;
    }

    //? if ornithe {
    /*// A backup from a newer version names keys (key.keyboard.m); 1.8.9's options.txt stores codes, so they are converted
    static Map<String, String> toLegacyCodes(Map<String, String> bindings) {
        Map<String, String> result = new LinkedHashMap<>();
        bindings.forEach((name, key) -> {
            if (key.matches("-?[0-9]{1,4}")) {
                result.put(name, key);
                return;
            }
            // the number means a different key there; that binding stays as it is
            if (key.startsWith("scancode.")) return;
            try {
                String bare = key.replaceFirst(":(SHIFT|CONTROL|ALT|NONE)$", "");
                result.put(name, String.valueOf(com.wwaypoints.legacy.input.KeyMapping.toBindingCode(
                    com.wwaypoints.legacy.input.InputConstants.getKey(bare))));
            } catch (RuntimeException unknown) {
                // a key 1.8.9 doesn't have: that binding stays as it is
            }
        });
        return result;
    }
    *///?}

    private static boolean validInput(String key) {
        if (key.matches("(?:key\\.(keyboard|mouse)\\.[A-Za-z0-9_.-]+|scancode\\.[0-9]+)(?::(?:SHIFT|CONTROL|ALT|NONE))?")) return true;
        //? if ornithe {
        /*// 1.8.9 saves a binding as its key code: a key's number, or a mouse button's number minus 100
        return key.matches("-?[0-9]{1,4}");
        *///?} else
        return false;
    }

    private static int inputSeparator(String line) {
        int separator = Math.max(line.lastIndexOf(":key."), line.lastIndexOf(":scancode."));
        //? if ornithe {
        /*if (separator < 0) {
            // 1.8.9 lines look like key_key.sneak:42; the code never holds a colon, so the last one splits
            int colon = line.lastIndexOf(':');
            if (colon > 0 && line.substring(colon + 1).matches("-?[0-9]{1,4}")) separator = colon;
        }
        *///?}
        return separator;
    }

    /** Wait for native registration, then let Minecraft parse its own binding representation. */
    public static void restorePending(Minecraft client, Collection<KeyMapping> mappings) {
        try {
            Path file = ModPaths.baseDir().resolve(FILE);
            if (!checked) {
                checked = true;
                if (!Files.exists(file)) return;
                if (Files.size(file) > 1024 * 1024) throw new IOException("Key-binding snapshot exceeds limit.");
                pending = validate(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
                //? if ornithe
                /*pending = toLegacyCodes(pending);*/
            }
            if (pending == null || client == null || client.options == null) return;
            Set<String> owned = new HashSet<>(), registered = new HashSet<>();
            for (KeyMapping mapping : mappings) owned.add(mapping.getName());
            owned.add(client.options.keyShift.getName());
            for (KeyMapping mapping : client.options.keyMappings) registered.add(mapping.getName());
            if (owned.isEmpty() || !registered.containsAll(owned)) return;
            if (pending.keySet().stream().noneMatch(owned::contains)) {
                Files.delete(file);
                pending = null;
                return;
            }
            Path recovery = ModPaths.gameDir().resolve("wwaypoints-backups/options-before-keybindings-" + UUID.randomUUID() + ".txt");
            applyBindings(client, pending, owned, recovery);
            Files.delete(file);
            pending = null;
        } catch (IOException | RuntimeException failure) {
            throw new IllegalStateException("wWaypoints key bindings could not be restored. Existing options have a recovery copy in wwaypoints-backups.", failure);
        }
    }

    /** Let Minecraft parse loader-specific key/modifier encodings after a narrow, recoverable file merge. */
    static void applyBindings(Minecraft client, Map<String, String> bindings, Set<String> owned, Path recovery) throws IOException {
        Path options = ModPaths.gameDir().resolve("options.txt");
        if (Files.isSymbolicLink(options)) throw new IOException("Linked Minecraft options are not supported for restore.");
        String original = Files.exists(options) ? Files.readString(options) : "";
        String merged = merge(original, bindings, owned);
        Files.createDirectories(recovery.getParent());
        if (!Files.exists(recovery)) Files.writeString(recovery, original, StandardOpenOption.CREATE_NEW);
        Path temporary = Files.createTempFile(options.getParent(), ".wwaypoints-options-", ".tmp");
        try {
            Files.writeString(temporary, merged);
            try { Files.move(temporary, options, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException unsupported) { Files.move(temporary, options, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
        client.options.load();
        KeyMapping.resetMapping();
    }
}
