package com.wwaypoints.client.screen;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ModConfig;
import com.wwaypoints.client.ServerWaypointRuntime;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.compat.WidgetVisibility;
import com.wwaypoints.client.label.compose.IconElement;
import com.wwaypoints.client.sharing.WaypointSharingService;

import java.util.List;

final class WaypointDetailsActionUpdater {
	private WaypointDetailsActionUpdater() {
	}

	static void update(WaypointListScreen screen) {
		boolean hasSelection = screen.selected != null;
		EditCollection bulkCollection = screen.currentBulkEditCollection();
		boolean bulkEditing = bulkCollection != null;
		BulkEditProfile bulkProfile = screen.currentBulkEditProfile();
		boolean selectionLocked = bulkEditing
			? screen.currentBulkEditSelection().stream().anyMatch(screen::isWaypointLockedIncludingContainers)
			: (hasSelection && screen.isSelectedLockedIncludingContainers());
		boolean multiEditing = screen.multiSelectedIds.size() > 1;
		Waypoint.Type selectedType = hasSelection ? screen.selected.getType() : null;
		WaypointListDetailsStateController.applyCustomizeLayoutForSelectedType(screen, selectedType);
		Waypoint.LabelType labelType = screen.getCurrentEditLabelType();
		Waypoint.DisplayMode displayMode = screen.getCurrentEditDisplayMode();
		boolean labelEnabled = displayMode.includesLabel();
		boolean dynamicYLocked = WaypointListBlockLabelEditActions.isDynamicYLocked(screen);
		boolean blockEnabled = displayMode.includesBlock() && !dynamicYLocked;
		boolean groupSelected = bulkEditing ? bulkCollection == EditCollection.GROUPS : selectedType == Waypoint.Type.GROUP;
		boolean folderSelected = bulkEditing ? bulkCollection == EditCollection.FOLDERS : selectedType == Waypoint.Type.FOLDER;
		boolean supportsLabels = bulkEditing ? bulkProfile != null && bulkProfile.supportsLabels() : !folderSelected;
		boolean supportsBlocks = bulkEditing ? bulkProfile != null && bulkProfile.supportsBlocks() : (!groupSelected && !folderSelected);
		boolean showBlockSection = supportsBlocks;
		ModConfig cfg = WaypointsClient.getConfig();
		ModConfig.PerWaypointEditorCustomization qc = cfg != null ? cfg.perWaypointEditor : null;
		boolean showQuickLabelFadeRange = qc != null && Boolean.TRUE.equals(qc.quickLabelFadeRange);
		boolean anyEnabled = labelEnabled || blockEnabled;
		boolean validCoords = screen.hasValidCoordinates();
		List<Waypoint> shareSelection = WaypointMultiActionService.sendSelection(
			screen.selected, screen.multiSelectedIds, WaypointsClient.waypointManager, screen.listEntries);
		Waypoint shareTarget = shareSelection.size() == 1 ? shareSelection.get(0) : null;
		WaypointSharingService.SharedFolderInfo sharedFolder = WaypointPartyFolderActions.sharedFolderToEnd(
			shareSelection, WaypointSharingService.get()::sharedFolderFor);
		boolean selectedSharedFolder = shareTarget != null && shareTarget.getType() == Waypoint.Type.FOLDER
			&& SharedFolderVisuals.isSharedFolder(shareTarget);
		boolean shareableSelection = !shareSelection.isEmpty()
			&& shareSelection.stream().noneMatch(waypoint -> waypoint.getType() == Waypoint.Type.FOLDER
				&& SharedFolderVisuals.isSharedFolder(waypoint));
		WaypointDetailsActionLayout.Controls actionControls = WaypointListDetailsStateController.detailsActionControls(screen);
		WaypointDetailsActionLayout.State actionState = new WaypointDetailsActionLayout.State(
			hasSelection,
			bulkEditing,
			multiEditing,
			selectedType,
			selectionLocked,
			groupSelected || folderSelected,
			validCoords,
			anyEnabled,
			selectedSharedFolder,
			sharedFolder != null && sharedFolder.owned(),
			shareableSelection,
			screen.windowLeft,
			screen.windowTop,
			screen.windowWidth,
			screen.windowHeight,
			screen.detailsLeft,
			screen.detailsWidth
		);
		WaypointDetailsActionLayout.applyTopFieldsBeforeNameSync(actionControls, actionState);
		if (bulkEditing && !screen.nameField.isFocused()) {
			WaypointListDetailsStateController.syncBulkNameField(screen);
		} else if (!bulkEditing && screen.nameField != null && !screen.nameField.isFocused()) {
			screen.nameField.setSuggestion("");
		}
		WaypointDetailsActionLayout.applyTopFieldsAfterNameSync(actionControls, actionState);
		if (!bulkEditing && com.wwaypoints.client.sharing.PartyPersonalFolderService.isCurrentPartyPersonalFolder(
			WaypointsClient.waypointManager, screen.selected)) {
			screen.nameField.active = false;
		}
		WaypointSharingAttributionPresenter.applyNameLayout(screen);
		WaypointDetailsActionLayout.applyActionButtons(actionControls, actionState);
		// Server waypoints are always locked, but the server decides whether they may be deleted.
		if (!bulkEditing && hasSelection && ServerWaypointRuntime.get().isManaged(screen.selected)
			&& WidgetVisibility.get(actionControls.deleteButton())) {
			actionControls.deleteButton().active = ServerWaypointRuntime.get()
				.deletionDeniedReason(screen.selected) == null;
		}
		WaypointPartyFolderActions.updateButton(screen);

		if (multiEditing && !bulkEditing) {
			WaypointListDetailsStateController.hideDetailsForMultiSelection(screen);
			WaypointListDetailsStateController.snapshotDetailsDesiredVisibility(screen);
			WaypointListDetailsStateController.layoutDetailsScrollWidgets(screen);
			return;
		}

		Waypoint displayedStyleTarget = WaypointListStyleEditingController.singleDisplayedStyleTarget(screen);
		Waypoint customizeTarget = WaypointListStyleEditingController.singleEditableStyleTarget(screen);
		WaypointDetailsVisibilityApplier.Controls visibilityControls = WaypointListDetailsStateController.detailsVisibilityControls(screen);
		WaypointDetailsVisibilityApplier.updateSectionAndPresetControls(
			visibilityControls,
			new WaypointDetailsVisibilityApplier.SectionState(
				bulkEditing,
				hasSelection,
				showBlockSection,
				supportsLabels,
				labelEnabled,
				selectionLocked,
				displayedStyleTarget,
				WaypointListStyleEditingController::visibleLabelPresetChoices,
				() -> WaypointListStyleEditingController.currentSourcePreset(screen),
				() -> WaypointListStyleEditingController.representativeUsesLockedSpecialPreset(screen),
				() -> WaypointListStyleEditingController.currentBulkWaypointStyleStatus(screen)
			)
		);
		boolean createMode = !hasSelection && !bulkEditing;
		boolean showCustomizeControls = displayedStyleTarget != null || createMode;
		boolean canCustomize = customizeTarget != null || createMode;
		boolean hasIconLayer = showCustomizeControls && WaypointListStyleEditingController.hasVisibleCurrentStyleIconLayer(screen, displayedStyleTarget);
		boolean labelControlsEnabled = labelEnabled && !selectionLocked;
		boolean multipleIconTypes = WaypointListIconDropdownState.bulkHasMultipleIconTypes(screen);
		IconElement.Source source = WaypointListIconDropdownState.currentQuickIconSource(screen);
		WaypointDetailsVisibilityApplier.updateIconCustomizationControls(
			visibilityControls,
			new WaypointDetailsVisibilityApplier.IconState(
				bulkEditing,
				folderSelected,
				showCustomizeControls,
				canCustomize,
				hasIconLayer,
				labelControlsEnabled,
				multipleIconTypes,
				source,
				new WaypointDetailsVisibilityApplier.ColorState(
					hasSelection,
					bulkEditing,
					groupSelected,
					folderSelected,
					selectionLocked,
					screen::commonBulkFieldsEditorActive,
					() -> WaypointListDetailsStateController.closeColorPickerForLockedSelection(screen)
				),
				() -> WaypointListIconDropdownState.pinnedBlockIconValues(screen),
				() -> WaypointListIconDropdownState.currentBlockIconDropdownValue(screen),
				() -> WaypointListIconDropdownState.pinnedCustomIconValues(screen),
				() -> WaypointListIconDropdownState.currentCustomIconDropdownValue(screen)
			)
		);
		boolean clumpSelected = bulkEditing
			? screen.bulkSelectionAllType(Waypoint.Type.CLUMP)
			: screen.selected != null && screen.selected.getType() == Waypoint.Type.CLUMP;
		boolean sharedFolderSelected = !bulkEditing && SharedFolderVisuals.isSharedFolder(screen.selected);
		WaypointDetailsVisibilityApplier.updatePropertyAndQuickControls(
			visibilityControls,
			new WaypointDetailsVisibilityApplier.PropertyState(
				hasSelection,
				bulkEditing,
				groupSelected,
				supportsLabels,
				supportsBlocks,
				blockEnabled,
				labelEnabled,
				selectionLocked,
				folderSelected,
				sharedFolderSelected,
				labelType,
				showQuickLabelFadeRange,
				clumpSelected,
				dynamicYLocked
			)
		);
		WaypointListDetailsStateController.layoutPropertiesWidgets(screen);
		WaypointListDetailsStateController.snapshotDetailsDesiredVisibility(screen);
		WaypointListDetailsStateController.layoutDetailsScrollWidgets(screen);
		screen.updateBackButtonState();
	}
}







