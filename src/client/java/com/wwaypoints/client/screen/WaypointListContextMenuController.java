package com.wwaypoints.client.screen;

import com.wwaypoints.client.Waypoint;
import com.wwaypoints.WaypointsClient;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

final class WaypointListContextMenuController {
	private WaypointListContextMenuController() {
	}

	static void open(WaypointListScreen screen, ListEntry entry, int mouseX, int mouseY) {
		List<Waypoint> selection = getContextSelection(screen, entry);
		screen.contextMenuActions.clear();
		boolean hasSelection = !selection.isEmpty();

		if (entry == null && !hasSelection) {
			if (WaypointListMutationPolicy.canCreateInActiveScope(screen).allowed()) {
				screen.contextMenuActions.add(new ContextAction("Create Waypoint", false, screen::createQuickWaypointFromContext));
				if (WaypointListCreateActions.canCreateFolder(screen)) {
					screen.contextMenuActions.add(new ContextAction("New Folder", false, screen::createFolderFromContext));
				}
			}
		}

		if (entry != null && entry.waypoint.getType() == Waypoint.Type.GROUP) {
			// Group rows are always expanded now.
			if (screen.canCreateTemplateFromGroup(entry.waypoint)) {
				screen.contextMenuActions.add(new ContextAction("Create template", false, () -> screen.createTemplateFromGroup(entry.waypoint)));
			}
		} else if (hasSelection) {
			Waypoint teleportTarget = WaypointListRules.getTeleportContextTarget(selection);
			if (teleportTarget != null && screen.canTeleportFromContextMenu()) {
				screen.contextMenuActions.add(new ContextAction("Teleport", false, () -> screen.teleportToWaypoint(teleportTarget)));
			}
			if (selection.size() == 1 && entry != null && entry.waypoint != null
				&& !WaypointsClient.waypointManager.isLockedIncludingContainers(entry.waypoint)) {
				String convertLabel = screen.conversionLabelForWaypoint(entry.waypoint);
				DimensionOption convertTarget = screen.conversionTargetForWaypoint(entry.waypoint);
				if (convertLabel != null && convertTarget != null) {
					screen.contextMenuActions.add(new ContextAction(convertLabel, false, () -> screen.copyWaypointToConvertedDimensionAndNavigate(entry.waypoint, convertTarget)));
				}
			}
		}

		if (hasSelection) {
			WaypointListMutationPolicy.Decision mutationPermission = WaypointListMutationPolicy.canMutate(
				WaypointsClient.waypointManager, selection, true);
			boolean canMutate = mutationPermission.allowed();
			boolean anyHideable = selection.stream().anyMatch(WaypointListRules::isHideableInList);
			boolean canHide = canMutate || WaypointListMutationPolicy.canMutateVisibility(
				WaypointsClient.waypointManager, selection).allowed();
			if (canHide && anyHideable) {
				boolean allHidden = selection.stream().filter(WaypointListRules::isHideableInList).allMatch(WaypointListRules::isHiddenInList);
				screen.contextMenuActions.add(new ContextAction(allHidden ? "Unhide" : "Hide", false, () -> screen.setHidden(selection, !allHidden)));
			}
			List<Waypoint> lockable = selection.stream().filter(WaypointListLockActions::lockable).toList();
			if (canMutate && !lockable.isEmpty()) {
				boolean allLocked = lockable.stream().allMatch(Waypoint::isLocked);
				screen.contextMenuActions.add(new ContextAction(allLocked ? "Unlock" : "Lock", false, () -> screen.toggleLockSelection(lockable)));
			}

			if (selection.stream().anyMatch(w -> !com.wwaypoints.client.ServerWaypointRuntime.isServerId(w.getId()))
				&& (selection.size() == 1 || selection.stream().noneMatch(SharedFolderVisuals::isSharedFolder))) {
				screen.contextMenuActions.add(new ContextAction("Send", false, screen::openSharing));
			}

			List<MultiAction> actions = canMutate ? WaypointMultiActionService.availableActions(selection) : List.of();
			for (MultiAction action : actions) {
				screen.contextMenuActions.add(new ContextAction(action.label, false, () -> screen.applyMultiAction(action, selection)));
			}

			boolean allClumps = selection.size() >= 2 && selection.stream().allMatch(w -> w != null && w.getType() == Waypoint.Type.CLUMP);
			if (canMutate && allClumps) {
				screen.contextMenuActions.add(new ContextAction("Combine clumps", false, () -> screen.combineSelectedClumps(selection)));
			}

			String groupId = WaypointMultiActionService.commonGroupId(selection, WaypointsClient.waypointManager);
			if (canMutate && groupId != null) {
				screen.contextMenuActions.add(new ContextAction("Remove from Group", false, WaypointListScreen.CONTEXT_ACTION_ORANGE, () -> screen.removeFromGroup(groupId, selection)));
			}
			String folderId = WaypointMultiActionService.commonFolderId(selection, WaypointsClient.waypointManager);
			if (canMutate && folderId != null) {
				if (!screen.isDeathsFolderId(folderId)) {
					screen.contextMenuActions.add(new ContextAction("Remove from Folder", false, WaypointListScreen.CONTEXT_ACTION_ORANGE, () -> screen.removeFromFolder(folderId, selection)));
				}
			}

			String deleteLabel = selection.size() > 1 ? "Delete Selected" : "Delete Waypoint";
			if (selection.size() == 1 && entry != null && entry.waypoint.getType() == Waypoint.Type.GROUP) {
				deleteLabel = "Delete Group";
			}
			if (selection.size() == 1 && entry != null && entry.waypoint.getType() == Waypoint.Type.FOLDER) {
				deleteLabel = "Delete Folder";
			}
			var party = com.wwaypoints.client.sharing.PartySyncService.get().snapshot();
			boolean lifecycleAction = selection.size() == 1 && WaypointPartyFolderActions.isPartyFolder(selection.get(0), party);
			if (lifecycleAction) {
				deleteLabel = WaypointPartyFolderActions.actionLabel(selection.get(0), party) + " Party";
			}
			if (selection.size() == 1) {
				var shared = WaypointPartyFolderActions.sharedFolderToEnd(
					selection, com.wwaypoints.client.sharing.WaypointSharingService.get()::sharedFolderFor);
				if (shared != null) {
					lifecycleAction = true;
					deleteLabel = shared.owned() ? WaypointPartyFolderActions.sharedActionLabel(shared) : "Leave Shared Folder";
				}
			}
			boolean canDelete = canMutate || WaypointListMutationPolicy.canDelete(WaypointsClient.waypointManager, selection).allowed();
			if (canDelete || lifecycleAction) {
				screen.contextMenuActions.add(new ContextAction(deleteLabel, true, () -> screen.deleteSelection(selection)));
			}
		}
		if (screen.contextMenuActions.isEmpty()) {
			return;
		}

		screen.contextMenuX = mouseX;
		screen.contextMenuY = mouseY;
		screen.contextMenuOpen = true;
	}

	static void close(WaypointListScreen screen) {
		screen.contextMenuOpen = false;
		screen.contextMenuActions.clear();
	}

	static boolean handleClick(WaypointListScreen screen, double mouseX, double mouseY) {
		return WaypointListContextMenu.handleClick(
			screen.contextMenuOpen,
			screen.contextMenuActions,
			screen.waypointListFont(),
			screen.contextMenuX,
			screen.contextMenuY,
			screen.windowLeft,
			screen.windowTop,
			screen.windowWidth,
			screen.windowHeight,
			screen.contextPad,
			screen.contextRowHeight,
			screen.contextHpad,
			mouseX,
			mouseY,
			() -> close(screen)
		);
	}

	static boolean isMouseOver(WaypointListScreen screen, double mouseX, double mouseY) {
		return WaypointListContextMenu.isMouseOver(
			screen.contextMenuOpen,
			screen.contextMenuActions,
			screen.waypointListFont(),
			screen.contextMenuX,
			screen.contextMenuY,
			screen.windowLeft,
			screen.windowTop,
			screen.windowWidth,
			screen.windowHeight,
			screen.contextPad,
			screen.contextRowHeight,
			screen.contextHpad,
			mouseX,
			mouseY
		);
	}

	static void render(WaypointListScreen screen, GuiGraphics guiGraphics, int mouseX, int mouseY) {
		WaypointListContextMenu.render(
			guiGraphics,
			screen.waypointListFont(),
			screen.contextMenuOpen,
			screen.contextMenuActions,
			screen.contextMenuX,
			screen.contextMenuY,
			screen.windowLeft,
			screen.windowTop,
			screen.windowWidth,
			screen.windowHeight,
			screen.contextPad,
			screen.contextRowHeight,
			screen.contextHpad,
			mouseX,
			mouseY
		);
	}

	private static List<Waypoint> getContextSelection(WaypointListScreen screen, ListEntry entry) {
		if (!screen.multiSelectedIds.isEmpty()) {
			return WaypointMultiActionService.selectedWaypoints(screen.multiSelectedIds, WaypointsClient.waypointManager, screen.listEntries);
		}
		if (entry != null) {
			return List.of(entry.waypoint);
		}
		if (screen.selected != null) {
			return List.of(screen.selected);
		}
		return List.of();
	}
}







