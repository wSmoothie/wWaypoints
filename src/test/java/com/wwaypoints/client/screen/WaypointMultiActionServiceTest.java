package com.wwaypoints.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wwaypoints.client.FolderData;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.sharing.WaypointSharingService;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class WaypointMultiActionServiceTest {
	@Test
	void connectActionUsesAreaLimit() {
		assertTrue(WaypointMultiActionService.availableActions(List.of(
			waypoint("first", 0, 0, 0),
			waypoint("second", 0, 0, 33)
		)).contains(MultiAction.CONNECT));

		assertFalse(WaypointMultiActionService.availableActions(List.of(
			waypoint("first", 0, 0, 0),
			waypoint("second", 31, 31, 31)
		)).contains(MultiAction.CONNECT));
	}

	@Test
	void selectedWaypointsFollowVisibleListOrderInsteadOfSetIterationOrder() {
		Waypoint first = waypoint("first", 0, 0, 0);
		Waypoint second = waypoint("second", 1, 0, 0);
		Waypoint third = waypoint("third", 2, 0, 0);
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(third, second, first), Map.of(), Map.of(), Map.of());

		List<Waypoint> selected = WaypointMultiActionService.selectedWaypoints(
			new HashSet<>(List.of("third", "first")),
			manager,
			List.of(entry(second), entry(first), entry(third))
		);

		assertEquals(List.of(first, third), selected);
	}

	@Test
	void sendUsesSelectAllWithoutRequiringAPrimaryWaypoint() {
		Waypoint first = waypoint("first", 0, 0, 0);
		Waypoint second = waypoint("second", 1, 0, 0);
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(first, second), Map.of(), Map.of(), Map.of());
		assertEquals(List.of(second, first), WaypointMultiActionService.sharingSelection(null,
			new HashSet<>(List.of("first", "second")), manager, List.of(entry(second), entry(first))));
	}

	@Test
	void sendUsesActualSelectedIdsInsteadOfAnUnrelatedPrimaryWaypoint() {
		Waypoint first = waypoint("first", 0, 0, 0);
		Waypoint second = waypoint("second", 1, 0, 0);
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(first, second), Map.of(), Map.of(), Map.of());
		assertEquals(List.of(second), WaypointMultiActionService.sharingSelection(first,
			new HashSet<>(List.of("second")), manager, List.of()));
		assertTrue(WaypointMultiActionService.sharingSelection(first,
			new HashSet<>(List.of("removed")), manager, List.of()).isEmpty());
	}

	@Test
	void deleteUsesTheOneFoundWaypointInsteadOfTheFolderSelectedBefore() {
		Waypoint folder = new Waypoint("folder", BlockPos.ZERO, "folder", 0xFFFFFF, "minecraft:stone", false, Waypoint.Type.FOLDER);
		Waypoint match = waypoint("match", 1, 0, 0);
		Waypoint sibling = waypoint("sibling", 2, 0, 0);
		FolderData members = new FolderData("folder");
		members.addMember("match");
		members.addMember("sibling");
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(folder, match, sibling), Map.of(), Map.of(), Map.of("folder", members));
		List<ListEntry> entries = List.of(new ListEntry(folder, null, "folder", 0, false, true), entry(match));
		HashSet<String> found = new HashSet<>(WaypointListSelectionController.selectAllIds(entries, true, java.util.Set.of("match")));

		assertEquals(List.of(match), WaypointListScreenActions.deleteTargets(folder, found, manager, entries));
		assertEquals(List.of(folder), WaypointListScreenActions.deleteTargets(folder, java.util.Set.of(), manager, entries));
		assertTrue(WaypointListScreenActions.deleteTargets(null, java.util.Set.of(), manager, entries).isEmpty());
	}

	@Test
	void deleteLabelFollowsTheFoundChildInsteadOfItsSharedFolder() {
		Waypoint folder = new Waypoint("folder", BlockPos.ZERO, "folder", 0xFFFFFF, "minecraft:stone", false, Waypoint.Type.FOLDER);
		Waypoint child = waypoint("child", 1, 0, 0);
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(folder, child), Map.of(), Map.of(), Map.of("folder", new FolderData("folder")));
		List<ListEntry> entries = List.of(new ListEntry(folder, null, "folder", 0, false, true), entry(child));
		HashSet<String> found = new HashSet<>(WaypointListSelectionController.selectAllIds(entries, true, java.util.Set.of("child")));

		for (boolean owned : new boolean[] {true, false}) {
			assertEquals("Delete", deleteLabel(WaypointListScreenActions.deleteTargets(folder, found, manager, entries), owned));
			assertEquals("Delete", deleteLabel(WaypointListScreenActions.deleteTargets(child, java.util.Set.of(), manager, entries), owned));
			assertEquals(owned ? "Stop Sharing" : "Leave",
				deleteLabel(WaypointListScreenActions.deleteTargets(folder, java.util.Set.of(), manager, entries), owned));
		}
	}

	/** The real lookup also finds the shared folder that contains a waypoint. */
	private static String deleteLabel(List<Waypoint> targets, boolean owned) {
		return WaypointPartyFolderActions.sharedActionLabel(WaypointPartyFolderActions.sharedFolderToEnd(
			targets, ignored -> new WaypointSharingService.SharedFolderInfo("remote", "folder", owned)));
	}

	@Test
	void ordinarySingleSelectionAndNoSelectionRetainTheirSendBehavior() {
		Waypoint first = waypoint("first", 0, 0, 0);
		WaypointManager manager = new WaypointManager();
		assertEquals(List.of(first), WaypointMultiActionService.sharingSelection(first, java.util.Set.of(), manager, List.of()));
		assertTrue(WaypointMultiActionService.sharingSelection(null, java.util.Set.of(), manager, List.of()).isEmpty());
	}

	@Test
	void sendLeavesOutTheServersOwnWaypoints() {
		Waypoint own = waypoint("own", 0, 0, 0);
		Waypoint server = waypoint("wwaypoints-server-shop", 1, 0, 0);
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(own, server), Map.of(), Map.of(), Map.of());
		assertEquals(List.of(own), WaypointMultiActionService.sendSelection(null,
			new HashSet<>(List.of("own", "wwaypoints-server-shop")), manager, List.of()));
		assertTrue(WaypointMultiActionService.sendSelection(server, java.util.Set.of(), manager, List.of()).isEmpty());
	}

	private static ListEntry entry(Waypoint waypoint) {
		return new ListEntry(waypoint, null, null, 0, false, false);
	}

	private static Waypoint waypoint(String id, int x, int y, int z) {
		return new Waypoint(id, new BlockPos(x, y, z), id, 0xFFFFFF, "minecraft:stone", false, Waypoint.Type.NORMAL);
	}
}
