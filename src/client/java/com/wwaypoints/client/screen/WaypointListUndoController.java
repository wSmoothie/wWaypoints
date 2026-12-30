package com.wwaypoints.client.screen;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointDataRevision;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class WaypointListUndoController {
	private WaypointListUndoController() {
	}

	static void pushUndoState(WaypointListScreen screen) {
		pushUndoState(captureUndoState(screen));
	}

	static void pushUndoState(UndoState state) {
		if (!belongsToCurrentContext(state)) return;
		UndoHistory history = WaypointUndoHistoryStore.current();
		WaypointUndoStackModel.push(history.undoStack, history.redoStack, state, WaypointListScreen.UNDO_LIMIT);
	}

	/** Takes the snapshot before the action and keeps it only when the action produced a waypoint. */
	static Waypoint recordAction(Supplier<UndoState> capture, Supplier<Waypoint> action, Consumer<UndoState> push) {
		UndoState before = capture.get();
		Waypoint result = action.get();
		if (result != null) push.accept(before);
		return result;
	}

	static void pushUndoStateForEditIfNeeded(WaypointListScreen screen, String key) {
		WaypointUndoStackModel.EditCaptureState capture = WaypointUndoStackModel.updateEditCapture(screen.editUndoKey, screen.editUndoCaptured, key);
		screen.editUndoKey = capture.key();
		screen.editUndoCaptured = capture.captured();
		if (screen.editUndoCaptured && !WaypointUndoHistoryStore.current().undoStack.isEmpty()) {
			return;
		}
		pushUndoState(screen);
		screen.editUndoCaptured = true;
	}

	static void undo(WaypointListScreen screen) {
		// A delete still animating has no snapshot yet, so taking it back means not committing it.
		if (screen.pendingDeleteCommitAtMs > 0L) {
			WaypointListDeleteActions.cancelPendingDelete(screen);
			return;
		}
		moveThroughHistory(screen, false);
	}

	static void redo(WaypointListScreen screen) {
		moveThroughHistory(screen, true);
	}

	private static void moveThroughHistory(WaypointListScreen screen, boolean redo) {
		UndoHistory history = WaypointUndoHistoryStore.current();
		UndoState target = (redo ? history.redoStack : history.undoStack).peek();
		if (target == null) return;
		if (!hasCurrentExternalRevision(target)) {
			history.undoStack.clear();
			history.redoStack.clear();
			screen.showStatusToast("Undo history cleared because shared waypoints changed.");
			return;
		}
		UndoState current = captureUndoState(screen);
		UndoState state = redo
			? WaypointUndoStackModel.redoTarget(history.undoStack, history.redoStack, current, WaypointListScreen.UNDO_LIMIT)
			: WaypointUndoStackModel.undoTarget(history.undoStack, history.redoStack, current);
		restoreUndoState(screen, state);
		screen.editUndoCaptured = false;
	}

	static boolean hasCurrentExternalRevision(UndoState state) {
		return state != null && state.externalRevision == WaypointDataRevision.externalRevision();
	}

	static boolean belongsToCurrentContext(UndoState state) {
		return state != null && state.context.equals(WaypointUndoHistoryStore.currentContext())
			&& state.historyIdentity == WaypointUndoHistoryStore.current().identity;
	}

	static UndoState captureUndoState(WaypointListScreen screen) {
		String selectedId = screen.selected != null ? screen.selected.getId() : null;
		String search = screen.searchBox != null ? screen.searchBox.getValue() : "";
		return WaypointUndoSnapshotService.capture(
			WaypointsClient.waypointManager,
			selectedId,
			screen.multiSelectedIds,
			screen.listScroll,
			screen.detailsScroll,
			search
		);
	}

	static void restoreUndoState(WaypointListScreen screen, UndoState state) {
		if (!belongsToCurrentContext(state) || !hasCurrentExternalRevision(state)) return;
		screen.closeContextMenu();
		UiDropdown.closeAnyMenu();

		WaypointUndoSnapshotService.restore(WaypointsClient.waypointManager, state);
		WaypointsClient.saveWaypoints();

		screen.listScroll = state.listScroll;
		screen.detailsScroll = state.detailsScroll;
		if (screen.searchBox != null) {
			screen.searchBox.setValue(state.searchText != null ? state.searchText : "");
		}

		screen.applySearchFilter();
		screen.rebuildList();
		int contentHeight = screen.listEntries.isEmpty() ? 0 : (screen.listEntries.size() * screen.listSpacing - screen.listRowGap);
		screen.listScroll = screen.clampListScroll(screen.listScroll, contentHeight);

		screen.multiSelectedIds.clear();
		if (state.multiSelectedIds != null) {
			screen.multiSelectedIds.addAll(state.multiSelectedIds);
		}

		if (state.selectedId != null) {
			Waypoint wp = WaypointsClient.waypointManager.getById(state.selectedId);
			if (wp != null) {
				screen.selectWaypoint(wp);
			} else {
				screen.enterCreateMode(true);
			}
		} else {
			screen.enterCreateMode(true);
		}
		WaypointListSelectionController.reconcileVisibleSelection(screen);
		screen.updateActionButtons();
		screen.requestRefresh();
	}
}







