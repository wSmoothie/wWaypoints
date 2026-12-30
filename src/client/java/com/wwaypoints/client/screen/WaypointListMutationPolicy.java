package com.wwaypoints.client.screen;

import com.wwaypoints.client.ServerWaypointRuntime;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.sharing.PartyPersonalFolderService;
import com.wwaypoints.client.sharing.PartySyncService;
import com.wwaypoints.client.sharing.WaypointSharingService;

import java.util.List;
import java.util.function.Function;

/** One permission gate for list mutations, including every source and the destination. */
final class WaypointListMutationPolicy {
	static final String READ_ONLY_FOLDER_MESSAGE = "You don't have edit permissions in this folder.";
	static final String PARTY_HOST_ACCESS_MESSAGE = "A Patreon host or an online Patreon member is required to edit this Party Folder.";
	static final Decision ALLOWED = new Decision(true, null);

	private WaypointListMutationPolicy() { }

	static Decision canMutate(WaypointManager manager, List<Waypoint> selection, boolean editsFolderMetadata) {
		if (selection == null || selection.isEmpty()) return new Decision(false, "Nothing selected.");
		return firstDenied(selection, waypoint -> sourceReason(manager, waypoint, editsFolderMetadata), null, ignored -> null);
	}

	static Decision canMutateVisibility(WaypointManager manager, List<Waypoint> selection) {
		if (selection == null || selection.isEmpty()) return new Decision(false, "Nothing selected.");
		return firstDenied(selection,
			waypoint -> waypoint != null && (waypoint.getType() == Waypoint.Type.FOLDER
				|| ServerWaypointRuntime.get().isManaged(waypoint)) ? null : sourceReason(manager, waypoint, true),
			null,
			ignored -> null);
	}

	/** Like {@link #canMutate}, except server waypoints may be deleted unless the server prevents it. */
	static Decision canDelete(WaypointManager manager, List<Waypoint> selection) {
		if (selection == null || selection.isEmpty()) return new Decision(false, "Nothing selected.");
		ServerWaypointRuntime server = ServerWaypointRuntime.get();
		return firstDenied(selection,
			waypoint -> server.isManaged(waypoint) ? server.deletionDeniedReason(waypoint) : sourceReason(manager, waypoint, true),
			null, ignored -> null);
	}

	static Decision canCreateIn(Waypoint destination) {
		return destination == null ? ALLOWED : decision(destinationReason(destination));
	}

	static Decision canCreateInActiveScope(WaypointListScreen screen) {
		return canCreateIn(WaypointListNavigationActions.activeInsertionContainer(screen));
	}

	static Decision canCut(WaypointManager manager, List<Waypoint> selection) {
		Decision permission = canMutate(manager, selection, true);
		if (!permission.allowed()) return permission;
		WaypointSharingService sharing = WaypointSharingService.get();
		var party = PartySyncService.get().snapshot();
		for (Waypoint waypoint : selection) {
			var shared = waypoint != null && waypoint.getType() == Waypoint.Type.FOLDER
				? sharing.sharedFolderFor(waypoint) : null;
			if (shared != null) {
				return new Decision(false, shared.owned()
					? "Use Stop Sharing for an owned Shared Folder."
					: "Use Leave for a received Shared Folder.");
			}
			if (WaypointPartyFolderActions.isPartyFolder(waypoint, party)) {
				return new Decision(false, "Use " + (party.owned() ? "Disband" : "Leave") + " for a Party Folder.");
			}
		}
		return ALLOWED;
	}

	static Decision canMove(WaypointManager manager, List<Waypoint> selection, Waypoint destination, boolean partyRootReorder) {
		String partyRootId = partyRootReorder ? PartySyncService.get().snapshot().localFolderId() : null;
		return firstDenied(selection,
			waypoint -> partyRootId != null && partyRootId.equals(waypoint.getId()) ? null : sourceReason(manager, waypoint, true),
			destination, WaypointListMutationPolicy::destinationReason);
	}

	static Decision canMoveInto(WaypointManager manager, List<Waypoint> selection, Waypoint destination) {
		Decision permission = firstDenied(selection, waypoint -> sourceReason(manager, waypoint, true), destination,
			WaypointListMutationPolicy::destinationReason);
		if (!permission.allowed() || destination == null || destination.getType() != Waypoint.Type.FOLDER) return permission;
		for (Waypoint source : selection) {
			if (!manager.canAddMemberToFolder(destination, source)) return new Decision(false, "Not allowed.");
		}
		return ALLOWED;
	}

	static Decision firstDenied(
		List<Waypoint> selection,
		Function<Waypoint, String> sourceReason,
		Waypoint destination,
		Function<Waypoint, String> destinationReason
	) {
		if (selection != null) {
			for (Waypoint waypoint : selection) {
				String reason = waypoint == null ? "Not allowed." : sourceReason.apply(waypoint);
				if (reason != null) return new Decision(false, reason);
			}
		}
		return decision(destination == null ? null : destinationReason.apply(destination));
	}

	private static String sourceReason(WaypointManager manager, Waypoint waypoint, boolean editsFolderMetadata) {
		if (waypoint == null) return "Not allowed.";
		if (editsFolderMetadata && !PartyPersonalFolderService.canEditCurrentFolderMetadata(manager, waypoint)) {
			return PartyPersonalFolderService.READ_ONLY_MESSAGE;
		}
		return destinationReason(waypoint);
	}

	private static String destinationReason(Waypoint waypoint) {
		if (waypoint == null) return null;
		if (ServerWaypointRuntime.get().isManaged(waypoint)) return ServerWaypointRuntime.MANAGED_MESSAGE;
		WaypointSharingService sharing = WaypointSharingService.get();
		var shared = sharing.containingSharedFolderFor(waypoint);
		if (shared != null && !sharing.canEditFolder(shared)) return READ_ONLY_FOLDER_MESSAGE;
		PartySyncService party = PartySyncService.get();
		var info = party.snapshot();
		boolean inParty = info.present() && (waypoint.getId().equals(info.localFolderId())
			|| party.transientWaypointIds().contains(waypoint.getId()));
		if (inParty && !info.canEdit()) {
			return !info.ownerPaid() ? PARTY_HOST_ACCESS_MESSAGE : READ_ONLY_FOLDER_MESSAGE;
		}
		return null;
	}

	private static Decision decision(String reason) {
		return reason == null ? ALLOWED : new Decision(false, reason);
	}

	record Decision(boolean allowed, String reason) { }
}
