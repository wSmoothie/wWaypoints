package com.wwaypoints.importers.xaero;

import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.wWaypointsClient;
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

	public record Profile(Path worldDir, String folderKey, String displayName) {}

	public record ScanResult(
		List<Profile> profiles,
		Map<Profile, ProfileScan> scansByProfile
	) {}

	public record ProfileScan(
		Map<WaypointStorage.DimensionKey, List<XaeroWaypointParser.Parsed>> byDimension,
		int failedLines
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
		if (profile == null || profile.worldDir == null || !Files.isDirectory(profile.worldDir)) {
			return new ProfileScan(byDim, failed[0]);
		}
		try (var walk = Files.walk(profile.worldDir, 16)) {
			walk.filter(Files::isRegularFile).forEach(p -> {
				String fn = p.getFileName() != null ? p.getFileName().toString().toLowerCase(Locale.ROOT) : "";
				if (!fn.endsWith(".txt")) return;
				WaypointStorage.DimensionKey dim = dimensionFromPath(p);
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
		return new ProfileScan(byDim, failed[0]);
	}

	private static WaypointStorage.DimensionKey dimensionFromPath(Path file) {
		if (file == null) return WaypointStorage.DimensionKey.OVERWORLD;
		Path p = file.toAbsolutePath().normalize();
		// Xaero commonly stores per-dimension folders like "dim%0", "dim%-1", "DIM1", etc.
		Path cur = p.getParent();
		for (int i = 0; i < 10 && cur != null; i++) {
			Path name = cur.getFileName();
			String seg = name != null ? name.toString() : "";
			WaypointStorage.DimensionKey dim = parseDimFolderSegment(seg);
			if (dim != null) {
				return dim;
			}
			cur = cur.getParent();
		}
		return WaypointStorage.DimensionKey.OVERWORLD;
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
		if (id.endsWith(":the_nether") || id.equals("minecraft:the_nether") || id.endsWith(":nether") || id.equals("minecraft:nether")) {
			return WaypointStorage.DimensionKey.NETHER;
		}
		if (id.endsWith(":the_end") || id.equals("minecraft:the_end") || id.endsWith(":end") || id.equals("minecraft:end")) {
			return WaypointStorage.DimensionKey.END;
		}
		if (id.endsWith(":overworld") || id.equals("minecraft:overworld") || id.endsWith(":game_world") || id.equals("minecraft:game_world")) {
			return WaypointStorage.DimensionKey.OVERWORLD;
		}
		return null;
	}

	public static Profile resolveCurrentSessionProfile(ScanResult scan) {
		if (scan == null || scan.profiles == null || scan.profiles.isEmpty()) {
			return null;
		}
		List<String> candidates = currentXaeroFolderKeyCandidates();
		if (candidates.isEmpty()) {
			return null;
		}
		int bestScore = 0;
		Profile best = null;
		for (Profile p : scan.profiles) {
			if (p == null) continue;
			String key = p.folderKey != null ? p.folderKey : "";
			String normKey = normalizeKey(key);
			for (String c : candidates) {
				String normCand = normalizeKey(c);
				if (normCand.isEmpty()) continue;
				if (normKey.contains(normCand)) {
					int score = normCand.length();
					if (score > bestScore) {
						bestScore = score;
						best = p;
					}
				}
			}
		}
		return best;
	}

	private static List<String> currentXaeroFolderKeyCandidates() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return List.of();
		}
		if (mc.getCurrentServer() != null) {
			String raw = mc.getCurrentServer().ip != null ? mc.getCurrentServer().ip.trim() : "";
			if (raw.isEmpty()) return List.of();
			String hostNoPort = stripPort(raw);
			String safeHost = hostNoPort.replaceAll("[^a-zA-Z0-9_.-]", "_");
			String safeRaw = raw.replaceAll("[^a-zA-Z0-9_.-]", "_");
			return List.of(
				"Multiplayer_" + hostNoPort,
				"Multiplayer_" + safeHost,
				"Multiplayer_" + raw,
				"Multiplayer_" + safeRaw
			);
		}
		if (mc.getSingleplayerServer() != null) {
			String folder = resolveSingleplayerSaveFolderName(mc);
			if (folder != null && !folder.isBlank()) {
				String safeFolder = folder.replaceAll("[^a-zA-Z0-9_.-]", "_");
				return List.of(folder, safeFolder);
			}
			try {
				if (mc.getSingleplayerServer().getWorldData() != null) {
					String name = mc.getSingleplayerServer().getWorldData().getLevelName();
					name = name != null ? name.trim() : "";
					if (!name.isBlank()) {
						return List.of(name, name.replaceAll("[^a-zA-Z0-9_.-]", "_"));
					}
				}
			} catch (Throwable ignored) {
			}
		}
		return List.of();
	}

	private static String stripPort(String ip) {
		if (ip == null) return "";
		String s = ip.trim();
		if (s.isEmpty()) return s;
		if (s.startsWith("[") && s.contains("]")) {
			int end = s.indexOf(']');
			if (end > 1) {
				return s.substring(1, end);
			}
		}
		int colon = s.lastIndexOf(':');
		if (colon > 0 && colon < s.length() - 1) {
			String tail = s.substring(colon + 1);
			if (tail.matches("\\d+") && s.indexOf(':') == colon) {
				return s.substring(0, colon);
			}
		}
		return s;
	}

	private static String normalizeKey(String s) {
		if (s == null) return "";
		return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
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

		String worldId = getWorldId();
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
			duplicateMode,
			createImportedFolder
		);

		int imported = 0;
		int skipped = 0;
		int overwritten = 0;
		int failed = psSource.failedLines();

		boolean reloadActiveAfter = false;
		for (WaypointStorage.DimensionKey dim : WaypointStorage.DimensionKey.values()) {
			List<XaeroWaypointParser.Parsed> sourceList = psSource.byDimension.get(dim);
			if (sourceList == null || sourceList.isEmpty()) continue;

			boolean active = dim.id.equals(wWaypointsClient.getActiveDimensionId());
			WaypointStorage.LoadResult loaded = WaypointStorage.load(worldId, dim);
			WaypointManager mgr = new WaypointManager();
			mgr.replaceAll(loaded.waypoints(), loaded.trapsById(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
			Waypoint importedFolder = null;
			String safeFolderName = importedFolderName != null ? importedFolderName.trim() : "";
			if (safeFolderName.isEmpty()) {
				safeFolderName = "Xaero Import";
			}

			for (XaeroWaypointParser.Parsed wp : sourceList) {
				if (wp == null) continue;

				BlockPos pos = new BlockPos(wp.x(), wp.y() - 1, wp.z());
				DeathKind deathKind = deathKindForXaeroName(wp.name());
				if (deathKind != null) {
					// User requested to ignore Xaero death waypoints entirely.
					continue;
				}

				Waypoint existingAt = mgr.getWaypointAt(pos);
				if (existingAt != null) {
					if (duplicateMode == DuplicateMode.OVERWRITE_EXISTING && existingAt.getType() == Waypoint.Type.NORMAL) {
						applyParsedWaypoint(existingAt, wp);
						if (createImportedFolder) {
							if (importedFolder == null) {
								importedFolder = findOrCreateImportedFolder(mgr, safeFolderName);
							}
							if (importedFolder != null) {
								mgr.addMemberToFolder(importedFolder, existingAt);
							}
						}
						overwritten++;
					} else {
						skipped++;
					}
					continue;
				}

				int rgb = wp.rgb() != null ? (wp.rgb() & 0xFFFFFF) : 0xFFFFFF;
				Waypoint created = mgr.createWaypoint(pos, wp.name(), rgb, "minecraft:grass_block", false, Waypoint.Type.NORMAL);
				applyParsedWaypoint(created, wp);
				if (createImportedFolder) {
					if (importedFolder == null) {
						importedFolder = findOrCreateImportedFolder(mgr, safeFolderName);
					}
					if (importedFolder != null) {
						mgr.addMemberToFolder(importedFolder, created);
					}
				}
				imported++;
			}

			WaypointStorage.save(
				worldId,
				dim,
				mgr.getInternal(),
				mgr.getTrapsByIdInternal(),
				mgr.getClumpsByIdInternal(),
				mgr.getGroupsByIdInternal(),
				mgr.getFoldersByIdInternal(),
				loaded.foldedGroupIds(),
				loaded.foldedFolderIds()
			);
			if (active) {
				reloadActiveAfter = true;
			}
		}

		if (reloadActiveAfter) {
			// Import runs off-thread; apply the saved result back into the live manager on the client thread.
			Minecraft.getInstance().execute(wWaypointsClient::reloadActiveDimensionWaypoints);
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

	private static Waypoint findOrCreateImportedFolder(WaypointManager mgr, String name) {
		if (mgr == null) return null;
		String n = name != null ? name.trim() : "";
		if (n.isEmpty()) n = "Xaero Import";
		for (Waypoint wp : mgr.getWaypoints()) {
			if (wp == null || wp.getType() != Waypoint.Type.FOLDER) continue;
			String wn = wp.getName() != null ? wp.getName().trim() : "";
			if (!wn.isEmpty() && wn.equalsIgnoreCase(n)) {
				return wp;
			}
		}
		return mgr.createEmptyFolder(n, 0xAAAAAA);
	}

	private static void applyCreateDefaults(Waypoint waypoint, BlockPos pos, boolean activeDimensionLoaded) {
		if (waypoint == null) {
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		Waypoint.LabelType type = cfg != null && cfg.defaultLabelType != null ? cfg.defaultLabelType : Waypoint.LabelType.INITIAL;
		waypoint.setLabelType(type);
		if (type == Waypoint.LabelType.ICON) {
			Waypoint.IconLabelMode mode = cfg != null && cfg.defaultIconLabelMode != null ? cfg.defaultIconLabelMode : Waypoint.IconLabelMode.BLOCK;
			waypoint.setIconLabelMode(mode);
		}
		if (activeDimensionLoaded && pos != null) {
			String iconId = iconIdForLoadedWorldBlock(pos);
			if (iconId != null && !iconId.isBlank()) {
				waypoint.setIconId(iconId);
			}
		}
	}

	private static void applyMinimapImportStyle(Waypoint waypoint) {
		if (waypoint == null) return;
		waypoint.setDisplayMode(Waypoint.DisplayMode.LABEL_ONLY);
		waypoint.setLabelType(Waypoint.LabelType.INITIAL);
		waypoint.setLocked(false);
	}

	private enum DeathKind { LATEST, OLD }

	private static final int DEATH_WAYPOINT_COLOR = 0xC8C8C8;
	private static final String LATEST_DEATH_WAYPOINT_NAME = "\u2620 Latest Death";
	private static final String OLD_DEATH_WAYPOINT_NAME = "\u2620 Old Death";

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

	private static void applyParsedWaypoint(Waypoint waypoint, XaeroWaypointParser.Parsed wp) {
		if (waypoint == null || wp == null) return;
		waypoint.setName(wp.name());
		if (wp.rgb() != null) {
			waypoint.setColor(wp.rgb());
		}
		applyMinimapImportStyle(waypoint);
		if (wp.disabled()) {
			waypoint.setDisplayMode(Waypoint.DisplayMode.HIDDEN);
		}
	}

	private static void applyDeathWaypointStyle(Waypoint waypoint, DeathKind kind) {
		if (waypoint == null || kind == null) return;
		waypoint.setName(kind == DeathKind.OLD ? OLD_DEATH_WAYPOINT_NAME : LATEST_DEATH_WAYPOINT_NAME);
		waypoint.setColor(DEATH_WAYPOINT_COLOR);
		waypoint.setDisplayMode(Waypoint.DisplayMode.LABEL_ONLY);
		waypoint.setLabelType(Waypoint.LabelType.INITIAL);
		waypoint.setShowDistanceOverride(Boolean.TRUE);
		waypoint.setRenderThroughWallsOverride(Boolean.FALSE);
		waypoint.setDeathWaypoint(true);
		waypoint.setLocked(false);
	}

	private static String iconIdForLoadedWorldBlock(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || pos == null) {
			return "minecraft:grass_block";
		}
		try {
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
			var item = state.getBlock().asItem();
			if (item == null || item == Items.AIR) {
				item = Items.GRASS_BLOCK;
			}
			var id = BuiltInRegistries.ITEM.getKey(item);
			return id != null ? id.toString() : "minecraft:grass_block";
		} catch (Throwable t) {
			return "minecraft:grass_block";
		}
	}

	private static String getWorldId() {
		return wWaypointsClient.getCurrentWorldId();
	}
}
