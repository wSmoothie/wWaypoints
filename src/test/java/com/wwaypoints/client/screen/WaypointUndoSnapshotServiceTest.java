package com.wwaypoints.client.screen;

import com.wwaypoints.api.ServerWaypoint;
import com.wwaypoints.client.BlockModelShape;
import com.wwaypoints.client.ClumpData;
import com.wwaypoints.client.FolderData;
import com.wwaypoints.client.GroupData;
import com.wwaypoints.client.ServerWaypointRuntime;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.label.compose.LabelCompositions;
import com.wwaypoints.client.label.preset.LabelGlobals;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WaypointUndoSnapshotServiceTest {
	@Test
	void undoAndRedoOfAnUnrelatedRenamePreserveOverridesAndMembership() {
		WaypointManager manager = new WaypointManager();
		Waypoint folder = waypoint("folder", Waypoint.Type.FOLDER);
		folder.setFolderNavigationKeybind("key.keyboard.g");
		Waypoint group = waypoint("group", Waypoint.Type.GROUP);
		group.setGroupCollapseDistanceOverride(127.5f);
		Waypoint death = waypoint("death", Waypoint.Type.NORMAL);
		death.setDeathWaypoint(true);
		death.setDeleteOnArrivalOverride(false);
		Waypoint pending = waypoint("pending", Waypoint.Type.NORMAL);
		pending.setPendingBlockIconResolution(true);
		pending.setDynamicY(true);
		pending.setDynamicYOffset(-1.5);
		pending.setLabelComposition(LabelCompositions.defaultComposition());
		pending.setLabelGlobals(new LabelGlobals());
		Waypoint other = waypoint("other", Waypoint.Type.NORMAL);
		FolderData folderData = new FolderData("folder");
		folderData.addMember("group");
		GroupData groupData = new GroupData("group");
		groupData.addMember("pending");
		groupData.addMember("other");
		manager.replaceAll(List.of(folder, group, death, pending, other), Map.of(),
			Map.of("group", groupData), Map.of("folder", folderData));

		UndoState before = capture(manager);
		other.setName("Renamed");
		UndoState after = capture(manager);
		pending.getLabelComposition().groupOffsetX = 42;
		pending.getLabelGlobals().totalScale = 42;
		groupData.removeMember("pending");
		for (UndoState state : List.of(before, after)) {
			manager.replaceAll(state.waypoints, state.clumpsById, state.groupsById, state.foldersById);
			Waypoint restored = manager.getById("pending");
			assertAll(
				() -> assertEquals(state == before ? "other" : "Renamed", manager.getById("other").getName()),
				() -> assertEquals("key.keyboard.g", manager.getById("folder").getFolderNavigationKeybind()),
				() -> assertEquals(127.5f, manager.getById("group").getGroupCollapseDistanceOverride()),
				() -> assertEquals(Boolean.FALSE, manager.getById("death").getDeleteOnArrivalOverride()),
				() -> assertNull(restored.getDeleteOnArrivalOverride()),
				() -> assertTrue(restored.hasPendingBlockIconResolution()),
				() -> assertTrue(restored.isDynamicY()),
				() -> assertEquals(-1.5, restored.getDynamicYOffset()),
				() -> assertNotEquals(42, restored.getLabelComposition().groupOffsetX),
				() -> assertNotEquals(42, restored.getLabelGlobals().totalScale),
				() -> assertEquals("group", manager.getGroupIdForWaypoint("pending")),
				() -> assertEquals(List.of("folder"), manager.getFolderPathForWaypoint("pending"))
			);
		}
	}

	@Test
	void clipboardCopiesStillLeaveLocalBindingsAndArrivalPreferencesBehind() {
		Waypoint folder = waypoint("folder", Waypoint.Type.FOLDER);
		folder.setFolderNavigationKeybind("key.keyboard.v");
		Waypoint marker = waypoint("drop", Waypoint.Type.NORMAL);
		marker.setAutoSupplyDrop(true);
		marker.setDeleteOnArrivalOverride(true);
		marker.setPendingBlockIconResolution(true);
		assertFalse(WaypointDimensionCopyService.copyWaypointWithNewId(folder, "copy").hasFolderNavigationKeybind());
		Waypoint copy = WaypointDimensionCopyService.copyWaypointWithNewId(marker, "drop-copy");
		assertFalse(copy.hasDeleteOnArrivalOverride());
		assertFalse(copy.hasPendingBlockIconResolution());
		assertTrue(marker.hasPendingBlockIconResolution());
		assertEquals(Boolean.TRUE, marker.getDeleteOnArrivalOverride());
	}

	@Test
	void snapshotsShareOnlyImmutableBlockMembersAndDetachMutablePositionsAndBoxes() {
		WaypointManager manager = new WaypointManager();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(12, 34, 56);
		Waypoint clump = new Waypoint("c", pos, "House", 0, "", false, Waypoint.Type.CLUMP);
		ClumpData data = new ClumpData("c");
		ClumpData.Member plain = new ClumpData.Member(BlockPos.ZERO, "Floor", 123, "stone");
		data.putMember(plain);
		data.putMember(new ClumpData.Member(pos, "Door", 456, "wood"));
		BlockModelShape shape = new BlockModelShape();
		BlockModelShape.Box box = new BlockModelShape.Box();
		box.maxX = box.maxY = box.maxZ = 1;
		shape.boxes.add(box);
		clump.setBlockModelShape(shape);
		BlockPos top = new BlockPos(0, 4, 0);
		var roof = new ClumpData.Member(top, "Roof", 789, "stone", shape);
		data.putMember(roof);
		manager.replaceAll(List.of(clump), Map.of("c", data));

		UndoState undo = capture(manager);
		ClumpData saved = undo.clumpsById.get("c");
		roof.blockModelShape().boxes.clear();
		clump.getBlockModelShape().boxes.clear();
		data.clear();
		pos.set(99, 99, 99);

		assertEquals(new BlockPos(12, 34, 56), undo.waypoints.get(0).getPosition());
		assertEquals(1, undo.waypoints.get(0).getBlockModelShape().boxes.size());
		assertTrue(saved.contains(new BlockPos(12, 34, 56)));
		assertSame(plain, saved.getMembersByPos().get(BlockPos.ZERO));
		assertEquals(1, saved.getMembersByPos().get(top).blockModelShape().boxes.size());
		saved.setAllColor(1000);
		assertEquals(123, plain.color());
	}

	@Test
	void placementAndUndoKeepExactColorsAndOverrides() {
		Waypoint marker = waypoint("original", Waypoint.Type.NORMAL);
		marker.setColorHsv(278.125f, 0, 0.813f); // Grayscale RGB cannot recover the chosen hue.
		marker.setHidden(true);
		marker.setLocked(true);
		marker.setAutoPickWaypoint(true);
		marker.setDisplayMode(Waypoint.DisplayMode.LABEL_ONLY);
		marker.setLabelType(Waypoint.LabelType.STYLIST);
		marker.setIconLabelMode(Waypoint.IconLabelMode.FIRST_LETTER);
		marker.setSourcePresetId("custom");
		marker.setOutlineOpacityPercentOverride(32);
		marker.setFillOpacityPercentOverride(61);
		marker.setOutlineThicknessOverride(2.5f);
		marker.setIconScaleOverride(1.25f);
		marker.setShowDistanceOverride(false);
		marker.setRenderThroughWallsOverride(true);
		marker.setLabelFadeRangeOverride(3.5f, 23.75f);
		int color = marker.getColor();
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(marker), Map.of());
		Waypoint placement = WaypointDimensionCopyService.copyWaypointWithNewId(marker, "new");
		Waypoint undo = capture(manager).waypoints.get(0);
		marker.setColor(0xff0000);
		marker.clearLabelFadeRangeOverride();
		assertEquals("original", undo.getId());
		assertEquals("new", placement.getId());
		for (Waypoint copy : List.of(placement, undo)) {
			assertEquals(color, copy.getColor());
			assertEquals(278.125f, copy.getHueDeg());
			assertEquals(0f, copy.getSaturation());
			assertEquals(0.813f, copy.getValue());
			assertTrue(copy.isHidden());
			assertTrue(copy.isLocked());
			assertTrue(copy.isAutoPickWaypoint());
			assertEquals(Waypoint.DisplayMode.LABEL_ONLY, copy.getDisplayMode());
			assertEquals(Waypoint.LabelType.STYLIST, copy.getLabelType());
			assertEquals(Waypoint.IconLabelMode.FIRST_LETTER, copy.getIconLabelMode());
			assertEquals("custom", copy.getSourcePresetId());
			assertEquals(32, copy.getOutlineOpacityPercentOverride());
			assertEquals(61, copy.getFillOpacityPercentOverride());
			assertEquals(2.5f, copy.getOutlineThicknessOverride());
			assertEquals(1.25f, copy.getIconScaleOverride());
			assertEquals(Boolean.FALSE, copy.getShowDistanceOverride());
			assertEquals(Boolean.TRUE, copy.getRenderThroughWallsOverride());
			assertEquals(3.5f, copy.getLabelFadeStartBlocksOverride());
			assertEquals(23.75f, copy.getLabelFadeEndBlocksOverride());
		}
	}

	@Test
	void serverWaypointsStayOutOfSnapshotsAndLiveOnesSurviveAnUndo() {
		ServerWaypointRuntime server = new ServerWaypointRuntime(() -> "server");
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(waypoint("other", Waypoint.Type.NORMAL)), Map.of(), Map.of(), Map.of());
		server.display(ServerWaypoint.of("rally", "Rally", 1, 64, 1, 0xFF0000));
		server.display(ServerWaypoint.of("gone", "Gone", 2, 64, 2, 0xFF0000));
		server.reconcile(manager, true);

		UndoState before = capture(manager);
		assertEquals(List.of("other"), before.waypoints.stream().map(Waypoint::getId).toList());
		assertTrue(before.foldersById.isEmpty());

		manager.getById("other").setName("Renamed");
		server.display(ServerWaypoint.of("rally", "Rally moved", 9, 64, 9, 0xFF0000));
		server.remove("gone");
		server.reconcile(manager, true);
		assertTrue(WaypointListUndoController.hasCurrentExternalRevision(before));

		WaypointUndoSnapshotService.restore(manager, before);

		assertEquals("other", manager.getById("other").getName());
		List<Waypoint> markers = manager.getInternal().stream()
			.filter(waypoint -> server.isManaged(waypoint) && waypoint.getType() == Waypoint.Type.NORMAL).toList();
		assertEquals(List.of("Rally moved"), markers.stream().map(Waypoint::getName).toList());
		assertNotNull(manager.getFolderIdForWaypoint(markers.get(0).getId()));
	}

	private static UndoState capture(WaypointManager manager) {
		return WaypointUndoSnapshotService.capture(manager, "other", Set.of(), 0, 0, "");
	}

	private static Waypoint waypoint(String id, Waypoint.Type type) {
		return new Waypoint(id, BlockPos.ZERO, id, 0x336699, "minecraft:stone", false, type);
	}
}
