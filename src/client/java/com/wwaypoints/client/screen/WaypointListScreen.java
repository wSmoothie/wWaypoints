package com.wwaypoints.client.screen;

import com.wwaypoints.client.compat.WidgetVisibility;

import com.wwaypoints.client.WaypointCreationStyle;
	import com.wwaypoints.client.GroupData;
	import com.wwaypoints.client.FolderData;
	import com.wwaypoints.client.ClumpData;
import com.wwaypoints.client.ColorUtil;
import com.wwaypoints.client.HsvPickerMath;
	import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointClipboard;
import com.wwaypoints.client.WaypointCoordinateClipboardParser;
import com.wwaypoints.client.WaypointColors;
import com.wwaypoints.client.WaypointMenuNavigation;
	import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.WaypointIcons;
import com.wwaypoints.client.WorldBlockIconService;
import com.wwaypoints.client.UiScale;
import com.wwaypoints.client.ModConfig;
import com.wwaypoints.client.label.compose.IconElement;
import com.wwaypoints.client.label.compose.LabelComposition;
import com.wwaypoints.client.label.preset.LabelGlobals;
import com.wwaypoints.client.label.preset.LabelPreset;
import com.wwaypoints.client.label.preset.LabelPresetStore;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import com.wwaypoints.WaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
public class WaypointListScreen extends WaypointListScreenState {
	private static final Logger LOGGER = LoggerFactory.getLogger("wWaypoints");
	static final String DEFAULT_ICON_ID = "minecraft:grass_block";
	static final String DEFAULT_BLOCK_ICON_ID = WaypointIcons.DEFAULT_BLOCK_ICON_ID;
	static final String DEFAULT_BLOCK_DROPDOWN_ID = "__wwaypoints_default_block__";
	static final String MULTIPLE_BLOCKS_DROPDOWN_ID = "__wwaypoints_multiple_blocks__";
	static final String MULTIPLE_CUSTOM_ICONS_DROPDOWN_ID = "__wwaypoints_multiple_custom_icons__";
	static final int LIST_ROW_HEIGHT = 22;
	static final int LIST_ROW_GAP = 4;
	static final int LIST_INNER_PADDING = 8;
	static final int LIST_SCROLL_PADDING = 36;
	static final int CONTEXT_ROW_HEIGHT = 18;
	static final int CONTEXT_PAD = 4;
	static final int CONTEXT_HPAD = 8;
	static final int GROUP_FOLD_BUTTON_W = 12;
	static final int FOLDER_FOLD_BUTTON_W = 16;
	static final int FOLDER_ICON_TEXT_GAP = 5;
	static final long SCALE_ANIM_DURATION_MS = 240L;
	static final Identifier LOCK_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/lock.png");
	static final Identifier COLLAPSE_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/collapse.png");
	static final Identifier EYEDROPPER_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/eyedropper.png");
	static final Identifier RESET_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/reset.png");
	static final Identifier OPEN_MENU_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/open_menu.png");
	static final Identifier LABEL_STYLIST_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/nav_label_stylist.png");
	static final Identifier FOLDER_OPEN_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/folder_open.png");
	private static final Identifier FOLDER_HALF_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/folder_half.png");
	private static final Identifier FOLDER_CLOSED_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/folder_closed.png");
	public WaypointListScreen() {
		this(null);
	}
	public WaypointListScreen(String initialSelectedId) {
		this(initialSelectedId, null);
	}

	public WaypointListScreen(String initialSelectedId, BlockPos initialCreatePos) {
		this(initialSelectedId, initialCreatePos, null);
	}

	public WaypointListScreen(String initialSelectedId, BlockPos initialCreatePos, WaypointCreatePreset initialCreatePreset) {
		this(initialSelectedId, initialCreatePos, initialCreatePreset, false);
	}

	WaypointListScreen(String initialSelectedId, BlockPos initialCreatePos, WaypointCreatePreset initialCreatePreset, boolean mapEditorOnly) {
		super(initialSelectedId, initialCreatePos, initialCreatePreset, mapEditorOnly);
		LOGGER.info("WaypointListScreen constructor called");
		try {
			if (WaypointsClient.waypointManager != null) {
				Minecraft mc = Minecraft.getInstance();
				WaypointsClient.waypointManager.applyWaypointMenuSortNow(mc != null && mc.player != null
					? mc.player.blockPosition()
					: null);
			}
		} catch (Throwable ignored) {
		}
	}
	public static WaypointListScreen mapCreateEditor(BlockPos position) { return new WaypointListScreen(null, position, null, true); }
	public static WaypointListScreen mapEditEditor(String waypointId) { return new WaypointListScreen(waypointId, null, null, true); }

	static float computeMenuScreenScale(Minecraft mc, ModConfig cfg, int actualW, int actualH) {
		return UiMenuFrameLayout.scale(mc, cfg, actualW, actualH);
	}

	@Override
	protected void init() {
		LOGGER.info("WaypointListScreen.init called - width: {}, height: {}", this.width, this.height);
		WaypointListInitControlsCoordinator.initScreen(this);
	}

	void finishInitLayoutAndRestoreSelection(
		int panelPadding,
		int btnH,
		int footerActionY,
		boolean prevInitialized,
		String prevSelectedId,
		String prevName,
		String prevX,
		String prevY,
		String prevZ,
		float prevHue,
		float prevSat,
		float prevVal
	) {
		WaypointListDetailsStateController.layoutPropertiesWidgets(this);
		WaypointListDetailsStateController.snapshotDetailsDesiredVisibility(this);
		WaypointListDetailsStateController.layoutDetailsScrollWidgets(this);
		WaypointListInitControlsCoordinator.initFooterActionButtons(this, panelPadding, btnH, footerActionY);
		applySearchFilter();
		rebuildList();
		WaypointListInitControlsCoordinator.restoreSelectionStateAfterInit(this, prevInitialized, prevSelectedId, prevName, prevX, prevY, prevZ, prevHue, prevSat, prevVal);
	}

	void onNameFieldChanged(String value) {
		WaypointListFieldChangeController.onNameFieldChanged(this, value);
	}

	@Override
	public void tick() {
		super.tick();
		WaypointListTickController.tick(this, System.currentTimeMillis());
	}

	@Override
	public void removed() {
		WaypointListTickController.flushPendingEdits(this);
		super.removed();
	}

	public void onExternalNavigationChanged() {
		onNavigationChanged();
	}

	public void requestRefresh() {
		refreshRequested = true;
	}

	int sc(int v) {
		return WaypointListViewportModel.sc(v);
	}

	//? if (>=1.20.2 && <26) || ornithe {
	@Override
	public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		// WaypointListScreenRenderer already draws the configured dim surface.
	}
	//?}

	int scCeil(int v) {
		return WaypointListViewportModel.scCeil(v);
	}

	void applySearchFilter() {
		WaypointListSearchListModel.applySearchFilter(this);
	}

	ModConfig.WaypointMenuSortOrder currentSortOrder() {
		return WaypointListRules.currentSortOrder(WaypointsClient.getConfig());
	}

	void warnSortOverrideIfNeeded() {
		if (dragSortWarningShown || isCustomSortOrder()) {
			return;
		}
		showStatusToast(WaypointListSearchListModel.sortOverrideWarningMessage(currentSortOrder()));
		dragSortWarningShown = true;
	}

	// Group view always shows the group's members in the list.
	int rowTopForIndex(int index) {
		ensureLayoutCache();
		return WaypointListViewportModel.rowTopForIndex(index, layoutRowTops, listTop, listScroll, listSpacing);
	}

	void clearMultiSelection() {
		WaypointListSelectionController.clearMultiSelection(this);
	}

	void applyMultiAction(MultiAction action, List<Waypoint> selection) {
		Waypoint result = WaypointListUndoController.recordAction(this::captureUndoState, () -> WaypointMultiActionService.applyAction(
			action, selection, WaypointsClient.waypointManager, WaypointsClient.getConfig(),
			this::applyCreationPreset, this::showStatusToast
		), this::pushUndoState);
		if (result == null) {
			return;
		}
		WaypointsClient.saveWaypoints();
		applySearchFilter();
		clearMultiSelection();
		selectWaypoint(result);
	}

	void combineSelectedClumps(List<Waypoint> selection) {
		if (selection == null || selection.size() < 2) {
			return;
		}
		Waypoint result = WaypointListUndoController.recordAction(this::captureUndoState, () -> WaypointMultiActionService.combineClumps(
			selection, WaypointsClient.waypointManager, this::showStatusToast), this::pushUndoState);
		if (result == null) {
			return;
		}
		WaypointsClient.saveWaypoints();
		applySearchFilter();
		clearMultiSelection();
		selectWaypoint(result);
	}
	void deleteSelection(List<Waypoint> selection) {
		WaypointListDeleteActions.deleteSelection(this, () -> this.minecraft, selection);
	}

	void selectAllInScope() {
		WaypointListSelectionController.selectAllInScope(this);
	}
	boolean copySelectionToClipboard() {
		return WaypointListClipboardDimensionActions.copySelectionToClipboard(this);
	}
	boolean cutSelectionToClipboard() {
		return WaypointListClipboardDimensionActions.cutSelectionToClipboard(this);
	}
	void copySelectedCoordsToClipboard() {
		WaypointListClipboardDimensionActions.copySelectedCoordsToClipboard(this);
	}
	boolean tryPasteCoordsIntoCreateDraftFromClipboard() {
		return WaypointListClipboardDimensionActions.tryPasteCoordsIntoCreateDraftFromClipboard(this);
	}
	boolean tryPasteCoordsIntoSelectedNormalFromClipboard() {
		return WaypointListClipboardDimensionActions.tryPasteCoordsIntoSelectedNormalFromClipboard(this);
	}

	boolean tryPasteImportFromClipboard() {
		return WaypointListClipboardDimensionActions.tryPasteImportFromClipboard(this);
	}

	DimensionOption conversionTargetForWaypoint(Waypoint waypoint) {
		return WaypointListClipboardDimensionActions.conversionTargetForWaypoint(this, waypoint);
	}

	String conversionLabelForWaypoint(Waypoint waypoint) {
		return WaypointListClipboardDimensionActions.conversionLabelForWaypoint(this, waypoint);
	}

	void copyWaypointToConvertedDimensionAndNavigate(Waypoint waypoint, DimensionOption targetDimension) {
		WaypointListClipboardDimensionActions.copyWaypointToConvertedDimensionAndNavigate(this, waypoint, targetDimension);
	}

	boolean isDragOverDimensionButton(double mx, double my) {
		return dimensionButton != null && WidgetVisibility.get(dimensionButton) && dimensionButton.active
			&& mx >= dimensionButton.getX() && mx < dimensionButton.getX() + dimensionButton.getWidth()
			&& my >= dimensionButton.getY() && my < dimensionButton.getY() + dimensionButton.getHeight();
	}

	boolean isDragEligibleForDimensionDrop() {
		return draggingActive
			&& dragSelectionIds.size() <= 1
			&& draggingEntry != null
			&& draggingEntry.waypoint != null
			&& draggingEntry.waypoint.getType() == Waypoint.Type.NORMAL
			&& WaypointDimensionCopyService.dragDropConvertTarget(menuDimension) != null;
	}

	void clearTextInputFocus() {
		WaypointListTextInputFocus.clear(nameField, xField, yField, zField, searchBox);
		setFocused(null);
		editUndoCaptured = false;
		editUndoKey = null;
	}

	boolean isAnyTextInputFocused() {
		return WaypointListTextInputFocus.anyFocused(nameField, xField, yField, zField, searchBox);
	}

	void pushUndoState() {
		WaypointListUndoController.pushUndoState(this);
	}

	void pushUndoState(UndoState state) {
		WaypointListUndoController.pushUndoState(state);
	}

	void pushUndoStateForEditIfNeeded(String key) {
		WaypointListUndoController.pushUndoStateForEditIfNeeded(this, key);
	}

	void undo() {
		WaypointListUndoController.undo(this);
	}

	void redo() {
		WaypointListUndoController.redo(this);
	}

	UndoState captureUndoState() {
		return WaypointListUndoController.captureUndoState(this);
	}

	void toggleLockSelection(List<Waypoint> selection) {
		WaypointListLockActions.toggle(selection, WaypointsClient.waypointManager, this::showStatusToast,
			this::pushUndoState, this::rebuildList, this::updateActionButtons);
	}

	void removeFromGroup(String groupId, List<Waypoint> selection) {
		WaypointListContainerActions.removeFromGroup(
			groupId,
			selection,
			WaypointsClient.waypointManager,
			this::showStatusToast,
			this::pushUndoState,
			this::applySearchFilter,
			this::clearMultiSelection,
			this::rebuildList,
			this::updateActionButtons
		);
	}

	void removeFromFolder(String folderId, List<Waypoint> selection) {
		WaypointListContainerActions.removeFromFolder(
			folderId,
			selection,
			WaypointsClient.waypointManager,
			this::isDeathsFolderId,
			this::showStatusToast,
			this::pushUndoState,
			this::applySearchFilter,
			this::clearMultiSelection,
			this::rebuildList,
			this::updateActionButtons
		);
	}

	void createFolderFromContext() {
		createFolder("New Folder");
	}

	void createSharedFolderFromContext() {
		WaypointListCreateActions.createEmptySharedFolder(this);
	}

	void createGroupFromContext() {
		WaypointListCreateActions.createEmptyGroup(this);
	}

	private void createFolder(String name) {
		String parentFolderId = nav() != null && nav().activeType() == WaypointMenuNavigation.ScopeType.FOLDER
			? nav().activeId() : null;
		Waypoint parent = parentFolderId != null ? WaypointsClient.waypointManager.getById(parentFolderId) : null;
		if (WaypointsClient.isSystemDeathsFolder(parent) || WaypointsClient.isSystemHopliteFolder(parent)) {
			showStatusToast("System folders cannot contain subfolders.");
			return;
		}
		WaypointListCreateActions.createFolderFromContext(
			WaypointsClient.waypointManager,
			name,
			parentFolderId,
			this::showStatusToast,
			this::pushUndoState,
			this::applySearchFilter,
			this::rebuildList,
			folder -> {
				selectWaypoint(folder);
			}
		);
	}

	void openCreateMenu() {
		ScreenPopupHost.open(this, new WaypointCreateMenuScreen(this));
	}

	void openInvitationInbox() {
		if (menuDimension != null) ScreenPopupHost.open(this, new SharingInvitationInboxScreen(this, menuDimension.dimensionId));
	}

	void createQuickWaypointFromContext() {
		WaypointListCreateActions.createQuickWaypointFromContext(this, this.minecraft);
	}

	boolean isDeathsFolderId(String folderId) {
		return WaypointMultiActionService.isDeathsFolderId(folderId, WaypointsClient.waypointManager);
	}

	boolean isHopliteFolderId(String folderId) {
		return WaypointMultiActionService.isHopliteFolderId(folderId, WaypointsClient.waypointManager);
	}

	boolean isAllowedHopliteFolderMember(Waypoint waypoint) {
		return com.wwaypoints.client.SystemFolderService.isHopliteFolderMemberAllowed(
			waypoint,
			candidate -> candidate.isAutoSupplyDrop() || candidate.isAutoPickWaypoint() || WaypointsClient.isAutoPickWaypoint(candidate)
		);
	}

	boolean isHopliteWaypoint(Waypoint waypoint) {
		return waypoint != null && (waypoint.isAutoSupplyDrop() || waypoint.isAutoPickWaypoint() || WaypointsClient.isAutoPickWaypoint(waypoint));
	}

	ListEntry entryAt(double mouseX, double mouseY) {
		if (!isMouseOverList(mouseX, mouseY)) {
			return null;
		}
		ensureLayoutCache();
		if (layoutRowTops == null) {
			return null;
		}
		if (listLayout.uniform()) {
			return WaypointListHitGeometry.uniformEntryAt(mouseY, listEntries, layoutRowTops,
				listTop, listHeight, listSpacing, listRowHeight);
		}
		return WaypointListHitGeometry.entryAt(mouseY, listEntries, layoutRowTops, layoutRowClipTops,
			layoutRowClipBottoms, layoutRowReveal, listTop, listHeight, listRowHeight);
	}

	ResolvedDropTarget computeDropTarget(double mouseX, double mouseY, boolean multiDragging) {
		return WaypointListDropController.computeDropTarget(this, mouseX, mouseY, multiDragging);
	}

	void clearDragSelection() {
		WaypointListDragCollapseController.clearDragSelection(this);
	}

	void beginDragCollapseForSelection() {
		WaypointListDragCollapseController.beginDragCollapseForSelection(this);
	}

	void restoreDragCollapsedContainers() {
		WaypointListDragCollapseController.restoreDragCollapsedContainers(this);
	}

	void captureDragSelection() {
		WaypointListDragCollapseController.captureDragSelection(this);
	}

	DropTarget resolveEmptySpaceDropTargetForDrag() {
		return WaypointListDragCollapseController.resolveEmptySpaceDropTargetForDrag(this);
	}

	boolean isMouseOverList(double mouseX, double mouseY) {
		return WaypointListHitGeometry.listContains(mouseX, mouseY, listLeft, listTop, listWidth, listHeight);
	}

	boolean isDragStartAllowed(ListEntry entry, double mouseX) {
		return entry != null
			&& !WaypointListDragRules.isFixedDeathsFolder(entry, this::isDeathsFolderId)
			&& WaypointListRules.isDragStartAllowed(mouseX, listLeft, listWidth);
	}

	double clampListScroll(double value, int contentHeight) {
		return WaypointListViewportModel.clampListScroll(value, contentHeight, listHeight, listScrollPadding);
	}

	boolean isDragOutOfContainer(double mouseX, int indent, boolean inContainer) {
		return WaypointListDropController.isDragOutOfContainer(this, mouseX, indent, inContainer);
	}

	List<ListEntry> getMultiDragEntriesInListOrder() {
		return WaypointDragSelectionModel.entriesInListOrder(dragSelectionOrderedIds, multiSelectedIds, listEntries);
	}

	boolean handleDropMulti(ListEntry dragged, ListEntry target, boolean dropAfter, double mouseX, double mouseY, boolean allowMoveInto) {
		return WaypointListMultiDropActions.handleDropMulti(this, dragged, target, dropAfter, mouseX, mouseY, allowMoveInto);
	}

	boolean moveDragSelectionToRootFromContainer() {
		return WaypointListDragMoveOutActions.moveDragSelectionToRootFromContainer(this);
	}

	void rebuildList() {
		listLayout.invalidate();
		listEntries.clear();
		listEntries.addAll(WaypointListSearchListModel.buildListEntries(this));
		int content = listEntries.isEmpty() ? 0 : (listEntries.size() * listSpacing - listRowGap);
		listScroll = clampListScroll(listScroll, content);
		liveRefreshHash = WaypointListLiveHash.compute(WaypointsClient.waypointManager);
	}

	void enterCreateMode(boolean fillFromPlayer) {
		WaypointListCreateActions.enterCreateMode(this, fillFromPlayer);
	}

	void enterCreateModeAt(BlockPos pos) {
		WaypointListCreateActions.enterCreateModeAt(this, pos);
	}

	void enterCreateModeFromPreset(WaypointCreatePreset preset) {
		WaypointListCreateActions.enterCreateModeFromPreset(this, preset);
	}

	void clearCreateCoordHints() {
		WaypointListCreateActions.clearCreateCoordHints(this);
	}

	void applyCreateCoordHints(BlockPos pos) {
		WaypointListCreateActions.applyCreateCoordHints(this, pos);
	}

	void primaryAction() {
		WaypointListCreateActions.primaryAction(this);
	}

	void selectWaypoint(Waypoint waypoint) {
		WaypointListSelectionDetailsController.selectWaypoint(this, waypoint);
	}

	Waypoint.LabelType getCurrentEditLabelType() {
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			return anchor.getLabelType();
		}
		WaypointCreationStyle d = createDraftStyle();
		return d != null ? WaypointListRules.normalizeLabelType(d.labelType) : Waypoint.LabelType.INITIAL;
	}

	Waypoint.DisplayMode getCurrentEditDisplayMode() {
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			return WaypointListRules.normalizeDisplayMode(anchor.getDisplayMode());
		}
		WaypointCreationStyle d = createDraftStyle();
		return WaypointListRules.normalizeDisplayMode(d != null ? d.displayMode : null);
	}

	BlockPos currentDraftOrPlayerPosition() {
		BlockPos pos = readPosFromFields();
		if (pos == null && this.minecraft != null && this.minecraft.player != null) {
			pos = WaypointsClient.standingWaypointPos(this.minecraft.player);
		}
		return pos;
	}

	@Override
	public void onPresetLibraryClosed() {
		LabelPresetStore.ensureLoaded();
	}

	@Override
	public void openPresetForEditing(String presetId) {
		WaypointListStyleEditingController.openPresetForEditing(this, presetId);
	}

	boolean isCurrentLockEnabled() {
		List<Waypoint> bulkSelection = currentBulkEditSelection();
		if (!bulkSelection.isEmpty() && currentBulkEditCollection() != null) {
			return WaypointListLockActions.anyDirectlyLocked(bulkSelection);
		}
		return selected != null && selected.isLocked();
	}

	boolean isCurrentWaypointVisible() {
		return WaypointListVisibilityActions.isCurrentVisible(currentBulkEditSelection(), currentBulkEditCollection(), selected);
	}

	void toggleCurrentWaypointVisible() {
		List<Waypoint> bulkSelection = currentBulkEditSelection();
		if (!bulkSelection.isEmpty() && currentBulkEditCollection() != null) {
			boolean nextVisible = !isCurrentWaypointVisible();
			setHidden(bulkSelection, !nextVisible);
			return;
		}
		if (selected != null) {
			setHidden(List.of(selected), isCurrentWaypointVisible());
		}
	}

	void toggleCurrentLock() {
		List<Waypoint> bulkSelection = currentBulkEditSelection();
		if (!bulkSelection.isEmpty() && currentBulkEditCollection() != null) {
			toggleLockSelection(bulkSelection);
			return;
		}
		if (selected != null) {
			toggleLockSelection(List.of(selected));
		}
	}

	void applyHexColorIfValid(String raw) {
		WaypointListColorPickerController.applyHexColorIfValid(this, raw);
	}

	boolean isSelectedLockedIncludingContainers() {
		return isWaypointLockedIncludingContainers(selected);
	}

	Component lockedEditTooltip() {
		if (com.wwaypoints.client.ServerWaypointRuntime.get().isManaged(selected)) {
			return Component.literal(com.wwaypoints.client.ServerWaypointRuntime.MANAGED_MESSAGE);
		}
		if (!com.wwaypoints.client.sharing.PartyPersonalFolderService.canEditCurrentFolderMetadata(
			WaypointsClient.waypointManager, selected)) {
			return Component.literal(com.wwaypoints.client.sharing.PartyPersonalFolderService.READ_ONLY_MESSAGE);
		}
		var shared = com.wwaypoints.client.sharing.WaypointSharingService.get().containingSharedFolderFor(selected);
		if (shared != null && !com.wwaypoints.client.sharing.WaypointSharingService.get().canEditFolder(shared)) {
			return Component.literal("Viewer access is read-only.");
		}
		var party = com.wwaypoints.client.sharing.PartySyncService.get();
		var partyInfo = party.snapshot();
		if (selected != null && partyInfo.present() && !partyInfo.canEdit()
			&& party.transientWaypointIds().contains(selected.getId())) {
			return Component.literal(partyInfo.ownerPaid()
				? "Viewer access is read-only." : WaypointListDragRules.PARTY_HOST_ACCESS_MESSAGE);
		}
		Waypoint owner = selected != null ? WaypointsClient.waypointManager.lockedContainerFor(selected) : null;
		if (owner == null) {
			return Component.literal("Unlock waypoint to edit.");
		}
		String type = switch (owner.getType()) {
			case FOLDER -> "Folder";
			case GROUP -> "Group";
			default -> "Waypoint";
		};
		return Component.literal(type + " is locked.");
	}

	boolean hasValidCoordinates() {
		return WaypointListCoordinateFields.hasValidCoordinates(xField, yField, zField, selected == null && createHintsActive, createHintX, createHintY, createHintZ);
	}

	BlockPos readPosFromFields() {
		BlockPos standing = this.minecraft != null && this.minecraft.player != null
			? WaypointsClient.standingWaypointPos(this.minecraft.player) : null;
		return WaypointListCoordinateFields.readPos(xField, yField, zField, selected == null && createHintsActive, createHintX, createHintY, createHintZ,
			WaypointListCoordinateFields.dynamicYFallback(selected, createHintsActive, standing));
	}

	void updateActionButtons() {
		WaypointFolderKeybindCaptureController.cancelIfTargetChanged(this);
		WaypointDetailsActionUpdater.update(this);
	}

	void onCoordsChanged() {
		WaypointListFieldChangeController.onCoordsChanged(this);
		WaypointListCoordinateDraft.noteEdited(this);
	}

	void markDirty() {
		WaypointListTickController.markDirty(this);
	}

	String iconIdForWorldBlock(BlockPos pos) {
		return WorldBlockIconService.iconIdForWorldBlock(pos);
	}

	String iconIdForWorldBlockIgnoringAir(BlockPos pos) {
		return WorldBlockIconService.iconIdForWorldBlockIgnoringAir(pos);
	}

	void createWaypoint() {
		WaypointListCreateActions.createWaypoint(this);
	}

	void closeAfterCreate() {
		closeScreen();
	}

	@Override
	public void onClose() {
		closeScreen();
	}

	void closeScreen() {
		WaypointListTickController.flushPendingEdits(this);
		if (mapEditorOnly) {
			WaypointListDeleteActions.flushPendingDeleteAnimation(this);
			if (client() != null) {
				WaypointsClient.onWaypointMenuClosed(client());
			}
			if (ScreenPopupHost.closeCurrent()) return;
		}
		WaypointListScreenActions.closeScreen(this);
	}

	void deleteSelected() {
		WaypointListScreenActions.deleteSelected(this);
	}

	void openSharing() {
		List<Waypoint> shareSelection = WaypointMultiActionService.sendSelection(
			selected, multiSelectedIds, WaypointsClient.waypointManager, listEntries);
		if (shareSelection.size() == 1 && WaypointSharedFolderEditor.openPeople(this, shareSelection.get(0))) return;
		boolean managingSharedFolder = shareSelection.size() == 1
			&& com.wwaypoints.client.sharing.WaypointSharingService.get().sharedFolderFor(shareSelection.get(0)) != null;
		if (shareSelection.isEmpty() || (!managingSharedFolder && shareSelection.stream().anyMatch(waypoint ->
			waypoint.getType() == Waypoint.Type.FOLDER && SharedFolderVisuals.isSharedFolder(waypoint)))) return;
		ScreenPopupHost.open(this, new WaypointShareScreen(this, shareSelection));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (WaypointListScaleAnimation.inputBlocked(this)) {
			return true;
		}
		return WaypointListMouseClickHandler.mouseClicked(this, event, doubleClick, super::mouseClicked);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (WaypointListScaleAnimation.inputBlocked(this)) {
			return true;
		}
		return WaypointListMouseDragHandler.mouseDragged(this, event, deltaX, deltaY, super::mouseDragged);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (WaypointListScaleAnimation.inputBlocked(this)) {
			return true;
		}
		return WaypointListMouseDragHandler.mouseReleased(this, event, super::mouseReleased);
	}

	boolean finishDetailsDrag(MouseButtonEvent event) {
		return WaypointListScreenActions.finishDetailsDrag(this, event);
	}

	boolean finishListDrag(MouseButtonEvent event) {
		return WaypointListDropController.finishListDrag(this, event);
	}

	@Override
	public boolean mouseScrolled(
		double mouseX,
		double mouseY,
		//? if >=1.20.2
		double deltaX,
		double deltaY
	) {
		//? if <1.20.2
		//double deltaX = 0.0;
		//? if >=1.20.2 {
		return WaypointListScrollHandler.mouseScrolled(this, mouseX, mouseY, deltaX, deltaY, super::mouseScrolled);
		//?} else {
		/*return WaypointListScrollHandler.mouseScrolled(this, mouseX, mouseY, deltaX, deltaY,
			(x, y, dx, dy) -> super.mouseScrolled(x, y, dy));
		*///?}
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		return WaypointListKeyHandler.keyPressed(this, this.minecraft, event, super::keyPressed);
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
		if (WaypointFolderKeybindCaptureController.handleChar(this)) return true;
		if (event != null && event.codepoint() == ' ' && WaypointListCoordinateFields.focusNextCoordinateField(this)) return true;
		if (event != null && event.codepoint() == '~' && WaypointListCoordinateFields.setFocusedYFieldDynamic(this)) return true;
		if (event != null
			&& WaypointListCoordinateFields.focusedCoordinateFieldExists(this)
			&& !WaypointListCoordinateFields.isAllowedFocusedCoordinateFieldCharacter(this, event.codepoint())) {
			return true;
		}
		return super.charTyped(event);
	}

	@Override
	public boolean keyReleased(net.minecraft.client.input.KeyEvent event) {
		if (WaypointFolderKeybindCaptureController.active(this)) {
			return true;
		}
		if (event != null) {
			int key = event.key();
			if (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL) {
				undoRedoHeld = false;
			}
		}
		return super.keyReleased(event);
	}

	boolean isCreateDraftInProgress() {
		return WaypointListCreateActions.isCreateDraftInProgress(this);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		WaypointListScreenRenderer.render(this, guiGraphics, mouseX, mouseY, delta, (g, mx, my, d) -> super.render(g, mx, my, d));
		MembershipCelebrationOverlay.render(this, guiGraphics);
	}

	static final int QUICK_COLOR_SWATCH_COUNT = 9;

	void renderCustomizeTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY, int tooltipMouseX, int tooltipMouseY) {
		WaypointListTooltipRenderer.renderCustomizeTooltips(this, guiGraphics, mouseX, mouseY, tooltipMouseX, tooltipMouseY);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return true;
	}

	net.minecraft.client.gui.Font waypointListFont() {
		return this.font;
	}

	void renderList(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        WaypointListRenderer.render(this, guiGraphics, mouseX, mouseY);
    }

	boolean isRectFullyInsideListViewport(int x, int y, int w, int h) {
		return WaypointListViewportModel.rectFullyInsideListViewport(x, y, w, h, listLeft, listTop, listWidth, listHeight);
	}

	Identifier folderIconTexture(String folderId, boolean folded) {
		return WaypointListFoldAnimationModel.folderIconTexture(
			folderId,
			folded,
			isSearchActive() ? 1.0f : WaypointListFoldAnimationModel.easedProgress(folderId, folderAnimProgress, folderAnimTargets, foldedFolderIds),
			FOLDER_CLOSED_ICON_TEX,
			FOLDER_OPEN_ICON_TEX,
			FOLDER_HALF_ICON_TEX
		);
	}

	Identifier folderToggleIconTexture() {
		return WaypointListFoldAnimationModel.folderToggleIconTexture(
			folderToggleAnimTargetOpen,
			folderToggleAnimFolderIds,
			folderToggleAnimGroupIds,
			folderAnimTargets,
			groupAnimTargets,
			() -> {
				WaypointListFoldAnimationModel.clearToggleAnimationTracking(folderToggleAnimFolderIds, folderToggleAnimGroupIds);
				folderToggleAnimTargetOpen = null;
			},
			this::isFolderToggleOpen,
			FOLDER_OPEN_ICON_TEX,
			FOLDER_CLOSED_ICON_TEX,
			FOLDER_HALF_ICON_TEX
		);
	}

	void setFolderToggleAnimationTracking(Set<String> folderIds, Set<String> groupIds, boolean open) {
		folderToggleAnimTargetOpen = WaypointListFoldAnimationModel.setToggleAnimationTracking(
			folderToggleAnimFolderIds,
			folderToggleAnimGroupIds,
			folderIds,
			groupIds,
			open
		);
	}

	void renderListScrollbar(GuiGraphics guiGraphics) {
		ensureLayoutCache();
		WaypointListScrollbarRenderer.render(guiGraphics, layoutContentHeight, listScrollPadding, listHeight, listLeft, listWidth, listTop, listScroll);
	}

	void openContextMenu(ListEntry entry, int mouseX, int mouseY) {
		WaypointListContextMenuController.open(this, entry, mouseX, mouseY);
	}

	boolean canTeleportFromContextMenu() {
		return WaypointListTeleportActions.canTeleport(this.minecraft);
	}

	void teleportToWaypoint(Waypoint waypoint) {
		WaypointListTeleportActions.teleport(this.minecraft, waypoint, WaypointListClipboardDimensionActions.getMenuDimensionForActions(this), WaypointsClient.waypointManager);
	}

	void setHidden(List<Waypoint> selection, boolean hidden) {
		WaypointListVisibilityActions.setHidden(
			selection,
			hidden,
			foldedGroupIds,
			foldedFolderIds,
			this::showStatusToast,
			this::pushUndoState,
			this::persistFoldedGroupsForCurrentContext,
			this::persistFoldedFoldersForCurrentContext,
			this::markDirty,
			() -> WaypointListScreenActions.refreshWaypointsList(this),
			this::requestRefresh
		);
	}

	void openTemplatePicker() {
		WaypointListTemplateActions.openTemplatePicker(this.minecraft, this, () -> WaypointListScreenActions.refreshWaypointsList(this));
	}

	void createTemplateFromGroup(Waypoint group) {
		WaypointListTemplateActions.createTemplateFromGroup(this.minecraft, this, group);
	}

	boolean canCreateTemplateFromGroup(Waypoint group) {
		return WaypointListTemplateActions.canCreateTemplateFromGroup(this.minecraft, group, WaypointsClient.getConfig(), WaypointsClient.waypointManager);
	}

	void closeContextMenu() {
		WaypointListContextMenuController.close(this);
	}

	boolean handleContextMenuClick(double mouseX, double mouseY) {
		return WaypointListContextMenuController.handleClick(this, mouseX, mouseY);
	}

	boolean isMouseOverContextMenu(double mouseX, double mouseY) {
		return WaypointListContextMenuController.isMouseOver(this, mouseX, mouseY);
	}

	void renderContextMenu(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		WaypointListContextMenuController.render(this, guiGraphics, mouseX, mouseY);
	}

	@Override
	public boolean isPauseScreen() {
		return true;
	}

}
