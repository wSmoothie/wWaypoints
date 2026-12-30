package com.wwaypoints.client;

import com.wwaypoints.client.screen.WaypointUndoHistoryStore;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class DeathWaypointRuntime {
	/** Blocks to search outward for a free cell when the exact death block is already taken. */
	private static final int SEARCH_RADIUS = 3;

	public interface Context {
		WaypointManager activeManager();
		ModConfig config();
		String currentWorldId();
		String activeDimensionId();
		String resolveDimensionId(Minecraft client);
		String canonicalizeDimensionId(String raw);
		boolean syncDeathsFolder(WaypointManager manager, boolean enabled);
		void saveWaypoints();
		void saveConfig();
	}

	private final Context context;
	private boolean lastPlayerDead;
	private boolean lastDeathScreenOpen;
	private BlockPos lastAlivePos;
	private GlobalPos lastRecordedDeathLocation;
	// Distinguishes "never observed a death location yet" from "observed an absent one". Only a
	// change measured against an adopted baseline may be treated as a fresh death.
	private boolean deathLocationBaselineAdopted;
	private boolean pendingDeathWaypoint;
	private long pendingDeathAtMs;
	private BlockPos pendingDeathFallbackPos;
	private String pendingDeathFallbackDimensionId;
	private boolean pendingDeathCreatedFromFallback;
	/** Deaths created since joining: the only ones a server's own limit may remove. */
	private final Set<String> visitDeathIds = new HashSet<>();

	public DeathWaypointRuntime(Context context) {
		this.context = context;
	}

	/** Leaving or joining a world. */
	public void reset() {
		visitDeathIds.clear();
		resetObservation();
	}

	private void resetObservation() {
		lastPlayerDead = false;
		lastDeathScreenOpen = false;
		lastAlivePos = null;
		lastRecordedDeathLocation = null;
		deathLocationBaselineAdopted = false;
		pendingDeathWaypoint = false;
		pendingDeathAtMs = 0L;
		pendingDeathFallbackPos = null;
		pendingDeathFallbackDimensionId = null;
		pendingDeathCreatedFromFallback = false;
	}

	public void tickCleanup(Minecraft client) {
		if (client == null || client.player == null) {
			return;
		}
		ModConfig config = context.config();
		if (config == null || !config.deathWaypoints
			&& (visitDeathIds.isEmpty() || !ServerFeaturePolicy.createsDeathWaypoints(config))) {
			return;
		}
		WaypointManager manager = context.activeManager();
		if (manager.getInternal().isEmpty()) {
			return;
		}
		boolean changed = false;
		if (config.deathWaypoints) changed |= DeathWaypointService.trimToLimit(manager, DeathWaypointService.limit(config));
		if (allowsArrivalDeletion(isDead(client.player), isDeathScreenOpen(client),
			context.activeDimensionId(), context.resolveDimensionId(client))) {
			changed |= removeReachedDeaths(manager, config, client.player.getX(), client.player.getY(), client.player.getZ());
		}
		changed |= context.syncDeathsFolder(manager, true);
		if (changed) {
			context.saveWaypoints();
		}
	}

	/** Lying dead at the marker, or standing at its coordinates in another dimension, is not an arrival. */
	static boolean allowsArrivalDeletion(boolean dead, boolean deathScreenOpen, String activeDimensionId, String actualDimensionId) {
		return !dead && !deathScreenOpen && actualDimensionId != null && actualDimensionId.equals(activeDimensionId);
	}

	private static boolean isDead(net.minecraft.client.player.LocalPlayer player) {
		try {
			return player.getHealth() <= 0.0f || player.isDeadOrDying() || !player.isAlive();
		} catch (Throwable t) {
			return false;
		}
	}

	private static boolean isDeathScreenOpen(Minecraft client) {
		return com.wwaypoints.client.compat.ClientScreenCompat.screen(client) instanceof net.minecraft.client.gui.screens.DeathScreen;
	}

	boolean removeReachedDeaths(WaypointManager manager, ModConfig config, double px, double py, double pz) {
		boolean changed = false;
		List<Waypoint> internal = manager.getInternal();
		for (int i = internal.size() - 1; i >= 0; i--) {
			Waypoint waypoint = internal.get(i);
			if (!DeathWaypointService.isDeathWaypointLike(waypoint)
				|| !config.deathWaypoints && !visitDeathIds.contains(waypoint.getId())) {
				continue;
			}
			boolean deleteOnArrival = waypoint.hasDeleteOnArrivalOverride()
				? waypoint.isDeleteOnArrival()
				: DeathWaypointService.deleteOnArrivalDefault(config);
			if (!deleteOnArrival) {
				continue;
			}
			double wx = waypoint.getX() + 0.5;
			double wy = waypoint.getY() + 0.5;
			double wz = waypoint.getZ() + 0.5;
			double dx = wx - px;
			double dy = wy - py;
			double dz = wz - pz;
			double distSq = dx * dx + dy * dy + dz * dz;
			double end = deleteOnArrivalDistanceBlocks(waypoint, config);
			double endSq = end * end;
			if (distSq <= endSq) {
				manager.removeWaypoint(waypoint);
				changed = true;
			}
		}
		return changed;
	}

	public void enforceLimitNow() {
		ModConfig config = context.config();
		if (config == null || context.currentWorldId() == null) {
			return;
		}
		WaypointManager manager = context.activeManager();
		if (manager.getInternal().isEmpty()) {
			return;
		}
		boolean changed = DeathWaypointService.trimToLimit(manager, DeathWaypointService.limit(config));
		changed |= context.syncDeathsFolder(manager, config.deathWaypoints);
		if (changed) {
			context.saveWaypoints();
		}
	}

	public void syncHiddenStateAfterToggle(boolean enabled) {
		ModConfig config = context.config();
		String currentWorldId = context.currentWorldId();
		if (config == null || currentWorldId == null || currentWorldId.isBlank()) {
			return;
		}
		if (config.deathWaypointsAutoHiddenIds == null) {
			config.deathWaypointsAutoHiddenIds = new java.util.ArrayList<>();
		}

		String activeDimensionId = context.canonicalizeDimensionId(context.activeDimensionId());
		java.util.LinkedHashSet<String> autoHidden = new java.util.LinkedHashSet<>(config.deathWaypointsAutoHiddenIds);
		boolean configChanged = false;

		WaypointManager activeManager = context.activeManager();
		boolean activeChanged = DeathWaypointService.updateVisibility(activeManager, enabled, autoHidden);
		activeChanged |= context.syncDeathsFolder(activeManager, enabled);
		if (activeChanged) {
			context.saveWaypoints();
		}

		for (WaypointStorage.DimensionKey key : WaypointStorage.DimensionKey.values()) {
			if (key.id.equals(activeDimensionId)) {
				continue;
			}
			if (!WaypointStorage.hasData(currentWorldId, key)) {
				continue;
			}
			WaypointStorage.LoadResult loaded = WaypointStorage.load(currentWorldId, key);
			WaypointManager manager = new WaypointManager();
			manager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
			boolean changed = DeathWaypointService.updateVisibility(manager, enabled, autoHidden);
			changed |= context.syncDeathsFolder(manager, enabled);
			if (!changed) {
				continue;
			}
			WaypointUndoHistoryStore.invalidateDimension(key.id);
			WaypointStorage.save(
				currentWorldId,
				key,
				manager.getInternal(),
				manager.getClumpsByIdInternal(),
				manager.getGroupsByIdInternal(),
				manager.getFoldersByIdInternal(),
				loaded.foldedGroupIds(),
				loaded.foldedFolderIds(),
				loaded.waypointMenuNavStack()
			);
		}
		syncOtherModdedDimensions(currentWorldId, activeDimensionId, enabled, autoHidden);

		if (!config.deathWaypointsAutoHiddenIds.equals(new java.util.ArrayList<>(autoHidden))) {
			config.deathWaypointsAutoHiddenIds.clear();
			config.deathWaypointsAutoHiddenIds.addAll(autoHidden);
			configChanged = true;
		}
		if (configChanged) {
			context.saveConfig();
		}
	}

	/** Modded and data pack dimensions are known only by their files. One that cannot be read is left alone. */
	private void syncOtherModdedDimensions(String worldId, String activeDimensionId, boolean enabled, java.util.LinkedHashSet<String> autoHidden) {
		WaypointStorage.flushPendingSaves();
		for (String dimensionId : WaypointStorage.listDimensionIdsForActiveLocation()) {
			if (WaypointStorage.DimensionKey.fromId(dimensionId).id.equals(dimensionId)
				|| WaypointStorage.sameDimensionFile(WaypointStorage.getActiveLocation(), dimensionId, activeDimensionId)) {
				continue;
			}
			WaypointStorage.LoadResult loaded = WaypointStorage.tryLoad(WaypointStorage.getPathForDimensionId(worldId, dimensionId));
			if (loaded == null) {
				continue;
			}
			WaypointManager manager = new WaypointManager();
			manager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
			boolean changed = DeathWaypointService.updateVisibility(manager, enabled, autoHidden);
			changed |= context.syncDeathsFolder(manager, enabled);
			if (changed) {
				saveLoadedDimension(worldId, dimensionId, manager, loaded);
			}
		}
	}

	public void maybeCreateOnDeath(Minecraft client) {
		if (client == null || client.level == null) {
			resetObservation();
			return;
		}
		ModConfig config = context.config();
		boolean enabled = ServerFeaturePolicy.createsDeathWaypoints(config);

		net.minecraft.client.player.LocalPlayer player = client.player;
		if (player == null) {
			resetObservation();
			return;
		}
		boolean deadNow = isDead(player);

		GlobalPos deathLoc = null;
		try {
			Optional<GlobalPos> opt = (Optional<GlobalPos>) (Object) player.getLastDeathLocation();
			if (opt != null && opt.isPresent()) {
				deathLoc = opt.get();
			}
		} catch (Throwable ignored) {
		}

		if (!deadNow) {
			lastAlivePos = player.blockPosition();
		}

		boolean deathScreenNow = isDeathScreenOpen(client);
		boolean deathEvent = (enabled && !lastPlayerDead && deadNow) || (enabled && !lastDeathScreenOpen && deathScreenNow);
		long nowMs = System.currentTimeMillis();

		// Adopt whatever the server already knew about on join so an older death does not
		// produce a waypoint. Only changes measured after this baseline count as a new death.
		if (enabled && !deathLocationBaselineAdopted && !deadNow && !deathScreenNow && !lastPlayerDead && !lastDeathScreenOpen) {
			lastRecordedDeathLocation = deathLoc;
			deathLocationBaselineAdopted = true;
		}

		if (!enabled) {
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = false;
		}

		if (enabled && deathEvent) {
			pendingDeathWaypoint = true;
			pendingDeathAtMs = nowMs;
			pendingDeathFallbackPos = lastAlivePos != null ? lastAlivePos : player.blockPosition();
			pendingDeathFallbackDimensionId = context.resolveDimensionId(client);
			pendingDeathCreatedFromFallback = false;
		}

		boolean deathLocChanged = enabled && deathLoc != null && !deathLoc.equals(lastRecordedDeathLocation);
		if (enabled && pendingDeathCreatedFromFallback && deathLocChanged) {
			lastRecordedDeathLocation = deathLoc;
			deathLocationBaselineAdopted = true;
			pendingDeathCreatedFromFallback = false;
			moveLatestTo(deathLoc);
		} else if (deathLocChanged) {
			// The authoritative death location changing is proof of a death on its own. The client
			// does not have to have observed the dying tick or the death screen: with an immediate
			// respawn, or a respawn taken between two client ticks, it never sees either, and a
			// grave data pack makes that the normal way to die.
			lastRecordedDeathLocation = deathLoc;
			deathLocationBaselineAdopted = true;
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = false;
			createAt(deathLoc.pos(), deathLoc.dimension().identifier().toString());
		} else if (enabled && pendingDeathWaypoint && nowMs - pendingDeathAtMs >= 1500L) {
			BlockPos pos = pendingDeathFallbackPos != null ? pendingDeathFallbackPos : player.blockPosition();
			String dim = pendingDeathFallbackDimensionId != null ? pendingDeathFallbackDimensionId : context.resolveDimensionId(client);
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			// Only claim a fallback marker exists if one was actually created, otherwise the later
			// exact-position update would try to move a waypoint that was never placed and the
			// death would be dropped entirely.
			pendingDeathCreatedFromFallback = createAt(pos, dim);
		}

		lastPlayerDead = deadNow;
		lastDeathScreenOpen = deathScreenNow;
	}

	private void moveLatestTo(GlobalPos deathLoc) {
		String currentWorldId = context.currentWorldId();
		if (deathLoc == null || deathLoc.pos() == null || currentWorldId == null) {
			return;
		}
		String dimId = context.canonicalizeDimensionId(deathLoc.dimension().identifier().toString());
		BlockPos targetPos = deathLoc.pos();

		if (dimId != null && dimId.equals(context.activeDimensionId())) {
			WaypointManager manager = context.activeManager();
			Waypoint latest = findLatestDeath(manager);
			if (latest == null) {
				// The fallback marker was never placed, so create the real one here instead of
				// silently dropping a death we already know the exact location of.
				createAt(targetPos, dimId);
				return;
			}
			if (!targetPos.equals(latest.getPosition()) && manager.isOccupied(targetPos)) {
				return;
			}
			latest.setPosition(targetPos);
			DeathWaypointService.applyStyle(latest, DeathWaypointService.displayName(context.config(), "Latest", 1), context.config());
			context.syncDeathsFolder(manager, true);
			context.saveWaypoints();
			return;
		}

		WaypointStorage.LoadResult loaded = WaypointStorage.loadByDimensionId(currentWorldId, dimId);
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		Waypoint latest = findLatestDeath(manager);
		if (latest == null) {
			createAt(targetPos, dimId);
			return;
		}
		if (!targetPos.equals(latest.getPosition()) && manager.isOccupied(targetPos)) {
			return;
		}
		latest.setPosition(targetPos);
		DeathWaypointService.applyStyle(latest, DeathWaypointService.displayName(context.config(), "Latest", 1), context.config());
		context.syncDeathsFolder(manager, true);
		saveLoadedDimension(currentWorldId, dimId, manager, loaded);
	}

	boolean createAt(BlockPos pos, String dimensionIdRaw) {
		String currentWorldId = context.currentWorldId();
		if (pos == null || currentWorldId == null) {
			return false;
		}
		String dimId = dimensionIdRaw != null ? context.canonicalizeDimensionId(dimensionIdRaw) : context.activeDimensionId();

		if (dimId != null && dimId.equals(context.activeDimensionId())) {
			WaypointManager manager = context.activeManager();
			Waypoint target = resolveDeathTarget(manager, pos);
			if (target == null) {
				return false;
			}

			DeathWaypointService.renameExistingToOld(manager, context.config());
			DeathWaypointService.applyStyle(target, DeathWaypointService.displayName(context.config(), "Latest", 1), context.config());
			trimAfterCreate(manager);
			context.syncDeathsFolder(manager, true);
			context.saveWaypoints();
			return true;
		}

		WaypointStorage.LoadResult loaded = WaypointStorage.loadByDimensionId(currentWorldId, dimId);
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		Waypoint target = resolveDeathTarget(manager, pos);
		if (target == null) {
			return false;
		}

		DeathWaypointService.renameExistingToOld(manager, context.config());
		DeathWaypointService.applyStyle(target, DeathWaypointService.displayName(context.config(), "Latest", 1), context.config());
		trimAfterCreate(manager);
		context.syncDeathsFolder(manager, true);
		saveLoadedDimension(currentWorldId, dimId, manager, loaded);
		return true;
	}

	private void trimAfterCreate(WaypointManager manager) {
		if (context.config().deathWaypoints) {
			DeathWaypointService.trimToLimit(manager, DeathWaypointService.limit(context.config()));
		}
		DeathWaypointService.trimToLimit(manager, ServerFeaturePolicy.deathWaypointLimitOnCreate(context.config()),
			waypoint -> DeathWaypointService.isDeathWaypointLike(waypoint) && visitDeathIds.contains(waypoint.getId()));
	}

	private Waypoint resolveDeathTarget(WaypointManager manager, BlockPos pos) {
		Waypoint existing = manager.getWaypointAt(pos);
		if (existing != null) {
			if (existing.getType() == Waypoint.Type.NORMAL && DeathWaypointService.isDeathWaypointLike(existing)) {
				return existing;
			}
			// An unrelated waypoint already owns this block. Losing the death outright is worse
			// than marking the nearest free block, so fall through to the free-cell search.
		} else if (!manager.isOccupied(pos)) {
			return createDeathWaypointAt(manager, pos);
		}
		BlockPos free = nearestFreeCell(manager, pos);
		return free != null ? createDeathWaypointAt(manager, free) : null;
	}

	private Waypoint createDeathWaypointAt(WaypointManager manager, BlockPos pos) {
		Waypoint created = manager.createWaypoint(
			pos,
			DeathWaypointService.displayName(context.config(), "Latest", 1),
			DeathWaypointService.COLOR,
			"minecraft:grass_block",
			false,
			Waypoint.Type.NORMAL
		);
		visitDeathIds.add(created.getId());
		return created;
	}

	/**
	 * Finds the closest unoccupied block around a death position. Dying on top of an existing
	 * waypoint, a clump member, or a previous death marker is common around bases and farms, and
	 * the exact block matters far less than recording that the death happened at all.
	 */
	static BlockPos nearestFreeCell(WaypointManager manager, BlockPos pos) {
		if (manager == null || pos == null) {
			return null;
		}
		if (manager.getWaypointAt(pos) == null && !manager.isOccupied(pos)) {
			return pos;
		}
		for (int radius = 1; radius <= SEARCH_RADIUS; radius++) {
			BlockPos best = null;
			double bestDistanceSq = Double.MAX_VALUE;
			for (int dx = -radius; dx <= radius; dx++) {
				for (int dy = -radius; dy <= radius; dy++) {
					for (int dz = -radius; dz <= radius; dz++) {
						// Only the newly reachable shell; inner shells were checked already.
						if (Math.abs(dx) != radius && Math.abs(dy) != radius && Math.abs(dz) != radius) {
							continue;
						}
						BlockPos candidate = pos.offset(dx, dy, dz);
						if (manager.getWaypointAt(candidate) != null || manager.isOccupied(candidate)) {
							continue;
						}
						double distanceSq = (double) dx * dx + (double) dy * dy + (double) dz * dz;
						if (distanceSq < bestDistanceSq) {
							bestDistanceSq = distanceSq;
							best = candidate;
						}
					}
				}
			}
			if (best != null) {
				return best;
			}
		}
		return null;
	}

	private Waypoint findLatestDeath(WaypointManager manager) {
		for (Waypoint waypoint : manager.getInternal()) {
			if (!DeathWaypointService.isDeathWaypointLike(waypoint)) continue;
			if (!DeathWaypointService.isLatestName(waypoint.getName(), context.config())) continue;
			return waypoint;
		}
		return null;
	}

	private double deleteOnArrivalDistanceBlocks(Waypoint waypoint, ModConfig config) {
		if (waypoint == null) {
			return 0.0;
		}
		if (waypoint.hasLabelFadeRangeOverride()) {
			float value = waypoint.getLabelFadeEndBlocksOverride();
			return Double.isFinite(value) ? Math.max(0.0, value) : 0.0;
		}
		ModConfig.HopliteAppearance appearance = config != null ? config.deathWaypointAppearance : null;
		Float value = appearance != null ? appearance.labelFadeEndBlocks : null;
		return value != null && Float.isFinite(value) ? Math.max(0.0, value) : WaypointFadeDefaults.DEATH_LABEL_FADE_END_BLOCKS;
	}

	private static void saveLoadedDimension(String currentWorldId, String dimId, WaypointManager manager, WaypointStorage.LoadResult loaded) {
		WaypointUndoHistoryStore.invalidateDimension(dimId);
		WaypointStorage.saveByDimensionId(
			currentWorldId,
			dimId,
			manager.getInternal(),
			manager.getClumpsByIdInternal(),
			manager.getGroupsByIdInternal(),
			manager.getFoldersByIdInternal(),
			loaded.foldedGroupIds(),
			loaded.foldedFolderIds(),
			loaded.waypointMenuNavStack()
		);
	}
}
