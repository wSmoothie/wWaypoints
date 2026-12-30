package com.wwaypoints.importers.xaero;

import com.wwaypoints.client.SystemFolderService;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.label.compose.IconElement;
import com.wwaypoints.client.label.compose.LabelComposition;
import com.wwaypoints.client.label.compose.LabelCompositions;
import com.wwaypoints.client.label.preset.LabelGlobals;
import com.wwaypoints.client.label.preset.LabelPreset;
import com.wwaypoints.client.label.preset.LabelPresetStore;
import com.wwaypoints.client.util.ClientDimensionUtils;
import com.wwaypoints.WaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class XaeroWaypointImporter {
	private static final Logger LOGGER = LoggerFactory.getLogger("wWaypoints");
	private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "wwaypoints-xaero-import");
		t.setDaemon(true);
		return t;
	});

	private XaeroWaypointImporter() {}

	public enum DuplicateMode {
		SKIP,
		OVERWRITE_EXISTING
	}

	public enum IconMode {
		INITIAL,
		BLOCK,
		CUSTOM
	}

	public enum BlockIconMode {
		WAYPOINT_BLOCK,
		SET_BLOCK_FOR_ALL
	}

	public enum LabelHeightSource {
		XAERO,
		PRESET
	}

	public record ImportOptions(
		DuplicateMode duplicateMode,
		boolean createImportedFolder,
		String importedFolderName,
		boolean addBlockDisplays,
		String labelPresetId,
		IconMode iconMode,
		BlockIconMode blockIconMode,
		String fixedBlockIconId,
		String customIconFile,
		LabelHeightSource labelHeightSource
	) {
		public ImportOptions normalized() {
			DuplicateMode dup = duplicateMode != null ? duplicateMode : DuplicateMode.SKIP;
			String folder = importedFolderName != null && !importedFolderName.trim().isEmpty() ? importedFolderName.trim() : "Xaero Import";
			LabelPreset preset = LabelPresetStore.findById(labelPresetId);
			if (preset == null) preset = LabelPresetStore.defaultPreset();
			String presetId = preset != null ? preset.id : "";
			IconMode im = iconMode != null ? iconMode : IconMode.INITIAL;
			BlockIconMode bim = blockIconMode != null ? blockIconMode : BlockIconMode.WAYPOINT_BLOCK;
			String block = fixedBlockIconId != null && !fixedBlockIconId.isBlank() ? fixedBlockIconId : "minecraft:grass_block";
			String custom = customIconFile != null ? customIconFile : "";
			LabelHeightSource height = labelHeightSource != null ? labelHeightSource : LabelHeightSource.PRESET;
			return new ImportOptions(dup, createImportedFolder, folder, addBlockDisplays, presetId, im, bim, block, custom, height);
		}
	}

	public record Profile(Path worldDir, String folderKey, String displayName) {}

	public record ScanResult(
		List<Profile> profiles,
		Map<Profile, ProfileScan> scansByProfile
	) {}

	public record ProfileScan(
		Map<WaypointStorage.DimensionKey, List<XaeroWaypointParser.Parsed>> byDimension,
		int failedLines,
		boolean hasUnsupportedDimensions
	) {
		public int total() {
			int n = 0;
			for (List<XaeroWaypointParser.Parsed> list : byDimension.values()) n += list.size();
			return n;
		}
	}

	public record ImportResult(int imported, int skippedDuplicates, int overwritten, int failedLines) {}

	public static CompletableFuture<ScanResult> scanAsync(Path minecraftDir) {
		return CompletableFuture.supplyAsync(() -> scan(minecraftDir), EXEC);
	}

	public static ScanResult scan(Path minecraftDir) {
		List<Profile> profiles = discoverProfiles(minecraftDir);
		LOGGER.info("Xaero scan: mcDir={} worlds={}", minecraftDir, profiles.size());
		Map<Profile, ProfileScan> scans = new HashMap<>();
		for (Profile p : profiles) {
			scans.put(p, scanProfile(p));
		}
		return new ScanResult(profiles, scans);
	}

	public static List<Profile> discoverProfiles(Path minecraftDir) {
		if (minecraftDir == null) {
			return List.of();
		}
		List<Path> storageRoots = new ArrayList<>();
		// Newer Xaero minimap storage: <mcdir>/xaero/minimap
		Path xaeroDir = findChildDirCaseInsensitive(minecraftDir, "xaero");
		if (xaeroDir != null) {
			Path minimapDir = findChildDirCaseInsensitive(xaeroDir, "minimap");
			if (minimapDir != null) {
				storageRoots.add(minimapDir);
			}
		}
		// Legacy Xaero storage: <mcdir>/mods/XaeroWaypoints
		Path modsDir = findChildDirCaseInsensitive(minecraftDir, "mods");
		if (modsDir != null) {
			Path legacy = findChildDirCaseInsensitive(modsDir, "XaeroWaypoints");
			if (legacy != null) {
				storageRoots.add(legacy);
			}
		}

		Map<String, Profile> byKey = new LinkedHashMap<>();
		for (Path storageRoot : storageRoots) {
			for (Profile p : discoverProfilesInStorageRoot(storageRoot)) {
				if (p == null || p.folderKey == null || p.folderKey.isBlank()) continue;
				byKey.putIfAbsent(p.folderKey.toLowerCase(Locale.ROOT), p);
			}
		}
		return new ArrayList<>(byKey.values());
	}

	private static List<Profile> discoverProfilesInStorageRoot(Path storageRoot) {
		List<Profile> out = new ArrayList<>();
		if (storageRoot == null || !Files.isDirectory(storageRoot)) {
			return out;
		}

		Path worldsDir = findChildDirCaseInsensitive(storageRoot, "worlds");
		if (worldsDir != null && Files.isDirectory(worldsDir)) {
			try (var stream = Files.list(worldsDir)) {
				stream.filter(Files::isDirectory).forEach(dir -> {
					String key = dir.getFileName() != null ? dir.getFileName().toString() : "";
					if (key.isBlank()) return;
					out.add(new Profile(dir, key, displayNameForFolderKey(key)));
				});
			} catch (IOException ignored) {
			}
			return out;
		}

		// Legacy layouts sometimes store world folders directly under the root. Filter aggressively.
		try (var stream = Files.list(storageRoot)) {
			stream.filter(Files::isDirectory).forEach(dir -> {
				String key = dir.getFileName() != null ? dir.getFileName().toString() : "";
				if (key.isBlank()) return;
				if (!looksLikeWorldFolder(dir, key)) return;
				out.add(new Profile(dir, key, displayNameForFolderKey(key)));
			});
		} catch (IOException ignored) {
		}
		return out;
	}

	private static boolean looksLikeWorldFolder(Path dir, String folderKey) {
		if (dir == null || folderKey == null) return false;
		String k = folderKey.toLowerCase(Locale.ROOT);
		if (k.startsWith("multiplayer_")) return true;
		Path waypoints = findChildDirCaseInsensitive(dir, "waypoints");
		if (waypoints != null && Files.isDirectory(waypoints)) return true;
		// As a fallback, consider it a world folder if it contains any .txt files nearby.
		try (var walk = Files.walk(dir, 3)) {
			return walk.anyMatch(p -> Files.isRegularFile(p) && p.getFileName() != null && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt"));
		} catch (IOException ignored) {
			return false;
		}
	}

	private static Path findChildDirCaseInsensitive(Path parent, String desiredName) {
		if (parent == null || desiredName == null || desiredName.isBlank()) return null;
		if (!Files.isDirectory(parent)) return null;
		String want = desiredName.toLowerCase(Locale.ROOT);
		try (var stream = Files.list(parent)) {
			return stream
				.filter(Files::isDirectory)
				.filter(p -> {
					String n = p.getFileName() != null ? p.getFileName().toString() : "";
					return n.toLowerCase(Locale.ROOT).equals(want);
				})
				.findFirst()
				.orElse(null);
		} catch (IOException ignored) {
			return null;
		}
	}

	private static String displayNameForFolderKey(String folderKey) {
		if (folderKey == null) return "";
		String k = folderKey.trim();
		if (k.toLowerCase(Locale.ROOT).startsWith("multiplayer_")) {
			String suffix = k.substring(Math.min(k.length(), "multiplayer_".length()));
			return "Multiplayer: " + suffix;
		}
		return k;
	}

	private static ProfileScan scanProfile(Profile profile) {
		Map<WaypointStorage.DimensionKey, List<XaeroWaypointParser.Parsed>> byDim = new EnumMap<>(WaypointStorage.DimensionKey.class);
		for (WaypointStorage.DimensionKey k : WaypointStorage.DimensionKey.values()) {
			byDim.put(k, new ArrayList<>());
		}
		int[] failed = {0};
		boolean[] unsupported = {false};
		if (profile == null || profile.worldDir == null || !Files.isDirectory(profile.worldDir)) {
			return new ProfileScan(byDim, failed[0], unsupported[0]);
		}
		try (var walk = Files.walk(profile.worldDir, 16)) {
			walk.filter(Files::isRegularFile).forEach(p -> {
				String fn = p.getFileName() != null ? p.getFileName().toString().toLowerCase(Locale.ROOT) : "";
				if (!fn.endsWith(".txt")) return;
				WaypointStorage.DimensionKey dim = dimensionFromPath(p, profile.worldDir);
				try (BufferedReader reader = Files.newBufferedReader(p)) {
					String line;
					while ((line = reader.readLine()) != null) {
						String trimmed = line != null ? line.trim() : "";
						if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
							continue;
						}
						// Xaero minimap files contain many different record types; we only care about waypoint lines.
						if (!trimmed.toLowerCase(Locale.ROOT).startsWith("waypoint")) {
							continue;
						}
						XaeroWaypointParser.Parsed parsed = XaeroWaypointParser.parseLine(line);
						if (parsed == null) {
							failed[0]++;
							continue;
						}
						if (deathKindForXaeroName(parsed.name()) != null) {
							// Ignore death waypoints entirely (per user request).
							continue;
						}
						if (dim == null) {
							// Its coordinates belong to a dimension this import cannot target.
							failed[0]++;
							unsupported[0] = true;
							continue;
						}
						byDim.get(dim).add(parsed);
					}
				} catch (IOException e) {
					failed[0]++;
				} catch (Throwable t) {
					failed[0]++;
				}
			});
		} catch (IOException ignored) {
		}
		return new ProfileScan(byDim, failed[0], unsupported[0]);
	}

	/** Returns null when the source folder names a dimension that has no import destination. */
	static WaypointStorage.DimensionKey dimensionFromPath(Path file, Path worldDir) {
		if (file == null) return WaypointStorage.DimensionKey.OVERWORLD;
		Path p = file.toAbsolutePath().normalize();
		// Xaero commonly stores per-dimension folders like "dim%0", "dim%-1", "DIM1", etc.
		Path world = worldDir.toAbsolutePath().normalize();
		Path cur = p.getParent();
		for (int i = 0; i < 10 && cur != null; i++) {
			Path name = cur.getFileName();
			String seg = name != null ? name.toString() : "";
			WaypointStorage.DimensionKey dim = parseDimFolderSegment(seg);
			if (dim != null) {
				return dim;
			}
			if (!cur.equals(world) && cur.startsWith(world) && namesOtherDimension(seg)) {
				return null;
			}
			cur = cur.getParent();
		}
		return WaypointStorage.DimensionKey.OVERWORLD;
	}

	/** Matches "dim%example$mines", "dim%7" and "DIM7", but not a folder that merely starts with "dim". */
	private static boolean namesOtherDimension(String segment) {
		return segment.trim().toLowerCase(Locale.ROOT).matches("dim%?-?\\d+|dim%.*[$:].*");
	}

	private static WaypointStorage.DimensionKey parseDimFolderSegment(String segment) {
		if (segment == null || segment.isBlank()) return null;
		String s = segment.trim();
		String lower = s.toLowerCase(Locale.ROOT);
		if (lower.startsWith("dim%")) {
			String rest = lower.substring(4);
			if ("-1".equals(rest)) return WaypointStorage.DimensionKey.NETHER;
			if ("0".equals(rest)) return WaypointStorage.DimensionKey.OVERWORLD;
			if ("1".equals(rest)) return WaypointStorage.DimensionKey.END;
			WaypointStorage.DimensionKey vanilla = parseVanillaDimId(rest);
			if (vanilla != null) return vanilla;
			return null;
		}
		if (lower.startsWith("dim")) {
			String rest = lower.substring(3);
			if ("-1".equals(rest)) return WaypointStorage.DimensionKey.NETHER;
			if ("0".equals(rest)) return WaypointStorage.DimensionKey.OVERWORLD;
			if ("1".equals(rest)) return WaypointStorage.DimensionKey.END;
			WaypointStorage.DimensionKey vanilla = parseVanillaDimId(rest);
			if (vanilla != null) return vanilla;
		}
		return null;
	}

	private static WaypointStorage.DimensionKey parseVanillaDimId(String xaeroDimToken) {
		if (xaeroDimToken == null || xaeroDimToken.isBlank()) return null;
		String t = xaeroDimToken.trim().toLowerCase(Locale.ROOT);
		// Xaero sometimes uses a registry id in the folder name, e.g. "dim%minecraft$overworld".
		// The "$" commonly stands in for ":".
		String id = t.replace('$', ':');
		// Another namespace is a custom dimension, even when its path ends like a vanilla one.
		if (!id.startsWith("minecraft:")) return null;
		return switch (ClientDimensionUtils.canonicalize(id)) {
			case "minecraft:the_nether" -> WaypointStorage.DimensionKey.NETHER;
			case "minecraft:the_end" -> WaypointStorage.DimensionKey.END;
			case "minecraft:overworld" -> WaypointStorage.DimensionKey.OVERWORLD;
			default -> null;
		};
	}

	public static Profile resolveCurrentSessionProfile(ScanResult scan) {
		if (scan == null || scan.profiles == null || scan.profiles.isEmpty()) {
			return null;
		}
		return uniqueProfileMatch(scan.profiles, currentXaeroFolderKeyCandidates());
	}

	/**
	 * Folder names are compared whole. A similar or ambiguous one is another save until the player picks it.
	 * Case only matters for worlds: "Base" and "base" can be two saves, but never two servers.
	 */
	static Profile uniqueProfileMatch(List<Profile> profiles, List<String> folderNames) {
		List<Profile> matches = profiles.stream()
			.filter(p -> p != null && folderNames.stream().anyMatch(name ->
				name.startsWith("Multiplayer_") ? name.equalsIgnoreCase(p.folderKey) : name.equals(p.folderKey))).toList();
		return matches.size() == 1 ? matches.get(0) : null;
	}

	private static List<String> currentXaeroFolderKeyCandidates() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return List.of();
		}
		if (mc.getCurrentServer() != null) {
			return serverFolderNames(mc.getCurrentServer().ip);
		}
		return worldFolderNames(resolveSingleplayerSaveFolderName(mc));
	}

	/** Xaero drops the port, trailing dots and IPv6 brackets. Older versions wrote the IPv6 colons differently. */
	static List<String> serverFolderNames(String address) {
		String host = address != null ? address.trim() : "";
		int port = host.indexOf(':') != host.lastIndexOf(':') ? host.lastIndexOf("]:") + 1 : host.indexOf(':');
		if (port > 0) host = host.substring(0, port);
		host = host.replaceAll("\\.+$", "").replace("[", "").replace("]", "");
		if (host.isEmpty()) return List.of();
		return List.of("Multiplayer_" + escapeFolderName(host.replace(':', '.')),
			"Multiplayer_" + escapeFolderName(host.replace(':', '\u00a7')));
	}

	/** Older Xaero versions left square brackets as they are. */
	static List<String> worldFolderNames(String saveFolder) {
		if (saveFolder == null || saveFolder.isBlank()) return List.of();
		String name = escapeFolderName(saveFolder);
		return List.of(name, name.replace("[", "%lb%").replace("]", "%rb%"));
	}

	private static String escapeFolderName(String name) {
		return name.replace("_", "%us%").replace("/", "%fs%").replace("\\", "%bs%");
	}

	private static String resolveSingleplayerSaveFolderName(Minecraft client) {
		if (client == null || client.getSingleplayerServer() == null) {
			return null;
		}
		try {
			java.nio.file.Path root = client.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
			if (root == null) {
				return null;
			}
			java.nio.file.Path normalized = root.toAbsolutePath().normalize();
			java.nio.file.Path folder = normalized.getFileName();
			if (folder == null || folder.toString().isBlank() || ".".equals(folder.toString())) {
				java.nio.file.Path parent = normalized.getParent();
				folder = parent != null ? parent.getFileName() : null;
			}
			return folder != null ? folder.toString() : null;
		} catch (Throwable ignored) {
			return null;
		}
	}

	public static ImportResult importIntoCurrentWorld(
		ScanResult scan,
		Profile sourceProfile,
		DuplicateMode duplicateMode,
		boolean createImportedFolder,
		String importedFolderName
	) {
		return importIntoCurrentWorld(scan, sourceProfile, new ImportOptions(
			duplicateMode,
			createImportedFolder,
			importedFolderName,
			false,
			LabelPresetStore.defaultPresetId(),
			IconMode.INITIAL,
			BlockIconMode.WAYPOINT_BLOCK,
			"minecraft:grass_block",
			"",
			LabelHeightSource.PRESET
		));
	}

	public static ImportResult importIntoCurrentWorld(
		ScanResult scan,
		Profile sourceProfile,
		ImportOptions rawOptions
	) {
		return importIntoWorld(scan, sourceProfile, rawOptions, XaeroImportTarget.capture());
	}

	static ImportResult importIntoWorld(ScanResult scan, Profile sourceProfile, ImportOptions rawOptions, XaeroImportTarget target) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return new ImportResult(0, 0, 0, 0);
		}
		if (scan == null || scan.scansByProfile == null || scan.profiles == null) {
			return new ImportResult(0, 0, 0, 0);
		}
		if (sourceProfile == null) {
			return new ImportResult(0, 0, 0, 0);
		}
		ImportOptions options = (rawOptions != null ? rawOptions : new ImportOptions(null, true, "Xaero Import", false, null, null, null, null, null, null)).normalized();

		String worldId = target.worldId();
		if (worldId == null || worldId.isBlank()) {
			return new ImportResult(0, 0, 0, 0);
		}

		ProfileScan psSource = scan.scansByProfile().get(sourceProfile);
		if (psSource == null) {
			return new ImportResult(0, 0, 0, 0);
		}

		LOGGER.info(
			"Xaero import: world={} source={} duplicateMode={} folder={}",
			worldId,
			sourceProfile.folderKey,
			options.duplicateMode(),
			options.createImportedFolder()
		);

		int imported = 0;
		int skipped = 0;
		int overwritten = 0;
		int failed = psSource.failedLines();

		var written = EnumSet.noneOf(WaypointStorage.DimensionKey.class);
		try {
			for (WaypointStorage.DimensionKey dim : WaypointStorage.DimensionKey.values()) {
				List<XaeroWaypointParser.Parsed> rows = psSource.byDimension.get(dim);
				if (rows == null || rows.isEmpty()) continue;
				ImportResult result = importDimension(rows, options, target, dim);
				if (result.imported() > 0 || result.overwritten() > 0) written.add(dim);
				imported += result.imported();
				skipped += result.skippedDuplicates();
				overwritten += result.overwritten();
			}
		} finally {
			if (!written.isEmpty()) mc.execute(() -> target.publish(written));
		}

		LOGGER.info(
			"Xaero import done: imported={} skippedDuplicates={} overwritten={} failedLines={}",
			imported,
			skipped,
			overwritten,
			failed
		);
		return new ImportResult(imported, skipped, overwritten, failed);
	}

	static ImportResult importDimension(List<XaeroWaypointParser.Parsed> sourceList, ImportOptions options,
		XaeroImportTarget target, WaypointStorage.DimensionKey dim) {
		boolean active = dim.id.equals(WaypointsClient.getCurrentDimensionId());
		var input = target.load(dim);
		var loaded = input.data();
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		ImportResult result = manager.batchCreation(() -> importRows(manager, sourceList, options, active));
		if (result.imported() > 0 || result.overwritten() > 0) target.save(dim, manager, input);
		return result;
	}

	private static ImportResult importRows(WaypointManager manager, List<XaeroWaypointParser.Parsed> rows,
		ImportOptions options, boolean active) {
		int imported = 0;
		int skipped = 0;
		int overwritten = 0;
		Waypoint importedFolder = null;
		LabelPreset preset = LabelPresetStore.findById(options.labelPresetId());
		if (preset == null) preset = LabelPresetStore.defaultPreset();
		XaeroImportPositions positions = new XaeroImportPositions(manager, rows);
		for (XaeroWaypointParser.Parsed row : rows) {
			if (row == null || deathKindForXaeroName(row.name()) != null) continue;

			BlockPos pos = XaeroImportPositions.position(row);
			Waypoint point = positions.at(pos);
			if (point == null) {
				int rgb = row.rgb() != null ? (row.rgb() & 0xFFFFFF) : 0xFFFFFF;
				point = manager.createWaypoint(pos, row.name(), rgb, "minecraft:grass_block", false, Waypoint.Type.NORMAL);
				positions.added(point);
				imported++;
			} else if (options.duplicateMode() == DuplicateMode.OVERWRITE_EXISTING && point.getType() == Waypoint.Type.NORMAL) {
				overwritten++;
			} else {
				skipped++;
				continue;
			}
			applyParsedWaypoint(point, row, options, preset, active);
			if (options.createImportedFolder()) {
				if (importedFolder == null) importedFolder = findOrCreateImportedFolder(manager, options.importedFolderName());
				if (importedFolder != null) manager.addMemberToFolder(importedFolder, point);
			}
		}
		return new ImportResult(imported, skipped, overwritten, 0);
	}

	private static Waypoint findOrCreateImportedFolder(WaypointManager mgr, String name) {
		if (mgr == null) return null;
		String n = name != null ? name.trim() : "";
		if (n.isEmpty()) n = "Xaero Import";
		for (Waypoint wp : mgr.getWaypoints()) {
			if (wp == null || wp.getType() != Waypoint.Type.FOLDER || SystemFolderService.isHopliteFolder(wp)) continue;
			String wn = wp.getName() != null ? wp.getName().trim() : "";
			if (!wn.isEmpty() && wn.equalsIgnoreCase(n)) {
				return wp;
			}
		}
		return mgr.createEmptyFolder(n, 0xAAAAAA);
	}

	private enum DeathKind { LATEST, OLD }

	private static DeathKind deathKindForXaeroName(String xaeroName) {
		if (xaeroName == null) return null;
		String n = xaeroName.trim();
		if (n.equalsIgnoreCase("gui.xaero_deathwaypoint") || n.equalsIgnoreCase("gui.xaero_deathpoint")) {
			return DeathKind.LATEST;
		}
		if (n.equalsIgnoreCase("gui.xaero_deathwaypoint_old") || n.equalsIgnoreCase("gui.xaero_deathpoint_old")) {
			return DeathKind.OLD;
		}
		return null;
	}

	private static void applyParsedWaypoint(Waypoint waypoint, XaeroWaypointParser.Parsed wp, ImportOptions options,
		LabelPreset preset, boolean activeDimensionLoaded) {
		if (waypoint == null || wp == null) return;
		waypoint.setName(wp.name());
		if (wp.rgb() != null) {
			waypoint.setColor(wp.rgb());
		}
		applyImportStyle(waypoint, options, preset, activeDimensionLoaded);
		waypoint.setHidden(wp.disabled());
	}

	private static void applyImportStyle(Waypoint waypoint, ImportOptions o, LabelPreset preset, boolean activeDimensionLoaded) {
		boolean blockRender = preset == null || preset.blockRender;
		waypoint.setDisplayMode(o.addBlockDisplays() && blockRender ? Waypoint.DisplayMode.BOTH : Waypoint.DisplayMode.LABEL_ONLY);
		waypoint.setLabelType(Waypoint.LabelType.STYLIST);
		waypoint.setLocked(false);
		waypoint.clearPendingBlockIconResolution();
		if (preset == null) {
			waypoint.clearSourcePresetId();
			waypoint.clearLabelComposition();
			waypoint.clearLabelGlobals();
			return;
		}
		waypoint.setSourcePresetId(preset.id);
		waypoint.clearLabelComposition();
		waypoint.clearLabelGlobals();

		LabelGlobals globals = preset.globals != null ? LabelGlobals.copy(preset.globals) : new LabelGlobals();
		if (o.labelHeightSource() == LabelHeightSource.XAERO) {
			globals.labelEyeOffset = 1.0f;
			waypoint.setLabelGlobals(globals);
		}

		if (!presetHasVisibleIcon(preset)) {
			return;
		}
		LabelComposition comp = LabelCompositions.deepCopy(preset.composition);
		if (comp == null) return;
		if (comp.icon == null) comp.icon = new IconElement();
		comp.icon.visible = true;
		switch (o.iconMode()) {
			case INITIAL -> {
				comp.icon.source = IconElement.Source.FIRST_LETTER;
				comp.icon.customIconFile = "";
			}
			case CUSTOM -> {
				comp.icon.source = IconElement.Source.CUSTOM;
				comp.icon.customIconFile = o.customIconFile();
			}
			case BLOCK -> {
				if (o.blockIconMode() == BlockIconMode.SET_BLOCK_FOR_ALL) {
					comp.icon.source = IconElement.Source.BLOCK;
					comp.icon.iconId = o.fixedBlockIconId();
					waypoint.setIconId(o.fixedBlockIconId());
				} else if (activeDimensionLoaded) {
					String resolved = iconIdForLoadedWorldBlock(waypoint.getPosition());
					if (resolved != null && !resolved.isBlank()) {
						comp.icon.source = IconElement.Source.BLOCK;
						comp.icon.iconId = resolved;
						waypoint.setIconId(resolved);
					} else {
						comp.icon.source = IconElement.Source.CUSTOM;
						comp.icon.customIconFile = "";
						waypoint.setPendingBlockIconResolution(true);
					}
				} else {
					comp.icon.source = IconElement.Source.CUSTOM;
					comp.icon.customIconFile = "";
					waypoint.setPendingBlockIconResolution(true);
				}
			}
		}
		waypoint.setLabelComposition(comp);
	}

	public static boolean presetHasVisibleIcon(LabelPreset preset) {
		return preset != null
			&& preset.composition != null
			&& preset.composition.icon != null
			&& preset.composition.icon.visible;
	}

	private static String iconIdForLoadedWorldBlock(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || pos == null) {
			return null;
		}
		try {
			if (!mc.level.hasChunkAt(pos)) {
				return null;
			}
			var state = mc.level.getBlockState(pos);
			var fluid = state.getFluidState();
			if (fluid != null && !fluid.isEmpty()) {
				if (fluid.is(Fluids.WATER) || fluid.is(Fluids.FLOWING_WATER)) {
					var id = BuiltInRegistries.ITEM.getKey(Items.WATER_BUCKET);
					return id != null ? id.toString() : "minecraft:water_bucket";
				}
				if (fluid.is(Fluids.LAVA) || fluid.is(Fluids.FLOWING_LAVA)) {
					var id = BuiltInRegistries.ITEM.getKey(Items.LAVA_BUCKET);
					return id != null ? id.toString() : "minecraft:lava_bucket";
				}
			}
			var item = com.wwaypoints.client.compat.BlockItemCompat.item(state);
			if (item == null || item == Items.AIR) {
				item = Items.GRASS_BLOCK;
			}
			var id = BuiltInRegistries.ITEM.getKey(item);
			return id != null ? id.toString() : "minecraft:grass_block";
		} catch (Throwable t) {
			return "minecraft:grass_block";
		}
	}

}
