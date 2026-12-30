package com.wwaypoints.client;

import com.wwaypoints.api.ServerWaypoint;
import com.wwaypoints.client.label.compose.ElementStyle;
import com.wwaypoints.client.label.compose.IconElement;
import com.wwaypoints.client.label.compose.LabelComposition;
import com.wwaypoints.client.label.compose.TextElement;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerWaypointRuntimeTest {
	private final ServerWaypointRuntime runtime = new ServerWaypointRuntime();
	private final WaypointManager manager = new WaypointManager();

	@Test
	void displayCreatesLockedWaypointInServerFolder() {
		runtime.display(new ServerWaypoint("koth", "KoTH", 500, 100, 500, 0xFFA500, false, false, true, true,
			3.0f, false, 1.5f));
		runtime.reconcile(manager, true);

		Waypoint folder = manager.getById(ServerWaypointRuntime.FOLDER_ID);
		Waypoint waypoint = serverWaypoint("koth");
		assertNotNull(folder);
		assertEquals(ServerWaypointRuntime.FOLDER_NAME, folder.getName());
		assertEquals(ServerWaypointRuntime.FOLDER_ID, manager.getFolderIdForWaypoint(waypoint.getId()));
		assertEquals("KoTH", waypoint.getName());
		assertEquals(new BlockPos(500, 100, 500), waypoint.getPosition());
		assertEquals(0xFFA500, waypoint.getColor() & 0xFFFFFF);
		assertTrue(waypoint.isLocked());
		assertEquals(Waypoint.DisplayMode.BOTH, waypoint.getDisplayMode());
		assertEquals(3.0f, waypoint.getOutlineThicknessOverride());
		assertEquals(Boolean.FALSE, waypoint.getShowDistanceOverride());
		assertEquals(1.5f, waypoint.getIconScaleOverride());
		assertEquals(Set.of(folder.getId(), waypoint.getId()), runtime.transientIds());
	}

	@Test
	void updateRemoveAndClearFollowTheServer() {
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0xFF0000));
		runtime.display(ServerWaypoint.of("b", "B", 10, 64, 10, 0x00FF00));
		runtime.reconcile(manager, true);

		runtime.display(ServerWaypoint.of("a", "A moved", 5, 70, 5, 0x0000FF));
		runtime.remove("b");
		runtime.reconcile(manager, true);
		assertEquals("A moved", serverWaypoint("a").getName());
		assertEquals(new BlockPos(5, 70, 5), serverWaypoint("a").getPosition());
		assertNull(manager.getById(ServerWaypointRuntime.idFor("b")));

		runtime.clear();
		runtime.reconcile(manager, true);
		assertNull(manager.getById(ServerWaypointRuntime.FOLDER_ID));
		assertNull(manager.getById(ServerWaypointRuntime.idFor("a")));
		assertTrue(runtime.transientIds().isEmpty());
	}

	@Test
	void disconnectClearsWithoutATickOutsideAWorld() {
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0xFF0000));
		runtime.setHidden("a", true);
		runtime.reconcile(manager, true);

		// A direct server switch: disconnect, then the next server's first tick, with no tick in between.
		runtime.onDisconnect(manager);
		assertNull(manager.getById(ServerWaypointRuntime.FOLDER_ID));
		assertNull(manager.getById(ServerWaypointRuntime.idFor("a")));
		assertTrue(runtime.transientIds().isEmpty());

		WaypointManager next = new WaypointManager();
		runtime.reconcile(next, true);
		assertNull(next.getById(ServerWaypointRuntime.FOLDER_ID));
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0xFF0000));
		runtime.reconcile(next, true);
		assertFalse(next.getById(ServerWaypointRuntime.idFor("a")).isHidden());
	}

	@Test
	void disconnectKeepsAnEarlyWaypointFromTheNextServer() {
		Object[] connection = {"old"};
		ServerWaypointRuntime runtime = new ServerWaypointRuntime(() -> connection[0]);
		runtime.display(ServerWaypoint.of("old", "Old", 0, 64, 0, 0xFF0000));
		runtime.reconcile(manager, true);

		// On 1.8.9 the next server's packets can run before the tick that sees the old connection go.
		connection[0] = "new";
		runtime.display(ServerWaypoint.of("new", "New", 0, 64, 0, 0x00FF00));
		runtime.onDisconnect(manager);
		assertNull(manager.getById(ServerWaypointRuntime.FOLDER_ID));
		assertNull(manager.getById(ServerWaypointRuntime.idFor("new")));

		WaypointManager next = new WaypointManager();
		runtime.reconcile(next, true);
		assertNull(next.getById(ServerWaypointRuntime.idFor("old")));
		assertNotNull(next.getById(ServerWaypointRuntime.idFor("new")));

		// Leaving that server clears what it sent.
		runtime.onDisconnect(next);
		assertTrue(runtime.isEmpty());
		assertNull(next.getById(ServerWaypointRuntime.idFor("new")));
	}

	@Test
	void sameTickSwitchClearsMarkersFromAServerThatDisabledTheMod() {
		Object[] connection = {"old"};
		ServerWaypointRuntime runtime = new ServerWaypointRuntime(() -> connection[0]);
		runtime.display(ServerWaypoint.of("old", "Old", 0, 64, 0, 0xFF0000));
		// The server's policy blocks the tick, so it only notes the connection and never reconciles.
		runtime.observeConnection();

		connection[0] = "new";
		runtime.display(ServerWaypoint.of("new", "New", 0, 64, 0, 0x00FF00));
		assertEquals("old", runtime.onDisconnect(manager));
		runtime.onJoin();
		runtime.reconcile(manager, true);

		assertNull(manager.getById(ServerWaypointRuntime.idFor("old")));
		assertNotNull(manager.getById(ServerWaypointRuntime.idFor("new")));
	}

	@Test
	void aFullServerLeavesRoomForTheNextOnesEarlyWaypoints() {
		Object[] connection = {"old"};
		ServerWaypointRuntime runtime = new ServerWaypointRuntime(() -> connection[0]);
		for (int i = 0; i < ServerWaypointRuntime.MAX_WAYPOINTS; i++) {
			assertTrue(runtime.display(ServerWaypoint.of("old" + i, "Old", i, 64, 0, 0)));
		}
		assertFalse(runtime.display(ServerWaypoint.of("old-extra", "Old", 0, 64, 0, 0)));
		connection[0] = "new";
		assertTrue(runtime.display(ServerWaypoint.of("new", "New", 0, 64, 0, 0)));
	}

	@Test
	void aJoinWithoutADisconnectForgetsTheHiddenFolder() {
		Object[] connection = {"old"};
		ServerWaypointRuntime runtime = new ServerWaypointRuntime(() -> connection[0]);
		runtime.display(ServerWaypoint.of("old", "Old", 0, 64, 0, 0));
		runtime.reconcile(manager, true);
		manager.getById(ServerWaypointRuntime.FOLDER_ID).setHidden(true);

		connection[0] = "new";
		runtime.display(ServerWaypoint.of("new", "New", 0, 64, 0, 0));
		runtime.onJoin();
		manager.replaceAll(List.of(), Map.of(), Map.of(), Map.of());
		runtime.reconcile(manager, true);
		assertFalse(manager.getById(ServerWaypointRuntime.FOLDER_ID).isHidden());
	}

	@Test
	void joinClearsMarkersFromAConnectionThatNeverTicked() {
		Object[] connection = {"old"};
		ServerWaypointRuntime runtime = new ServerWaypointRuntime(() -> connection[0]);
		runtime.display(ServerWaypoint.of("old", "Old", 0, 64, 0, 0xFF0000));
		connection[0] = "new";
		runtime.onJoin();
		assertTrue(runtime.isEmpty());
	}

	@Test
	void aMomentWithoutAConnectionKeepsTheDepartingOne() {
		Object[] connection = {"old"};
		ServerWaypointRuntime runtime = new ServerWaypointRuntime(() -> connection[0]);
		runtime.display(ServerWaypoint.of("old", "Old", 0, 64, 0, 0xFF0000));
		runtime.observeConnection();
		connection[0] = null;
		runtime.observeConnection();
		assertEquals("old", runtime.onDisconnect(manager));
		assertTrue(runtime.isEmpty());
	}

	@Test
	void clientTickNotesTheConnectionBeforeTheServerPolicyCanStopIt() throws IOException {
		String source = Files.readString(Path.of("src/client/java/com/wwaypoints/WaypointsClient.java"));
		String tick = source.substring(source.indexOf("public static void tickClient("));
		int observed = tick.indexOf("ServerWaypointRuntime.get().observeConnection()");
		assertTrue(observed >= 0 && observed < tick.indexOf("ServerFeaturePolicy.allowsMod()"));
	}

	@Test
	void serverUpdatesLeaveExternalRevisionAlone() {
		long revision = WaypointDataRevision.externalRevision();
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0xFF0000));
		runtime.reconcile(manager, true);
		runtime.display(ServerWaypoint.of("a", "A moved", 5, 64, 5, 0xFF0000));
		runtime.reconcile(manager, true);
		runtime.onDisconnect(manager);
		assertEquals(revision, WaypointDataRevision.externalRevision());
	}

	@Test
	void serverShowAndHideWinOverThePlayersToggle() {
		runtime.display(new ServerWaypoint("a", "A", 0, 64, 0, 0, false, true, true, true, null, null, null));
		runtime.reconcile(manager, true);
		assertTrue(serverWaypoint("a").isHidden());

		serverWaypoint("a").setHidden(false);
		runtime.reconcile(manager, true);
		assertFalse(serverWaypoint("a").isHidden());

		runtime.setHidden("a", true);
		runtime.reconcile(manager, true);
		assertTrue(serverWaypoint("a").isHidden());
	}

	@Test
	void aServerUpdateKeepsThePlayersHideUntilTheServerChangesIt() {
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.reconcile(manager, true);
		serverWaypoint("a").setHidden(true);
		for (int x = 1; x <= 3; x++) {
			runtime.display(ServerWaypoint.of("a", "A", x, 64, 0, 0));
			runtime.reconcile(manager, true);
			assertEquals(new BlockPos(x, 64, 0), serverWaypoint("a").getPosition());
			assertTrue(serverWaypoint("a").isHidden());
		}
		runtime.setHidden("a", false);
		runtime.reconcile(manager, true);
		assertFalse(serverWaypoint("a").isHidden());
	}

	@Test
	void aRebuiltFolderStaysHidden() {
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.reconcile(manager, true);
		manager.getById(ServerWaypointRuntime.FOLDER_ID).setHidden(true);

		manager.replaceAll(List.of(), Map.of(), Map.of(), Map.of());
		runtime.reconcile(manager, true);
		assertTrue(manager.getById(ServerWaypointRuntime.FOLDER_ID).isHidden());

		runtime.onDisconnect(manager);
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.reconcile(manager, true);
		assertFalse(manager.getById(ServerWaypointRuntime.FOLDER_ID).isHidden());
	}

	@Test
	void rebuildsAfterTheManagerIsReplacedAndKeepsThePlayersHide() {
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.reconcile(manager, true);
		serverWaypoint("a").setHidden(true);
		runtime.reconcile(manager, true);

		manager.replaceAll(List.of(), Map.of(), Map.of(), Map.of());
		runtime.reconcile(manager, true);

		assertNotNull(manager.getById(ServerWaypointRuntime.FOLDER_ID));
		assertTrue(serverWaypoint("a").isHidden());
	}

	@Test
	void playerDeletionSticksUnlessTheServerPreventsRemoval() {
		runtime.display(ServerWaypoint.of("free", "Free", 0, 64, 0, 0));
		runtime.display(new ServerWaypoint("pinned", "Pinned", 1, 64, 1, 0, true, false, true, true, null, null, null));
		runtime.reconcile(manager, true);
		assertNull(runtime.deletionDeniedReason(serverWaypoint("free")));
		assertEquals(ServerWaypointRuntime.PREVENT_REMOVAL_MESSAGE, runtime.deletionDeniedReason(serverWaypoint("pinned")));
		assertEquals(ServerWaypointRuntime.MANAGED_MESSAGE,
			runtime.deletionDeniedReason(manager.getById(ServerWaypointRuntime.FOLDER_ID)));

		manager.removeWaypoint(serverWaypoint("free"));
		manager.removeWaypoint(serverWaypoint("pinned"));
		runtime.reconcile(manager, true);
		runtime.reconcile(manager, true);

		assertNull(manager.getById(ServerWaypointRuntime.idFor("free")));
		assertNotNull(manager.getById(ServerWaypointRuntime.idFor("pinned")));

		runtime.display(ServerWaypoint.of("free", "Free", 0, 64, 0, 0));
		runtime.reconcile(manager, true);
		assertNotNull(manager.getById(ServerWaypointRuntime.idFor("free")));
	}

	@Test
	void staysOutOfAnotherDimensionShownInTheMenu() {
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.reconcile(manager, false);
		assertNull(manager.getById(ServerWaypointRuntime.FOLDER_ID));
	}

	@Test
	void saveFilterIncludesServerWaypoints() {
		Waypoint own = manager.createWaypointWithId("own", new BlockPos(3, 64, 3), "Own", 0, "", false, Waypoint.Type.NORMAL);
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.reconcile(manager, true);

		Set<String> excluded = ServerWaypointRuntime.withTransientIds(Set.of("party"), manager);
		TransientWaypointFilter.Snapshot persistent = TransientWaypointFilter.filter(manager.getInternal(),
			manager.getClumpsByIdInternal(), manager.getGroupsByIdInternal(), manager.getFoldersByIdInternal(), excluded);

		assertTrue(excluded.contains("party"));
		assertEquals(List.of(own), persistent.waypoints());
		assertFalse(persistent.folders().containsKey(ServerWaypointRuntime.FOLDER_ID));
	}

	@Test
	void aTickWithoutAWorldLeavesNothingForTheDisconnectToSave() {
		Waypoint own = manager.createWaypointWithId("own", new BlockPos(3, 64, 3), "Own", 0, "", false, Waypoint.Type.NORMAL);
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.reconcile(manager, true);

		runtime.tick(null, manager, false);

		assertEquals(List.of(own), manager.getInternal());
		assertTrue(manager.getFoldersByIdInternal().isEmpty());
		assertTrue(runtime.isEmpty());
	}

	@Test
	void saveFilterDoesNotDependOnTheLiveIds() {
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.reconcile(manager, true);
		assertEquals(Set.of(ServerWaypointRuntime.FOLDER_ID, ServerWaypointRuntime.idFor("a")),
			ServerWaypointRuntime.withTransientIds(null, manager));
	}

	@Test
	void shownFollowsHidingDeletionAndTheHideDistance() {
		assertFalse(shown("a", HideWaypointCycle.SHOW_ALL));
		runtime.display(ServerWaypoint.of("a", "A", 0, 100, 0, 0xFF0000));
		runtime.reconcile(manager, true);
		assertTrue(shown("a", HideWaypointCycle.SHOW_ALL));
		assertFalse(shown("a", HideWaypointCycle.HIDE_ALL));
		assertFalse(shown("a", 20));
		assertTrue(shown("a", 50));

		serverWaypoint("a").setHidden(true);
		assertFalse(shown("a", HideWaypointCycle.SHOW_ALL));
		serverWaypoint("a").setHidden(false);
		manager.getById(ServerWaypointRuntime.FOLDER_ID).setHidden(true);
		assertFalse(shown("a", HideWaypointCycle.SHOW_ALL));
		manager.getById(ServerWaypointRuntime.FOLDER_ID).setHidden(false);
		assertTrue(shown("a", HideWaypointCycle.SHOW_ALL));

		manager.removeWaypoint(serverWaypoint("a"));
		assertFalse(shown("a", HideWaypointCycle.SHOW_ALL));
	}

	private boolean shown(String key, int hideThreshold) {
		runtime.refreshShown(manager, new WaypointMenuNavigation.State(), hideThreshold, 0.5, 64, 0.5);
		return runtime.isShown(key);
	}

	@Test
	void anUnchangedTickStillNoticesWhatThePlayerDid() {
		runtime.display(ServerWaypoint.of("a", "A", 0, 64, 0, 0));
		runtime.display(ServerWaypoint.of("b", "B", 1, 64, 1, 0));
		for (int i = 0; i < 3; i++) runtime.reconcile(manager, true);
		Waypoint a = serverWaypoint("a");
		runtime.reconcile(manager, true);
		assertSame(a, serverWaypoint("a"));

		a.setHidden(true);
		manager.removeWaypoint(serverWaypoint("b"));
		runtime.reconcile(manager, true);
		runtime.reconcile(manager, true);
		assertNull(manager.getById(ServerWaypointRuntime.idFor("b")));
		assertEquals(Set.of(ServerWaypointRuntime.FOLDER_ID, a.getId()), runtime.transientIds());

		manager.replaceAll(List.of(), Map.of(), Map.of(), Map.of());
		assertFalse(shown("a", HideWaypointCycle.SHOW_ALL));
		runtime.reconcile(manager, true);
		assertTrue(serverWaypoint("a").isHidden());
		assertNull(manager.getById(ServerWaypointRuntime.idFor("b")));
	}

	@Test
	void capsTheNumberOfServerWaypoints() {
		for (int i = 0; i < ServerWaypointRuntime.MAX_WAYPOINTS; i++) {
			assertTrue(runtime.display(ServerWaypoint.of("w" + i, "W", i, 64, 0, 0)));
		}
		assertFalse(runtime.display(ServerWaypoint.of("one-too-many", "W", 0, 64, 0, 0)));
		assertTrue(runtime.display(ServerWaypoint.of("w0", "Replaced", 0, 64, 0, 0)));
	}

	@Test
	void specClampsAndRejectsBadKeys() {
		ServerWaypoint spec = new ServerWaypoint("k", "x".repeat(1000), Integer.MAX_VALUE, -99999, 0, 0xFF123456,
			false, false, true, true, 99f, null, Float.NaN);
		assertEquals(ServerWaypoint.MAX_NAME_LENGTH, spec.name().length());
		assertEquals(30_000_000, spec.x());
		assertEquals(-2048, spec.y());
		assertEquals(0x123456, spec.rgb());
		assertEquals(ServerWaypoint.MAX_OUTLINE_THICKNESS, spec.outlineThickness());
		assertNull(spec.iconScale());
		assertThrows(IllegalArgumentException.class, () -> ServerWaypoint.of(" ", "A", 0, 0, 0, 0));
		assertThrows(IllegalArgumentException.class, () -> ServerWaypoint.of("k".repeat(300), "A", 0, 0, 0, 0));
	}

	@Test
	void displayModeFollowsLabelAndHighlightFlags() {
		assertEquals(Waypoint.DisplayMode.LABEL_ONLY, ServerWaypointRuntime.displayMode(
			new ServerWaypoint("k", "", 0, 0, 0, 0, false, false, false, true, null, null, null)));
		assertEquals(Waypoint.DisplayMode.BLOCK_ONLY, ServerWaypointRuntime.displayMode(
			new ServerWaypoint("k", "", 0, 0, 0, 0, false, false, true, false, null, null, null)));
		assertEquals(Waypoint.DisplayMode.HIDDEN, ServerWaypointRuntime.displayMode(
			new ServerWaypoint("k", "", 0, 0, 0, 0, false, false, false, false, null, null, null)));
	}

	@Test
	void labelsTakeTheServerColour() {
		Waypoint waypoint = new Waypoint("id", BlockPos.ZERO, "A", 0xFF0000, null, true, Waypoint.Type.NORMAL);
		LabelComposition composition = new LabelComposition();
		composition.icon = new IconElement();
		composition.text = new TextElement();
		composition.text.style.backgroundEnabled = false;
		waypoint.setLabelComposition(composition);

		ServerWaypointRuntime.colorLabel(waypoint);

		for (ElementStyle style : List.of(waypoint.getLabelComposition().icon.style, waypoint.getLabelComposition().text.style)) {
			assertTrue(style.backgroundEnabled);
			assertTrue(style.coloredFill);
			assertTrue(style.outlineEnabled);
			assertTrue(style.coloredOutline);
		}
	}

	@Test
	void clearingTheNameBringsTheIconBackAndKeepsThePlayersHide() {
		runtime.display(ServerWaypoint.of("a", "Spawn", 0, 64, 0, 0xFF0000));
		runtime.display(ServerWaypoint.of("unnamed", "", 10, 64, 0, 0xFF0000));
		runtime.reconcile(manager, true);
		LabelComposition unnamed = serverWaypoint("unnamed").getLabelComposition();
		assertTrue(unnamed.icon.visible);
		assertFalse(serverWaypoint("a").getLabelComposition().icon.visible);

		serverWaypoint("a").setHidden(true);
		runtime.display(ServerWaypoint.of("a", "", 0, 64, 0, 0xFF0000));
		runtime.reconcile(manager, true);
		assertTrue(serverWaypoint("a").getLabelComposition().icon.visible);
		assertTrue(serverWaypoint("a").isHidden());
		assertEquals(ServerWaypointRuntime.FOLDER_ID, manager.getFolderIdForWaypoint(serverWaypoint("a").getId()));
	}

	@Test
	void theNameReplacesTheInitialInAnIconOnlyLayout() {
		Waypoint waypoint = new Waypoint("id", BlockPos.ZERO, "Spawn", 0xFF0000, null, true, Waypoint.Type.NORMAL);
		LabelComposition composition = new LabelComposition();
		composition.icon = new IconElement();
		composition.icon.offsetY = -5;
		composition.text = new TextElement();
		composition.text.visible = false;
		composition.layerOrder = new ArrayList<>(List.of("icon", "distance"));
		waypoint.setLabelComposition(composition);

		ServerWaypointRuntime.showName(waypoint);

		LabelComposition shown = waypoint.getLabelComposition();
		assertTrue(shown.text.visible);
		assertFalse(shown.icon.visible);
		assertEquals(-5, shown.text.offsetY);
		assertEquals(List.of("text", "distance"), shown.layerOrder);

		// A layout that already shows both keeps both.
		shown.icon.visible = true;
		ServerWaypointRuntime.showName(waypoint);
		assertTrue(waypoint.getLabelComposition().icon.visible);
	}

	private Waypoint serverWaypoint(String key) {
		Waypoint waypoint = manager.getById(ServerWaypointRuntime.idFor(key));
		assertNotNull(waypoint, key);
		return waypoint;
	}
}
