package com.wwaypoints.client;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.api.ServerWaypoint;
import com.wwaypoints.client.label.compose.ElementStyle;
import com.wwaypoints.client.label.compose.LabelComposition;
import com.wwaypoints.client.label.compose.TextElement;
import com.wwaypoints.client.label.preset.BuiltInPresets;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Mirrors the waypoints a server sent through {@link com.wwaypoints.api.ServerWaypoints} into the live manager.
 *
 * <p>Callers only change the wanted state, from any thread. {@link #reconcile} runs on the client thread each tick and
 * makes the manager match it, so a dimension switch or server transfer that replaces the manager simply gets the
 * folder rebuilt. The folder and its members are listed in {@link #transientIds()} and never saved.
 */
public final class ServerWaypointRuntime {
	public static final int MAX_WAYPOINTS = 256;
	private static final String ID_PREFIX = "wwaypoints-server-";
	static final String FOLDER_ID = ID_PREFIX + "folder";
	static final String FOLDER_NAME = "Server Waypoints";
	public static final String MANAGED_MESSAGE = "This waypoint is managed by the server.";
	public static final String PREVENT_REMOVAL_MESSAGE = "The server doesn't allow removing this waypoint.";
	private static final String FOLDER_ICON_ID = "minecraft:beacon";
	private static final int FOLDER_COLOR = 0x55FFFF;
	private static final Logger LOGGER = LoggerFactory.getLogger("wWaypoints/ServerWaypoints");
	private static final ServerWaypointRuntime INSTANCE = new ServerWaypointRuntime(ServerWaypointRuntime::liveConnection);

	private final LinkedHashMap<String, Entry> wanted = new LinkedHashMap<>();
	private long nextRevision = 1L;
	private volatile long wantedVersion;
	private boolean limitLogged;

	// changed on the client thread only
	private final Map<String, Long> appliedRevisions = new HashMap<>();
	private final Map<String, HiddenOverride> hiddenOverrides = new HashMap<>();
	private volatile Set<String> liveIds = Set.of();
	private volatile Map<String, Applied> applied = Map.of();
	private long appliedVersion = -1L;
	private Waypoint appliedFolder;
	private int appliedFolderSize;
	private Object activeConnection;

	/** The play connection a call comes from, so a disconnect takes only that server's waypoints. */
	private final Supplier<Object> connections;

	ServerWaypointRuntime() {
		this(() -> null);
	}

	public ServerWaypointRuntime(Supplier<Object> connections) {
		this.connections = connections;
	}

	static Object liveConnection() {
		Minecraft client = Minecraft.getInstance();
		return client == null ? null : client.getConnection();
	}

	/**
	 * Whether a call comes from a server the player already left. 1.8.9 still runs a left server's queued packets on the
	 * client thread, where the next server's can't run before its connection is known.
	 */
	static boolean isLate(Object connection) {
		//? if ornithe {
		/*Minecraft client = Minecraft.getInstance();
		return connection == null && client != null && client.isSameThread();
		*///?} else
		return false;
	}

	public static ServerWaypointRuntime get() {
		return INSTANCE;
	}

	public synchronized boolean display(ServerWaypoint waypoint) {
		Objects.requireNonNull(waypoint, "waypoint");
		Object connection = connections.get();
		if (isLate(connection)) return false;
		if (!wanted.containsKey(waypoint.key()) && isFull(connection)) {
			if (!limitLogged) {
				limitLogged = true;
				LOGGER.warn("Ignoring server waypoints past the limit of {}", MAX_WAYPOINTS);
			}
			return false;
		}
		Entry before = wanted.get(waypoint.key());
		long revision = nextRevision++;
		long hiddenRevision = before != null && before.waypoint().hidden() == waypoint.hidden() ? before.hiddenRevision() : revision;
		wanted.put(waypoint.key(), new Entry(idFor(waypoint.key()), waypoint, revision, hiddenRevision, connection));
		wantedVersion++;
		return true;
	}

	private boolean isFull(Object connection) {
		return wanted.size() >= MAX_WAYPOINTS
			&& wanted.values().stream().filter(entry -> Objects.equals(entry.connection(), connection)).count() >= MAX_WAYPOINTS;
	}

	public synchronized void remove(String key) {
		if (key != null && !isLate(connections.get()) && wanted.remove(key) != null) wantedVersion++;
	}

	public synchronized void setHidden(String key, boolean hidden) {
		Entry entry = key == null ? null : wanted.get(key);
		if (entry == null || isLate(connections.get())) return;
		long revision = nextRevision++;
		wanted.put(key, new Entry(entry.id(), entry.waypoint().withHidden(hidden), revision, revision, entry.connection()));
		wantedVersion++;
	}

	public synchronized void clear() {
		if (!isLate(connections.get())) clearWanted();
	}

	private synchronized void clearWanted() {
		wanted.clear();
		wantedVersion++;
		limitLogged = false;
	}

	public synchronized boolean isEmpty() {
		return wanted.isEmpty();
	}

	/** IDs of the server folder and every server waypoint now in the manager; these must never be persisted. */
	public Set<String> transientIds() {
		return liveIds;
	}

	/** {@code other} plus every server ID in {@code manager}, for the save filter. */
	public static Set<String> withTransientIds(Set<String> other, WaypointManager manager) {
		Set<String> combined = other == null ? new HashSet<>() : new HashSet<>(other);
		for (Waypoint waypoint : manager.getInternal()) {
			if (waypoint != null && isServerId(waypoint.getId())) combined.add(waypoint.getId());
		}
		return combined;
	}

	/**
	 * Works out which waypoints the world shows: those in {@code manager} that neither the server nor the player hid,
	 * within the player's hide distance. {@code hideThreshold} is a {@link HideWaypointCycle} value.
	 */
	void refreshShown(WaypointManager manager, WaypointMenuNavigation.State navigation, int hideThreshold,
		double playerX, double playerY, double playerZ) {
		for (Applied item : applied.values()) {
			item.shown = isShown(item, manager, navigation, hideThreshold, playerX, playerY, playerZ);
		}
	}

	private static boolean isShown(Applied item, WaypointManager manager, WaypointMenuNavigation.State navigation,
		int hideThreshold, double playerX, double playerY, double playerZ) {
		Waypoint waypoint = item.waypoint;
		if (manager.getById(item.entry.id()) != waypoint || !navigation.allowsWaypoint(manager, waypoint.getId())
			|| manager.isHiddenIncludingGroup(waypoint, navigation)) return false;
		if (hideThreshold < HideWaypointCycle.HIDE_ALL) return true;
		double dx = waypoint.getX() + 0.5 - playerX;
		double dy = waypoint.getY() + 1.0 - playerY;
		double dz = waypoint.getZ() + 0.5 - playerZ;
		return hideThreshold > 0 && dx * dx + dy * dy + dz * dz <= (double) hideThreshold * hideThreshold;
	}

	/** Whether the world showed this waypoint at the last client tick. */
	public boolean isShown(String key) {
		Applied item = key == null ? null : applied.get(key);
		return item != null && item.shown && ServerFeaturePolicy.allowsMod();
	}

	public boolean isManaged(Waypoint waypoint) {
		return waypoint != null && liveIds.contains(waypoint.getId());
	}

	/** Why a player may not delete this server waypoint, or null when they may (or it isn't one). */
	public String deletionDeniedReason(Waypoint waypoint) {
		if (!isManaged(waypoint)) return null;
		if (FOLDER_ID.equals(waypoint.getId())) return MANAGED_MESSAGE;
		Entry entry = entryForId(waypoint.getId());
		return entry != null && entry.waypoint().preventRemoval() ? PREVENT_REMOVAL_MESSAGE : null;
	}

	/** Client tick: clears state outside a world, otherwise reconciles the live manager. */
	public void tick(Minecraft client, WaypointManager manager, boolean menuShowsOtherDimension) {
		if (client == null || client.level == null) {
			if (!liveIds.isEmpty() || !isEmpty()) onNoWorld(manager);
			return;
		}
		reconcile(manager, !menuShowsOtherDimension);
		if (manager != null && client.player != null && !applied.isEmpty()) {
			refreshShown(manager, WaypointsClient.getRenderWaypointMenuNavigation(), WaypointsClient.currentHideWaypointThreshold(),
				client.player.getX(), client.player.getY(), client.player.getZ());
		}
	}

	/**
	 * Clears everything once the player is out of a world, so nothing carries over to the next server. On 1.8.9 this
	 * tick runs before the disconnect that saves {@code manager}, so the folder has to leave it here.
	 */
	public void onNoWorld(WaypointManager manager) {
		clearWanted();
		removeFolder(manager);
		forgetApplied();
	}

	private void forgetApplied() {
		appliedRevisions.clear();
		hiddenOverrides.clear();
		liveIds = Set.of();
		applied = Map.of();
		appliedFolder = null;
		appliedVersion = -1L;
	}

	/**
	 * Notes which connection the client is on, so its waypoints can be told apart when it ends. Called on ticks the
	 * server's policy blocks too. A moment without a connection keeps the last one, which {@link #onDisconnect} needs.
	 */
	public void observeConnection() {
		Object live = connections.get();
		if (live != null) activeConnection = live;
	}

	/** Join: forgets waypoints from a connection that ended without a disconnect being seen. */
	public void onJoin() {
		observeConnection();
		Object joined = activeConnection;
		if (joined == null) return;
		synchronized (this) {
			if (wanted.values().removeIf(entry -> entry.connection() != null && !entry.connection().equals(joined))) forgetApplied();
			wantedVersion++;
		}
	}

	/**
	 * Disconnect: takes server waypoints out of {@code manager} and forgets the ones the departing connection sent.
	 * Needed besides {@link #tick}, which only clears on a tick without a world, and a direct server switch can
	 * disconnect and join in the same tick. On 1.8.9 the next server's packets can even arrive before the disconnect
	 * is seen, so waypoints from any other connection are kept.
	 *
	 * @return the departing connection, or null when none was seen
	 */
	public Object onDisconnect(WaypointManager manager) {
		Object departing = activeConnection;
		activeConnection = null;
		synchronized (this) {
			wanted.values().removeIf(entry -> entry.connection() == null || entry.connection().equals(departing));
			wantedVersion++;
			if (wanted.isEmpty()) limitLogged = false;
		}
		removeFolder(manager);
		forgetApplied();
		return departing;
	}

	/**
	 * Makes {@code manager} match the wanted state. {@code active} is false while the waypoint menu shows another
	 * dimension, when the manager holds that dimension's saved waypoints and server waypoints stay out of it.
	 */
	public void reconcile(WaypointManager manager, boolean active) {
		observeConnection();
		if (manager == null || !active) return;
		if (wantedVersion == appliedVersion && stillApplied(manager)) return;
		List<Entry> entries;
		long version;
		synchronized (this) {
			version = wantedVersion;
			entries = List.copyOf(wanted.values());
		}
		if (entries.isEmpty()) {
			removeFolder(manager);
			forgetApplied();
			appliedVersion = version;
			return;
		}
		Waypoint folder = manager.getById(FOLDER_ID);
		if (folder == null || folder.getType() != Waypoint.Type.FOLDER) {
			boolean hidden = appliedFolder != null && appliedFolder.isHidden();
			folder = createFolder(manager);
			folder.setHidden(hidden);
			appliedRevisions.clear();
		}
		removeUnwanted(manager, entries);
		Map<String, Applied> now = new HashMap<>();
		Set<String> live = new HashSet<>();
		live.add(FOLDER_ID);
		for (Entry entry : entries) {
			Waypoint waypoint = reconcileOne(manager, folder, entry);
			if (waypoint == null) continue;
			now.put(entry.key(), new Applied(entry, waypoint));
			live.add(entry.id());
		}
		liveIds = Set.copyOf(live);
		applied = now;
		appliedFolder = folder;
		appliedFolderSize = folderSize(manager);
		appliedVersion = version;
	}

	/** Whether {@code manager} still holds what the last full pass put there. Runs every tick, so it allocates nothing. */
	private boolean stillApplied(WaypointManager manager) {
		if (manager.getById(FOLDER_ID) != appliedFolder) return false;
		if (appliedFolder == null) return true;
		if (folderSize(manager) != appliedFolderSize) return false;
		for (Applied item : applied.values()) {
			if (manager.getById(item.entry.id()) != item.waypoint) return false;
			rememberHidden(item.entry, item.waypoint);
		}
		return true;
	}

	private static int folderSize(WaypointManager manager) {
		FolderData data = manager.getFolderData(FOLDER_ID);
		return data == null ? 0 : data.getMemberIds().size();
	}

	/** Returns the entry's waypoint in {@code manager}, or null when the player deleted it. */
	private Waypoint reconcileOne(WaypointManager manager, Waypoint folder, Entry entry) {
		String key = entry.key();
		String id = entry.id();
		Waypoint waypoint = manager.getById(id);
		Long revision = appliedRevisions.get(key);
		boolean current = revision != null && revision == entry.revision();
		if (waypoint == null) {
			if (current && !entry.waypoint().preventRemoval()) {
				// The player deleted it; keep it gone until the server sends it again.
				forgetIfUnchanged(key, entry);
				return null;
			}
			ServerWaypoint spec = entry.waypoint();
			waypoint = manager.createWaypointWithId(id, new BlockPos(spec.x(), spec.y(), spec.z()), spec.name(),
				spec.rgb(), null, true, Waypoint.Type.NORMAL);
			apply(waypoint, entry, hiddenFor(key, entry));
			manager.addMemberToFolder(folder, waypoint);
			appliedRevisions.put(key, entry.revision());
			return waypoint;
		}
		if (!current) {
			Applied before = applied.get(key);
			if (before != null && before.waypoint == waypoint) {
				rememberHidden(before.entry, waypoint);
				if (before.entry.waypoint().name().isBlank() != entry.waypoint().name().isBlank()) {
					// Showing a name replaces the icon, so start again from the player's layout.
					manager.removeWaypoint(waypoint);
					return reconcileOne(manager, folder, entry);
				}
			}
			apply(waypoint, entry, hiddenFor(key, entry));
			if (!FOLDER_ID.equals(manager.getFolderIdForWaypoint(id))) manager.addMemberToFolder(folder, waypoint);
			appliedRevisions.put(key, entry.revision());
			return waypoint;
		}
		rememberHidden(entry, waypoint);
		return waypoint;
	}

	/** Remembers a hide or unhide the player made, so it survives the folder being rebuilt. */
	private void rememberHidden(Entry entry, Waypoint waypoint) {
		HiddenOverride override = hiddenOverrides.get(entry.key());
		if (override != null && override.revision() == entry.hiddenRevision() && override.hidden() == waypoint.isHidden()) return;
		hiddenOverrides.put(entry.key(), new HiddenOverride(entry.hiddenRevision(), waypoint.isHidden()));
	}

	private boolean hiddenFor(String key, Entry entry) {
		HiddenOverride override = hiddenOverrides.get(key);
		return override != null && override.revision() == entry.hiddenRevision() ? override.hidden() : entry.waypoint().hidden();
	}

	private synchronized void forgetIfUnchanged(String key, Entry entry) {
		if (wanted.get(key) == entry) wanted.remove(key);
		wantedVersion++;
		appliedRevisions.remove(key);
		hiddenOverrides.remove(key);
	}

	private synchronized Entry entryForId(String id) {
		for (Entry entry : wanted.values()) {
			if (entry.id().equals(id)) return entry;
		}
		return null;
	}

	private void removeUnwanted(WaypointManager manager, List<Entry> entries) {
		Set<String> wantedIds = new HashSet<>();
		Set<String> wantedKeys = new HashSet<>();
		for (Entry entry : entries) {
			wantedIds.add(entry.id());
			wantedKeys.add(entry.key());
		}
		Set<String> candidates = new HashSet<>(liveIds);
		FolderData data = manager.getFolderData(FOLDER_ID);
		if (data != null) candidates.addAll(data.getMemberIds());
		candidates.remove(FOLDER_ID);
		for (String id : candidates) {
			if (wantedIds.contains(id)) continue;
			Waypoint stale = manager.getById(id);
			if (stale != null) manager.removeWaypoint(stale);
		}
		appliedRevisions.keySet().retainAll(wantedKeys);
		hiddenOverrides.keySet().retainAll(wantedKeys);
	}

	private static void removeFolder(WaypointManager manager) {
		if (manager == null || manager.getById(FOLDER_ID) == null) return;
		for (Waypoint waypoint : List.copyOf(manager.getInternal())) {
			if (waypoint != null && isServerId(waypoint.getId())) manager.removeWaypoint(waypoint);
		}
	}

	private static Waypoint createFolder(WaypointManager manager) {
		Waypoint folder = manager.createWaypointWithId(FOLDER_ID, BlockPos.ZERO, FOLDER_NAME, FOLDER_COLOR,
			FOLDER_ICON_ID, true, Waypoint.Type.FOLDER);
		folder.setIconId(FOLDER_ICON_ID);
		folder.setLabelType(Waypoint.LabelType.TEXT);
		return folder;
	}

	private static void apply(Waypoint waypoint, Entry entry, boolean hidden) {
		ServerWaypoint spec = entry.waypoint();
		BlockPos position = new BlockPos(spec.x(), spec.y(), spec.z());
		if (!position.equals(waypoint.getPosition())) {
			waypoint.setPosition(position);
			waypoint.setBlockModelShape(BlockModelHighlightGeometry.captureCurrentShapeData(position));
		}
		waypoint.setName(spec.name());
		waypoint.setColor(spec.rgb());
		waypoint.setLocked(true);
		waypoint.setHidden(hidden);
		waypoint.setDisplayMode(displayMode(spec));
		if (spec.outlineThickness() != null) waypoint.setOutlineThicknessOverride(spec.outlineThickness());
		else waypoint.clearOutlineThicknessOverride();
		if (spec.showDistance() != null) waypoint.setShowDistanceOverride(spec.showDistance());
		else waypoint.clearShowDistanceOverride();
		if (spec.iconScale() != null) waypoint.setIconScaleOverride(spec.iconScale());
		else waypoint.clearIconScaleOverride();
		if (!waypoint.hasLabelComposition()) {
			// A block-only preset has no label to colour.
			waypoint.setLabelComposition(BuiltInPresets.compositionFor(spec.name().isBlank() ? "builtin.icon_colored" : "builtin.text_colored"));
			waypoint.setLabelType(Waypoint.LabelType.STYLIST);
		}
		if (!spec.name().isBlank()) showName(waypoint);
		colorLabel(waypoint);
	}

	/**
	 * Players don't know a server's waypoints by their initial, so in a layout that shows only the icon the name takes
	 * the icon's place, as in the built-in text presets.
	 */
	static void showName(Waypoint waypoint) {
		LabelComposition composition = waypoint.hasLabelComposition() ? waypoint.getLabelComposition() : null;
		if (composition == null || composition.icon == null || !composition.icon.visible) return;
		if (composition.text == null) composition.text = new TextElement();
		else if (composition.text.visible) return;
		composition.text.visible = true;
		composition.text.source = TextElement.Source.WAYPOINT_NAME;
		composition.text.offsetX = composition.icon.offsetX;
		composition.text.offsetY = composition.icon.offsetY;
		composition.icon.visible = false;
		if (composition.layerOrder != null) {
			composition.layerOrder.remove("text");
			composition.layerOrder.replaceAll(kind -> "icon".equals(kind) ? "text" : kind);
		}
	}

	/**
	 * Server waypoints show the server's colour in the label, as the built-in "(Colored)" presets do: the icon and
	 * text keep the player's layout but are filled and outlined in the waypoint colour.
	 */
	static void colorLabel(Waypoint waypoint) {
		LabelComposition composition = waypoint.hasLabelComposition() ? waypoint.getLabelComposition() : null;
		if (composition == null) return;
		if (composition.icon != null) colorStyle(composition.icon.style);
		if (composition.text != null) colorStyle(composition.text.style);
	}

	private static void colorStyle(ElementStyle style) {
		if (style == null) return;
		style.backgroundEnabled = true;
		style.coloredFill = true;
		style.outlineEnabled = true;
		style.coloredOutline = true;
	}

	static Waypoint.DisplayMode displayMode(ServerWaypoint spec) {
		if (spec.showLabel()) return spec.highlightBlock() ? Waypoint.DisplayMode.BOTH : Waypoint.DisplayMode.LABEL_ONLY;
		return spec.highlightBlock() ? Waypoint.DisplayMode.BLOCK_ONLY : Waypoint.DisplayMode.HIDDEN;
	}

	/** True for the server folder and every server waypoint, whether or not it is in the manager right now. */
	public static boolean isServerId(String id) {
		return id != null && id.startsWith(ID_PREFIX);
	}

	static String idFor(String key) {
		return ID_PREFIX + UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
	}

	private record Entry(String id, ServerWaypoint waypoint, long revision, long hiddenRevision, Object connection) {
		String key() {
			return waypoint.key();
		}
	}

	private static final class Applied {
		final Entry entry;
		final Waypoint waypoint;
		volatile boolean shown;

		Applied(Entry entry, Waypoint waypoint) {
			this.entry = entry;
			this.waypoint = waypoint;
		}
	}

	private record HiddenOverride(long revision, boolean hidden) {
	}
}
