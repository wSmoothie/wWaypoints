package com.wwaypoints.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles per-world waypoint persistence.
 */
public class WaypointStorage {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int CURRENT_VERSION = 9;

	public record LoadResult(
		List<Waypoint> waypoints,
		Map<String, TrapData> trapsById,
		Map<String, ClumpData> clumpsById,
		Map<String, GroupData> groupsById,
		Map<String, FolderData> foldersById,
		Set<String> foldedGroupIds,
		Set<String> foldedFolderIds,
		List<WaypointMenuNavigation.Entry> waypointMenuNavStack
	) {}

	public enum DimensionKey {
		OVERWORLD("minecraft:overworld", "overworld.json"),
		NETHER("minecraft:the_nether", "nether.json"),
		END("minecraft:the_end", "end.json");

		public final String id;
		public final String fileName;

		DimensionKey(String id, String fileName) {
			this.id = id;
			this.fileName = fileName;
		}

		public static DimensionKey fromId(String id) {
			if (id == null) return OVERWORLD;
			String normalized = id.trim().toLowerCase(java.util.Locale.ROOT);
			if ("minecraft:game_world".equals(normalized) || normalized.endsWith(":game_world")) {
				return OVERWORLD;
			}
			if ("minecraft:game_nether".equals(normalized) || normalized.endsWith(":game_nether") || "minecraft:nether".equals(normalized)) {
				return NETHER;
			}
			if ("minecraft:game_end".equals(normalized) || normalized.endsWith(":game_end") || "minecraft:end".equals(normalized)) {
				return END;
			}
			for (DimensionKey k : values()) {
				if (k.id.equals(normalized)) return k;
			}
			return OVERWORLD;
		}
	}

	private static Path getLegacyPath(String worldId) {
		return WwPaths.baseDir().resolve(worldId + ".json");
	}

	public static Path getPath(String worldId, DimensionKey dimension) {
		Path dir = WwPaths.worldsDir().resolve(worldId);
		return dir.resolve(dimension != null ? dimension.fileName : DimensionKey.OVERWORLD.fileName);
	}

	private static Path getLegacyWorldDirPath(String worldId, DimensionKey dimension) {
		Path dir = WwPaths.baseDir().resolve(worldId);
		return dir.resolve(dimension != null ? dimension.fileName : DimensionKey.OVERWORLD.fileName);
	}

	private static void migrateLegacyWorldFolderIfNeeded(String worldId) {
		if (worldId == null || worldId.isBlank()) {
			return;
		}
		Path legacyDir = WwPaths.baseDir().resolve(worldId);
		Path newDir = WwPaths.worldsDir().resolve(worldId);
		if (!Files.exists(legacyDir) || Files.exists(newDir)) {
			return;
		}
		try {
			Files.createDirectories(newDir);
		} catch (IOException ignored) {
		}
		try {
			Files.walk(legacyDir).forEach(p -> {
				try {
					Path rel = legacyDir.relativize(p);
					Path dst = newDir.resolve(rel);
					if (Files.isDirectory(p)) {
						Files.createDirectories(dst);
					} else {
						try {
							Files.createDirectories(dst.getParent());
						} catch (IOException ignored) {
						}
						Files.copy(p, dst, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
					}
				} catch (Exception ignored) {
				}
			});
		} catch (Exception ignored) {
		}
	}

	private static void migrateLegacyToOverworldIfNeeded(String worldId) {
		if (worldId == null || worldId.isBlank()) {
			return;
		}
		Path legacy = getLegacyPath(worldId);
		Path overworld = getPath(worldId, DimensionKey.OVERWORLD);
		if (!Files.exists(legacy) || Files.exists(overworld)) {
			return;
		}
		try {
			Files.createDirectories(overworld.getParent());
		} catch (IOException ignored) {
		}
		try {
			Files.copy(legacy, overworld, StandardCopyOption.COPY_ATTRIBUTES);
		} catch (IOException ignored) {
		}
	}

	public static boolean hasData(String worldId, DimensionKey dimension) {
		if (worldId == null || worldId.isBlank()) {
			return false;
		}
		DimensionKey dim = dimension != null ? dimension : DimensionKey.OVERWORLD;

		// Current location
		if (Files.exists(getPath(worldId, dim))) {
			return true;
		}
		// Legacy per-world folder
		if (Files.exists(getLegacyWorldDirPath(worldId, dim))) {
			return true;
		}
		// Legacy overworld flat file
		if (dim == DimensionKey.OVERWORLD && Files.exists(getLegacyPath(worldId))) {
			return true;
		}
		return false;
	}

	public static boolean hasAnyData(String worldId) {
		if (worldId == null || worldId.isBlank()) {
			return false;
		}
		return hasData(worldId, DimensionKey.OVERWORLD)
			|| hasData(worldId, DimensionKey.NETHER)
			|| hasData(worldId, DimensionKey.END);
	}

	/**
	 * Safe migration helper when the world id scheme changes (e.g., singleplayer display-name -> save-folder name).
	 * Copies data from {@code fromWorldId} into {@code toWorldId} without overwriting existing files.
	 */
	public static void migrateWorldIdIfNeeded(String fromWorldId, String toWorldId) {
		if (fromWorldId == null || fromWorldId.isBlank() || toWorldId == null || toWorldId.isBlank()) {
			return;
		}
		if (fromWorldId.equals(toWorldId)) {
			return;
		}

		// Ensure any older layout for the legacy id is copied into the current worlds folder structure first.
		migrateLegacyWorldFolderIfNeeded(fromWorldId);
		migrateLegacyToOverworldIfNeeded(fromWorldId);

		Path srcDir = WwPaths.worldsDir().resolve(fromWorldId);
		if (!Files.exists(srcDir)) {
			return;
		}
		Path dstDir = WwPaths.worldsDir().resolve(toWorldId);
		try {
			Files.createDirectories(dstDir);
		} catch (IOException ignored) {
		}
		try {
			Files.walk(srcDir).forEach(p -> {
				try {
					Path rel = srcDir.relativize(p);
					Path dst = dstDir.resolve(rel);
					if (Files.isDirectory(p)) {
						Files.createDirectories(dst);
					} else {
						if (Files.exists(dst)) {
							return;
						}
						try {
							Files.createDirectories(dst.getParent());
						} catch (IOException ignored) {
						}
						Files.copy(p, dst, StandardCopyOption.COPY_ATTRIBUTES);
					}
				} catch (Exception ignored) {
				}
			});
		} catch (Exception ignored) {
		}
	}

	public static LoadResult load(String worldId, DimensionKey dimension) {
		migrateLegacyWorldFolderIfNeeded(worldId);
		migrateLegacyToOverworldIfNeeded(worldId);

		Path path = getPath(worldId, dimension != null ? dimension : DimensionKey.OVERWORLD);
		if (!Files.exists(path)) {
			// Legacy fallback: older versions stored per-world under `.minecraft/wwaypoints/<worldId>/...`
			path = getLegacyWorldDirPath(worldId, dimension != null ? dimension : DimensionKey.OVERWORLD);
		}
		if (!Files.exists(path) && (dimension == null || dimension == DimensionKey.OVERWORLD)) {
			// Legacy fallback for overworld (pre-dimension-scoped storage).
			path = getLegacyPath(worldId);
		}
		if (!Files.exists(path)) {
			return emptyLoadResult();
		}
		LoadResult loaded = tryLoad(path);
		if (loaded != null) {
			return loaded;
		}
		Path bak = path.resolveSibling(path.getFileName().toString() + ".bak");
		if (Files.exists(bak)) {
			loaded = tryLoad(bak);
			if (loaded != null) {
				return loaded;
			}
		}
		return emptyLoadResult();
	}

	private static LoadResult emptyLoadResult() {
		return new LoadResult(new ArrayList<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashMap<>(), new HashSet<>(), new HashSet<>(), new ArrayList<>());
	}

	private static LoadResult tryLoad(Path path) {
		try (BufferedReader reader = Files.newBufferedReader(path)) {
			JsonElement root = GSON.fromJson(reader, JsonElement.class);
			List<Waypoint> waypoints = new ArrayList<>();
			Map<String, TrapData> trapsById = new HashMap<>();
			Map<String, ClumpData> clumpsById = new HashMap<>();
			Map<String, GroupData> groupsById = new HashMap<>();
			Map<String, FolderData> foldersById = new HashMap<>();
			Set<String> foldedGroupIds = new HashSet<>();
			Set<String> foldedFolderIds = new HashSet<>();
			List<WaypointMenuNavigation.Entry> navStack = new ArrayList<>();

			if (root == null) {
				return new LoadResult(waypoints, trapsById, clumpsById, groupsById, foldersById, foldedGroupIds, foldedFolderIds, navStack);
			}

			if (root.isJsonArray()) {
				// v1 legacy format: array of waypoint objects, no ids, no trap internals
				JsonArray array = root.getAsJsonArray();
				for (JsonElement element : array) {
					if (!element.isJsonObject()) continue;
					JsonObject obj = element.getAsJsonObject();
					String id = UUID.randomUUID().toString();
					readWaypointInto(id, obj, waypoints, trapsById, clumpsById, groupsById, foldersById);
				}
				return new LoadResult(waypoints, trapsById, clumpsById, groupsById, foldersById, foldedGroupIds, foldedFolderIds, navStack);
			}

			if (!root.isJsonObject()) {
				return new LoadResult(waypoints, trapsById, clumpsById, groupsById, foldersById, foldedGroupIds, foldedFolderIds, navStack);
			}

			JsonObject rootObj = root.getAsJsonObject();
			if (rootObj.has("foldedGroups") && rootObj.get("foldedGroups").isJsonArray()) {
				for (JsonElement el : rootObj.getAsJsonArray("foldedGroups")) {
					if (!el.isJsonPrimitive()) continue;
					String id = el.getAsString();
					if (id != null && !id.isBlank()) {
						foldedGroupIds.add(id);
					}
				}
			}
			if (rootObj.has("foldedFolders") && rootObj.get("foldedFolders").isJsonArray()) {
				for (JsonElement el : rootObj.getAsJsonArray("foldedFolders")) {
					if (!el.isJsonPrimitive()) continue;
					String id = el.getAsString();
					if (id != null && !id.isBlank()) {
						foldedFolderIds.add(id);
					}
				}
			}
			if (rootObj.has("navStack") && rootObj.get("navStack").isJsonArray()) {
				for (JsonElement el : rootObj.getAsJsonArray("navStack")) {
					if (!el.isJsonObject()) continue;
					JsonObject obj = el.getAsJsonObject();
					String typeRaw = obj.has("type") ? obj.get("type").getAsString() : null;
					String id = obj.has("id") ? obj.get("id").getAsString() : null;
					if (typeRaw == null || typeRaw.isBlank()) continue;
					try {
						WaypointMenuNavigation.ScopeType type = WaypointMenuNavigation.ScopeType.valueOf(typeRaw.trim().toUpperCase());
						if (type == WaypointMenuNavigation.ScopeType.ROOT) continue;
						if (id == null || id.isBlank()) continue;
						navStack.add(new WaypointMenuNavigation.Entry(type, id));
					} catch (Exception ignored) {
					}
				}
			}
			JsonArray array = rootObj.has("waypoints") && rootObj.get("waypoints").isJsonArray()
				? rootObj.getAsJsonArray("waypoints") : new JsonArray();
			for (JsonElement element : array) {
				if (!element.isJsonObject()) continue;
				JsonObject obj = element.getAsJsonObject();
				String id = obj.has("id") ? obj.get("id").getAsString() : UUID.randomUUID().toString();
				readWaypointInto(id, obj, waypoints, trapsById, clumpsById, groupsById, foldersById);
			}

			return new LoadResult(waypoints, trapsById, clumpsById, groupsById, foldersById, foldedGroupIds, foldedFolderIds, navStack);
		} catch (Exception ignored) {
			return null;
		}
	}

	private static void readWaypointInto(
		String id,
		JsonObject obj,
		List<Waypoint> waypoints,
		Map<String, TrapData> trapsById,
		Map<String, ClumpData> clumpsById,
		Map<String, GroupData> groupsById,
		Map<String, FolderData> foldersById
	) {
		String name = obj.has("name") ? obj.get("name").getAsString() : "";
		if (name != null && name.matches("^\\s*WP\\s+\\d+\\s*$")) {
			name = "";
		}
		int x = obj.has("x") ? obj.get("x").getAsInt() : 0;
		int y = obj.has("y") ? obj.get("y").getAsInt() : 0;
		int z = obj.has("z") ? obj.get("z").getAsInt() : 0;
		// Legacy RGB support: if HSV isn't present, fall back to "color".
		int legacyRgb = obj.has("color") ? obj.get("color").getAsInt() : 0xFFFFFF;
		float hue = obj.has("h") ? obj.get("h").getAsFloat() : Float.NaN;
		float sat = obj.has("s") ? obj.get("s").getAsFloat() : Float.NaN;
		float val = obj.has("v") ? obj.get("v").getAsFloat() : Float.NaN;
		String iconId = obj.has("iconId") ? obj.get("iconId").getAsString() : "minecraft:grass_block";
		boolean locked = obj.has("locked") && obj.get("locked").getAsBoolean();
		boolean autoSupplyDrop = obj.has("autoSupplyDrop") && obj.get("autoSupplyDrop").getAsBoolean();
		boolean autoPickWaypoint = obj.has("autoPickWaypoint") && obj.get("autoPickWaypoint").getAsBoolean();
		boolean deathWaypoint = obj.has("deathWaypoint") && obj.get("deathWaypoint").getAsBoolean();
		Boolean deleteOnArrival = obj.has("deleteOnArrival") ? Boolean.valueOf(obj.get("deleteOnArrival").getAsBoolean()) : null;
		String rawType = obj.has("type") ? obj.get("type").getAsString() : "NORMAL";
		Waypoint.Type type =
			"TRAP".equalsIgnoreCase(rawType) ? Waypoint.Type.TRAP
				: ("CLUMP".equalsIgnoreCase(rawType) ? Waypoint.Type.CLUMP
				: ("GROUP".equalsIgnoreCase(rawType) ? Waypoint.Type.GROUP
				: ("FOLDER".equalsIgnoreCase(rawType) ? Waypoint.Type.FOLDER : Waypoint.Type.NORMAL)));

		// Migration: legacy "Group Collapse: OFF" groups become folders.
		if (type == Waypoint.Type.GROUP && obj.has("collapseEnabled")) {
			try {
				boolean collapseEnabled = obj.get("collapseEnabled").getAsBoolean();
				if (!collapseEnabled) {
					type = Waypoint.Type.FOLDER;
				}
			} catch (Exception ignored) {
			}
		}

		// Traps are a legacy feature; ignore them on load to keep the mod simple.
		if (type == Waypoint.Type.TRAP) {
			return;
		}

		Waypoint waypoint = new Waypoint(id, new BlockPos(x, y, z), name, legacyRgb, iconId, locked, type);
		if (!Float.isNaN(hue) && !Float.isNaN(sat) && !Float.isNaN(val)) {
			waypoint.setColorHsv(hue, sat, val);
		}

		Waypoint.LabelType labelType = null;
		if (obj.has("labelType")) {
			try {
				labelType = Waypoint.LabelType.valueOf(obj.get("labelType").getAsString().toUpperCase());
			} catch (IllegalArgumentException ignored) {
			}
		} else {
			// Migration: older versions always had icon ids; keep labels visible by default.
			labelType = (type == Waypoint.Type.GROUP || type == Waypoint.Type.FOLDER) ? Waypoint.LabelType.TEXT : Waypoint.LabelType.ICON;
		}

		Waypoint.IconLabelMode iconLabelMode = Waypoint.IconLabelMode.BLOCK;
		if (obj.has("iconLabelMode")) {
			try {
				iconLabelMode = Waypoint.IconLabelMode.valueOf(obj.get("iconLabelMode").getAsString().toUpperCase());
			} catch (IllegalArgumentException ignored) {
			}
		}

		Waypoint.DisplayMode displayMode = null;
		if (obj.has("displayMode")) {
			try {
				displayMode = Waypoint.DisplayMode.valueOf(obj.get("displayMode").getAsString().toUpperCase());
			} catch (IllegalArgumentException ignored) {
			}
		}
		if (displayMode == null) {
			Waypoint.LabelType normalized = labelType != null ? labelType : Waypoint.LabelType.NONE;
			// Migration: labelType NONE historically meant "no label" (block only).
			displayMode = normalized == Waypoint.LabelType.NONE ? Waypoint.DisplayMode.BLOCK_ONLY : Waypoint.DisplayMode.BOTH;
		}

		// Migration: old "textInitialOnly" lived under TEXT labels. It is now ICON mode (FIRST_LETTER).
		boolean legacyTextInitialOnly = obj.has("textInitialOnly") && obj.get("textInitialOnly").getAsBoolean();
		if (legacyTextInitialOnly && labelType == Waypoint.LabelType.TEXT) {
			labelType = Waypoint.LabelType.ICON;
			iconLabelMode = Waypoint.IconLabelMode.FIRST_LETTER;
		}
		// 0.0.6+: FIRST_LETTER is now a dedicated label type.
		if (labelType == Waypoint.LabelType.ICON && iconLabelMode == Waypoint.IconLabelMode.FIRST_LETTER) {
			labelType = Waypoint.LabelType.INITIAL;
		}

		// Migration: "HIDDEN" is no longer a display style. Convert it into a stored hidden flag.
		if (displayMode == Waypoint.DisplayMode.HIDDEN) {
			waypoint.setHidden(true);
			displayMode = Waypoint.DisplayMode.BOTH;
		}

		waypoint.setDisplayMode(displayMode);
		waypoint.setLabelType(labelType);
		waypoint.setIconLabelMode(iconLabelMode);
		waypoint.setAutoSupplyDrop(autoSupplyDrop);
		waypoint.setAutoPickWaypoint(autoPickWaypoint);
		waypoint.setDeathWaypoint(deathWaypoint);
		waypoint.setDeleteOnArrivalOverride(deleteOnArrival);
		if (!autoPickWaypoint && !obj.has("autoPickWaypoint") && com.wwaypoints.wWaypointsClient.isAutoPickWaypoint(waypoint)) {
			waypoint.setAutoPickWaypoint(true);
		}
		if (obj.has("outlineOpacity")) {
			waypoint.setOutlineOpacityPercentOverride(obj.get("outlineOpacity").getAsInt());
		}
		if (obj.has("fillOpacity")) {
			waypoint.setFillOpacityPercentOverride(obj.get("fillOpacity").getAsInt());
		}
		if (obj.has("outlineThickness")) {
			waypoint.setOutlineThicknessOverride(obj.get("outlineThickness").getAsFloat());
		}
		if (obj.has("iconScale")) {
			waypoint.setIconScaleOverride(obj.get("iconScale").getAsFloat());
		}
		if (obj.has("showDistance")) {
			waypoint.setShowDistanceOverride(obj.get("showDistance").getAsBoolean());
		}
		if (obj.has("renderThroughWalls")) {
			waypoint.setRenderThroughWallsOverride(obj.get("renderThroughWalls").getAsBoolean());
		}
		if (obj.has("labelFadeStart") && obj.has("labelFadeEnd")) {
			try {
				float start = obj.get("labelFadeStart").getAsFloat();
				float end = obj.get("labelFadeEnd").getAsFloat();
				if (Float.isFinite(start) && Float.isFinite(end)) {
					start = Math.max(0.0f, Math.min(100.0f, start));
					end = Math.max(0.0f, Math.min(100.0f, end));
					if (start < end) {
						float tmp = start;
						start = end;
						end = tmp;
					}
					waypoint.setLabelFadeRangeOverride(start, end);
				}
			} catch (Exception ignored) {
			}
		}
		if (obj.has("hidden")) {
			try {
				waypoint.setHidden(obj.get("hidden").getAsBoolean());
			} catch (Exception ignored) {
			}
		}
		if (type == Waypoint.Type.GROUP && obj.has("collapseDistance")) {
			try {
				float d = obj.get("collapseDistance").getAsFloat();
				if (Float.isFinite(d)) {
					waypoint.setGroupCollapseDistanceOverride(Math.max(0.0f, Math.min(128.0f, d)));
				}
			} catch (Exception ignored) {
			}
		}
		if (obj.has("partyLastEditorNode") || obj.has("partyLastEditorUuid") || obj.has("partyLastEditorName") || obj.has("partyLastEditAtMs") || obj.has("partyLastChangeSummary")) {
			String node = obj.has("partyLastEditorNode") ? obj.get("partyLastEditorNode").getAsString() : "";
			String uuid = obj.has("partyLastEditorUuid") ? obj.get("partyLastEditorUuid").getAsString() : "";
			String editor = obj.has("partyLastEditorName") ? obj.get("partyLastEditorName").getAsString() : "";
			String changeSummary = obj.has("partyLastChangeSummary") ? obj.get("partyLastChangeSummary").getAsString() : "";
			long atMs = 0L;
			try {
				atMs = obj.has("partyLastEditAtMs") ? obj.get("partyLastEditAtMs").getAsLong() : 0L;
			} catch (Exception ignored) {
			}
			waypoint.setPartyLastEditor(node, uuid, editor, atMs);
			waypoint.setPartyLastChangeSummary(changeSummary);
		}
		if (!waypoint.isHidden() && obj.has("tags") && obj.get("tags").isJsonArray()) {
			// Legacy migration: builtin:hidden tag.
			JsonArray tags = obj.getAsJsonArray("tags");
			for (JsonElement tagEl : tags) {
				if (!tagEl.isJsonPrimitive()) continue;
				String tagId = tagEl.getAsString();
				if ("builtin:hidden".equals(tagId)) {
					waypoint.setHidden(true);
					break;
				}
			}
		}
		waypoints.add(waypoint);

		if (type == Waypoint.Type.CLUMP) {
			ClumpData clumpData = new ClumpData(id);
			if (obj.has("open")) {
				clumpData.setOpen(obj.get("open").getAsBoolean());
			}
			if (obj.has("members") && obj.get("members").isJsonArray()) {
				JsonArray members = obj.getAsJsonArray("members");
				for (JsonElement memberEl : members) {
					if (!memberEl.isJsonObject()) continue;
					JsonObject memberObj = memberEl.getAsJsonObject();
					int mx = memberObj.has("x") ? memberObj.get("x").getAsInt() : 0;
					int my = memberObj.has("y") ? memberObj.get("y").getAsInt() : 0;
					int mz = memberObj.has("z") ? memberObj.get("z").getAsInt() : 0;
					String mName = memberObj.has("name") ? memberObj.get("name").getAsString() : "";
					int mColor = memberObj.has("color") ? memberObj.get("color").getAsInt() : legacyRgb;
					String mIcon = memberObj.has("iconId") ? memberObj.get("iconId").getAsString() : iconId;
					clumpData.putMember(new ClumpData.Member(new BlockPos(mx, my, mz), mName, mColor, mIcon));
				}
			}
			// Keep member visuals synced to the clump's current appearance.
			clumpData.setAllColor(waypoint.getColor());
			clumpData.setAllIcon(iconId);
			clumpsById.put(id, clumpData);
		}

		if (type == Waypoint.Type.GROUP) {
			GroupData groupData = new GroupData(id);
			if (obj.has("groupMembers") && obj.get("groupMembers").isJsonArray()) {
				JsonArray members = obj.getAsJsonArray("groupMembers");
				for (JsonElement memberEl : members) {
					if (!memberEl.isJsonPrimitive()) continue;
					String memberId = memberEl.getAsString();
					groupData.addMember(memberId);
				}
			}
			groupsById.put(id, groupData);
		}

		if (type == Waypoint.Type.FOLDER) {
			FolderData folderData = new FolderData(id);
			JsonArray members = null;
			if (obj.has("folderMembers") && obj.get("folderMembers").isJsonArray()) {
				members = obj.getAsJsonArray("folderMembers");
			} else if (obj.has("groupMembers") && obj.get("groupMembers").isJsonArray()) {
				// Migration: collapsed-off groups stored their children under "groupMembers".
				members = obj.getAsJsonArray("groupMembers");
			}
			if (members != null) {
				for (JsonElement memberEl : members) {
					if (!memberEl.isJsonPrimitive()) continue;
					String memberId = memberEl.getAsString();
					folderData.addMember(memberId);
				}
			}
			foldersById.put(id, folderData);
		}
	}

	public static void save(
		String worldId,
		DimensionKey dimension,
		List<Waypoint> waypoints,
		Map<String, TrapData> trapsById,
		Map<String, ClumpData> clumpsById,
		Map<String, GroupData> groupsById,
		Map<String, FolderData> foldersById,
		Set<String> foldedGroupIds,
		Set<String> foldedFolderIds
	) {
		save(worldId, dimension, waypoints, trapsById, clumpsById, groupsById, foldersById, foldedGroupIds, foldedFolderIds, null);
	}

	public static void save(
		String worldId,
		DimensionKey dimension,
		List<Waypoint> waypoints,
		Map<String, TrapData> trapsById,
		Map<String, ClumpData> clumpsById,
		Map<String, GroupData> groupsById,
		Map<String, FolderData> foldersById,
		Set<String> foldedGroupIds,
		Set<String> foldedFolderIds,
		List<WaypointMenuNavigation.Entry> waypointMenuNavStack
	) {
		Path path = getPath(worldId, dimension != null ? dimension : DimensionKey.OVERWORLD);
		try {
			Files.createDirectories(path.getParent());
		} catch (IOException ignored) {}
		Path tmp = path.resolveSibling(path.getFileName().toString() + ".tmp");
		Path bak = path.resolveSibling(path.getFileName().toString() + ".bak");

		JsonObject root = new JsonObject();
		root.addProperty("version", CURRENT_VERSION);
		if (foldedGroupIds != null && !foldedGroupIds.isEmpty()) {
			JsonArray folded = new JsonArray();
			for (String id : foldedGroupIds) {
				if (id == null || id.isBlank()) continue;
				folded.add(id);
			}
			if (!folded.isEmpty()) {
				root.add("foldedGroups", folded);
			}
		}
		if (foldedFolderIds != null && !foldedFolderIds.isEmpty()) {
			JsonArray folded = new JsonArray();
			for (String id : foldedFolderIds) {
				if (id == null || id.isBlank()) continue;
				folded.add(id);
			}
			if (!folded.isEmpty()) {
				root.add("foldedFolders", folded);
			}
		}
		if (waypointMenuNavStack != null && !waypointMenuNavStack.isEmpty()) {
			JsonArray nav = new JsonArray();
			for (WaypointMenuNavigation.Entry entry : waypointMenuNavStack) {
				if (entry == null || entry.type() == null || entry.type() == WaypointMenuNavigation.ScopeType.ROOT) continue;
				String id = entry.id();
				if (id == null || id.isBlank()) continue;
				JsonObject obj = new JsonObject();
				obj.addProperty("type", entry.type().name());
				obj.addProperty("id", id);
				nav.add(obj);
			}
			if (!nav.isEmpty()) {
				root.add("navStack", nav);
			}
		}
		JsonArray array = new JsonArray();
		for (Waypoint waypoint : waypoints) {
			if (waypoint.getType() != Waypoint.Type.NORMAL && waypoint.getType() != Waypoint.Type.CLUMP && waypoint.getType() != Waypoint.Type.GROUP && waypoint.getType() != Waypoint.Type.FOLDER) {
				continue;
			}
			JsonObject obj = new JsonObject();
			obj.addProperty("id", waypoint.getId());
			obj.addProperty("name", waypoint.getName());
			obj.addProperty("x", waypoint.getX());
			obj.addProperty("y", waypoint.getY());
			obj.addProperty("z", waypoint.getZ());
			obj.addProperty("h", waypoint.getHueDeg());
			obj.addProperty("s", waypoint.getSaturation());
			obj.addProperty("v", waypoint.getValue());
			obj.addProperty("iconId", waypoint.getIconId());
			obj.addProperty("displayMode", waypoint.getDisplayMode().name());
			obj.addProperty("labelType", waypoint.getLabelType().name());
			obj.addProperty("locked", waypoint.isLocked());
			if (waypoint.isHidden()) {
				obj.addProperty("hidden", true);
			}
			if (waypoint.isAutoSupplyDrop()) {
				obj.addProperty("autoSupplyDrop", true);
			}
			if (waypoint.isAutoPickWaypoint()) {
				obj.addProperty("autoPickWaypoint", true);
			}
			if (waypoint.isDeathWaypoint()) {
				obj.addProperty("deathWaypoint", true);
			}
			if ((waypoint.isDeathWaypoint() || waypoint.isAutoSupplyDrop() || waypoint.isAutoPickWaypoint()) && waypoint.hasDeleteOnArrivalOverride()) {
				obj.addProperty("deleteOnArrival", waypoint.isDeleteOnArrival());
			}
			if (waypoint.getLabelType() == Waypoint.LabelType.ICON && waypoint.getIconLabelMode() != Waypoint.IconLabelMode.BLOCK) {
				obj.addProperty("iconLabelMode", waypoint.getIconLabelMode().name());
			}
			obj.addProperty("type", waypoint.getType().name());
			if (waypoint.hasOutlineOpacityPercentOverride()) {
				obj.addProperty("outlineOpacity", waypoint.getOutlineOpacityPercentOverride());
			}
			if (waypoint.hasFillOpacityPercentOverride()) {
				obj.addProperty("fillOpacity", waypoint.getFillOpacityPercentOverride());
			}
			if (waypoint.hasOutlineThicknessOverride()) {
				obj.addProperty("outlineThickness", waypoint.getOutlineThicknessOverride());
			}
			if (waypoint.hasIconScaleOverride()) {
				obj.addProperty("iconScale", waypoint.getIconScaleOverride());
			}
			if (waypoint.hasShowDistanceOverride()) {
				Boolean v = waypoint.getShowDistanceOverride();
				if (v != null) {
					obj.addProperty("showDistance", v);
				}
			}
			if (waypoint.hasRenderThroughWallsOverride()) {
				Boolean v = waypoint.getRenderThroughWallsOverride();
				if (v != null) {
					obj.addProperty("renderThroughWalls", v);
				}
			}
			if (waypoint.hasLabelFadeRangeOverride()) {
				obj.addProperty("labelFadeStart", waypoint.getLabelFadeStartBlocksOverride());
				obj.addProperty("labelFadeEnd", waypoint.getLabelFadeEndBlocksOverride());
			}
			if (waypoint.getType() == Waypoint.Type.GROUP && waypoint.hasGroupCollapseDistanceOverride()) {
				obj.addProperty("collapseDistance", waypoint.getGroupCollapseDistanceOverride());
			}
			if (waypoint.getPartyLastEditAtMs() > 0L
				|| (waypoint.getPartyLastEditorNode() != null && !waypoint.getPartyLastEditorNode().isBlank())
				|| (waypoint.getPartyLastEditorUuid() != null && !waypoint.getPartyLastEditorUuid().isBlank())
				|| (waypoint.getPartyLastEditorName() != null && !waypoint.getPartyLastEditorName().isBlank())
				|| (waypoint.getPartyLastChangeSummary() != null && !waypoint.getPartyLastChangeSummary().isBlank())) {
				obj.addProperty("partyLastEditorNode", waypoint.getPartyLastEditorNode());
				obj.addProperty("partyLastEditorUuid", waypoint.getPartyLastEditorUuid());
				obj.addProperty("partyLastEditorName", waypoint.getPartyLastEditorName());
				obj.addProperty("partyLastChangeSummary", waypoint.getPartyLastChangeSummary());
				obj.addProperty("partyLastEditAtMs", waypoint.getPartyLastEditAtMs());
			}

			if (waypoint.getType() == Waypoint.Type.CLUMP) {
				ClumpData clump = clumpsById != null ? clumpsById.get(waypoint.getId()) : null;
				if (clump != null) {
					obj.addProperty("open", clump.isOpen());
					JsonArray members = new JsonArray();
					for (ClumpData.Member member : clump.getMembersByPos().values()) {
						JsonObject memberObj = new JsonObject();
						memberObj.addProperty("x", member.pos().getX());
						memberObj.addProperty("y", member.pos().getY());
						memberObj.addProperty("z", member.pos().getZ());
						memberObj.addProperty("name", member.name());
						memberObj.addProperty("color", member.color());
						memberObj.addProperty("iconId", member.iconId());
						members.add(memberObj);
					}
					obj.add("members", members);
				}
			}
			if (waypoint.getType() == Waypoint.Type.GROUP) {
				GroupData group = groupsById != null ? groupsById.get(waypoint.getId()) : null;
				if (group != null) {
					JsonArray members = new JsonArray();
					for (String memberId : group.getMemberIds()) {
						members.add(memberId);
					}
					obj.add("groupMembers", members);
				}
			}
			if (waypoint.getType() == Waypoint.Type.FOLDER) {
				FolderData folder = foldersById != null ? foldersById.get(waypoint.getId()) : null;
				if (folder != null) {
					JsonArray members = new JsonArray();
					for (String memberId : folder.getMemberIds()) {
						members.add(memberId);
					}
					obj.add("folderMembers", members);
				}
			}
			array.add(obj);
		}
		root.add("waypoints", array);

		try (BufferedWriter writer = Files.newBufferedWriter(tmp)) {
			GSON.toJson(root, writer);
		} catch (IOException ignored) {
			return;
		}
		try {
			if (Files.exists(path)) {
				Files.copy(path, bak, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
			}
		} catch (IOException ignored) {
		}
		try {
			Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException ignored) {
			try {
				Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored2) {
			}
		}
	}
}
