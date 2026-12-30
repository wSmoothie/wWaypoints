package com.wwaypoints.client.screen;

import com.wwaypoints.client.ClumpData;
import com.wwaypoints.client.FolderData;
import com.wwaypoints.client.GroupData;
import com.wwaypoints.client.ServerWaypointRuntime;
import com.wwaypoints.client.TransientWaypointFilter;
import com.wwaypoints.client.WaypointDataRevision;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;

final class WaypointUndoSnapshotService {
	private WaypointUndoSnapshotService() {
	}

	/** Server waypoints stay out: the server owns them and may change them between a snapshot and its undo. */
	static UndoState capture(
		WaypointManager manager,
		String selectedId,
		Set<String> multiSelectedIds,
		double listScroll,
		double detailsScroll,
		String searchText
	) {
		TransientWaypointFilter.Snapshot own = TransientWaypointFilter.filter(manager.getInternal(),
			manager.getClumpsByIdInternal(), manager.getGroupsByIdInternal(), manager.getFoldersByIdInternal(), serverIds(manager));
		List<Waypoint> waypoints = new ArrayList<>(own.waypoints().size());
		for (Waypoint wp : own.waypoints()) {
			if (wp != null) waypoints.add(new Waypoint(wp.getId(), wp));
		}

		Map<String, ClumpData> clumps = new HashMap<>();
		for (Map.Entry<String, ClumpData> e : own.clumps().entrySet()) {
			if (e.getKey() == null || e.getValue() == null) continue;
			clumps.put(e.getKey(), copyClumpData(e.getValue()));
		}

		Map<String, GroupData> groups = new HashMap<>();
		for (Map.Entry<String, GroupData> e : own.groups().entrySet()) {
			if (e.getKey() == null || e.getValue() == null) continue;
			groups.put(e.getKey(), copyGroupData(e.getValue()));
		}

		Map<String, FolderData> folders = new HashMap<>();
		for (Map.Entry<String, FolderData> e : own.folders().entrySet()) {
			if (e.getKey() == null || e.getValue() == null) continue;
			folders.put(e.getKey(), copyFolderData(e.getValue()));
		}

		return new UndoState(
			waypoints,
			clumps,
			groups,
			folders,
			WaypointDataRevision.externalRevision(),
			selectedId,
			new HashSet<>(multiSelectedIds),
			listScroll,
			detailsScroll,
			searchText
		);
	}

	/** Puts {@code state} back and leaves the server waypoints {@code manager} holds now as they are. */
	static void restore(WaypointManager manager, UndoState state) {
		List<Waypoint> waypoints = new ArrayList<>(state.waypoints);
		Map<String, FolderData> folders = new HashMap<>(state.foldersById);
		List<Waypoint> live = manager.getInternal();
		for (int i = 0; i < live.size(); i++) {
			Waypoint waypoint = live.get(i);
			if (waypoint == null || !ServerWaypointRuntime.isServerId(waypoint.getId())) continue;
			waypoints.add(Math.min(i, waypoints.size()), waypoint);
			FolderData folder = manager.getFolderData(waypoint.getId());
			if (folder != null) folders.put(waypoint.getId(), folder);
		}
		manager.replaceAll(waypoints, state.clumpsById, state.groupsById, folders);
	}

	private static Set<String> serverIds(WaypointManager manager) {
		Set<String> ids = new HashSet<>();
		for (Waypoint waypoint : manager.getInternal()) {
			if (waypoint != null && ServerWaypointRuntime.isServerId(waypoint.getId())) ids.add(waypoint.getId());
		}
		return ids;
	}

	private static ClumpData copyClumpData(ClumpData src) {
		ClumpData dst = new ClumpData(src.getId());
		dst.copyStorageBaselineFrom(src);
		dst.setOpen(src.isOpen());
		for (ClumpData.Member m : src.getMembersByPos().values()) {
			if (m == null || m.pos() == null) continue;
			// Plain members are immutable. Mutable positions and model boxes still need independent copies.
			BlockPos pos = m.pos().immutable();
			dst.putMember(pos == m.pos() && m.blockModelShape() == null
				? m : new ClumpData.Member(pos, m.name(), m.color(), m.iconId(), m.blockModelShape()));
		}
		return dst;
	}

	private static GroupData copyGroupData(GroupData src) {
		GroupData dst = new GroupData(src.getId());
		for (String id : src.getMemberIds()) {
			dst.addMember(id);
		}
		return dst;
	}

	private static FolderData copyFolderData(FolderData src) {
		FolderData dst = new FolderData(src.getId());
		for (String id : src.getMemberIds()) {
			dst.addMember(id);
		}
		return dst;
	}
}
