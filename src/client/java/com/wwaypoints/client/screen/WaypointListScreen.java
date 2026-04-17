package com.wwaypoints.client.screen;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
	import com.wwaypoints.client.GroupData;
	import com.wwaypoints.client.FolderData;
	import com.wwaypoints.client.ClumpData;
	import com.wwaypoints.client.ColorUtil;
	import com.wwaypoints.client.PartyLinkSync;
	import com.wwaypoints.client.Waypoint;
	import com.wwaypoints.client.WaypointClipboard;
	import com.wwaypoints.client.WaypointMenuNavigation;
	import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.WaypointFadeDefaults;
import com.wwaypoints.client.WaypointIcons;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.wWaypointsClient;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class WaypointListScreen extends Screen {
	public record CreatePreset(String name, int x, Integer y, int z, boolean yAsHint) {}

	private static final Logger LOGGER = LoggerFactory.getLogger("wWaypoints");
	private static final String DEFAULT_ICON_ID = "minecraft:grass_block";
	private static final int LIST_ROW_HEIGHT = 22;
	private static final int LIST_ROW_GAP = 4;
	private static final int LIST_SPACING = LIST_ROW_HEIGHT + LIST_ROW_GAP;
	private static final int LIST_INNER_PADDING = 8;
	private static final int LIST_SCROLL_PADDING = 36;
	private static final int CONTEXT_ROW_HEIGHT = 18;
	private static final int CONTEXT_PAD = 4;
	private static final int CONTEXT_HPAD = 8;
	private static final int GROUP_FOLD_BUTTON_W = 12;
	private static final int FOLDER_FOLD_BUTTON_W = 16;
	private static final int FOLDER_ICON_TEXT_GAP = 5;
	private static final int FOLDER_ICON_TEX_SIZE = 32;
	private static final int LOCK_ICON_TEX_SIZE = 32;
	private static final int PARTY_MARKER_ICON_SIZE = 16;
	private static final int PARTY_MEMBER_ICON_SIZE = 16;
	private static final int PARTY_MEMBER_ICON_GAP = 6;
	private static final int PARTY_LINK_INVITE_BUTTON_SIZE = 18;
	private static final int PARTY_LINK_INVITE_BUTTON_GAP = 6;
	private static final int PARTY_MEMBER_OUTLINE_PAD = 2;
	private static final int PARTY_MEMBER_LOCAL_OUTLINE = 0xFF8FFF66;
	private static final int PARTY_MEMBER_ACTIVE_OUTLINE = 0xFF8FFF66;
	private static final int PARTY_MEMBER_AWAITING_OUTLINE = 0xFFFFE24A;
	private static final int PARTY_MEMBER_INACTIVE_OUTLINE = 0xFFFF5A5A;
	private static final int PARTY_MEMBER_RATE_LIMITED_OUTLINE = 0xFFFFB347;
	private static final Identifier LOCK_ICON_TEX = Identifier.fromNamespaceAndPath("wwaypoints", "textures/gui/icons/lock.png");
	private static final Identifier FOLDER_OPEN_ICON_TEX = Identifier.fromNamespaceAndPath("wwaypoints", "textures/gui/icons/folder_open.png");
	private static final Identifier FOLDER_HALF_ICON_TEX = Identifier.fromNamespaceAndPath("wwaypoints", "textures/gui/icons/folder_half.png");
	private static final Identifier FOLDER_CLOSED_ICON_TEX = Identifier.fromNamespaceAndPath("wwaypoints", "textures/gui/icons/folder_closed.png");
	private static final boolean DEBUG_FOLDER_TOP_DROP = false;
	private static final boolean DEBUG_DROP_TARGET = false;
	private static Boolean lockIconPresent;
	private final Map<UUID, PlayerSkin> editorSkinByUuid = new HashMap<>();
	private final Set<UUID> editorSkinLookupInFlight = new HashSet<>();
	private final List<PartyLinkFaceHover> partyLinkFaceHovers = new ArrayList<>();

	private final List<ListEntry> listEntries = new ArrayList<>();
	private final Set<String> filteredIds = new HashSet<>();
	private final Set<String> multiSelectedIds = new HashSet<>();
	private final Set<String> foldedGroupIds = new HashSet<>();
	private final Set<String> foldedFolderIds = new HashSet<>();
	private final Set<String> closingGroupIds = new HashSet<>();
	private final Set<String> closingFolderIds = new HashSet<>();
	private boolean foldAnimationRebuildPending;
	private final java.util.Map<String, Float> folderAnimProgress = new java.util.HashMap<>();
	private final java.util.Map<String, Boolean> folderAnimTargets = new java.util.HashMap<>();
	private final java.util.Map<String, Float> groupAnimProgress = new java.util.HashMap<>();
	private final java.util.Map<String, Boolean> groupAnimTargets = new java.util.HashMap<>();
	private final Set<String> folderToggleAnimFolderIds = new HashSet<>();
	private final Set<String> folderToggleAnimGroupIds = new HashSet<>();
	private Boolean folderToggleAnimTargetOpen;
	private long lastFoldAnimUpdateMs;
	private double[] layoutRowTops;
	private double[] layoutRowClipTops;
	private double[] layoutRowClipBottoms;
	private float[] layoutRowReveal;
	private double layoutContentHeight;
	private Waypoint selected;
	private String passiveSelectedId;
	private final String initialSelectedId;
	private int partyLinkInviteButtonX = -1;
	private int partyLinkInviteButtonY = -1;
	private int partyLinkInviteButtonSize = 0;
	private boolean partyLinkInviteButtonVisible;
	private boolean partyLinkInviteButtonActive;

	private record PartyLinkFaceHover(int x, int y, int width, int height, Component tooltip) {
		private boolean contains(int mouseX, int mouseY) {
			return mouseX >= x && mouseX <= (x + width) && mouseY >= y && mouseY <= (y + height);
		}
	}
	private final BlockPos initialCreatePos;
	private final CreatePreset initialCreatePreset;
	private SelectedSnapshot selectedSnapshot;
private boolean dirty;
private boolean createDraftTouched;
private long lastDirtyAtMs;

	private int listLeft;
	private int listTop;
	private int listWidth;
	private int listHeight;
	private int detailsLeft;
	private int detailsTop;
	private int detailsWidth;
	private int customizeHeaderY;
	private int customizePickerTotalW;
	private int customizeSettingsX;
	private int customizeSettingsW;
	private SectionHeaderWidget propertiesHeaderWidget;

	// Scroll only the waypoint settings section in the right panel, so it never goes off-screen.
	private double detailsScroll;
	private int detailsScrollTop;
	private int detailsScrollBottom;
	private int detailsScrollContentHeight;
	private int detailsScrollLeft;
	private int detailsScrollWidth;
	private int propertiesPanelLeft;
	private int propertiesPanelTop;
	private int propertiesPanelWidth;
	private int propertiesPanelBottom;
	private final java.util.List<net.minecraft.client.gui.components.AbstractWidget> detailsScrollWidgets = new java.util.ArrayList<>();
	private final java.util.Map<net.minecraft.client.gui.components.AbstractWidget, Integer> detailsScrollBaseY = new java.util.IdentityHashMap<>();
	private final java.util.Map<net.minecraft.client.gui.components.AbstractWidget, Boolean> detailsScrollDesiredVisible = new java.util.IdentityHashMap<>();
	private final java.util.Map<net.minecraft.client.gui.components.AbstractWidget, Boolean> detailsScrollDesiredActive = new java.util.IdentityHashMap<>();
	private final java.util.Map<net.minecraft.client.gui.components.AbstractWidget, DetailsColumn> detailsScrollColumns = new java.util.IdentityHashMap<>();
	private int windowLeft;
	private int windowTop;
	private int windowWidth;
	private int windowHeight;
	private double listScroll;

	private float uiScale;
	private float screenScale = 1.0f;
	private int listRowHeight;
	private int listRowGap;
	private int listSpacing;
	private int listInnerPadding;
	private int listScrollPadding;
	private int contextRowHeight;
	private int contextPad;
	private int contextHpad;

	private GlassyButton backButton;
	private GlassyButton folderToggleButton;
	private EditBox searchBox;
	private EditBox nameField;
	private EditBox xField;
	private EditBox yField;
	private EditBox zField;
	private String createHintX;
	private String createHintY;
	private String createHintZ;
	private boolean createHintsActive;
	private static final int HINT_TEXT_RGB = 0xFF575757;
	private static final int CONTEXT_ACTION_ORANGE = 0xFFFFB14C;
	private static final int CONTEXT_ACTION_RED = 0xFFFF6B6B;
	private static final Component SLIDER_RIGHT_CLICK_HINT = Component.literal("Right click to set value.");
	private static final java.util.regex.Pattern COORDS_TRIPLE = java.util.regex.Pattern.compile("([+-]?\\d+)\\s*[ ,/|;]+\\s*([+-]?\\d+)\\s*[ ,/|;]+\\s*([+-]?\\d+)");
	private GlassyDropdown<DimensionOption> dimensionButton;
	private DimensionOption menuDimension;
	private WaypointMenuNavigation.State navState;

	private AbstractWidget createButton;
	private AbstractWidget deleteButton;
	private AbstractWidget copyCoordsButton;
	private AbstractWidget clearUnlockedButton;
	private AbstractWidget partyClearButton;
	private AbstractWidget partyStopButton;
	private AbstractWidget iconButton;
	private ToggleRowWidget blockToggleRow;
	private ToggleRowWidget throughWallsRow;
	private ToggleRowWidget labelToggleRow;
	private GlassyRangeSlider labelFadeRangeSlider;
	private ToggleRowWidget showDistanceRow;
	private SectionHeaderWidget blockHeaderWidget;
	private SectionHeaderWidget labelHeaderWidget;
	private GlassyDropdown<Waypoint.LabelType> labelTypeDropdown;
	private AbstractWidget settingsGroupSpacer;
	private AbstractWidget openClumpToggleButton;
	private AbstractWidget deleteOnArrivalToggleButton;
	private GlassyDropdown<MultiAction> multiActionButton;
	private RangedFloatSlider groupCollapseDistanceSlider;
	private RangedFloatSlider outlineThicknessSlider;
	private RangedFloatSlider iconScaleSlider;

	private int currentColorRgb = 0xFFFFFF;
	private float currentHueDeg = 0.0f;
	private float currentSaturation = 0.0f;
	private float currentValue = 1.0f;
	private boolean hsvDragSv;
	private boolean hsvDragHue;
	private int hsvSquareX;
	private int hsvSquareY;
	private int hsvSquareSize;
	private int hsvHueX;
	private int hsvHueY;
	private int hsvHueWidth;
	private int baseHsvSquareX;
	private int baseHsvHueX;
	private int baseCustomizeSettingsX;
	private int baseCustomizeSettingsW;
	private int baseDetailsScrollLeft;
	private int baseDetailsScrollWidth;
	private int settingsRowGap;
	private boolean outlineOpacityHeaderDrag;
	private int outlineOpacityHeaderX;
	private int outlineOpacityHeaderY;
	private int outlineOpacityHeaderW;
	private int outlineOpacityHeaderH;
	private long lastOutlineOpacitySaveAtMs;
	private boolean fillOpacityHeaderDrag;
	private int fillOpacityHeaderX;
	private int fillOpacityHeaderY;
	private int fillOpacityHeaderW;
	private int fillOpacityHeaderH;
	private long lastFillOpacitySaveAtMs;
	private WwConfig.TypeDefaults createDraftDefaults;
	private boolean resumeCreateMode;
	private String resumeSelectedId;
	private String pendingCutClipboard;
	private final Set<String> pendingCutIds = new HashSet<>();
	private final double[] tmpClumpAvg = new double[3];
	private boolean pendingListBlankClick;
	private int pendingListBlankX;
	private int pendingListBlankY;
	private boolean suppressFieldUpdates;
	private MultiAction multiAction = MultiAction.GROUP;
	private List<MultiAction> lastMultiActions = List.of();
	private ListEntry draggingEntry;
	private boolean draggingActive;
	private int draggingStartX;
	private int draggingStartY;
	private int dragClickOffsetX;
	private int dragClickOffsetY;
	private boolean pendingMultiSelectClick;
	private String pendingMultiSelectId;
	private boolean dragSortWarningShown;
	private boolean lastPartySyncBusyState;
	private final List<String> dragSelectionOrderedIds = new ArrayList<>();
	private final Set<String> dragSelectionIds = new HashSet<>();
	private boolean dragSelectionHasFolder;
	private boolean dragSelectionHasGroup;
	private boolean dragSelectionHasLeaf;
	private boolean dragSelectionMixedContainers;
	private String dragSelectionGroupId;
	private String dragSelectionFolderId;
	private int dragSelectionMinIndent;
	private boolean dragSelectionInvalid;
	private final Map<String, Boolean> dragPriorFolderOpen = new HashMap<>();
	private final Map<String, Boolean> dragPriorGroupOpen = new HashMap<>();
	private final Set<String> dragCollapsedFolderIds = new HashSet<>();
	private final Set<String> dragCollapsedGroupIds = new HashSet<>();
	private ResolvedDropTarget currentDropTarget;
	private long lastDropSuccessAtMs;
	private final Set<String> lastDropSuccessIds = new HashSet<>();
	private long lastDropRejectedAtMs;
	private final Set<String> lastDropRejectedIds = new HashSet<>();
	private long lastDimConvertHighlightAtMs;
	private String lastDimConvertHighlightId;
	// Micro-animations for premium-feeling interactions (create/delete/toggles).
	private long pendingDeleteCommitAtMs;
	private java.util.List<Waypoint> pendingDeleteSelection;
	private final java.util.Map<String, Long> deleteAnimStartAtMs = new java.util.HashMap<>();
	private long uiInputBlockedUntilMs;
	private int actionRowY;
	private int actionRowHeight;
	private int actionApplyWidth;
	private int actionDeleteWidth;
	private int actionGap;
	private int sectionTitleY;
	private int modeHintY;
	private int modeHintHeight;
	private boolean contextMenuOpen;
	private int contextMenuX;
	private int contextMenuY;
	private ListEntry contextMenuEntry;
	private final List<ContextAction> contextMenuActions = new ArrayList<>();
	private boolean marqueeActive;
	private boolean marqueeDragging;
	private boolean refreshRequested;
	private long liveRefreshHash = Long.MIN_VALUE;
	private long nextLiveRefreshCheckAtMs = 0L;
	private boolean undoRedoHeld;

	private enum DetailsColumn {
		BLOCK,
		LABEL,
		FULL
	}

	// Small in-menu status toast (for actions like templates).
	private String statusToastText;
	private long statusToastUntilMs;
	private boolean statusToastAnchoredToMouse;
	private int statusToastMouseX;
	private int statusToastMouseY;

	void showStatusToast(String text) {
		if (text == null || text.isBlank()) {
			return;
		}
		this.statusToastText = text;
		this.statusToastUntilMs = System.currentTimeMillis() + 2800L;
		this.statusToastAnchoredToMouse = false;
	}

	void showStatusToastAtMouse(String text, int mouseX, int mouseY) {
		if (text == null || text.isBlank()) {
			return;
		}
		this.statusToastText = text;
		this.statusToastUntilMs = System.currentTimeMillis() + 2800L;
		this.statusToastAnchoredToMouse = true;
		this.statusToastMouseX = mouseX;
		this.statusToastMouseY = mouseY;
	}

	private boolean isUiInputBlockedNow() {
		return uiInputBlockedUntilMs > 0L && System.currentTimeMillis() < uiInputBlockedUntilMs;
	}

	private void blockUiInputForMs(long durationMs) {
		if (durationMs <= 0L) {
			return;
		}
		long until = System.currentTimeMillis() + durationMs;
		if (until > uiInputBlockedUntilMs) {
			uiInputBlockedUntilMs = until;
		}
	}
	private boolean marqueeAdditive;
	private int marqueeStartX;
	private int marqueeStartY;
	private int marqueeEndX;
	private int marqueeEndY;
	private double marqueeStartContentY;
	private double marqueeEndContentY;
	private final Set<String> marqueeBaseSelectedIds = new HashSet<>();

	private static final int UNDO_LIMIT = 50;
	private final java.util.ArrayDeque<UndoState> undoStack = new java.util.ArrayDeque<>();
	private final java.util.ArrayDeque<UndoState> redoStack = new java.util.ArrayDeque<>();
	private boolean editUndoCaptured;
	private String editUndoKey;
	private boolean undoHistoryLoaded;

	private static final java.util.Map<String, UndoHistory> UNDO_HISTORY_BY_CONTEXT = new java.util.HashMap<>();

	public WaypointListScreen() {
		this(null);
	}

	public WaypointListScreen(String initialSelectedId) {
		this(initialSelectedId, null);
	}

	public WaypointListScreen(String initialSelectedId, BlockPos initialCreatePos) {
		this(initialSelectedId, initialCreatePos, null);
	}

	public WaypointListScreen(String initialSelectedId, BlockPos initialCreatePos, CreatePreset initialCreatePreset) {
		super(Component.literal("Waypoints"));
		this.initialSelectedId = initialSelectedId;
		this.initialCreatePos = initialCreatePos;
		this.initialCreatePreset = initialCreatePreset;
		LOGGER.info("WaypointListScreen constructor called");
		try {
			if (wWaypointsClient.waypointManager != null) {
				Minecraft mc = Minecraft.getInstance();
				wWaypointsClient.waypointManager.applyWaypointMenuSortNow(mc != null && mc.player != null
					? mc.player.blockPosition()
					: null);
			}
		} catch (Throwable ignored) {
		}
	}

	private boolean isCustomSortOrder() {
		WwConfig cfg = wWaypointsClient.getConfig();
		WwConfig.WaypointMenuSortOrder order = cfg != null ? cfg.waypointMenuSortOrder : null;
		return order == null || order == WwConfig.WaypointMenuSortOrder.CUSTOM;
	}

	private static Waypoint.Type normalizeType(Waypoint.Type type) {
		if (type == null) {
			return Waypoint.Type.NORMAL;
		}
		// TRAP is UI-invisible; treat it as a normal waypoint for defaults.
		return type == Waypoint.Type.TRAP ? Waypoint.Type.NORMAL : type;
	}

	private WwConfig.TypeDefaults quickDefaultsForType(Waypoint.Type type) {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return null;
		}
		type = normalizeType(type);
		return switch (type) {
			case CLUMP -> cfg.clumpDefaults;
			case GROUP -> cfg.groupDefaults;
			default -> cfg.singleWaypointDefaults;
		};
	}

	private WwConfig.TypeDefaults createDraftDefaults() {
		if (selected != null) {
			return null;
		}
		if (createDraftDefaults == null) {
			createDraftDefaults = copyDefaults(quickDefaultsForType(Waypoint.Type.NORMAL));
		}
		return createDraftDefaults;
	}

	private String getCurrentEditIconId() {
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			String id = anchor.getIconId();
			return (id == null || id.isBlank()) ? DEFAULT_ICON_ID : id;
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		if (d == null || d.iconId == null || d.iconId.isBlank()) {
			return DEFAULT_ICON_ID;
		}
		return d.iconId;
	}

	private List<Waypoint> currentBulkEditSelection() {
		if (multiSelectedIds.size() <= 1) {
			return List.of();
		}
		return getMultiSelectedWaypoints();
	}

	private EditCollection classifyBulkEditCollection(List<Waypoint> selection) {
		if (selection == null || selection.size() <= 1) {
			return null;
		}
		boolean allWaypoints = true;
		boolean allGroups = true;
		boolean allFolders = true;
		for (Waypoint waypoint : selection) {
			if (waypoint == null) {
				return null;
			}
			Waypoint.Type type = waypoint.getType();
			if (type != Waypoint.Type.NORMAL && type != Waypoint.Type.CLUMP) {
				allWaypoints = false;
			}
			if (type != Waypoint.Type.GROUP) {
				allGroups = false;
			}
			if (type != Waypoint.Type.FOLDER) {
				allFolders = false;
			}
		}
		if (allWaypoints) {
			return EditCollection.WAYPOINTS;
		}
		if (allGroups) {
			return EditCollection.GROUPS;
		}
		if (allFolders) {
			return EditCollection.FOLDERS;
		}
		return null;
	}

	private EditCollection currentBulkEditCollection() {
		return classifyBulkEditCollection(currentBulkEditSelection());
	}

	private boolean isBulkEditActive() {
		return currentBulkEditCollection() != null;
	}

	private boolean isWaypointLockedIncludingContainers(Waypoint waypoint) {
		if (waypoint == null) {
			return false;
		}
		if (isPartyLinkReadOnlyActive() && isWaypointInPartyLinkScope(waypoint)) {
			return true;
		}
		return wWaypointsClient.waypointManager.isLockedIncludingContainers(waypoint);
	}

	private boolean isCurrentEditLocked() {
		EditCollection bulkCollection = currentBulkEditCollection();
		if (bulkCollection != null) {
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (isWaypointLockedIncludingContainers(waypoint)) {
					return true;
				}
			}
			return false;
		}
		return isSelectedLockedIncludingContainers();
	}

	private boolean bulkSelectionAllType(Waypoint.Type type) {
		List<Waypoint> selection = currentBulkEditSelection();
		if (selection.isEmpty()) {
			return false;
		}
		for (Waypoint waypoint : selection) {
			if (waypoint == null || waypoint.getType() != type) {
				return false;
			}
		}
		return true;
	}

	private boolean supportsDeleteOnArrival(Waypoint waypoint) {
		if (waypoint == null || waypoint.getType() != Waypoint.Type.NORMAL) {
			return false;
		}
		return waypoint.isDeathWaypoint() || waypoint.isAutoSupplyDrop() || wWaypointsClient.isAutoPickWaypoint(waypoint) || waypoint.isAutoPickWaypoint();
	}

	private Waypoint currentEditAnchor() {
		if (selected != null) {
			return selected;
		}
		List<Waypoint> bulkSelection = currentBulkEditSelection();
		return bulkSelection.isEmpty() ? null : bulkSelection.get(0);
	}

	private static WwConfig.TypeDefaults copyDefaults(WwConfig.TypeDefaults src) {
		WwConfig.TypeDefaults out = new WwConfig.TypeDefaults();
		if (src == null) {
			return out;
		}
		out.displayMode = src.displayMode;
		out.labelType = src.labelType;
		out.colorRule = src.colorRule;
		out.fixedColorRgb = src.fixedColorRgb;
		out.iconId = src.iconId;
		out.overrideLabelStylist = src.overrideLabelStylist;
		out.showDistance = src.showDistance;
		out.blockThroughWalls = src.blockThroughWalls;
		out.outlineOpacityPercent = src.outlineOpacityPercent;
		out.fillOpacityPercent = src.fillOpacityPercent;
		out.outlineThickness = src.outlineThickness;
		out.iconScale = src.iconScale;
		out.labelFadeStartBlocks = src.labelFadeStartBlocks;
		out.labelFadeEndBlocks = src.labelFadeEndBlocks;
		return out;
	}

	private void loadFoldedGroupsForCurrentContext() {
		foldedGroupIds.clear();
		Set<String> saved = wWaypointsClient.getFoldedGroupIdsForCurrentContext();
		if (saved != null) {
			foldedGroupIds.addAll(saved);
		}
	}

	private void persistFoldedGroupsForCurrentContext() {
		wWaypointsClient.setFoldedGroupIdsForCurrentContext(new HashSet<>(foldedGroupIds));
	}

	private void loadFoldedFoldersForCurrentContext() {
		foldedFolderIds.clear();
		Set<String> saved = wWaypointsClient.getFoldedFolderIdsForCurrentContext();
		if (saved != null) {
			foldedFolderIds.addAll(saved);
		}
	}

	private void persistFoldedFoldersForCurrentContext() {
		wWaypointsClient.setFoldedFolderIdsForCurrentContext(new HashSet<>(foldedFolderIds));
	}

	private float getFolderAnimProgress(String folderId) {
		if (folderId == null) {
			return 1.0f;
		}
		Float p = folderAnimProgress.get(folderId);
		if (p != null) {
			return p;
		}
		return foldedFolderIds.contains(folderId) ? 0.0f : 1.0f;
	}

	private float getGroupAnimProgress(String groupId) {
		if (groupId == null) {
			return 1.0f;
		}
		Float p = groupAnimProgress.get(groupId);
		if (p != null) {
			return p;
		}
		return foldedGroupIds.contains(groupId) ? 0.0f : 1.0f;
	}

	private static float easeOutCubic(float t) {
		t = Mth.clamp(t, 0.0f, 1.0f);
		float inv = 1.0f - t;
		return 1.0f - inv * inv * inv;
	}

	private static float easeInCubic(float t) {
		t = Mth.clamp(t, 0.0f, 1.0f);
		return t * t * t;
	}

	private float getFolderAnimProgressEased(String folderId) {
		float raw = getFolderAnimProgress(folderId);
		Boolean target = folderAnimTargets.get(folderId);
		if (target == null) {
			return raw;
		}
		return target ? easeOutCubic(raw) : easeInCubic(raw);
	}

	private float getGroupAnimProgressEased(String groupId) {
		float raw = getGroupAnimProgress(groupId);
		Boolean target = groupAnimTargets.get(groupId);
		if (target == null) {
			return raw;
		}
		return target ? easeOutCubic(raw) : easeInCubic(raw);
	}

	private float getEntryAnimProgress(ListEntry entry) {
		if (entry == null) {
			return 1.0f;
		}
		float progress = 1.0f;
		if (entry.folderId != null && !entry.folderHeader) {
			progress = Math.min(progress, getFolderAnimProgressEased(entry.folderId));
		}
		if (entry.groupId != null && !entry.groupHeader) {
			progress = Math.min(progress, getGroupAnimProgressEased(entry.groupId));
		}
		return progress;
	}

	private void setFolderAnimTarget(String folderId, boolean open) {
		if (folderId == null) {
			return;
		}
		folderAnimTargets.put(folderId, open);
		if (!folderAnimProgress.containsKey(folderId)) {
			folderAnimProgress.put(folderId, open ? 0.0f : 1.0f);
		}
	}

	private void setGroupAnimTarget(String groupId, boolean open) {
		if (groupId == null) {
			return;
		}
		groupAnimTargets.put(groupId, open);
		if (!groupAnimProgress.containsKey(groupId)) {
			groupAnimProgress.put(groupId, open ? 0.0f : 1.0f);
		}
	}

	private void updateFoldAnimations() {
		long now = System.currentTimeMillis();
		if (lastFoldAnimUpdateMs == 0L) {
			lastFoldAnimUpdateMs = now;
			return;
		}
		long elapsed = now - lastFoldAnimUpdateMs;
		if (elapsed <= 0L) {
			return;
		}
		lastFoldAnimUpdateMs = now;
		float step = Math.min(1.0f, elapsed / 140.0f);
		if (!folderAnimTargets.isEmpty()) {
			List<String> ids = new ArrayList<>(folderAnimTargets.keySet());
			for (String id : ids) {
				Boolean open = folderAnimTargets.get(id);
				if (open == null) {
					folderAnimTargets.remove(id);
					continue;
				}
				float p = folderAnimProgress.getOrDefault(id, open ? 0.0f : 1.0f);
				p += (open ? 1.0f : -1.0f) * step;
				p = Mth.clamp(p, 0.0f, 1.0f);
				folderAnimProgress.put(id, p);
				if ((open && p >= 1.0f) || (!open && p <= 0.0f)) {
					folderAnimTargets.remove(id);
					if (!open) {
						if (closingFolderIds.remove(id)) {
							foldedFolderIds.add(id);
							persistFoldedFoldersForCurrentContext();
							foldAnimationRebuildPending = true;
						}
						folderAnimProgress.remove(id);
					}
				}
			}
		}
		if (!groupAnimTargets.isEmpty()) {
			List<String> ids = new ArrayList<>(groupAnimTargets.keySet());
			for (String id : ids) {
				Boolean open = groupAnimTargets.get(id);
				if (open == null) {
					groupAnimTargets.remove(id);
					continue;
				}
				float p = groupAnimProgress.getOrDefault(id, open ? 0.0f : 1.0f);
				p += (open ? 1.0f : -1.0f) * step;
				p = Mth.clamp(p, 0.0f, 1.0f);
				groupAnimProgress.put(id, p);
				if ((open && p >= 1.0f) || (!open && p <= 0.0f)) {
					groupAnimTargets.remove(id);
					if (!open) {
						if (closingGroupIds.remove(id)) {
							foldedGroupIds.add(id);
							persistFoldedGroupsForCurrentContext();
							foldAnimationRebuildPending = true;
						}
						groupAnimProgress.remove(id);
					}
				}
			}
		}
	}

	private void ensureLayoutCache() {
		int count = listEntries.size();
		if (count == 0) {
			layoutRowTops = null;
			layoutRowClipTops = null;
			layoutRowClipBottoms = null;
			layoutRowReveal = null;
			layoutContentHeight = 0.0;
			return;
		}
		if (layoutRowTops == null || layoutRowTops.length != count) {
			layoutRowTops = new double[count];
			layoutRowClipTops = new double[count];
			layoutRowClipBottoms = new double[count];
			layoutRowReveal = new float[count];
		}

		int[] headerChildCounts = new int[count];
		java.util.ArrayDeque<Integer> countStack = new java.util.ArrayDeque<>();
		for (int i = 0; i < count; i++) {
			ListEntry entry = listEntries.get(i);
			if (entry == null) {
				continue;
			}
			while (!countStack.isEmpty()) {
				int topIdx = countStack.peek();
				ListEntry topEntry = listEntries.get(topIdx);
				if (topEntry == null || entry.indent <= topEntry.indent) {
					countStack.pop();
					continue;
				}
				break;
			}
			for (int idx : countStack) {
				headerChildCounts[idx]++;
			}
			if (entry.folderHeader || entry.groupHeader) {
				countStack.push(i);
			}
		}

		java.util.Map<String, Integer> folderIndex = new java.util.HashMap<>();
		java.util.Map<String, Integer> groupIndex = new java.util.HashMap<>();
		int[] stackIndent = new int[count];
		double[] stackCollapseOffset = new double[count];
		double[] stackEffectiveTop = new double[count];
		double[] stackEffectiveBottom = new double[count];
		int[] stackRemainingChildren = new int[count];
		int stackSize = 0;
		double y = listTop - listScroll;
		double offset = 0.0;
		double listClipTop = listTop;
		double listClipBottom = listTop + listHeight;
		float staggerStep = 0.07f;

		for (int i = 0; i < count; i++) {
			ListEntry entry = listEntries.get(i);
			if (entry == null) {
				double clipTop = stackSize == 0 ? listClipTop : Math.max(listClipTop, stackEffectiveTop[stackSize - 1]);
				double clipBottom = stackSize == 0 ? listClipBottom : Math.min(listClipBottom, stackEffectiveBottom[stackSize - 1]);
				layoutRowTops[i] = y - offset;
				layoutRowClipTops[i] = clipTop;
				layoutRowClipBottoms[i] = clipBottom;
				layoutRowReveal[i] = 1.0f;
				y += listSpacing;
				continue;
			}

			while (stackSize > 0 && entry.indent <= stackIndent[stackSize - 1]) {
				stackSize--;
				offset += stackCollapseOffset[stackSize];
			}

			double clipTop = stackSize == 0 ? listClipTop : Math.max(listClipTop, stackEffectiveTop[stackSize - 1]);
			double clipBottom = stackSize == 0 ? listClipBottom : Math.min(listClipBottom, stackEffectiveBottom[stackSize - 1]);

			layoutRowTops[i] = y - offset;
			layoutRowClipTops[i] = clipTop;
			layoutRowClipBottoms[i] = clipBottom;

			float baseProgress = getEntryAnimProgress(entry);
			float reveal = 1.0f;
			if (!entry.folderHeader && !entry.groupHeader) {
				int idx = 0;
				if (entry.groupId != null) {
					idx = groupIndex.getOrDefault(entry.groupId, 0);
					groupIndex.put(entry.groupId, idx + 1);
				} else if (entry.folderId != null) {
					idx = folderIndex.getOrDefault(entry.folderId, 0);
					folderIndex.put(entry.folderId, idx + 1);
				}
				float start = idx * staggerStep;
				float denom = Math.max(0.001f, 1.0f - start);
				reveal = Mth.clamp((baseProgress - start) / denom, 0.0f, 1.0f);
			}
			layoutRowReveal[i] = reveal;

			for (int j = 0; j < stackSize; j++) {
				stackRemainingChildren[j]--;
			}

			if (entry.waypoint != null && (entry.folderHeader || entry.groupHeader)) {
				int childCount = headerChildCounts[i];
				if (childCount > 0) {
					String id = entry.waypoint.getId();
					float progress = entry.folderHeader ? getFolderAnimProgressEased(id) : getGroupAnimProgressEased(id);
					progress = Mth.clamp(progress, 0.0f, 1.0f);
					if (progress < 1.0f && stackSize == 0) {
						double fullHeight = childCount * listSpacing;
						double childTop = layoutRowTops[i] + listSpacing;
						double childBottom = childTop + (double) progress * fullHeight;
						double effectiveTop = Math.max(clipTop, childTop);
						double effectiveBottom = Math.min(clipBottom, childBottom);
						double collapseOffset = (1.0 - progress) * fullHeight;
						stackIndent[stackSize] = entry.indent;
						stackCollapseOffset[stackSize] = collapseOffset;
						stackEffectiveTop[stackSize] = effectiveTop;
						stackEffectiveBottom[stackSize] = effectiveBottom;
						stackRemainingChildren[stackSize] = childCount;
						stackSize++;
					}
				}
			}

			while (stackSize > 0 && stackRemainingChildren[stackSize - 1] <= 0) {
				stackSize--;
				offset += stackCollapseOffset[stackSize];
			}

			y += listSpacing;
		}

		layoutContentHeight = Math.max(0.0, (count * listSpacing) - listRowGap - offset);
	}

	private WaypointMenuNavigation.State nav() {
		if (navState == null) {
			navState = wWaypointsClient.getWaypointMenuNavigationForCurrentContext();
		}
		return navState;
	}

	private void updateBackButtonState() {
		if (backButton != null) {
			WaypointMenuNavigation.State n = nav();
			backButton.active = n != null && n.canGoBack();
		}
	}

	private boolean isRootScope() {
		WaypointMenuNavigation.State n = nav();
		return n == null || n.activeType() == WaypointMenuNavigation.ScopeType.ROOT;
	}

	private String activeFolderId() {
		WaypointMenuNavigation.State n = nav();
		if (n == null || n.activeType() != WaypointMenuNavigation.ScopeType.FOLDER) {
			return null;
		}
		return n.activeId();
	}

	private boolean folderHasGroups(String folderId) {
		if (folderId == null) {
			return false;
		}
		FolderData data = wWaypointsClient.waypointManager.getFolderData(folderId);
		if (data == null) {
			return false;
		}
		for (String memberId : data.getMemberIds()) {
			if (memberId == null) continue;
			Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
			if (member == null || member.getType() != Waypoint.Type.GROUP) {
				continue;
			}
			if (isHiddenInList(member)) {
				continue;
			}
			return true;
		}
		return false;
	}

	private boolean isFolderScopeWithGroups() {
		String folderId = activeFolderId();
		return folderId != null && folderHasGroups(folderId);
	}

	private boolean isContainerScope() {
		WaypointMenuNavigation.State n = nav();
		if (n == null) {
			return false;
		}
		WaypointMenuNavigation.ScopeType type = n.activeType();
		return type == WaypointMenuNavigation.ScopeType.FOLDER || type == WaypointMenuNavigation.ScopeType.GROUP;
	}

	private boolean anyFolderOpen() {
		for (Waypoint waypoint : wWaypointsClient.waypointManager.getWaypoints()) {
			if (waypoint == null || waypoint.getType() != Waypoint.Type.FOLDER) {
				continue;
			}
			if (isHiddenInList(waypoint)) {
				continue;
			}
			if (!foldedFolderIds.contains(waypoint.getId()) || closingFolderIds.contains(waypoint.getId())) {
				return true;
			}
		}
		return false;
	}

	private void collectGroupAndSubgroups(String groupId, java.util.Set<String> out, java.util.Set<String> visiting) {
		if (groupId == null || out == null || visiting == null) {
			return;
		}
		if (!visiting.add(groupId)) {
			return;
		}
		Waypoint group = wWaypointsClient.waypointManager.getById(groupId);
		if (group == null || group.getType() != Waypoint.Type.GROUP) {
			return;
		}
		if (isHiddenInList(group)) {
			return;
		}
		out.add(groupId);
		GroupData data = wWaypointsClient.waypointManager.getGroupData(groupId);
		if (data == null) {
			return;
		}
		for (String memberId : data.getMemberIds()) {
			if (memberId == null) continue;
			Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
			if (member == null || member.getType() != Waypoint.Type.GROUP) {
				continue;
			}
			collectGroupAndSubgroups(member.getId(), out, visiting);
		}
	}

	private java.util.Set<String> collectAllGroupIds() {
		java.util.Set<String> out = new java.util.HashSet<>();
		java.util.Set<String> visiting = new java.util.HashSet<>();
		for (Waypoint waypoint : wWaypointsClient.waypointManager.getWaypoints()) {
			if (waypoint == null || waypoint.getType() != Waypoint.Type.GROUP) {
				continue;
			}
			collectGroupAndSubgroups(waypoint.getId(), out, visiting);
		}
		return out;
	}

	private java.util.Set<String> collectGroupIdsInFolder(String folderId) {
		java.util.Set<String> out = new java.util.HashSet<>();
		if (folderId == null) {
			return out;
		}
		FolderData data = wWaypointsClient.waypointManager.getFolderData(folderId);
		if (data == null) {
			return out;
		}
		java.util.Set<String> visiting = new java.util.HashSet<>();
		for (String memberId : data.getMemberIds()) {
			if (memberId == null) continue;
			Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
			if (member == null || member.getType() != Waypoint.Type.GROUP) {
				continue;
			}
			collectGroupAndSubgroups(member.getId(), out, visiting);
		}
		return out;
	}

	private boolean isBackDropTarget(double mouseX, double mouseY) {
		if (backButton == null || !backButton.visible || !backButton.active) {
			return false;
		}
		WaypointMenuNavigation.State n = nav();
		if (n == null || !n.canGoBack()) {
			return false;
		}
		return isMouseOverRect(mouseX, mouseY, backButton.getX(), backButton.getY(), backButton.getWidth(), backButton.getHeight());
	}

	private boolean isEmptyListSpaceDrop(double mouseX, double mouseY) {
		if (!isMouseOverList(mouseX, mouseY)) {
			return false;
		}
		if (listEntries.isEmpty()) {
			return true;
		}
		int lastIdx = listEntries.size() - 1;
		int lastBottom = rowTopForIndex(lastIdx) + listRowHeight;
		return mouseY > lastBottom;
	}

	private int folderTopDropZonePx() {
		return Math.min(22, Math.max(14, listRowHeight / 2));
	}

	private boolean isMouseOverListExtendedTop(double mouseX, double mouseY, int extraTopPx) {
		return mouseX >= listLeft && mouseX <= listLeft + listWidth
			&& mouseY >= listTop - extraTopPx && mouseY <= listTop + listHeight;
	}

	private List<Integer> folderIndicesInList() {
		if (listEntries.isEmpty()) {
			return List.of();
		}
		List<Integer> out = new ArrayList<>();
		for (int i = 0; i < listEntries.size(); i++) {
			ListEntry entry = listEntries.get(i);
			if (entry != null && entry.folderHeader) {
				out.add(i);
			}
		}
		return out;
	}

	private boolean isMouseInFolderSection(double mouseY, List<Integer> folderIndices) {
		if (folderIndices == null || folderIndices.isEmpty()) {
			return false;
		}
		int firstIdx = folderIndices.getFirst();
		int lastIdx = folderIndices.getLast();
		int top = rowTopForIndex(firstIdx);
		int bottom = rowTopForIndex(lastIdx) + listRowHeight;
		return mouseY >= top && mouseY <= bottom;
	}

	private DropTarget resolveNearestFolderDropTarget(double mouseY, List<Integer> folderIndices) {
		if (folderIndices == null || folderIndices.isEmpty()) {
			return null;
		}
		int bestIdx = folderIndices.getFirst();
		double bestDist = Double.POSITIVE_INFINITY;
		for (int idx : folderIndices) {
			int rowY = rowTopForIndex(idx);
			double center = rowY + (listRowHeight / 2.0);
			double dist = Math.abs(mouseY - center);
			if (dist < bestDist) {
				bestDist = dist;
				bestIdx = idx;
			}
		}
		return new DropTarget(listEntries.get(bestIdx), false);
	}

	private String lastRootAnchorId(java.util.Set<String> movingIds) {
		String anchorId = null;
		for (Waypoint waypoint : wWaypointsClient.waypointManager.getWaypoints()) {
			if (waypoint == null) continue;
			String id = waypoint.getId();
			if (id == null || (movingIds != null && movingIds.contains(id))) {
				continue;
			}
			if (wWaypointsClient.waypointManager.getGroupIdForWaypoint(id) != null) {
				continue;
			}
			if (wWaypointsClient.waypointManager.getFolderIdForWaypoint(id) != null) {
				continue;
			}
			anchorId = id;
		}
		return anchorId;
	}

	private String lastFolderAnchorId(String folderId, java.util.Set<String> movingIds) {
		if (folderId == null) {
			return null;
		}
		FolderData data = wWaypointsClient.waypointManager.getFolderData(folderId);
		if (data == null) {
			return null;
		}
		String anchorId = null;
		for (String memberId : data.getMemberIds()) {
			if (memberId == null) continue;
			if (movingIds != null && movingIds.contains(memberId)) {
				continue;
			}
			anchorId = memberId;
		}
		return anchorId;
	}

	private boolean anyGroupOpenInFolder(String folderId) {
		if (folderId == null) {
			return false;
		}
		FolderData data = wWaypointsClient.waypointManager.getFolderData(folderId);
		if (data == null) {
			return false;
		}
		for (String memberId : data.getMemberIds()) {
			if (memberId == null) continue;
			Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
			if (member == null || member.getType() != Waypoint.Type.GROUP) {
				continue;
			}
			if (isHiddenInList(member)) {
				continue;
			}
			if (!foldedGroupIds.contains(member.getId()) || closingGroupIds.contains(member.getId())) {
				return true;
			}
		}
		return false;
	}

	private boolean anyGroupOpen() {
		for (String id : collectAllGroupIds()) {
			if (!foldedGroupIds.contains(id) || closingGroupIds.contains(id)) {
				return true;
			}
		}
		return false;
	}

	private boolean isFolderToggleOpen() {
		if (isRootScope()) {
			return anyFolderOpen() || anyGroupOpen();
		}
		String folderId = activeFolderId();
		return anyGroupOpenInFolder(folderId);
	}

	private String currentSearchQuery() {
		if (searchBox == null) {
			return "";
		}
		String query = searchBox.getValue();
		return query == null ? "" : query.trim();
	}

	private boolean isSearchActive() {
		return !currentSearchQuery().isEmpty();
	}

	private void updateFolderToggleButtonState() {
		if (folderToggleButton == null) {
			return;
		}
		boolean show = isRootScope() || isFolderScopeWithGroups();
		boolean active = show && !isSearchActive();
		folderToggleButton.visible = show;
		folderToggleButton.active = active;
		updateHeaderLayoutForFolderToggle();
	}

	private void updateHeaderLayoutForFolderToggle() {
		if (backButton == null || searchBox == null || dimensionButton == null || folderToggleButton == null) {
			return;
		}
		int dimGap = WwUiScale.s(6, uiScale, 3);
		int backW = backButton.getWidth();
		int backGap = dimGap;
		int folderToggleW = folderToggleButton.getWidth();
		int folderToggleGap = dimGap;
		int dimW = dimensionButton.getWidth();
		boolean showFolderToggle = isRootScope() || isFolderScopeWithGroups();
		int extra = showFolderToggle ? (folderToggleW + folderToggleGap) : 0;
		int searchX = listLeft + backW + backGap + extra;
		int searchW = listWidth - backW - backGap - extra - dimW - dimGap;
		searchW = Math.max(40, searchW);
		searchBox.setX(searchX);
		searchBox.setWidth(searchW);
		dimensionButton.setX(searchX + searchW + dimGap);
	}

	private void toggleAllFoldersFolded() {
		if (isSearchActive()) {
			return;
		}
		if (!isRootScope() && !isFolderScopeWithGroups()) {
			return;
		}
		if (!isRootScope()) {
			toggleAllGroupsFoldedInFolder(activeFolderId());
			return;
		}
		java.util.Set<String> folderIds = new java.util.HashSet<>();
		for (Waypoint waypoint : wWaypointsClient.waypointManager.getWaypoints()) {
			if (waypoint == null || waypoint.getType() != Waypoint.Type.FOLDER) {
				continue;
			}
			if (isHiddenInList(waypoint)) {
				continue;
			}
			folderIds.add(waypoint.getId());
		}
		java.util.Set<String> groupIds = collectAllGroupIds();
		if (folderIds.isEmpty() && groupIds.isEmpty()) {
			return;
		}
		boolean closingAll = anyFolderOpen() || anyGroupOpen();
		java.util.Set<String> animatedFolderIds = new java.util.HashSet<>();
		java.util.Set<String> animatedGroupIds = new java.util.HashSet<>();
		if (closingAll) {
			for (String id : folderIds) {
				if (!foldedFolderIds.contains(id) || closingFolderIds.contains(id)) {
					closingFolderIds.add(id);
					setFolderAnimTarget(id, false);
					animatedFolderIds.add(id);
				}
			}
			for (String id : groupIds) {
				if (!foldedGroupIds.contains(id) || closingGroupIds.contains(id)) {
					closingGroupIds.add(id);
					setGroupAnimTarget(id, false);
					animatedGroupIds.add(id);
				}
			}
		} else {
			foldedFolderIds.removeAll(folderIds);
			closingFolderIds.removeAll(folderIds);
			for (String id : folderIds) {
				setFolderAnimTarget(id, true);
				animatedFolderIds.add(id);
			}
			persistFoldedFoldersForCurrentContext();
			foldedGroupIds.removeAll(groupIds);
			closingGroupIds.removeAll(groupIds);
			for (String id : groupIds) {
				setGroupAnimTarget(id, true);
				animatedGroupIds.add(id);
			}
			persistFoldedGroupsForCurrentContext();
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
		setFolderToggleAnimationTracking(animatedFolderIds, animatedGroupIds, !closingAll);
		wWaypointsClient.saveWaypoints();
	}

	private void toggleAllGroupsFoldedInFolder(String folderId) {
		if (folderId == null) {
			return;
		}
		FolderData data = wWaypointsClient.waypointManager.getFolderData(folderId);
		if (data == null) {
			return;
		}
		java.util.Set<String> groupIds = collectGroupIdsInFolder(folderId);
		if (groupIds.isEmpty()) {
			return;
		}
		boolean closingAll = anyGroupOpenInFolder(folderId);
		if (closingAll) {
			for (String id : groupIds) {
				if (!foldedGroupIds.contains(id) || closingGroupIds.contains(id)) {
					closingGroupIds.add(id);
					setGroupAnimTarget(id, false);
				}
			}
		} else {
			foldedGroupIds.removeAll(groupIds);
			closingGroupIds.removeAll(groupIds);
			for (String id : groupIds) {
				setGroupAnimTarget(id, true);
			}
			persistFoldedGroupsForCurrentContext();
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
		wWaypointsClient.saveWaypoints();
	}

	private void onNavigationChanged() {
		contextMenuOpen = false;
		draggingActive = false;
		draggingEntry = null;
		marqueeActive = false;
		marqueeDragging = false;
		pendingListBlankClick = false;
		listScroll = 0.0;
		folderAnimProgress.clear();
		folderAnimTargets.clear();
		groupAnimProgress.clear();
		groupAnimTargets.clear();
		lastFoldAnimUpdateMs = 0L;

		WaypointMenuNavigation.State n = nav();
		Waypoint priorSelected = selected;
		boolean clearedSelection = false;
		if (selected != null && (n == null || !n.allowsWaypoint(wWaypointsClient.waypointManager, selected.getId()))) {
			clearMultiSelection();
			selected = null;
			selectedSnapshot = null;
			dirty = false;
			clearedSelection = true;
		}
		// If we navigated away from a folder/group row, don't leak its name into create mode.
		if (clearedSelection && priorSelected != null && (priorSelected.getType() == Waypoint.Type.FOLDER || priorSelected.getType() == Waypoint.Type.GROUP)) {
			enterCreateMode(true);
		}
		updateBackButtonState();
		updateFolderToggleButtonState();
		applySearchFilter();
		rebuildList();
		updateActionButtons();
		requestRefresh();
	}

	private void goBackNavigation() {
		WaypointMenuNavigation.State n = nav();
		if (n == null || !n.canGoBack()) {
			return;
		}
		n.goBack();
		wWaypointsClient.saveWaypoints();
		onNavigationChanged();
	}

	private void enterFolder(String folderId) {
		WaypointMenuNavigation.State n = nav();
		n.enterFolder(folderId, wWaypointsClient.waypointManager);
		wWaypointsClient.saveWaypoints();
		onNavigationChanged();
	}

	private void enterGroup(String groupId) {
		WaypointMenuNavigation.State n = nav();
		n.enterGroup(groupId, wWaypointsClient.waypointManager);
		wWaypointsClient.saveWaypoints();
		onNavigationChanged();
	}

	private void enterItem(String itemId) {
		WaypointMenuNavigation.State n = nav();
		n.enterItem(itemId, wWaypointsClient.waypointManager);
		wWaypointsClient.saveWaypoints();
		Waypoint wp = itemId != null ? wWaypointsClient.waypointManager.getById(itemId) : null;
		if (wp != null) {
			selectWaypoint(wp);
		}
		onNavigationChanged();
	}

	private boolean isOverFoldControl(ListEntry entry, double mouseX) {
		if (entry == null || entry.waypoint == null) {
			return false;
		}
		if (!entry.groupHeader && !entry.folderHeader) {
			return false;
		}
		int indentPixels = entry.indent * 14;
		int foldX0 = listLeft + listInnerPadding + indentPixels;
		int foldW = entry.folderHeader ? FOLDER_FOLD_BUTTON_W : GROUP_FOLD_BUTTON_W;
		return mouseX >= foldX0 && mouseX <= foldX0 + foldW;
	}

	private boolean handleListEntryDoubleClick(ListEntry entry) {
		if (entry == null || entry.waypoint == null) {
			return false;
		}
		Waypoint wp = entry.waypoint;
		if (wp.getType() == Waypoint.Type.FOLDER && entry.folderHeader) {
			if (foldedFolderIds.remove(wp.getId())) {
				setFolderAnimTarget(wp.getId(), true);
				persistFoldedFoldersForCurrentContext();
			}
			enterFolder(wp.getId());
			return true;
		}
		if (wp.getType() == Waypoint.Type.GROUP && entry.groupHeader) {
			if (foldedGroupIds.remove(wp.getId())) {
				setGroupAnimTarget(wp.getId(), true);
				persistFoldedGroupsForCurrentContext();
			}
			enterGroup(wp.getId());
			return true;
		}
		if (wp.getType() == Waypoint.Type.NORMAL || wp.getType() == Waypoint.Type.CLUMP) {
			enterItem(wp.getId());
			return true;
		}
		return false;
	}

	private String navigationCrumbText() {
		WaypointMenuNavigation.State n = nav();
		if (n == null || n.stack().isEmpty()) {
			return "All Waypoints";
		}
		StringBuilder sb = new StringBuilder("All Waypoints");
		for (WaypointMenuNavigation.Entry e : n.stack()) {
			if (e == null || e.id() == null) continue;
			Waypoint wp = wWaypointsClient.waypointManager.getById(e.id());
			String label = null;
			if (wp != null) {
				label = wp.getName() != null ? wp.getName().trim() : "";
				if (label.isBlank()) {
					if (wp.getType() == Waypoint.Type.NORMAL || wp.getType() == Waypoint.Type.CLUMP) {
						label = "(" + wp.getX() + ", " + wp.getY() + ", " + wp.getZ() + ")";
					} else if (wp.getType() == Waypoint.Type.FOLDER) {
						label = "Folder";
					} else if (wp.getType() == Waypoint.Type.GROUP) {
						label = "Group";
					} else {
						label = e.type().name();
					}
				}
			}
			if (label == null || label.isBlank()) {
				label = e.type().name();
			}
			sb.append(" > ").append(label);
		}
		return sb.toString();
	}

	private void maybeAddWaypointToActiveScope(Waypoint waypoint) {
		if (waypoint == null || waypoint.getId() == null) {
			return;
		}
		WaypointMenuNavigation.State n = nav();
		if (n == null) {
			return;
		}
		String folderId = null;
		String groupId = null;
		WaypointMenuNavigation.ScopeType type = n.activeType();
		if (type == WaypointMenuNavigation.ScopeType.FOLDER) {
			folderId = n.activeId();
		} else if (type == WaypointMenuNavigation.ScopeType.GROUP) {
			groupId = n.activeId();
		} else if (type == WaypointMenuNavigation.ScopeType.ITEM) {
			List<WaypointMenuNavigation.Entry> stack = n.stack();
			if (stack.size() >= 2) {
				WaypointMenuNavigation.Entry parent = stack.get(stack.size() - 2);
				if (parent != null && parent.type() == WaypointMenuNavigation.ScopeType.GROUP) {
					groupId = parent.id();
				} else if (parent != null && parent.type() == WaypointMenuNavigation.ScopeType.FOLDER) {
					folderId = parent.id();
				}
			}
		}
		if (folderId == null && groupId == null && passiveSelectedId != null) {
			Waypoint passive = wWaypointsClient.waypointManager.getById(passiveSelectedId);
			if (passive != null && passive.getType() == Waypoint.Type.FOLDER) {
				folderId = passive.getId();
			}
		}
		if (blockIfPartyLinkReadOnlyDestination(folderId, groupId)) {
			return;
		}
		if (groupId != null) {
			Waypoint group = wWaypointsClient.waypointManager.getById(groupId);
			if (group != null && group.getType() == Waypoint.Type.GROUP) {
				wWaypointsClient.waypointManager.addMemberToGroup(group, waypoint);
			}
			return;
		}
		if (folderId != null) {
			Waypoint folder = wWaypointsClient.waypointManager.getById(folderId);
			if (folder != null && folder.getType() == Waypoint.Type.FOLDER) {
				wWaypointsClient.waypointManager.addMemberToFolder(folder, waypoint);
			}
		}
	}

	private boolean maybeExitDeathsFolderAfterWaypointCreated(Waypoint created) {
		if (created == null || created.isDeathWaypoint()) {
			return false;
		}
		WaypointMenuNavigation.State n = nav();
		if (n == null || n.activeType() != WaypointMenuNavigation.ScopeType.FOLDER) {
			return false;
		}
		String folderId = n.activeId();
		if (!isDeathsFolderId(folderId)) {
			return false;
		}
		n.resetToRoot();
		return true;
	}

	private boolean maybeNavigateToContainerAfterWaypointCreated(Waypoint created) {
		if (created == null) {
			return false;
		}
		WaypointMenuNavigation.State n = nav();
		if (n == null || n.activeType() != WaypointMenuNavigation.ScopeType.ITEM) {
			return false;
		}

		List<WaypointMenuNavigation.Entry> before = new ArrayList<>(n.stack());

		String createdId = created.getId();
		String groupId = createdId != null ? wWaypointsClient.waypointManager.getGroupIdForWaypoint(createdId) : null;
		if (groupId != null) {
			n.enterGroup(groupId, wWaypointsClient.waypointManager);
		} else {
			String folderId = createdId != null ? wWaypointsClient.waypointManager.getFolderIdForWaypoint(createdId) : null;
			if (folderId != null) {
				n.enterFolder(folderId, wWaypointsClient.waypointManager);
			} else if (n.canGoBack()) {
				n.goBack();
			} else {
				n.resetToRoot();
			}
		}
		return !before.equals(n.stack());
	}

	void prepareResumeAfterChild(boolean createMode, String selectedId) {
		this.resumeCreateMode = createMode;
		this.resumeSelectedId = selectedId;
	}

	@Override
	protected void init() {
		LOGGER.info("WaypointListScreen.init called - width: {}, height: {}", this.width, this.height);

		boolean prevInitialized = nameField != null;
		String prevSelectedId = selected != null ? selected.getId() : null;
		String prevName = prevInitialized && nameField != null ? nameField.getValue() : null;
		String prevX = prevInitialized && xField != null ? xField.getValue() : null;
		String prevY = prevInitialized && yField != null ? yField.getValue() : null;
		String prevZ = prevInitialized && zField != null ? zField.getValue() : null;
		float prevHue = currentHueDeg;
		float prevSat = currentSaturation;
		float prevVal = currentValue;

		this.clearWidgets();
		GlassyDropdown.closeAnyMenu();

		if (!prevInitialized) {
			loadUndoHistoryForCurrentContextIfNeeded();
		}

		Minecraft mc = Minecraft.getInstance();
		float baseScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		final float TARGET_W = 980f;
		final float TARGET_H = 620f;
		float fitW = (float) actualW / TARGET_W;
		float fitH = (float) actualH / TARGET_H;
		float fitScale = Math.min(1.0f, Math.min(fitW, fitH));
		screenScale = Math.min(baseScale, fitScale);
		// Clamp to keep the menu usable even when the game window is extremely small.
		screenScale = Mth.clamp(screenScale, 0.25f, baseScale);
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));
		uiScale = 1.0f;
		listRowHeight = WwUiScale.s(LIST_ROW_HEIGHT, uiScale, 14);
		listRowGap = WwUiScale.s(LIST_ROW_GAP, uiScale, 2);
		listSpacing = listRowHeight + listRowGap;
		listInnerPadding = WwUiScale.s(LIST_INNER_PADDING, uiScale, 4);
		listScrollPadding = WwUiScale.s(LIST_SCROLL_PADDING, uiScale, 18);
		contextRowHeight = WwUiScale.s(CONTEXT_ROW_HEIGHT, uiScale, 12);
		contextPad = WwUiScale.s(CONTEXT_PAD, uiScale, 2);
		contextHpad = WwUiScale.s(CONTEXT_HPAD, uiScale, 4);

		int minDim = Math.min(this.width, this.height);
		int windowMargin = Math.max(8, Math.min(24, minDim / 18));
		windowWidth = Math.min(this.width - windowMargin * 2, 920);
		windowHeight = Math.min(this.height - windowMargin * 2, 560);
		windowLeft = (this.width - windowWidth) / 2;
		windowTop = (this.height - windowHeight) / 2;

		boolean compact = windowHeight < 420 || windowWidth < 720;
		int panelPadding = WwUiScale.s(compact ? 12 : 16, uiScale, 8);
		int headerHeight = WwUiScale.s(compact ? 16 : 18, uiScale, 12);
		int headerGap = WwUiScale.s(compact ? 6 : 8, uiScale, 4);
		int footerGap = WwUiScale.s(compact ? 6 : 8, uiScale, 4);

		listLeft = windowLeft + panelPadding;
		listWidth = Math.min(420, (int) Math.round(windowWidth * 0.40));
		detailsLeft = listLeft + listWidth + panelPadding;
		detailsWidth = windowLeft + windowWidth - panelPadding - detailsLeft;
		detailsTop = windowTop + panelPadding;

		int searchY = detailsTop + headerHeight + headerGap;
		int dimBtnW = WwUiScale.s(compact ? 112 : 124, uiScale, 92);
		int dimBtnH = WwUiScale.s(20, uiScale, 14);
		int dimGap = WwUiScale.s(6, uiScale, 3);
		int minSearchW = WwUiScale.s(compact ? 86 : 96, uiScale, 64);
		int minDimW = WwUiScale.s(compact ? 92 : 98, uiScale, 70);
		int dimW = dimBtnW;
		navState = wWaypointsClient.getWaypointMenuNavigationForCurrentContext();
		int backW = dimBtnH;
		int backGap = dimGap;
		int folderToggleW = dimBtnH;
		int folderToggleGap = dimGap;
		int searchW = listWidth - backW - backGap - folderToggleW - folderToggleGap - dimW - dimGap;
		if (searchW < minSearchW) {
			int deficit = minSearchW - searchW;
			int reduceDim = Math.min(deficit, Math.max(0, dimW - minDimW));
			dimW -= reduceDim;
			searchW = listWidth - backW - backGap - folderToggleW - folderToggleGap - dimW - dimGap;
			searchW = Math.max(40, searchW);
		}

		backButton = new GlassyButton(listLeft, searchY, backW, dimBtnH, Component.literal("←"), this::goBackNavigation, true);
		backButton.active = navState != null && navState.canGoBack();
		addRenderableWidget(backButton);

		folderToggleButton = new GlassyButton(listLeft + backW + backGap, searchY, folderToggleW, dimBtnH, Component.empty(), this::toggleAllFoldersFolded, true);
		addRenderableWidget(folderToggleButton);
		updateFolderToggleButtonState();

		int searchX = listLeft + backW + backGap + folderToggleW + folderToggleGap;
		searchBox = new EditBox(this.font, searchX, searchY, searchW, dimBtnH, Component.literal("Search"));
		searchBox.setHint(Component.literal("Search..."));
		searchBox.setResponder(query -> {
			applySearchFilter();
			rebuildList();
			updateFolderToggleButtonState();
		});
		addRenderableWidget(searchBox);

		menuDimension = DimensionOption.fromDimensionId(wWaypointsClient.getActiveDimensionId());
		dimensionButton = new GlassyDropdown<>(
			searchX + searchW + dimGap,
			searchY,
			dimW,
			dimBtnH,
			List.of(DimensionOption.values()),
			menuDimension,
			v -> v != null ? v.label : "",
			v -> v != null ? v.icon : null,
			value -> {
				menuDimension = value != null ? value : DimensionOption.OVERWORLD;
				wWaypointsClient.setWaypointMenuDimensionOverride(menuDimension.dimensionId);
				// Switching dimensions should feel like opening a fresh list: reset list state/selection/scroll.
				contextMenuOpen = false;
				draggingActive = false;
				draggingEntry = null;
				marqueeActive = false;
				marqueeDragging = false;
				loadFoldedGroupsForCurrentContext();
				loadFoldedFoldersForCurrentContext();
				navState = wWaypointsClient.getWaypointMenuNavigationForCurrentContext();
				if (backButton != null) {
					backButton.active = navState != null && navState.canGoBack();
				}
				updateFolderToggleButtonState();
				listScroll = 0.0;
				detailsScroll = 0.0;
				clearMultiSelection();
				selected = null;
				selectedSnapshot = null;
				dirty = false;
				enterCreateMode(true);
				applySearchFilter();
				rebuildList();
				updateActionButtons();
			}
		);
		addRenderableWidget(dimensionButton);
		updateFolderToggleButtonState();

		loadFoldedGroupsForCurrentContext();
		loadFoldedFoldersForCurrentContext();
		navState = wWaypointsClient.getWaypointMenuNavigationForCurrentContext();
		if (backButton != null) {
			backButton.active = navState != null && navState.canGoBack();
		}
		updateFolderToggleButtonState();

		sectionTitleY = Math.max(windowTop + WwUiScale.s(26, uiScale, 18), searchBox.getY() - WwUiScale.s(14, uiScale, 10));
		modeHintHeight = WwUiScale.s(compact ? 26 : 30, uiScale, 18);
		modeHintY = detailsTop + headerHeight + 2;

		int rowGap = WwUiScale.s(compact ? 4 : 6, uiScale, 3);
		listTop = searchBox.getY() + WwUiScale.s(28, uiScale, 20);
		int baseBtnH = WwUiScale.s(compact ? 18 : 20, uiScale, 14);
		int listControlsHeight = baseBtnH + rowGap;
		int availableListHeight = windowTop + windowHeight - panelPadding - footerGap - listControlsHeight - listTop;
		listHeight = Math.max(0, availableListHeight);

		int fieldHeight = WwUiScale.s(compact ? 18 : 20, uiScale, 14);
		int y = detailsTop + headerHeight + headerGap + modeHintHeight;

		nameField = new EditBox(this.font, detailsLeft, y, detailsWidth, fieldHeight, Component.literal("Name"));
		nameField.setHint(Component.empty());
		nameField.setSuggestion("");
		nameField.setCentered(true);
		nameField.setResponder(v -> {
			if (suppressFieldUpdates) {
				return;
			}
			if (selected == null && v != null && !v.isBlank()) {
				createDraftTouched = true;
			}
			if (selected != null) {
				String nextName = v != null ? v.trim() : "";
				String priorName = selected.getName() != null ? selected.getName() : "";
				if (isSelectedLockedIncludingContainers()) {
					if (nameField != null && !java.util.Objects.equals(v, priorName)) {
						suppressFieldUpdates = true;
						nameField.setValue(priorName);
						suppressFieldUpdates = false;
					}
					updateActionButtons();
					return;
				}
				if (!nextName.equals(priorName)) {
					pushUndoStateForEditIfNeeded("name");
					selected.setName(nextName);
				}
				if (selected.getType() == Waypoint.Type.CLUMP) {
					wWaypointsClient.waypointManager.markClumpDisplayNamesDirty();
				}
				markDirty();
				refreshListAfterNameEditIfNeeded();
			}
			updateActionButtons();
		});
		addRenderableWidget(nameField);
		y += fieldHeight + rowGap;

		int coordGap = 6;
		int coordWidth = (detailsWidth - coordGap * 2) / 3;
		xField = new EditBox(this.font, detailsLeft, y, coordWidth, fieldHeight, Component.empty());
		yField = new EditBox(this.font, detailsLeft + coordWidth + coordGap, y, coordWidth, fieldHeight, Component.empty());
		zField = new EditBox(this.font, detailsLeft + (coordWidth + coordGap) * 2, y, coordWidth, fieldHeight, Component.empty());
		xField.setHint(Component.empty());
		yField.setHint(Component.empty());
		zField.setHint(Component.empty());
		xField.setSuggestion("");
		yField.setSuggestion("");
		zField.setSuggestion("");
		xField.setCentered(true);
		yField.setCentered(true);
		zField.setCentered(true);
		xField.setResponder(v -> onCoordsChanged());
		yField.setResponder(v -> onCoordsChanged());
		zField.setResponder(v -> onCoordsChanged());
		addRenderableWidget(xField);
		addRenderableWidget(yField);
		addRenderableWidget(zField);
		y += fieldHeight + rowGap;

		// Customize header
		customizeHeaderY = y + rowGap;
		int copyBtnW = WwUiScale.s(110, uiScale, 84);
		int copyBtnH = baseBtnH;
		int copyBtnX = detailsLeft + detailsWidth - copyBtnW;
		int copyBtnY = customizeHeaderY - Math.max(0, (copyBtnH - 14) / 2) - 1;
		copyCoordsButton = new GlassyButton(copyBtnX, copyBtnY, copyBtnW, copyBtnH, Component.literal("Copy Coords"), this::copySelectedCoordsToClipboard, true);
		addRenderableWidget(copyCoordsButton);
		y += 14 + rowGap * 2;

		int btnH = baseBtnH;

		// Color picker
		int pickerGap = 6;
		hsvHueWidth = 14;
		int opacityW = 14;
		int opacityGap = 4;
		int extrasW = pickerGap + hsvHueWidth + pickerGap + (opacityW * 2) + opacityGap;
		int preferredPicker = compact ? 110 : 150;
		int maxPicker = Math.max(70, detailsWidth - extrasW);
		hsvSquareSize = Math.min(preferredPicker, maxPicker);
		hsvSquareX = detailsLeft;
		hsvSquareY = y;
		hsvHueX = hsvSquareX + hsvSquareSize + pickerGap;
		hsvHueY = hsvSquareY;

		customizePickerTotalW = hsvSquareSize + extrasW;
		customizeSettingsX = 0;
		customizeSettingsW = 0;

		// Bottom anchors: Create/Delete row
		int closeY = windowTop + windowHeight - 30;
		int createY = closeY - rowGap - btnH;
		int deleteY = createY - rowGap - btnH;

		int actionGap = 8;
		int deleteW = Math.min(110, Math.max(78, detailsWidth / 4));
		deleteButton = new GlassyButton(detailsLeft, createY, deleteW, btnH, Component.literal("Delete"), this::deleteSelected, true, GlassyButton.Style.DANGER);
		addRenderableWidget(deleteButton);

		createButton = new GlassyButton(detailsLeft + deleteW + actionGap, createY, Math.max(0, detailsWidth - deleteW - actionGap), btnH, Component.literal("Create"), this::primaryAction, true, GlassyButton.Style.PRIMARY);
		addRenderableWidget(createButton);

		// Properties (below the color picker)
		propertiesPanelLeft = detailsLeft;
		propertiesPanelTop = hsvSquareY + hsvSquareSize + 14;
		propertiesPanelWidth = customizePickerTotalW;
		propertiesPanelBottom = propertiesPanelTop;

		// Settings - scrollable (to the right of the color picker)
		int rightPanelGap = 10;
		detailsScrollLeft = detailsLeft + customizePickerTotalW + rightPanelGap;
		detailsScrollWidth = Math.max(0, detailsWidth - customizePickerTotalW - rightPanelGap);
		customizeSettingsX = detailsScrollLeft;
		customizeSettingsW = detailsScrollWidth;
		detailsScrollTop = hsvSquareY;
		detailsScrollBottom = Math.max(detailsScrollTop, deleteY - rowGap);
		detailsScrollWidgets.clear();
		detailsScrollColumns.clear();
		detailsScrollBaseY.clear();
		detailsScrollDesiredVisible.clear();
		detailsScrollDesiredActive.clear();
		detailsScroll = 0.0;
		settingsRowGap = rowGap;

		baseHsvSquareX = hsvSquareX;
		baseHsvHueX = hsvHueX;
		baseCustomizeSettingsX = customizeSettingsX;
		baseCustomizeSettingsW = customizeSettingsW;
		baseDetailsScrollLeft = detailsScrollLeft;
		baseDetailsScrollWidth = detailsScrollWidth;

		propertiesHeaderWidget = new SectionHeaderWidget(propertiesPanelLeft, propertiesPanelTop, Math.max(0, propertiesPanelWidth), 20, "Properties");
		addRenderableWidget(propertiesHeaderWidget);

		groupCollapseDistanceSlider = new RangedFloatSlider(propertiesPanelLeft, propertiesPanelTop, Math.max(0, propertiesPanelWidth), btnH,
			this::getSelectedGroupCollapseDistance,
			this::setSelectedGroupCollapseDistance,
			8.0f,
			128.0f,
			1.0f,
			this::groupCollapseDistanceLabel,
			wWaypointsClient.getConfig().groupCollapseDistance
		);
		addRenderableWidget(groupCollapseDistanceSlider);

		openClumpToggleButton = new GlassyButton(propertiesPanelLeft, propertiesPanelTop, Math.max(0, propertiesPanelWidth), btnH, openClumpLabel(), this::toggleOpenClump, true);
		addRenderableWidget(openClumpToggleButton);

		deleteOnArrivalToggleButton = new GlassyButton(propertiesPanelLeft, propertiesPanelTop, Math.max(0, propertiesPanelWidth), btnH, deleteOnArrivalLabel(), this::toggleDeleteOnArrival, true);
		addRenderableWidget(deleteOnArrivalToggleButton);

		labelHeaderWidget = new SectionHeaderWidget(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), 20, "Label");
		addRenderableWidget(labelHeaderWidget);
		registerDetailsScrollWidget(labelHeaderWidget, DetailsColumn.FULL);

		labelToggleRow = new ToggleRowWidget(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), btnH, "Label", this::isLabelEnabled, this::toggleLabelEnabled);
		addRenderableWidget(labelToggleRow);
		registerDetailsScrollWidget(labelToggleRow, DetailsColumn.FULL);

		labelTypeDropdown = new GlassyDropdown<>(
			detailsScrollLeft,
			detailsScrollTop,
			Math.max(0, detailsScrollWidth),
			btnH,
			List.of(Waypoint.LabelType.INITIAL, Waypoint.LabelType.TEXT, Waypoint.LabelType.ICON),
			normalizeLabelType(getCurrentEditLabelType()),
			v -> "Label Type: " + switch (v) {
				case TEXT -> "Text";
				case ICON -> "Icon";
				case INITIAL -> "Initial";
				default -> "Initial";
			},
			v -> setEditLabelType(normalizeLabelType(v)),
			GlassyDropdown.Style.EMBEDDED_ROW
		);
		addRenderableWidget(labelTypeDropdown);
		registerDetailsScrollWidget(labelTypeDropdown, DetailsColumn.FULL);

		iconButton = new IconPickerRowWidget(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), btnH, iconLabel(), this::toggleIcon);
		addRenderableWidget(iconButton);
		registerDetailsScrollWidget(iconButton, DetailsColumn.FULL);

		iconScaleSlider = new RangedFloatSlider(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), btnH,
			this::getSelectedIconScale,
			this::setSelectedIconScale,
			0.5f,
			4.0f,
			0.1f,
			this::labelScaleOverrideLabel,
			wWaypointsClient.getConfig().iconScale
		);
		addRenderableWidget(iconScaleSlider);
		registerDetailsScrollWidget(iconScaleSlider, DetailsColumn.FULL);

		showDistanceRow = new ToggleRowWidget(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), btnH, "Show Distance", this::getCurrentEditShowDistanceEffective, this::toggleShowDistance);
		addRenderableWidget(showDistanceRow);
		registerDetailsScrollWidget(showDistanceRow, DetailsColumn.FULL);

		labelFadeRangeSlider = new GlassyRangeSlider(
			detailsScrollLeft,
			detailsScrollTop,
			Math.max(0, detailsScrollWidth),
			btnH,
			0.0f,
			10.0f,
			0.1f,
			2.0f,
			this::getCurrentEditLabelFadeStartEffective,
			this::getCurrentEditLabelFadeEndEffective,
			this::setCurrentEditLabelFadeRange,
			this::labelFadeRangeLabel,
			this::defaultLabelFadeStartForSelected,
			this::defaultLabelFadeEndForSelected
		);
		addRenderableWidget(labelFadeRangeSlider);
		registerDetailsScrollWidget(labelFadeRangeSlider, DetailsColumn.FULL);

		settingsGroupSpacer = new SpacerWidget(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), Math.max(14, rowGap + 10));
		addRenderableWidget(settingsGroupSpacer);
		registerDetailsScrollWidget(settingsGroupSpacer, DetailsColumn.FULL);

		blockHeaderWidget = new SectionHeaderWidget(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), 20, "Block");
		addRenderableWidget(blockHeaderWidget);
		registerDetailsScrollWidget(blockHeaderWidget, DetailsColumn.FULL);

		blockToggleRow = new ToggleRowWidget(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), btnH, "Block", this::isBlockEnabled, this::toggleBlockEnabled);
		addRenderableWidget(blockToggleRow);
		registerDetailsScrollWidget(blockToggleRow, DetailsColumn.FULL);

		throughWallsRow = new ToggleRowWidget(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), btnH, "Render Through Walls", this::getCurrentEditRenderThroughWallsEffective, this::toggleRenderThroughBlocks);
		addRenderableWidget(throughWallsRow);
		registerDetailsScrollWidget(throughWallsRow, DetailsColumn.FULL);

		outlineThicknessSlider = new RangedFloatSlider(detailsScrollLeft, detailsScrollTop, Math.max(0, detailsScrollWidth), btnH,
			this::getSelectedOutlineThickness,
			this::setSelectedOutlineThickness,
			0.5f,
			6.0f,
			0.1f,
			this::outlineThicknessLabel,
			wWaypointsClient.getConfig().outlineThickness
		);
		addRenderableWidget(outlineThicknessSlider);
		registerDetailsScrollWidget(outlineThicknessSlider, DetailsColumn.FULL);

		layoutPropertiesWidgets();
		snapshotDetailsDesiredVisibility();
		layoutDetailsScrollWidgets();

		GlassyButton closeButton = new GlassyButton(
			windowLeft + windowWidth - panelPadding - 80,
			windowTop + windowHeight - 30,
			80,
			20,
			Component.literal("Close"),
			this::closeScreen,
			true
		);
		addRenderableWidget(closeButton);

		int listControlsY = listTop + listHeight + 8;

		boolean partyLinkEnabled = wWaypointsClient.isPartyLinkEnabled();
		partyClearButton = null;
		partyStopButton = null;
		if (partyLinkEnabled) {
			int buttonGap = 4;
			int baseWidth = Math.max(40, (listWidth - buttonGap * 2) / 3);
			int syncWidth = baseWidth;
			int clearWidth = baseWidth;
			int stopWidth = Math.max(40, listWidth - syncWidth - clearWidth - buttonGap * 2);
			clearUnlockedButton = new GlassyButton(listLeft, listControlsY, syncWidth, btnH, Component.literal("Sync"), () -> {
				if (this.minecraft == null) {
					return;
				}
				if (wWaypointsClient.getPartyLinkSync().isManualSyncActive()) {
					wWaypointsClient.getPartyLinkSync().cancelManualSync();
					return;
				}
				wWaypointsClient.getPartyLinkSync().forceSyncNow(this.minecraft);
			}, true);
			partyClearButton = new GlassyButton(listLeft + syncWidth + buttonGap, listControlsY, clearWidth, btnH, Component.literal("Clear Party Link"), () -> {
				if (this.minecraft == null) {
					return;
				}
				if (isPartyLinkReadOnlyActive()) {
					showPartyLinkReadOnlyToast();
					return;
				}
				Component title = Component.literal("Clear Party Link waypoints?");
				Component desc = Component.literal("This clears Party Link waypoints for all linked members.");
				ConfirmScreen confirm = new ConfirmScreen(confirmed -> {
					if (confirmed) {
						wWaypointsClient.getPartyLinkSync().requestClearFromUiConfirmed(this.minecraft);
					}
					this.minecraft.setScreen(this);
				}, title, desc);
				this.minecraft.setScreen(confirm);
			}, true);
			partyStopButton = new GlassyButton(listLeft + syncWidth + buttonGap + clearWidth + buttonGap, listControlsY, stopWidth, btnH, Component.literal("Stop Party Link"), () -> {
				if (this.minecraft == null) {
					return;
				}
				wWaypointsClient.getPartyLinkSync().stopSession(this.minecraft);
				this.init();
			}, true);
			addRenderableWidget(clearUnlockedButton);
			addRenderableWidget(partyClearButton);
			addRenderableWidget(partyStopButton);
		} else {
			clearUnlockedButton = new GlassyButton(listLeft, listControlsY, listWidth, btnH, Component.literal("Clear Unlocked"), () -> {
				if (this.minecraft == null) {
					return;
				}
				Component title = Component.literal("Clear unlocked waypoints?");
				Component desc = Component.literal("You can undo with Ctrl+Z.");
				ConfirmScreen confirm = new ConfirmScreen(confirmed -> {
					if (confirmed) {
						pushUndoState();
						wWaypointsClient.waypointManager.clearUnlocked();
						wWaypointsClient.saveWaypoints();
						enterCreateMode(true);
						applySearchFilter();
						rebuildList();
						updateActionButtons();
					}
					this.minecraft.setScreen(this);
				}, title, desc);
				this.minecraft.setScreen(confirm);
			}, true);
			addRenderableWidget(clearUnlockedButton);
		}

		applySearchFilter();
		rebuildList();

		String targetId = null;
		boolean restoreCreate = false;
		if (resumeSelectedId != null) {
			targetId = resumeSelectedId;
		} else if (resumeCreateMode) {
			restoreCreate = true;
		} else if (initialSelectedId != null) {
			targetId = initialSelectedId;
		} else if (prevSelectedId != null) {
			targetId = prevSelectedId;
		} else if (prevInitialized) {
			restoreCreate = true;
		}

		if (targetId != null) {
			Waypoint initial = wWaypointsClient.waypointManager.getById(targetId);
			if (initial != null) {
				selectWaypoint(initial);
			} else {
				restoreCreate = true;
			}
		}

		if (restoreCreate) {
			clearMultiSelection();
			selected = null;
			selectedSnapshot = null;
			dirty = false;
			suppressFieldUpdates = true;
			nameField.setValue(prevName != null ? prevName : "");
			xField.setValue(prevX != null ? prevX : "");
			yField.setValue(prevY != null ? prevY : "");
			zField.setValue(prevZ != null ? prevZ : "");
			suppressFieldUpdates = false;
			setCurrentHsv(prevHue, prevSat, prevVal, false);

			// Preserve the "create mode defaults" UX across screen re-inits (resize / GUI scale changes):
			// if the coord fields are blank, restore the current-player coordinate hints instead of falling back to X/Y/Z.
			if (this.minecraft != null && this.minecraft.player != null
				&& (prevX == null || prevX.isBlank())
				&& (prevY == null || prevY.isBlank())
				&& (prevZ == null || prevZ.isBlank())
			) {
				applyCreateCoordHints(wWaypointsClient.standingWaypointPos(this.minecraft.player));
			}
		} else if (selected == null && !prevInitialized) {
			if (initialCreatePreset != null) {
				enterCreateModeFromPreset(initialCreatePreset);
			} else if (initialCreatePos != null) {
				enterCreateModeAt(initialCreatePos);
			} else {
				enterCreateMode(true);
			}
		}
		resumeCreateMode = false;
		resumeSelectedId = null;

		updateActionButtons();
		editUndoCaptured = false;
		if (!prevInitialized && nameField != null) {
			setFocused(nameField);
			nameField.setFocused(true);
			nameField.setCursorPosition(nameField.getValue().length());
		}
	}

	@Override
	public void tick() {
		super.tick();
		boolean syncBusyNow = isPartySyncBusy();
		if (syncBusyNow != lastPartySyncBusyState) {
			lastPartySyncBusyState = syncBusyNow;
			updateActionButtons();
		}
		long now = System.currentTimeMillis();
		if (pendingDeleteCommitAtMs > 0L && now >= pendingDeleteCommitAtMs) {
			pendingDeleteCommitAtMs = 0L;
			deleteAnimStartAtMs.clear();
			java.util.List<Waypoint> toDelete = pendingDeleteSelection;
			pendingDeleteSelection = null;
			if (toDelete != null && !toDelete.isEmpty()) {
				deleteSelectionInternal(toDelete);
			}
		}
		if (refreshRequested) {
			refreshRequested = false;
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
		if (foldAnimationRebuildPending) {
			foldAnimationRebuildPending = false;
			rebuildList();
			updateActionButtons();
		}
		maybeAutoSave();
		refreshCreateCoordHintsFromPlayer();
		maybeRefreshLiveList(now);
	}

	private void maybeRefreshLiveList(long now) {
		if (now < nextLiveRefreshCheckAtMs) {
			return;
		}
		nextLiveRefreshCheckAtMs = now + 250L;
		long currentHash = computeLiveListHash();
		if (liveRefreshHash == Long.MIN_VALUE) {
			liveRefreshHash = currentHash;
			return;
		}
		if (currentHash == liveRefreshHash) {
			return;
		}
		liveRefreshHash = currentHash;
		if (dirty || draggingActive || contextMenuOpen) {
			refreshRequested = true;
			return;
		}
		applySearchFilter();
		rebuildList();
		updateActionButtons();
	}

	private long computeLiveListHash() {
		var manager = wWaypointsClient.waypointManager;
		if (manager == null) {
			return 0L;
		}
		long hash = 0xCBF29CE484222325L;
		for (Waypoint waypoint : manager.getWaypoints()) {
			if (waypoint == null) {
				continue;
			}
			hash = mixLiveHash(hash, waypoint.getId());
			hash = mixLiveHash(hash, waypoint.getType() != null ? waypoint.getType().ordinal() : -1);
			hash = mixLiveHash(hash, waypoint.getName());
			hash = mixLiveHash(hash, waypoint.getColor());
			hash = mixLiveHash(hash, waypoint.getX());
			hash = mixLiveHash(hash, waypoint.getY());
			hash = mixLiveHash(hash, waypoint.getZ());
			hash = mixLiveHash(hash, waypoint.getIconId());
			hash = mixLiveHash(hash, waypoint.isHidden() ? 1 : 0);
			hash = mixLiveHash(hash, waypoint.getDisplayMode() != null ? waypoint.getDisplayMode().ordinal() : -1);
			hash = mixLiveHash(hash, waypoint.getLabelType() != null ? waypoint.getLabelType().ordinal() : -1);
			hash = mixLiveHash(hash, waypoint.getIconLabelMode() != null ? waypoint.getIconLabelMode().ordinal() : -1);
			hash = mixLiveHash(hash, waypoint.getPartyLastEditorNode());
			hash = mixLiveHash(hash, waypoint.getPartyLastEditorUuid());
			hash = mixLiveHash(hash, waypoint.getPartyLastEditAtMs());
			String id = waypoint.getId();
			hash = mixLiveHash(hash, manager.getGroupIdForWaypoint(id));
			hash = mixLiveHash(hash, manager.getFolderIdForWaypoint(id));
			ClumpData clump = manager.getClumpData(id);
			if (clump != null) {
				hash = mixLiveHash(hash, clump.size());
				for (BlockPos pos : clump.getMembersByPos().keySet()) {
					if (pos == null) {
						continue;
					}
					hash = mixLiveHash(hash, pos.getX());
					hash = mixLiveHash(hash, pos.getY());
					hash = mixLiveHash(hash, pos.getZ());
				}
			}
		}
		return hash;
	}

	private static long mixLiveHash(long hash, String value) {
		if (value == null) {
			return (hash ^ 0x9E3779B97F4A7C15L) * 0x100000001B3L;
		}
		long out = hash;
		for (int i = 0; i < value.length(); i++) {
			out ^= value.charAt(i);
			out *= 0x100000001B3L;
		}
		return out;
	}

	private static long mixLiveHash(long hash, long value) {
		long out = hash ^ value;
		out *= 0x100000001B3L;
		return out;
	}

	@Override
	public void removed() {
		super.removed();
		persistUndoHistoryForCurrentContext();
	}

	public void onExternalNavigationChanged() {
		onNavigationChanged();
	}

	private static String undoHistoryContextKey() {
		String worldId = wWaypointsClient.getCurrentWorldId();
		String dimId = wWaypointsClient.getActiveDimensionId();
		String wid = (worldId == null || worldId.isBlank()) ? "unknown" : worldId;
		String dim = (dimId == null || dimId.isBlank()) ? "minecraft:overworld" : dimId;
		return wid + "|" + dim;
	}

	private void loadUndoHistoryForCurrentContextIfNeeded() {
		if (undoHistoryLoaded) {
			return;
		}
		undoHistoryLoaded = true;
		UndoHistory history = UNDO_HISTORY_BY_CONTEXT.get(undoHistoryContextKey());
		if (history == null) {
			return;
		}
		undoStack.clear();
		redoStack.clear();
		if (history.undoStack != null) {
			undoStack.addAll(history.undoStack);
		}
		if (history.redoStack != null) {
			redoStack.addAll(history.redoStack);
		}
	}

	private void persistUndoHistoryForCurrentContext() {
		if (undoStack.isEmpty() && redoStack.isEmpty()) {
			UNDO_HISTORY_BY_CONTEXT.remove(undoHistoryContextKey());
			return;
		}
		UNDO_HISTORY_BY_CONTEXT.put(undoHistoryContextKey(), new UndoHistory(new java.util.ArrayDeque<>(undoStack), new java.util.ArrayDeque<>(redoStack)));
	}

	public void requestRefresh() {
		refreshRequested = true;
	}

	private void refreshCreateCoordHintsFromPlayer() {
		if (selected != null || !createHintsActive) {
			return;
		}
		if (this.minecraft == null || this.minecraft.player == null) {
			return;
		}
		applyCreateCoordHints(wWaypointsClient.standingWaypointPos(this.minecraft.player));
	}

	private int sc(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	private int scCeil(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	private void applySearchFilter() {
		String query = currentSearchQuery();
		List<Waypoint> results;
		if (query == null || query.isBlank()) {
			results = wWaypointsClient.waypointManager.getWaypoints();
		} else {
			String queryLower = query.toLowerCase(Locale.ROOT).trim();
			String queryNormalized = normalizeSearchText(queryLower);
			results = wWaypointsClient.waypointManager.getWaypoints()
				.stream()
				.filter(wp -> waypointMatchesSearchQuery(wp, queryLower, queryNormalized))
				.toList();
		}

		filteredIds.clear();
		for (Waypoint wp : results) {
			if (wp.getType() == Waypoint.Type.NORMAL || wp.getType() == Waypoint.Type.CLUMP || wp.getType() == Waypoint.Type.GROUP || wp.getType() == Waypoint.Type.FOLDER) {
				filteredIds.add(wp.getId());
			}
		}
		if (isSearchActive()) {
			forceOpenSearchResultContainers();
		}
	}

	private void forceOpenSearchResultContainers() {
		for (Waypoint waypoint : wWaypointsClient.waypointManager.getWaypoints()) {
			if (waypoint == null) {
				continue;
			}
			String id = waypoint.getId();
			if (id == null) {
				continue;
			}
			if (waypoint.getType() == Waypoint.Type.FOLDER) {
				if (!filteredIds.contains(id) && !anyFolderMemberVisible(id, true)) {
					continue;
				}
				closingFolderIds.remove(id);
				folderAnimTargets.remove(id);
				folderAnimProgress.put(id, 1.0f);
				continue;
			}
			if (waypoint.getType() == Waypoint.Type.GROUP) {
				if (!filteredIds.contains(id) && !anyGroupMemberVisible(id, true)) {
					continue;
				}
				closingGroupIds.remove(id);
				groupAnimTargets.remove(id);
				groupAnimProgress.put(id, 1.0f);
			}
		}
	}

	private static String normalizeSearchText(String input) {
		if (input == null || input.isBlank()) {
			return "";
		}
		StringBuilder sb = new StringBuilder(input.length());
		for (int i = 0; i < input.length(); i++) {
			char c = input.charAt(i);
			if (Character.isLetterOrDigit(c)) {
				sb.append(Character.toLowerCase(c));
			}
		}
		return sb.toString();
	}

	private boolean textMatchesSearchQuery(String text, String queryLower, String queryNormalized) {
		if (text == null || text.isBlank()) {
			return false;
		}
		String lower = text.toLowerCase(Locale.ROOT);
		if (lower.contains(queryLower)) {
			return true;
		}
		if (!queryNormalized.isEmpty()) {
			String normalized = normalizeSearchText(lower);
			return !normalized.isEmpty() && normalized.contains(queryNormalized);
		}
		return false;
	}

	private boolean waypointMatchesSearchQuery(Waypoint waypoint, String queryLower, String queryNormalized) {
		if (waypoint == null) {
			return false;
		}
		if (textMatchesSearchQuery(waypoint.getName(), queryLower, queryNormalized)) {
			return true;
		}
		if (textMatchesSearchQuery(formatWaypointLabel(waypoint), queryLower, queryNormalized)) {
			return true;
		}
		// Provide a stable coordinate search key even when labels differ by punctuation/spacing.
		if (waypoint.getType() == Waypoint.Type.NORMAL || waypoint.getType() == Waypoint.Type.CLUMP) {
			String coordText = waypoint.getX() + "," + waypoint.getY() + "," + waypoint.getZ();
			if (textMatchesSearchQuery(coordText, queryLower, queryNormalized)) {
				return true;
			}
		}
		return false;
	}

	private WwConfig.WaypointMenuSortOrder currentSortOrder() {
		WwConfig cfg = wWaypointsClient.getConfig();
		return cfg != null && cfg.waypointMenuSortOrder != null
			? cfg.waypointMenuSortOrder
			: WwConfig.WaypointMenuSortOrder.PROXIMITY;
	}

	private void warnSortOverrideIfNeeded() {
		if (dragSortWarningShown || isCustomSortOrder()) {
			return;
		}
		WwConfig.WaypointMenuSortOrder order = currentSortOrder();
		String label = switch (order) {
			case ALPHABETICAL -> "Alphabetical";
			case CUSTOM -> "Custom";
			default -> "Proximity";
		};
		showStatusToast("List is sorted by " + label + ". Switch to Custom sort to reorder.");
		dragSortWarningShown = true;
	}

	private void refreshListAfterNameEditIfNeeded() {
		boolean filterActive = searchBox != null && !searchBox.getValue().isBlank();
		if (currentSortOrder() == WwConfig.WaypointMenuSortOrder.ALPHABETICAL || filterActive) {
			applySearchFilter();
			rebuildList();
		}
	}

	private BlockPos currentPlayerPos() {
		if (this.minecraft == null || this.minecraft.player == null) {
			return BlockPos.ZERO;
		}
		return this.minecraft.player.blockPosition();
	}

	private boolean groupVisibleInList(String groupId, boolean filterActive) {
		if (groupId == null) {
			return false;
		}
		if (!filterActive) {
			return true;
		}
		return filteredIds.contains(groupId) || anyGroupMemberVisible(groupId, true);
	}

	private boolean leafVisibleForSort(Waypoint leaf, boolean filterActive) {
		if (leaf == null) {
			return false;
		}
		if (leaf.getType() != Waypoint.Type.NORMAL && leaf.getType() != Waypoint.Type.CLUMP) {
			return false;
		}
		if (isHiddenInList(leaf)) {
			return false;
		}
		return !filterActive || filteredIds.contains(leaf.getId());
	}

	private long leafDistanceSqForSort(Waypoint leaf, BlockPos playerPos) {
		if (leaf == null || playerPos == null) {
			return Long.MAX_VALUE;
		}
		if (leaf.getType() == Waypoint.Type.CLUMP && wWaypointsClient.waypointManager.clumpAverageInto(leaf.getId(), tmpClumpAvg)) {
			double dx = tmpClumpAvg[0] - playerPos.getX();
			double dy = tmpClumpAvg[1] - playerPos.getY();
			double dz = tmpClumpAvg[2] - playerPos.getZ();
			double distSq = dx * dx + dy * dy + dz * dz;
			if (!Double.isFinite(distSq) || distSq >= (double) Long.MAX_VALUE) {
				return Long.MAX_VALUE;
			}
			return (long) Math.round(distSq);
		}
		BlockPos pos = leaf.getPosition();
		if (pos == null) {
			return Long.MAX_VALUE;
		}
		long dx = (long) pos.getX() - (long) playerPos.getX();
		long dy = (long) pos.getY() - (long) playerPos.getY();
		long dz = (long) pos.getZ() - (long) playerPos.getZ();
		return dx * dx + dy * dy + dz * dz;
	}

	private long groupMinLeafDistanceSqForSort(String groupId, BlockPos playerPos, boolean filterActive, java.util.Set<String> visiting) {
		if (groupId == null || playerPos == null) {
			return Long.MAX_VALUE;
		}
		if (visiting == null) {
			visiting = new java.util.HashSet<>();
		}
		if (!visiting.add(groupId)) {
			return Long.MAX_VALUE;
		}
		GroupData data = wWaypointsClient.waypointManager.getGroupData(groupId);
		long best = Long.MAX_VALUE;
		if (data != null) {
			for (String memberId : data.getMemberIds()) {
				if (memberId == null) continue;
				Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
				if (member == null) continue;
				if (member.getType() == Waypoint.Type.GROUP) {
					long sub = groupMinLeafDistanceSqForSort(member.getId(), playerPos, filterActive, visiting);
					if (sub < best) {
						best = sub;
					}
					continue;
				}
				if (!leafVisibleForSort(member, filterActive)) {
					continue;
				}
				long dist = leafDistanceSqForSort(member, playerPos);
				if (dist < best) {
					best = dist;
				}
			}
		}
		visiting.remove(groupId);
		return best != Long.MAX_VALUE ? best : Long.MAX_VALUE;
	}

	private long proximitySortDistanceSqForList(Waypoint waypoint, BlockPos playerPos, boolean filterActive) {
		if (waypoint == null) {
			return Long.MAX_VALUE;
		}
		if (waypoint.getType() == Waypoint.Type.GROUP) {
			return groupMinLeafDistanceSqForSort(waypoint.getId(), playerPos, filterActive, new java.util.HashSet<>());
		}
		return leafDistanceSqForSort(waypoint, playerPos);
	}

	private java.util.Comparator<Waypoint> proximityComparator(BlockPos playerPos, boolean filterActive) {
		BlockPos safe = playerPos != null ? playerPos : BlockPos.ZERO;
		return java.util.Comparator
			.comparingLong((Waypoint wp) -> proximitySortDistanceSqForList(wp, safe, filterActive))
			.thenComparing(Waypoint::getId);
	}

	private static int compareNaturalText(String a, String b) {
		if (a == null) {
			a = "";
		}
		if (b == null) {
			b = "";
		}
		int aLen = a.length();
		int bLen = b.length();
		int i = 0;
		int j = 0;
		while (i < aLen && j < bLen) {
			char ca = a.charAt(i);
			char cb = b.charAt(j);
			boolean da = Character.isDigit(ca);
			boolean db = Character.isDigit(cb);
			if (da && db) {
				int startA = i;
				int startB = j;
				while (i < aLen && Character.isDigit(a.charAt(i))) {
					i++;
				}
				while (j < bLen && Character.isDigit(b.charAt(j))) {
					j++;
				}
				int zeroA = startA;
				while (zeroA < i && a.charAt(zeroA) == '0') {
					zeroA++;
				}
				int zeroB = startB;
				while (zeroB < j && b.charAt(zeroB) == '0') {
					zeroB++;
				}
				int lenA = i - zeroA;
				int lenB = j - zeroB;
				if (lenA != lenB) {
					return lenA - lenB;
				}
				if (lenA == 0) {
					int zeroCmp = (i - startA) - (j - startB);
					if (zeroCmp != 0) {
						return zeroCmp;
					}
				} else {
					for (int k = 0; k < lenA; k++) {
						char na = a.charAt(zeroA + k);
						char nb = b.charAt(zeroB + k);
						if (na != nb) {
							return na - nb;
						}
					}
					int zeroCmp = (i - startA) - (j - startB);
					if (zeroCmp != 0) {
						return zeroCmp;
					}
				}
				continue;
			}
			int la = Character.toLowerCase(ca);
			int lb = Character.toLowerCase(cb);
			if (la != lb) {
				return la - lb;
			}
			i++;
			j++;
		}
		return (aLen - i) - (bLen - j);
	}

	private java.util.Comparator<Waypoint> alphabeticalComparator() {
		return (a, b) -> {
			String nameA = a != null ? a.getName() : "";
			String nameB = b != null ? b.getName() : "";
			nameA = nameA != null ? nameA.trim() : "";
			nameB = nameB != null ? nameB.trim() : "";
			boolean emptyA = nameA.isEmpty();
			boolean emptyB = nameB.isEmpty();
			if (emptyA != emptyB) {
				return emptyA ? -1 : 1;
			}
			int cmp = compareNaturalText(nameA, nameB);
			if (cmp != 0) {
				return cmp;
			}
			String idA = a != null ? a.getId() : "";
			String idB = b != null ? b.getId() : "";
			return idA.compareTo(idB);
		};
	}

	private List<Waypoint> sortProximityItems(List<Waypoint> items, BlockPos playerPos, boolean filterActive) {
		if (items == null || items.size() < 2) {
			return items;
		}
		List<Waypoint> sorted = new ArrayList<>(items);
		sorted.sort(proximityComparator(playerPos, filterActive));
		return sorted;
	}

	private List<Waypoint> sortAlphabeticalItems(List<Waypoint> items) {
		if (items == null || items.size() < 2) {
			return items;
		}
		List<Waypoint> sorted = new ArrayList<>(items);
		sorted.sort(alphabeticalComparator());
		return sorted;
	}

	private List<ListEntry> buildListEntries() {
		List<ListEntry> entries = new ArrayList<>();
		boolean filterActive = searchBox != null && !searchBox.getValue().isBlank();
		boolean proximitySort = currentSortOrder() == WwConfig.WaypointMenuSortOrder.PROXIMITY;
		boolean alphabeticalSort = currentSortOrder() == WwConfig.WaypointMenuSortOrder.ALPHABETICAL;
		BlockPos playerPos = currentPlayerPos();
		WaypointMenuNavigation.State n = nav();
		if (n != null && n.sanitize(wWaypointsClient.waypointManager)) {
			wWaypointsClient.saveWaypoints();
			updateBackButtonState();
			updateFolderToggleButtonState();
		}

		boolean partyLinkVisible = shouldShowPartyLinkInUi();
		if (!partyLinkVisible && n != null && isNavigationInPartyLinkScope(n)) {
			n.resetToRoot();
			wWaypointsClient.saveWaypoints();
			updateBackButtonState();
			updateFolderToggleButtonState();
		}

		WaypointMenuNavigation.ScopeType scope = n != null ? n.activeType() : WaypointMenuNavigation.ScopeType.ROOT;
		String scopeId = n != null ? n.activeId() : null;
		if (scope == WaypointMenuNavigation.ScopeType.FOLDER && scopeId != null) {
			appendFolderMembers(entries, scopeId, filterActive, 0, proximitySort, alphabeticalSort, playerPos);
			return entries;
		}
		if (scope == WaypointMenuNavigation.ScopeType.GROUP && scopeId != null) {
			String folderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(scopeId);
			List<Waypoint> members = wWaypointsClient.waypointManager.getGroupMembers(scopeId);
			if (proximitySort || alphabeticalSort) {
				List<Waypoint> visibleMembers = new ArrayList<>();
				for (Waypoint member : members) {
					if (member == null) continue;
					if (member.getType() == Waypoint.Type.GROUP) {
						if (groupVisibleInList(member.getId(), filterActive)) {
							visibleMembers.add(member);
						}
						continue;
					}
					if (filterActive && !filteredIds.contains(member.getId())) continue;
					visibleMembers.add(member);
				}
				members = proximitySort
					? sortProximityItems(visibleMembers, playerPos, filterActive)
					: sortAlphabeticalItems(visibleMembers);
			}
			for (Waypoint member : members) {
				if (member == null) continue;
				if (member.getType() == Waypoint.Type.GROUP) {
					appendGroup(entries, member.getId(), folderId, filterActive, 0, proximitySort, alphabeticalSort, playerPos);
					continue;
				}
				if (filterActive && !filteredIds.contains(member.getId())) continue;
				entries.add(new ListEntry(member, scopeId, folderId, 0, false, false));
			}
			return entries;
		}
		if (scope == WaypointMenuNavigation.ScopeType.ITEM && scopeId != null) {
			Waypoint item = wWaypointsClient.waypointManager.getById(scopeId);
			if (item != null && (item.getType() == Waypoint.Type.NORMAL || item.getType() == Waypoint.Type.CLUMP)) {
				String groupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(scopeId);
				String folderId = groupId != null ? wWaypointsClient.waypointManager.getFolderIdForWaypoint(groupId) : wWaypointsClient.waypointManager.getFolderIdForWaypoint(scopeId);
				if (!filterActive || filteredIds.contains(scopeId)) {
					entries.add(new ListEntry(item, groupId, folderId, 0, false, false));
				}
			}
			return entries;
		}

		List<Waypoint> all = wWaypointsClient.waypointManager.getWaypoints();

		if (alphabeticalSort) {
			List<Waypoint> folders = new ArrayList<>();
			for (Waypoint waypoint : all) {
				if (waypoint == null || waypoint.getType() != Waypoint.Type.FOLDER) {
					continue;
				}
				if (!partyLinkVisible && wWaypointsClient.isPartyLinkFolder(waypoint)) {
					continue;
				}
				folders.add(waypoint);
			}
			folders = sortAlphabeticalItems(folders);
			for (Waypoint folder : folders) {
				appendFolder(entries, folder, filterActive, proximitySort, alphabeticalSort, playerPos);
			}
		} else {
			Waypoint deathsFolder = null;
			for (int i = 0; i < all.size(); i++) {
				Waypoint waypoint = all.get(i);
				if (waypoint == null || waypoint.getType() != Waypoint.Type.FOLDER) continue;
				if (wWaypointsClient.isSystemDeathsFolder(waypoint)) {
					deathsFolder = waypoint;
				}
			}

			for (int i = 0; i < all.size(); i++) {
				Waypoint waypoint = all.get(i);
				if (waypoint == null || waypoint.getType() != Waypoint.Type.FOLDER) {
					continue;
				}
				if (!partyLinkVisible && wWaypointsClient.isPartyLinkFolder(waypoint)) {
					continue;
				}
				if (wWaypointsClient.isSystemDeathsFolder(waypoint)) {
					continue;
				}
				appendFolder(entries, waypoint, filterActive, proximitySort, alphabeticalSort, playerPos);
			}
			if (deathsFolder != null) {
				appendFolder(entries, deathsFolder, filterActive, proximitySort, alphabeticalSort, playerPos);
			}
		}

		if (proximitySort || alphabeticalSort) {
			List<Waypoint> proximityItems = new ArrayList<>();
			for (Waypoint waypoint : all) {
				if (waypoint == null) {
					continue;
				}
				if (waypoint.getType() == Waypoint.Type.FOLDER || waypoint.getType() == Waypoint.Type.TRAP) {
					continue;
				}
				if (wWaypointsClient.waypointManager.getFolderIdForWaypoint(waypoint.getId()) != null) {
					continue;
				}
				if (waypoint.getType() == Waypoint.Type.GROUP) {
					if (groupVisibleInList(waypoint.getId(), filterActive)) {
						proximityItems.add(waypoint);
					}
					continue;
				}
				if (wWaypointsClient.waypointManager.getGroupIdForWaypoint(waypoint.getId()) != null) {
					continue;
				}
				if (filterActive && !filteredIds.contains(waypoint.getId())) {
					continue;
				}
				proximityItems.add(waypoint);
			}
			List<Waypoint> sorted = proximitySort
				? sortProximityItems(proximityItems, playerPos, filterActive)
				: sortAlphabeticalItems(proximityItems);
			for (Waypoint waypoint : sorted) {
				if (waypoint == null) continue;
				if (waypoint.getType() == Waypoint.Type.GROUP) {
					appendGroup(entries, waypoint.getId(), null, filterActive, 0, proximitySort, alphabeticalSort, playerPos);
				} else {
					entries.add(new ListEntry(waypoint, null, null, 0, false, false));
				}
			}
		} else {
			for (int i = 0; i < all.size(); i++) {
				Waypoint waypoint = all.get(i);
				if (waypoint == null) {
					continue;
				}
				if (waypoint.getType() == Waypoint.Type.FOLDER) {
					continue;
				}
				if (wWaypointsClient.waypointManager.getFolderIdForWaypoint(waypoint.getId()) != null) {
					continue;
				}
				if (waypoint.getType() == Waypoint.Type.GROUP) {
					appendGroup(entries, waypoint.getId(), null, filterActive, 0, proximitySort, alphabeticalSort, playerPos);
					continue;
				}
				if (!filteredIds.contains(waypoint.getId())) {
					continue;
				}
				if (wWaypointsClient.waypointManager.getGroupIdForWaypoint(waypoint.getId()) != null) {
					continue;
				}
				if (waypoint.getType() == Waypoint.Type.TRAP) {
					continue;
				}
				entries.add(new ListEntry(waypoint, null, null, 0, false, false));
			}
		}

		return entries;
	}

	private void appendFolder(List<ListEntry> out, Waypoint folder, boolean filterActive, boolean proximitySort, boolean alphabeticalSort, BlockPos playerPos) {
		if (out == null || folder == null || folder.getType() != Waypoint.Type.FOLDER) {
			return;
		}
		boolean memberVisible = anyFolderMemberVisible(folder.getId(), filterActive);
		if (!filteredIds.contains(folder.getId()) && !memberVisible) {
			return;
		}
		out.add(new ListEntry(folder, null, folder.getId(), 0, false, true));

		boolean hidden = isHiddenInList(folder);
		boolean folded = hidden
			|| (!filterActive && foldedFolderIds.contains(folder.getId()) && !closingFolderIds.contains(folder.getId()));
		if (hidden) {
			return;
		}
		if (folded) {
			return;
		}
		appendFolderMembers(out, folder.getId(), filterActive, 1, proximitySort, alphabeticalSort, playerPos);
	}

	private void appendFolderMembers(List<ListEntry> out, String folderId, boolean filterActive, int baseIndent, boolean proximitySort, boolean alphabeticalSort, BlockPos playerPos) {
		if (folderId == null) {
			return;
		}
		FolderData data = wWaypointsClient.waypointManager.getFolderData(folderId);
		if (data == null) {
			return;
		}
		List<Waypoint> members = new ArrayList<>();
		for (String memberId : data.getMemberIds()) {
			if (memberId == null) {
				continue;
			}
			Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
			if (member == null || member.getType() == Waypoint.Type.TRAP || member.getType() == Waypoint.Type.FOLDER) {
				continue;
			}
			if (member.getType() == Waypoint.Type.GROUP) {
				if (groupVisibleInList(member.getId(), filterActive)) {
					members.add(member);
				}
				continue;
			}
			if (filterActive && !filteredIds.contains(member.getId())) {
				continue;
			}
			members.add(member);
		}
		if (proximitySort) {
			members = sortProximityItems(members, playerPos, filterActive);
		} else if (alphabeticalSort) {
			members = sortAlphabeticalItems(members);
		}
		for (Waypoint member : members) {
			if (member == null) {
				continue;
			}
			if (member.getType() == Waypoint.Type.GROUP) {
				appendGroup(out, member.getId(), folderId, filterActive, baseIndent, proximitySort, alphabeticalSort, playerPos);
			} else {
				out.add(new ListEntry(member, null, folderId, baseIndent, false, false));
			}
		}
	}

	private void appendGroup(List<ListEntry> out, String groupId, String folderId, boolean filterActive, int baseIndent, boolean proximitySort, boolean alphabeticalSort, BlockPos playerPos) {
		if (groupId == null) {
			return;
		}
		Waypoint group = wWaypointsClient.waypointManager.getById(groupId);
		if (group == null || group.getType() != Waypoint.Type.GROUP) {
			return;
		}
		boolean memberVisible = anyGroupMemberVisible(groupId, filterActive);
		if (!filteredIds.contains(groupId) && !memberVisible) {
			return;
		}
		out.add(new ListEntry(group, groupId, folderId, baseIndent, true, false));

		boolean hidden = isHiddenInList(group);
		boolean folded = hidden
			|| (!filterActive && foldedGroupIds.contains(groupId) && !closingGroupIds.contains(groupId));
		if (hidden) {
			return;
		}
		if (folded) {
			return;
		}
		List<Waypoint> members = wWaypointsClient.waypointManager.getGroupMembers(groupId);
		if (proximitySort || alphabeticalSort) {
			List<Waypoint> visibleMembers = new ArrayList<>();
			for (Waypoint member : members) {
				if (member == null) {
					continue;
				}
				if (member.getType() == Waypoint.Type.GROUP) {
					if (groupVisibleInList(member.getId(), filterActive)) {
						visibleMembers.add(member);
					}
					continue;
				}
				if (filterActive && !filteredIds.contains(member.getId())) {
					continue;
				}
				visibleMembers.add(member);
			}
			members = proximitySort
				? sortProximityItems(visibleMembers, playerPos, filterActive)
				: sortAlphabeticalItems(visibleMembers);
		}
		for (Waypoint member : members) {
			if (member == null) {
				continue;
			}
			if (member.getType() == Waypoint.Type.GROUP) {
				appendGroup(out, member.getId(), folderId, filterActive, baseIndent + 1, proximitySort, alphabeticalSort, playerPos);
				continue;
			}
			if (filterActive && !filteredIds.contains(member.getId())) {
				continue;
			}
			out.add(new ListEntry(member, groupId, folderId, baseIndent + 1, false, false));
		}
	}

	// Group view always shows the group's members in the list.

	private boolean anyGroupMemberVisible(String groupId, boolean filterActive) {
		return anyGroupMemberVisible(groupId, filterActive, new java.util.HashSet<>());
	}

	private boolean anyGroupMemberVisible(String groupId, boolean filterActive, java.util.Set<String> visiting) {
		if (groupId == null) {
			return false;
		}
		if (visiting == null) {
			visiting = new java.util.HashSet<>();
		}
		if (!visiting.add(groupId)) {
			return false;
		}
		List<Waypoint> members = wWaypointsClient.waypointManager.getGroupMembers(groupId);
		for (Waypoint member : members) {
			if (member == null) {
				continue;
			}
			if (filteredIds.contains(member.getId())) {
				visiting.remove(groupId);
				return true;
			}
			if (member.getType() == Waypoint.Type.GROUP && anyGroupMemberVisible(member.getId(), filterActive, visiting)) {
				visiting.remove(groupId);
				return true;
			}
		}
		visiting.remove(groupId);
		return false;
	}

	private boolean anyFolderMemberVisible(String folderId, boolean filterActive) {
		if (folderId == null) {
			return false;
		}
		FolderData data = wWaypointsClient.waypointManager.getFolderData(folderId);
		if (data == null) {
			return false;
		}
		for (String memberId : data.getMemberIds()) {
			if (memberId == null) {
				continue;
			}
			if (filteredIds.contains(memberId)) {
				return true;
			}
			Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
			if (member != null && member.getType() == Waypoint.Type.GROUP) {
				if (filteredIds.contains(member.getId()) || anyGroupMemberVisible(member.getId(), filterActive)) {
					return true;
				}
			}
		}
		return false;
	}

	private boolean onListEntryClick(ListEntry entry, double mouseX) {
		pendingMultiSelectClick = false;
		pendingMultiSelectId = null;
		if (entry != null && (entry.groupHeader || entry.folderHeader) && entry.waypoint != null) {
			int indentPixels = entry.indent * 14;
			int foldX0 = listLeft + listInnerPadding + indentPixels;
			int foldW = entry.folderHeader ? FOLDER_FOLD_BUTTON_W : GROUP_FOLD_BUTTON_W;
			if (mouseX >= foldX0 && mouseX <= foldX0 + foldW) {
				if (isSearchActive()) {
					return true;
				}
				if (isHiddenInList(entry.waypoint)) {
					return true;
				}
				String id = entry.waypoint.getId();
				if (entry.folderHeader) {
					boolean wasFolded = foldedFolderIds.contains(id);
					if (wasFolded) {
						foldedFolderIds.remove(id);
						closingFolderIds.remove(id);
						persistFoldedFoldersForCurrentContext();
						setFolderAnimTarget(id, true);
						applySearchFilter();
						rebuildList();
						updateActionButtons();
					} else {
						closingFolderIds.add(id);
						setFolderAnimTarget(id, false);
					}
					wWaypointsClient.saveWaypoints();
				} else {
					boolean wasFolded = foldedGroupIds.contains(id);
					if (wasFolded) {
						foldedGroupIds.remove(id);
						closingGroupIds.remove(id);
						persistFoldedGroupsForCurrentContext();
						setGroupAnimTarget(id, true);
						applySearchFilter();
						rebuildList();
						updateActionButtons();
					} else {
						closingGroupIds.add(id);
						setGroupAnimTarget(id, false);
					}
					wWaypointsClient.saveWaypoints();
				}
				return true;
			}
		}
		Waypoint waypoint = entry.waypoint;
		if (waypoint != null && wWaypointsClient.isPartyLinkFolder(waypoint)) {
			if (isPartyLinkInviteButtonHit(mouseX)) {
				PartyLinkSync partySync = wWaypointsClient.getPartyLinkSync();
				if (partySync != null && this.minecraft != null) {
					partySync.inviteParty(this.minecraft);
				}
				return true;
			}
			clearMultiSelection();
			setPassiveSelectedId(waypoint.getId());
			selected = null;
			selectedSnapshot = null;
			dirty = false;
			editUndoCaptured = false;
			updateActionButtons();
			rebuildList();
			return true;
		}
		boolean shift = isShiftDown();
		if (shift) {
			if (waypoint != null) {
				if (selected != null && multiSelectedIds.isEmpty()) {
					if (isPartyLinkSelectionScope(selected) != isPartyLinkSelectionScope(waypoint)) {
						showStatusToast("Party Link multi-select cannot mix inside/outside items.");
						return false;
					}
					multiSelectedIds.add(selected.getId());
				}
				if (!canAddToMultiSelection(waypoint)) {
					return false;
				}
				if (!multiSelectedIds.contains(waypoint.getId())) {
					multiSelectedIds.add(waypoint.getId());
				}
				updateActionButtons();
				rebuildList();
			}
			return false;
		}
		if (waypoint != null && multiSelectedIds.size() > 1 && multiSelectedIds.contains(waypoint.getId())) {
			pendingMultiSelectClick = true;
			pendingMultiSelectId = waypoint.getId();
			selectWaypoint(waypoint);
			return true;
		}
		clearMultiSelection();
		selectWaypoint(waypoint);
		return true;
	}

	private void startMarqueeSelection(double mouseX, double mouseY) {
		marqueeActive = true;
		marqueeDragging = false;
		marqueeAdditive = isShiftDown();
		marqueeStartX = (int) mouseX;
		marqueeStartY = (int) mouseY;
		marqueeEndX = marqueeStartX;
		marqueeEndY = marqueeStartY;
		marqueeStartContentY = (mouseY - listTop) + listScroll;
		marqueeEndContentY = marqueeStartContentY;

		marqueeBaseSelectedIds.clear();
		if (marqueeAdditive) {
			marqueeBaseSelectedIds.addAll(multiSelectedIds);
		} else {
			clearMultiSelection();
		}
	}

	private void updateMarquee(double mouseX, double mouseY) {
		marqueeEndX = (int) mouseX;
		marqueeEndY = (int) mouseY;
		marqueeEndContentY = (mouseY - listTop) + listScroll;
		int dist = Math.abs(marqueeEndX - marqueeStartX) + Math.abs(marqueeEndY - marqueeStartY);
		if (dist > 3) {
			marqueeDragging = true;
		}
		if (marqueeDragging) {
			applyMarqueeSelection();
		}
	}

	private void finishMarqueeSelection() {
		if (!marqueeDragging) {
			if (!marqueeAdditive) {
				clearMultiSelection();
			}
		} else {
			applyMarqueeSelection();
		}
		marqueeActive = false;
		marqueeDragging = false;
	}

	private void applyMarqueeSelection() {
		int minX = Math.min(marqueeStartX, marqueeEndX);
		int maxX = Math.max(marqueeStartX, marqueeEndX);
		double minY = Math.min(marqueeStartContentY, marqueeEndContentY);
		double maxY = Math.max(marqueeStartContentY, marqueeEndContentY);

		multiSelectedIds.clear();
		multiSelectedIds.addAll(marqueeBaseSelectedIds);
		Boolean scopeIsPartyLink = null;
		for (String id : multiSelectedIds) {
			Waypoint base = wWaypointsClient.waypointManager.getById(id);
			if (base == null) continue;
			scopeIsPartyLink = isPartyLinkSelectionScope(base);
			break;
		}
		boolean skippedMixed = false;
		for (int i = 0; i < listEntries.size(); i++) {
			ListEntry entry = listEntries.get(i);
			if (entry == null) {
				continue;
			}
			if (entry.waypoint == null) {
				continue;
			}

			double rowTop = i * (double) listSpacing;
			double rowBottom = rowTop + listRowHeight;
			boolean intersects = maxX >= listLeft && minX <= (listLeft + listWidth) && maxY >= rowTop && minY <= rowBottom;
			if (intersects) {
				boolean candidateScope = isPartyLinkSelectionScope(entry.waypoint);
				if (scopeIsPartyLink == null) {
					scopeIsPartyLink = candidateScope;
				}
				if (candidateScope != scopeIsPartyLink) {
					skippedMixed = true;
					continue;
				}
				multiSelectedIds.add(entry.waypoint.getId());
			}
		}
		if (skippedMixed) {
			showStatusToast("Party Link multi-select cannot mix inside/outside items.");
		}
		updateActionButtons();
	}

	private int rowTopForIndex(int index) {
		ensureLayoutCache();
		if (layoutRowTops == null || index < 0 || index >= layoutRowTops.length) {
			return (int) Math.round(listTop - listScroll + index * listSpacing);
		}
		return (int) Math.round(layoutRowTops[index]);
	}

	private void toggleMultiSelect(Waypoint waypoint) {
		if (waypoint == null) {
			return;
		}
		String id = waypoint.getId();
		if (multiSelectedIds.contains(id)) {
			multiSelectedIds.remove(id);
		} else {
			if (!canAddToMultiSelection(waypoint)) {
				return;
			}
			multiSelectedIds.add(id);
		}
		updateActionButtons();
		rebuildList();
	}

	private void clearMultiSelection() {
		if (multiSelectedIds.isEmpty()) {
			return;
		}
		multiSelectedIds.clear();
		updateActionButtons();
		rebuildList();
	}

	private void setPassiveSelectedId(String waypointId) {
		passiveSelectedId = (waypointId != null && !waypointId.isBlank()) ? waypointId : null;
	}

	private boolean canAddToMultiSelection(Waypoint candidate) {
		if (candidate == null) {
			return false;
		}
		Boolean existingScope = null;
		for (String id : multiSelectedIds) {
			Waypoint existing = wWaypointsClient.waypointManager.getById(id);
			if (existing == null) {
				continue;
			}
			existingScope = isPartyLinkSelectionScope(existing);
			break;
		}
		if (existingScope == null && selected != null) {
			existingScope = isPartyLinkSelectionScope(selected);
		}
		if (existingScope != null && existingScope.booleanValue() != isPartyLinkSelectionScope(candidate)) {
			showStatusToast("Party Link multi-select cannot mix inside/outside items.");
			return false;
		}
		return true;
	}

	private boolean isPartyLinkSelectionScope(Waypoint waypoint) {
		if (waypoint == null || !wWaypointsClient.isPartyLinkEnabled()) {
			return false;
		}
		return wWaypointsClient.isPartyLinkFolder(waypoint) || wWaypointsClient.isInPartyLinkFolder(waypoint);
	}

	private boolean isShiftDown() {
		if (this.minecraft == null) {
			return false;
		}
		Window window = this.minecraft.getWindow();
		return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT)
			|| InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	private GlassyDropdown<MultiAction> buildMultiActionButton(List<MultiAction> actions) {
		List<MultiAction> values = actions.isEmpty() ? List.of(MultiAction.GROUP) : actions;
		int rightWidth = actionDeleteWidth + actionGap + actionApplyWidth;
		int width = Math.max(0, listWidth - rightWidth - actionGap);
		GlassyDropdown<MultiAction> button = new GlassyDropdown<>(
			listLeft,
			actionRowY,
			width,
			actionRowHeight,
			values,
			multiAction,
			action -> action != null ? ("Action: " + action.label) : "",
			value -> multiAction = value
		);
		if (!actions.isEmpty() && !actions.contains(multiAction)) {
			multiAction = actions.get(0);
			button.setValue(multiAction);
		}
		button.active = !actions.isEmpty();
		lastMultiActions = new ArrayList<>(actions);
		return button;
	}

	private void refreshMultiActionButton(List<MultiAction> actions) {
		if (multiActionButton != null && actions.equals(lastMultiActions)) {
			if (!actions.isEmpty() && !actions.contains(multiAction)) {
				multiAction = actions.get(0);
				multiActionButton.setValue(multiAction);
			}
			multiActionButton.active = !actions.isEmpty();
			return;
		}
		if (multiActionButton != null) {
			this.removeWidget(multiActionButton);
		}
		multiActionButton = buildMultiActionButton(actions);
		addRenderableWidget(multiActionButton);
	}

	private void applyMultiAction() {
		applyMultiAction(multiAction, getMultiSelectedWaypoints());
	}

	private void applyMultiAction(MultiAction action, List<Waypoint> selection) {
		List<MultiAction> options = getAvailableMultiActions(selection);
		if (options.isEmpty() || selection.isEmpty()) {
			return;
		}
		if (blockIfPartyLinkReadOnlySelection(selection)) {
			return;
		}
		if (!options.contains(action)) {
			action = options.get(0);
		}

		String commonGroupId = commonGroupId(selection);
		Waypoint result = null;
		if (action == MultiAction.CONNECT && selection.size() == 2) {
			result = wWaypointsClient.waypointManager.connectWaypoints(selection.get(0), selection.get(1));
		} else if (action == MultiAction.GROUP) {
			result = wWaypointsClient.waypointManager.createGroup("", selection);
		}

		if (result == null) {
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		if (result.getType() == Waypoint.Type.GROUP && cfg != null && cfg.groupDefaults != null) {
			WwConfig.TypeDefaults d = cfg.groupDefaults;
			result.setDisplayMode(d.displayMode != null ? d.displayMode : Waypoint.DisplayMode.LABEL_ONLY);
			boolean useStylist = !d.overrideLabelStylist;
			Waypoint.LabelType lt = useStylist
				? ((cfg.defaultLabelType != null && cfg.defaultLabelType != Waypoint.LabelType.NONE) ? cfg.defaultLabelType : Waypoint.LabelType.INITIAL)
				: ((d.labelType != null && d.labelType != Waypoint.LabelType.NONE) ? d.labelType : Waypoint.LabelType.TEXT);
			result.setLabelType(lt);
			if (useStylist) {
				result.clearShowDistanceOverride();
			} else {
				result.setShowDistanceOverride(d.showDistance);
			}
			result.setRenderThroughWallsOverride(d.blockThroughWalls);
			if (d.outlineOpacityPercent >= 0) result.setOutlineOpacityPercentOverride(d.outlineOpacityPercent); else result.clearOutlineOpacityPercentOverride();
			if (d.fillOpacityPercent >= 0) result.setFillOpacityPercentOverride(d.fillOpacityPercent); else result.clearFillOpacityPercentOverride();
			if (d.outlineThickness != null && Float.isFinite(d.outlineThickness)) {
				result.setOutlineThicknessOverride(d.outlineThickness);
			} else {
				result.clearOutlineThicknessOverride();
			}
			if (!useStylist && d.iconScale != null && Float.isFinite(d.iconScale)) {
				result.setIconScaleOverride(d.iconScale);
			} else {
				result.clearIconScaleOverride();
			}
			if (d.colorRule == WwConfig.DefaultColorRule.FIXED) {
				result.setColor(d.fixedColorRgb);
			} else if (d.colorRule == WwConfig.DefaultColorRule.RANDOM) {
				result.setColor(wWaypointsClient.pickNewWaypointColor(Waypoint.Type.GROUP));
			}
		}
		if (commonGroupId != null && action != MultiAction.GROUP) {
			Waypoint group = wWaypointsClient.waypointManager.getById(commonGroupId);
			if (group != null && group.getType() == Waypoint.Type.GROUP) {
				wWaypointsClient.waypointManager.addMemberToGroup(group, result);
			}
		}
		wWaypointsClient.saveWaypoints();
		applySearchFilter();
		clearMultiSelection();
		selectWaypoint(result);
	}

	private void combineSelectedClumps(List<Waypoint> selection) {
		if (selection == null || selection.size() < 2) {
			return;
		}
		if (blockIfPartyLinkReadOnlySelection(selection)) {
			return;
		}
		Waypoint result = wWaypointsClient.waypointManager.combineClumps(selection);
		if (result == null) {
			return;
		}
		wWaypointsClient.saveWaypoints();
		applySearchFilter();
		clearMultiSelection();
		selectWaypoint(result);
	}

	private void deleteMultiSelected() {
		deleteSelection(getMultiSelectedWaypoints());
	}

	private void beginDeleteAnimation(List<Waypoint> selection) {
		if (selection == null || selection.isEmpty()) {
			return;
		}
		// Avoid overlapping delete operations. If another delete is pending, commit it immediately.
		if (pendingDeleteCommitAtMs > 0L && pendingDeleteSelection != null && !pendingDeleteSelection.isEmpty()) {
			deleteSelectionInternal(pendingDeleteSelection);
			pendingDeleteSelection = null;
			pendingDeleteCommitAtMs = 0L;
			deleteAnimStartAtMs.clear();
		}

		long now = System.currentTimeMillis();
		pendingDeleteSelection = selection;
		pendingDeleteCommitAtMs = now + 160L;
		deleteAnimStartAtMs.clear();
		for (Waypoint wp : selection) {
			if (wp != null && wp.getId() != null && !wp.getId().isBlank()) {
				deleteAnimStartAtMs.put(wp.getId(), now);
			}
		}
		blockUiInputForMs(160L);
	}

	private void deleteSelection(List<Waypoint> selection) {
		if (selection.isEmpty()) {
			return;
		}
		List<Waypoint> expanded = expandSelectionForDeletion(selection);
		if (isPartyLinkReadOnlyActive() && expanded.stream().anyMatch(this::isWaypointInPartyLinkScope)) {
			showStatusToast("Party Link is read-only (Send is OFF).");
			return;
		}
		boolean hasLocked = expanded.stream().anyMatch(Waypoint::isLocked);
		if (hasLocked && this.minecraft != null) {
			this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
				if (confirmed) {
					beginDeleteAnimation(expanded);
				}
				if (this.minecraft != null) {
					this.minecraft.setScreen(this);
				}
			}, Component.literal("Delete locked waypoints?"), Component.literal("Your selection includes locked waypoints, are you sure that you want to delete them? You can undo with Ctrl+Z.")));
			return;
		}
		beginDeleteAnimation(expanded);
	}

	private void confirmDeleteSelection(List<Waypoint> selection) {
		if (selection == null || selection.isEmpty() || this.minecraft == null) {
			return;
		}
		List<Waypoint> expanded = expandSelectionForDeletion(selection);
		boolean hasLocked = expanded.stream().anyMatch(Waypoint::isLocked);
		String title = selection.size() == 1 ? "Delete waypoint?" : ("Delete " + selection.size() + " selected?");
		String msg = hasLocked
			? "Your selection includes locked waypoints. You can undo with Ctrl+Z."
			: "You can undo with Ctrl+Z.";
		this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) {
				beginDeleteAnimation(expanded);
			}
			if (this.minecraft != null) {
				this.minecraft.setScreen(this);
			}
		}, Component.literal(title), Component.literal(msg)));
	}

	private List<Waypoint> expandSelectionForDeletion(List<Waypoint> selection) {
		if (selection == null || selection.isEmpty() || wWaypointsClient.waypointManager == null) {
			return selection != null ? selection : List.of();
		}
		java.util.Set<String> ids = new java.util.HashSet<>();
		java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>();
		for (Waypoint wp : selection) {
			if (wp == null || wp.getId() == null) continue;
			if (ids.add(wp.getId()) && (wp.getType() == Waypoint.Type.GROUP || wp.getType() == Waypoint.Type.FOLDER)) {
				queue.add(wp.getId());
			}
		}

		while (!queue.isEmpty()) {
			String id = queue.removeFirst();
			Waypoint container = wWaypointsClient.waypointManager.getById(id);
			if (container == null) continue;
			if (container.getType() == Waypoint.Type.GROUP) {
				GroupData data = wWaypointsClient.waypointManager.getGroupData(id);
				if (data == null) continue;
				for (String memberId : data.getMemberIds()) {
					if (memberId == null || memberId.isBlank()) continue;
					if (!ids.add(memberId)) continue;
					Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
					if (member != null && (member.getType() == Waypoint.Type.GROUP || member.getType() == Waypoint.Type.FOLDER)) {
						queue.add(memberId);
					}
				}
			} else if (container.getType() == Waypoint.Type.FOLDER) {
				FolderData data = wWaypointsClient.waypointManager.getFolderData(id);
				if (data == null) continue;
				for (String memberId : data.getMemberIds()) {
					if (memberId == null || memberId.isBlank()) continue;
					if (!ids.add(memberId)) continue;
					Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
					if (member != null && (member.getType() == Waypoint.Type.GROUP || member.getType() == Waypoint.Type.FOLDER)) {
						queue.add(memberId);
					}
				}
			}
		}

		java.util.List<Waypoint> expanded = new java.util.ArrayList<>();
		for (Waypoint wp : wWaypointsClient.waypointManager.getInternal()) {
			if (wp != null && wp.getId() != null && ids.contains(wp.getId())) {
				expanded.add(wp);
			}
		}
		return expanded;
	}

	private void selectAllInScope() {
		if (listEntries.isEmpty()) {
			return;
		}
		multiSelectedIds.clear();
		for (ListEntry entry : listEntries) {
			if (entry == null || entry.waypoint == null) {
				continue;
			}
			multiSelectedIds.add(entry.waypoint.getId());
		}
		updateActionButtons();
		rebuildList();
	}

	private List<Waypoint> currentSelection() {
		if (!multiSelectedIds.isEmpty()) {
			return getMultiSelectedWaypoints();
		}
		if (selected != null) {
			return List.of(selected);
		}
		return List.of();
	}

	private java.util.Set<String> expandSelectionIdsForClipboard(List<Waypoint> selection) {
		java.util.Set<String> ids = new java.util.HashSet<>();
		if (selection == null || selection.isEmpty()) {
			return ids;
		}
		java.util.ArrayDeque<String> containerQueue = new java.util.ArrayDeque<>();
		for (Waypoint wp : selection) {
			if (wp == null || wp.getId() == null) continue;
			if (ids.add(wp.getId()) && (wp.getType() == Waypoint.Type.GROUP || wp.getType() == Waypoint.Type.FOLDER)) {
				containerQueue.add(wp.getId());
			}
		}

		while (!containerQueue.isEmpty()) {
			String id = containerQueue.removeFirst();
			Waypoint container = wWaypointsClient.waypointManager.getById(id);
			if (container == null) continue;
			if (container.getType() == Waypoint.Type.GROUP) {
				GroupData group = wWaypointsClient.waypointManager.getGroupsByIdInternal().get(id);
				if (group == null) continue;
				for (String memberId : group.getMemberIds()) {
					if (memberId == null || memberId.isBlank()) continue;
					if (!ids.add(memberId)) continue;
					Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
					if (member != null && (member.getType() == Waypoint.Type.GROUP || member.getType() == Waypoint.Type.FOLDER)) {
						containerQueue.add(memberId);
					}
				}
			} else if (container.getType() == Waypoint.Type.FOLDER) {
				FolderData folder = wWaypointsClient.waypointManager.getFoldersByIdInternal().get(id);
				if (folder == null) continue;
				for (String memberId : folder.getMemberIds()) {
					if (memberId == null || memberId.isBlank()) continue;
					if (!ids.add(memberId)) continue;
					Waypoint member = wWaypointsClient.waypointManager.getById(memberId);
					if (member != null && (member.getType() == Waypoint.Type.GROUP || member.getType() == Waypoint.Type.FOLDER)) {
						containerQueue.add(memberId);
					}
				}
			}
		}
		return ids;
	}

	private record ClipboardPayload(String json, java.util.Set<String> ids, int count) {}

	private ClipboardPayload buildClipboardPayload() {
		if (this.minecraft == null) {
			return null;
		}
		List<Waypoint> selection = currentSelection();
		if (selection.isEmpty()) {
			return null;
		}
		java.util.Set<String> idsToCopy = expandSelectionIdsForClipboard(selection);
		if (idsToCopy.isEmpty()) {
			return null;
		}

		java.util.List<Waypoint> ordered = new java.util.ArrayList<>();
		for (Waypoint wp : wWaypointsClient.waypointManager.getInternal()) {
			if (wp != null && idsToCopy.contains(wp.getId())) {
				ordered.add(wp);
			}
		}
		String json = WaypointClipboard.toClipboardJson(
			ordered,
			wWaypointsClient.waypointManager.getClumpsByIdInternal(),
			wWaypointsClient.waypointManager.getGroupsByIdInternal(),
			wWaypointsClient.waypointManager.getFoldersByIdInternal()
		);
		if (json == null || json.isBlank()) {
			return null;
		}
		return new ClipboardPayload(json, idsToCopy, ordered.size());
	}

	private boolean copySelectionToClipboard() {
		ClipboardPayload payload = buildClipboardPayload();
		if (payload == null) {
			return false;
		}
		try {
			this.minecraft.keyboardHandler.setClipboard(payload.json());
			pendingCutClipboard = null;
			pendingCutIds.clear();
			showStatusToast("Copied " + payload.count() + " waypoint" + (payload.count() == 1 ? "" : "s") + ".");
			return true;
		} catch (Exception e) {
			showStatusToast("Clipboard copy failed.");
			return true;
		}
	}

	private boolean cutSelectionToClipboard() {
		List<Waypoint> selection = currentSelection();
		if (selection.isEmpty()) {
			return false;
		}
		List<Waypoint> expanded = expandSelectionForDeletion(selection);
		if (blockIfPartyLinkReadOnlySelection(expanded)) {
			return true;
		}
		boolean hasLocked = expanded.stream().anyMatch(Waypoint::isLocked);
		if (hasLocked) {
			showStatusToast("Cannot cut locked items.");
			return true;
		}
		ClipboardPayload payload = buildClipboardPayload();
		if (payload == null) {
			return false;
		}
		try {
			this.minecraft.keyboardHandler.setClipboard(payload.json());
			showStatusToast("Cut " + payload.count() + " waypoint" + (payload.count() == 1 ? "" : "s") + ".");
			pendingCutClipboard = null;
			pendingCutIds.clear();
			deleteSelectionInternal(expanded);
			return true;
		} catch (Exception e) {
			showStatusToast("Clipboard copy failed.");
			return true;
		}
	}

	private void copySelectedCoordsToClipboard() {
		if (this.minecraft == null || selected == null) {
			return;
		}
		if (selected.getType() != Waypoint.Type.NORMAL && selected.getType() != Waypoint.Type.CLUMP) {
			return;
		}
		if (multiSelectedIds.size() > 1) {
			return;
		}
		int x;
		int y;
		int z;
		if (selected.getType() == Waypoint.Type.CLUMP) {
			double[] avg = wWaypointsClient.waypointManager.clumpAverage(selected.getId());
			if (avg != null) {
				x = (int) Math.round(avg[0]);
				y = (int) Math.round(avg[1]);
				z = (int) Math.round(avg[2]);
			} else {
				x = selected.getX();
				y = selected.getY();
				z = selected.getZ();
			}
		} else {
			x = selected.getX();
			y = selected.getY();
			z = selected.getZ();
		}
		String coords = x + " " + y + " " + z;
		try {
			this.minecraft.keyboardHandler.setClipboard(coords);
			showStatusToast("Copied coords.");
		} catch (Exception e) {
			showStatusToast("Clipboard copy failed.");
		}
	}

	private static String sanitizeCoordPasteNamePrefix(String prefixRaw) {
		if (prefixRaw == null) {
			return "";
		}
		String t = prefixRaw.trim();
		while (!t.isEmpty()) {
			char c = t.charAt(t.length() - 1);
			if (c == '(' || c == '[' || c == '{' || c == ':' || c == ',' || c == '-' || c == '–' || c == '—') {
				t = t.substring(0, t.length() - 1).trim();
				continue;
			}
			break;
		}
		return t;
	}

	private boolean tryPasteCoordsIntoCreateDraftFromClipboard() {
		if (this.minecraft == null || selected != null) {
			return false;
		}
		if (nameField == null || xField == null || yField == null || zField == null) {
			return false;
		}
		if (!nameField.visible || !xField.visible || !yField.visible || !zField.visible) {
			return false;
		}

		String text;
		try {
			text = this.minecraft.keyboardHandler.getClipboard();
		} catch (Exception e) {
			return false;
		}
		if (text == null) {
			return false;
		}
		String raw = text.trim();
		if (raw.isEmpty()) {
			return false;
		}
		char first = raw.charAt(0);
		if (first == '{' || first == '[') {
			return false;
		}

		var m = COORDS_TRIPLE.matcher(raw);
		if (!m.find()) {
			return false;
		}

		int x;
		int y;
		int z;
		try {
			x = Integer.parseInt(m.group(1));
			y = Integer.parseInt(m.group(2));
			z = Integer.parseInt(m.group(3));
		} catch (NumberFormatException e) {
			return false;
		}

		BlockPos newPos = new BlockPos(x, y, z);
		Waypoint occupied = wWaypointsClient.waypointManager.getWaypointAt(newPos);
		if (occupied != null && occupied.getId() != null) {
			showStatusToast("That location already has a waypoint.");
			return true;
		}

		String prefix = raw.substring(0, m.start());
		String nameCandidate = sanitizeCoordPasteNamePrefix(prefix);
		if (nameCandidate.isEmpty()) {
			nameCandidate = "Pasted Waypoint";
		}

		suppressFieldUpdates = true;
		nameField.setValue(nameCandidate);
		xField.setValue(Integer.toString(newPos.getX()));
		yField.setValue(Integer.toString(newPos.getY()));
		zField.setValue(Integer.toString(newPos.getZ()));
		suppressFieldUpdates = false;

		updateActionButtons();
		showStatusToast("Pasted coords.");
		return true;
	}

	private boolean tryPasteCoordsIntoSelectedNormalFromClipboard() {
		if (this.minecraft == null || selected == null) {
			return false;
		}
		if (selected.getType() != Waypoint.Type.NORMAL) {
			return false;
		}
		if (multiSelectedIds.size() > 1) {
			return false;
		}
		if (isSelectedLockedIncludingContainers()) {
			showStatusToast(lockedEditTooltip().getString());
			return true;
		}

		String text;
		try {
			text = this.minecraft.keyboardHandler.getClipboard();
		} catch (Exception e) {
			return false;
		}
		if (text == null) {
			return false;
		}
		String raw = text.trim();
		if (raw.isEmpty()) {
			return false;
		}
		char first = raw.charAt(0);
		if (first == '{' || first == '[') {
			return false;
		}

		var m = COORDS_TRIPLE.matcher(raw);
		if (!m.find()) {
			return false;
		}

		int x;
		int y;
		int z;
		try {
			x = Integer.parseInt(m.group(1));
			y = Integer.parseInt(m.group(2));
			z = Integer.parseInt(m.group(3));
		} catch (NumberFormatException e) {
			return false;
		}

		BlockPos newPos = new BlockPos(x, y, z);
		Waypoint occupied = wWaypointsClient.waypointManager.getWaypointAt(newPos);
		if (occupied != null && occupied.getId() != null && !occupied.getId().equals(selected.getId())) {
			showStatusToast("That location already has a waypoint.");
			return true;
		}

		String prefix = raw.substring(0, m.start());
		String nameCandidate = sanitizeCoordPasteNamePrefix(prefix);
		String priorName = selected.getName() != null ? selected.getName().trim() : "";
		boolean changeName = !nameCandidate.isEmpty() && !nameCandidate.equals(priorName);
		boolean changePos = !newPos.equals(selected.getPosition());

		if (changeName || changePos) {
			pushUndoStateForEditIfNeeded("paste-coords");
			if (changeName) {
				selected.setName(nameCandidate);
			}
			if (changePos) {
				selected.setPosition(newPos);
			}
			markDirty();
		}

		suppressFieldUpdates = true;
		if (changeName && nameField != null) {
			nameField.setValue(nameCandidate);
		}
		if (xField != null) xField.setValue(Integer.toString(newPos.getX()));
		if (yField != null) yField.setValue(Integer.toString(newPos.getY()));
		if (zField != null) zField.setValue(Integer.toString(newPos.getZ()));
		suppressFieldUpdates = false;

		updateActionButtons();
		rebuildList();
		showStatusToast("Pasted coords.");
		return true;
	}

	private boolean tryPasteImportFromClipboard() {
		if (this.minecraft == null) {
			return false;
		}
		String text;
		try {
			text = this.minecraft.keyboardHandler.getClipboard();
		} catch (Exception e) {
			showStatusToast("Clipboard read failed.");
			return true;
		}
		if (pendingCutClipboard != null && !pendingCutClipboard.equals(text)) {
			pendingCutClipboard = null;
			pendingCutIds.clear();
		}
		WaypointClipboard.Parsed parsed = WaypointClipboard.parse(text);
		if (parsed == null || parsed.waypoints() == null || parsed.waypoints().isEmpty()) {
			return false;
		}
		if (blockIfPartyLinkReadOnlyCurrentScope()) {
			return true;
		}

		boolean applyCut = pendingCutClipboard != null && pendingCutClipboard.equals(text);
		int imported = importWaypointsFromClipboardParsed(parsed, applyCut);
		if (imported > 0) {
			showStatusToast("Imported " + imported + " waypoint" + (imported == 1 ? "" : "s") + ".");
		} else {
			showStatusToast("Import failed.");
		}
		return true;
	}

	private int importWaypointsFromClipboardParsed(WaypointClipboard.Parsed parsed, boolean applyCut) {
		if (parsed == null || parsed.waypoints() == null || parsed.waypoints().isEmpty()) {
			return 0;
		}
		if (blockIfPartyLinkReadOnlyCurrentScope()) {
			return 0;
		}
		pushUndoState();

		var mgr = wWaypointsClient.waypointManager;
		java.util.List<Waypoint> newWaypoints = new java.util.ArrayList<>(mgr.getInternal());
		java.util.Map<String, com.wwaypoints.client.TrapData> newTraps = new java.util.HashMap<>(mgr.getTrapsByIdInternal());
		java.util.Map<String, com.wwaypoints.client.ClumpData> newClumps = new java.util.HashMap<>(mgr.getClumpsByIdInternal());
		java.util.Map<String, GroupData> newGroups = new java.util.HashMap<>(mgr.getGroupsByIdInternal());
		java.util.Map<String, FolderData> newFolders = new java.util.HashMap<>(mgr.getFoldersByIdInternal());

		java.util.Map<String, String> idMap = new java.util.HashMap<>();
		java.util.Set<String> occupiedKeys = new java.util.HashSet<>();
		for (Waypoint existing : newWaypoints) {
			if (existing == null) {
				continue;
			}
			if (existing.getType() != Waypoint.Type.NORMAL && existing.getType() != Waypoint.Type.CLUMP) {
				continue;
			}
			occupiedKeys.add(existing.getType() + "|" + existing.getX() + "|" + existing.getY() + "|" + existing.getZ());
		}
		int skippedOverlapCount = 0;
		for (Waypoint src : parsed.waypoints()) {
			if (src == null || src.getId() == null) continue;
			if (src.getType() == Waypoint.Type.NORMAL || src.getType() == Waypoint.Type.CLUMP) {
				String key = src.getType() + "|" + src.getX() + "|" + src.getY() + "|" + src.getZ();
				if (!occupiedKeys.add(key)) {
					skippedOverlapCount++;
					continue;
				}
			}
			idMap.put(src.getId(), java.util.UUID.randomUUID().toString());
		}

		java.util.Map<String, Waypoint> newWaypointByNewId = new java.util.HashMap<>();
		java.util.List<Waypoint> imported = new java.util.ArrayList<>();
		for (Waypoint src : parsed.waypoints()) {
			if (src == null || src.getId() == null) continue;
			String newId = idMap.get(src.getId());
			if (newId == null) continue;
			Waypoint dst = copyWaypointWithNewId(src, newId);
			if (dst == null) continue;
			newWaypointByNewId.put(newId, dst);
			imported.add(dst);
			newWaypoints.add(dst);
		}
		if (imported.isEmpty()) {
			if (skippedOverlapCount > 0) {
				showStatusToast("Skipped " + skippedOverlapCount + " overlapping waypoint" + (skippedOverlapCount == 1 ? "" : "s") + ".");
			}
			return 0;
		}

		for (Waypoint src : parsed.waypoints()) {
			if (src == null || src.getId() == null) continue;
			String newId = idMap.get(src.getId());
			if (newId == null) continue;

			if (src.getType() == Waypoint.Type.CLUMP) {
				com.wwaypoints.client.ClumpData srcClump = parsed.clumpsById() != null ? parsed.clumpsById().get(src.getId()) : null;
				com.wwaypoints.client.ClumpData dstClump = new com.wwaypoints.client.ClumpData(newId);
				if (srcClump != null) {
					dstClump.setOpen(srcClump.isOpen());
					for (com.wwaypoints.client.ClumpData.Member m : srcClump.getMembersByPos().values()) {
						if (m == null || m.pos() == null) continue;
						BlockPos pos = new BlockPos(m.pos().getX(), m.pos().getY(), m.pos().getZ());
						dstClump.putMember(new com.wwaypoints.client.ClumpData.Member(pos, m.name(), m.color(), m.iconId()));
					}
				} else {
					dstClump.setOpen(true);
				}

				Waypoint dstWp = newWaypointByNewId.get(newId);
				if (dstWp != null) {
					dstClump.setAllColor(dstWp.getColor());
					dstClump.setAllIcon(dstWp.getIconId());
				}
				newClumps.put(newId, dstClump);
			}

			if (src.getType() == Waypoint.Type.GROUP) {
				GroupData srcGroup = parsed.groupsById() != null ? parsed.groupsById().get(src.getId()) : null;
				GroupData dstGroup = new GroupData(newId);
				if (srcGroup != null) {
					for (String memberId : srcGroup.getMemberIds()) {
						if (memberId == null || memberId.isBlank()) continue;
						String mapped = idMap.get(memberId);
						if (mapped != null && !mapped.isBlank()) {
							dstGroup.addMember(mapped);
						}
					}
				}
				newGroups.put(newId, dstGroup);
			}

			if (src.getType() == Waypoint.Type.FOLDER) {
				FolderData srcFolder = parsed.foldersById() != null ? parsed.foldersById().get(src.getId()) : null;
				FolderData dstFolder = new FolderData(newId);
				if (srcFolder != null) {
					for (String memberId : srcFolder.getMemberIds()) {
						if (memberId == null || memberId.isBlank()) continue;
						String mapped = idMap.get(memberId);
						if (mapped != null && !mapped.isBlank()) {
							dstFolder.addMember(mapped);
						}
					}
				}
				newFolders.put(newId, dstFolder);
			}
		}

		for (GroupData group : newGroups.values()) {
			if (group == null) continue;
			java.util.List<String> snapshot = new java.util.ArrayList<>(group.getMemberIds());
			for (String memberId : snapshot) {
				Waypoint member = newWaypointByNewId.get(memberId);
				if (member == null) continue;
				if (member.getType() == Waypoint.Type.GROUP || member.getType() == Waypoint.Type.FOLDER) {
					group.removeMember(memberId);
				}
			}
		}

		for (FolderData folder : newFolders.values()) {
			if (folder == null) continue;
			java.util.List<String> snapshot = new java.util.ArrayList<>(folder.getMemberIds());
			for (String memberId : snapshot) {
				Waypoint member = newWaypointByNewId.get(memberId);
				if (member != null && member.getType() == Waypoint.Type.FOLDER) {
					folder.removeMember(memberId);
				}
			}
		}

		mgr.replaceAll(newWaypoints, newTraps, newClumps, newGroups, newFolders);
		WaypointMenuNavigation.State n = nav();
		WaypointMenuNavigation.ScopeType scope = n != null ? n.activeType() : WaypointMenuNavigation.ScopeType.ROOT;
		String scopeId = n != null ? n.activeId() : null;
		String targetGroupId = null;
		String targetFolderId = null;
		if (scope == WaypointMenuNavigation.ScopeType.FOLDER) {
			targetFolderId = scopeId;
		} else if (scope == WaypointMenuNavigation.ScopeType.GROUP) {
			targetGroupId = scopeId;
			targetFolderId = targetGroupId != null ? mgr.getFolderIdForWaypoint(targetGroupId) : null;
		} else if (scope == WaypointMenuNavigation.ScopeType.ITEM && scopeId != null) {
			targetGroupId = mgr.getGroupIdForWaypoint(scopeId);
			targetFolderId = targetGroupId != null ? mgr.getFolderIdForWaypoint(targetGroupId) : mgr.getFolderIdForWaypoint(scopeId);
		}
		Waypoint targetGroup = targetGroupId != null ? mgr.getById(targetGroupId) : null;
		if (targetGroup != null && targetGroup.getType() != Waypoint.Type.GROUP) {
			targetGroup = null;
		}
		Waypoint targetFolder = targetFolderId != null ? mgr.getById(targetFolderId) : null;
		if (targetFolder != null && targetFolder.getType() != Waypoint.Type.FOLDER) {
			targetFolder = null;
		}

		if (targetGroup != null) {
			for (Waypoint wp : imported) {
				if (wp == null) continue;
				if (wp.getType() != Waypoint.Type.NORMAL && wp.getType() != Waypoint.Type.CLUMP) continue;
				if (mgr.getGroupIdForWaypoint(wp.getId()) != null) continue;
				mgr.addMemberToGroup(targetGroup, wp);
			}
		}
		if (targetFolder != null) {
			for (Waypoint wp : imported) {
				if (wp == null) continue;
				if (wp.getType() == Waypoint.Type.FOLDER) continue;
				if (wp.getType() != Waypoint.Type.GROUP) {
					if (mgr.getGroupIdForWaypoint(wp.getId()) != null) {
						continue;
					}
				}
				if (mgr.getFolderIdForWaypoint(wp.getId()) != null) {
					continue;
				}
				mgr.addMemberToFolder(targetFolder, wp);
			}
		}

		if (applyCut && pendingCutClipboard != null && !pendingCutIds.isEmpty()) {
			for (String id : pendingCutIds) {
				Waypoint toRemove = mgr.getById(id);
				if (toRemove != null) {
					mgr.removeWaypoint(toRemove);
				}
			}
			pendingCutClipboard = null;
			pendingCutIds.clear();
		}

		wWaypointsClient.saveWaypoints();
		applySearchFilter();
		if (skippedOverlapCount > 0) {
			showStatusToast("Skipped " + skippedOverlapCount + " overlapping waypoint" + (skippedOverlapCount == 1 ? "" : "s") + ".");
		}

		multiSelectedIds.clear();
		for (Waypoint wp : imported) {
			if (wp != null) {
				multiSelectedIds.add(wp.getId());
			}
		}
		updateActionButtons();
		rebuildList();
		requestRefresh();
		return imported.size();
	}

	private static Waypoint copyWaypointWithNewId(Waypoint src, String newId) {
		if (src == null || newId == null || newId.isBlank()) {
			return null;
		}
		BlockPos pos = new BlockPos(src.getX(), src.getY(), src.getZ());
		Waypoint dst = new Waypoint(newId, pos, src.getName(), src.getColor(), src.getIconId(), src.isLocked(), src.getType());
		dst.setColorHsv(src.getHueDeg(), src.getSaturation(), src.getValue());
		dst.setDisplayMode(src.getDisplayMode());
		dst.setLabelType(src.getLabelType());
		dst.setIconLabelMode(src.getIconLabelMode());
		dst.setHidden(src.isHidden());

		if (src.hasOutlineOpacityPercentOverride()) dst.setOutlineOpacityPercentOverride(src.getOutlineOpacityPercentOverride());
		if (src.hasFillOpacityPercentOverride()) dst.setFillOpacityPercentOverride(src.getFillOpacityPercentOverride());
		if (src.hasOutlineThicknessOverride()) dst.setOutlineThicknessOverride(src.getOutlineThicknessOverride());
		if (src.hasIconScaleOverride()) dst.setIconScaleOverride(src.getIconScaleOverride());
		if (src.hasShowDistanceOverride()) dst.setShowDistanceOverride(src.getShowDistanceOverride());
		if (src.hasRenderThroughWallsOverride()) dst.setRenderThroughWallsOverride(src.getRenderThroughWallsOverride());
		if (src.hasLabelFadeRangeOverride()) dst.setLabelFadeRangeOverride(src.getLabelFadeStartBlocksOverride(), src.getLabelFadeEndBlocksOverride());
		if (src.getType() == Waypoint.Type.GROUP && src.hasGroupCollapseDistanceOverride()) dst.setGroupCollapseDistanceOverride(src.getGroupCollapseDistanceOverride());
		if (src.getType() == Waypoint.Type.GROUP && src.hasGroupCollapseDistanceOverride()) dst.setGroupCollapseDistanceOverride(src.getGroupCollapseDistanceOverride());

		dst.setAutoSupplyDrop(src.isAutoSupplyDrop());
		dst.setAutoPickWaypoint(src.isAutoPickWaypoint());
		dst.setDeathWaypoint(src.isDeathWaypoint());
		return dst;
	}

	private static String convertedWaypointName(String name) {
		String base = name != null ? name.trim() : "";
		if (base.isEmpty()) {
			base = "Waypoint";
		}
		return base.endsWith(" (Converted)") ? base : (base + " (Converted)");
	}

	private static BlockPos convertWaypointPositionToDimension(BlockPos sourcePos, DimensionOption targetDimension) {
		if (sourcePos == null || targetDimension == null) {
			return sourcePos;
		}
		if (targetDimension == DimensionOption.OVERWORLD) {
			return new BlockPos(sourcePos.getX() * 8, sourcePos.getY(), sourcePos.getZ() * 8);
		}
		if (targetDimension == DimensionOption.NETHER) {
			return new BlockPos(Math.floorDiv(sourcePos.getX(), 8), sourcePos.getY(), Math.floorDiv(sourcePos.getZ(), 8));
		}
		return sourcePos;
	}

	private static boolean hasWaypointAtPosition(List<Waypoint> waypoints, BlockPos pos) {
		if (waypoints == null || pos == null) {
			return false;
		}
		for (Waypoint waypoint : waypoints) {
			if (waypoint == null) {
				continue;
			}
			if (waypoint.getType() != Waypoint.Type.NORMAL && waypoint.getType() != Waypoint.Type.CLUMP) {
				continue;
			}
			if (pos.equals(waypoint.getPosition())) {
				return true;
			}
		}
		return false;
	}

	private static boolean containsWaypointId(List<Waypoint> waypoints, String id) {
		if (waypoints == null || id == null || id.isBlank()) {
			return false;
		}
		for (Waypoint waypoint : waypoints) {
			if (waypoint != null && id.equals(waypoint.getId())) {
				return true;
			}
		}
		return false;
	}

	private static Waypoint copyWaypointForConvertedDimension(Waypoint src, String newId, BlockPos newPos, String newName) {
		Waypoint dst = copyWaypointWithNewId(src, newId);
		if (dst == null || newPos == null) {
			return dst;
		}
		dst.setPosition(newPos);
		dst.setName(newName);
		if (src.hasDeleteOnArrivalOverride()) {
			dst.setDeleteOnArrivalOverride(src.getDeleteOnArrivalOverride());
		} else {
			dst.clearDeleteOnArrivalOverride();
		}
		dst.setPartyLastEditor(src.getPartyLastEditorNode(), src.getPartyLastEditorUuid(), src.getPartyLastEditorName(), src.getPartyLastEditAtMs());
		dst.setPartyLastChangeSummary(src.getPartyLastChangeSummary());
		return dst;
	}

	private DimensionOption getMenuDimensionForActions() {
		if (menuDimension != null) {
			return menuDimension;
		}
		return DimensionOption.fromDimensionId(wWaypointsClient.getActiveDimensionId());
	}

	private DimensionOption conversionTargetForWaypoint(Waypoint waypoint) {
		if (waypoint == null || waypoint.getType() != Waypoint.Type.NORMAL) {
			return null;
		}
		DimensionOption currentDimension = DimensionOption.fromDimensionId(wWaypointsClient.getCurrentDimensionId());
		DimensionOption viewedDimension = getMenuDimensionForActions();
		if (currentDimension == viewedDimension) {
			return null;
		}
		if (currentDimension == DimensionOption.OVERWORLD && viewedDimension == DimensionOption.NETHER) {
			return DimensionOption.OVERWORLD;
		}
		if (currentDimension == DimensionOption.NETHER && viewedDimension == DimensionOption.OVERWORLD) {
			return DimensionOption.NETHER;
		}
		return null;
	}

	private String conversionLabelForWaypoint(Waypoint waypoint) {
		DimensionOption targetDimension = conversionTargetForWaypoint(waypoint);
		if (targetDimension == null) {
			return null;
		}
		return targetDimension == DimensionOption.OVERWORLD ? "Convert to Overworld" : "Convert to Nether";
	}

	private String copyWaypointToConvertedDimension(Waypoint waypoint, DimensionOption targetDimension) {
		if (waypoint == null || waypoint.getType() != Waypoint.Type.NORMAL || targetDimension == null) {
			return null;
		}
		if (blockIfPartyLinkReadOnlySelection(List.of(waypoint))) {
			return null;
		}
		if (wWaypointsClient.waypointManager.isLockedIncludingContainers(waypoint)) {
			Waypoint owner = wWaypointsClient.waypointManager.lockedContainerFor(waypoint);
			if (owner == null) {
				showStatusToast("Waypoint is locked.");
			} else {
				String type = switch (owner.getType()) {
					case FOLDER -> "Folder";
					case GROUP -> "Group";
					default -> "Waypoint";
				};
				showStatusToast(type + " is locked.");
			}
			return null;
		}

		String worldId = wWaypointsClient.getCurrentWorldId();
		if (worldId == null || worldId.isBlank()) {
			showStatusToast("World is not ready.");
			return null;
		}

		BlockPos targetPos = convertWaypointPositionToDimension(waypoint.getPosition(), targetDimension);
		if (targetPos == null) {
			showStatusToast("Could not convert waypoint.");
			return null;
		}

		WaypointStorage.DimensionKey targetKey = WaypointStorage.DimensionKey.fromId(targetDimension.dimensionId);
		WaypointStorage.LoadResult loaded = WaypointStorage.load(worldId, targetKey);
		List<Waypoint> targetWaypoints = new ArrayList<>(loaded.waypoints());
		if (hasWaypointAtPosition(targetWaypoints, targetPos)) {
			showStatusToast("That location already has a waypoint.");
			return null;
		}

		String newId = waypoint.getId();
		if (containsWaypointId(targetWaypoints, newId)) {
			do {
				newId = UUID.randomUUID().toString();
			} while (containsWaypointId(targetWaypoints, newId));
		}

		Waypoint converted = copyWaypointForConvertedDimension(
			waypoint,
			newId,
			targetPos,
			convertedWaypointName(waypoint.getName())
		);
		if (converted == null) {
			showStatusToast("Could not convert waypoint.");
			return null;
		}

		targetWaypoints.add(converted);
		WaypointStorage.save(
			worldId,
			targetKey,
			targetWaypoints,
			new HashMap<>(loaded.trapsById()),
			new HashMap<>(loaded.clumpsById()),
			new HashMap<>(loaded.groupsById()),
			new HashMap<>(loaded.foldersById()),
			new HashSet<>(loaded.foldedGroupIds()),
			new HashSet<>(loaded.foldedFolderIds()),
			loaded.waypointMenuNavStack() != null ? new ArrayList<>(loaded.waypointMenuNavStack()) : null
		);

		showStatusToast("Copied to " + targetDimension.label + ".");
		return newId;
	}

	private void copyWaypointToConvertedDimensionAndNavigate(Waypoint waypoint, DimensionOption targetDimension) {
		String convertedId = copyWaypointToConvertedDimension(waypoint, targetDimension);
		if (convertedId == null) return;
		menuDimension = targetDimension;
		wWaypointsClient.setWaypointMenuDimensionOverride(targetDimension.dimensionId);
		if (dimensionButton != null) dimensionButton.setValue(targetDimension);
		contextMenuOpen = false;
		loadFoldedGroupsForCurrentContext();
		loadFoldedFoldersForCurrentContext();
		navState = wWaypointsClient.getWaypointMenuNavigationForCurrentContext();
		if (backButton != null) backButton.active = navState != null && navState.canGoBack();
		updateFolderToggleButtonState();
		listScroll = 0.0;
		detailsScroll = 0.0;
		clearMultiSelection();
		selected = null;
		selectedSnapshot = null;
		dirty = false;
		enterCreateMode(true);
		applySearchFilter();
		rebuildList();
		updateActionButtons();
		lastDimConvertHighlightAtMs = System.currentTimeMillis();
		lastDimConvertHighlightId = convertedId;
	}

	private DimensionOption dragDropConvertTarget() {
		if (menuDimension == DimensionOption.OVERWORLD) return DimensionOption.NETHER;
		if (menuDimension == DimensionOption.NETHER) return DimensionOption.OVERWORLD;
		return null;
	}

	private boolean isDragOverDimensionButton(double mx, double my) {
		return dimensionButton != null && dimensionButton.visible && dimensionButton.active
			&& mx >= dimensionButton.getX() && mx < dimensionButton.getX() + dimensionButton.getWidth()
			&& my >= dimensionButton.getY() && my < dimensionButton.getY() + dimensionButton.getHeight();
	}

	private boolean isDragEligibleForDimensionDrop() {
		return draggingActive
			&& dragSelectionIds.size() <= 1
			&& draggingEntry != null
			&& draggingEntry.waypoint != null
			&& draggingEntry.waypoint.getType() == Waypoint.Type.NORMAL
			&& dragDropConvertTarget() != null;
	}

	private void clearTextInputFocus() {
		if (nameField != null) nameField.setFocused(false);
		if (xField != null) xField.setFocused(false);
		if (yField != null) yField.setFocused(false);
		if (zField != null) zField.setFocused(false);
		if (searchBox != null) searchBox.setFocused(false);
		setFocused(null);
		editUndoCaptured = false;
		editUndoKey = null;
	}

	private boolean isAnyTextInputFocused() {
		return (nameField != null && nameField.visible && nameField.isFocused())
			|| (xField != null && xField.visible && xField.isFocused())
			|| (yField != null && yField.visible && yField.isFocused())
			|| (zField != null && zField.visible && zField.isFocused())
			|| (searchBox != null && searchBox.visible && searchBox.isFocused());
	}

	private void pushUndoState() {
		undoStack.push(captureUndoState());
		while (undoStack.size() > UNDO_LIMIT) {
			undoStack.removeLast();
		}
		redoStack.clear();
	}

	private void pushUndoState(UndoState state) {
		if (state == null) {
			return;
		}
		undoStack.push(state);
		while (undoStack.size() > UNDO_LIMIT) {
			undoStack.removeLast();
		}
		redoStack.clear();
	}

	private void pushUndoStateForEditIfNeeded(String key) {
		if (key == null) {
			key = "";
		}
		if (!java.util.Objects.equals(editUndoKey, key)) {
			editUndoKey = key;
			editUndoCaptured = false;
		}
		if (editUndoCaptured) {
			return;
		}
		pushUndoState();
		editUndoCaptured = true;
	}

	private void undo() {
		if (undoStack.isEmpty()) {
			return;
		}
		redoStack.push(captureUndoState());
		restoreUndoState(undoStack.pop());
		editUndoCaptured = false;
	}

	private void redo() {
		if (redoStack.isEmpty()) {
			return;
		}
		undoStack.push(captureUndoState());
		while (undoStack.size() > UNDO_LIMIT) {
			undoStack.removeLast();
		}
		restoreUndoState(redoStack.pop());
		editUndoCaptured = false;
	}

	private UndoState captureUndoState() {
		var mgr = wWaypointsClient.waypointManager;
		List<Waypoint> waypoints = new ArrayList<>();
		for (Waypoint wp : mgr.getInternal()) {
			Waypoint copy = copyWaypoint(wp);
			if (copy != null) {
				waypoints.add(copy);
			}
		}

		java.util.Map<String, com.wwaypoints.client.TrapData> traps = new java.util.HashMap<>();
		for (java.util.Map.Entry<String, com.wwaypoints.client.TrapData> e : mgr.getTrapsByIdInternal().entrySet()) {
			if (e.getKey() == null || e.getValue() == null) continue;
			traps.put(e.getKey(), copyTrapData(e.getValue()));
		}

		java.util.Map<String, com.wwaypoints.client.ClumpData> clumps = new java.util.HashMap<>();
		for (java.util.Map.Entry<String, com.wwaypoints.client.ClumpData> e : mgr.getClumpsByIdInternal().entrySet()) {
			if (e.getKey() == null || e.getValue() == null) continue;
			clumps.put(e.getKey(), copyClumpData(e.getValue()));
		}

		java.util.Map<String, GroupData> groups = new java.util.HashMap<>();
		for (java.util.Map.Entry<String, GroupData> e : mgr.getGroupsByIdInternal().entrySet()) {
			if (e.getKey() == null || e.getValue() == null) continue;
			groups.put(e.getKey(), copyGroupData(e.getValue()));
		}

		java.util.Map<String, FolderData> folders = new java.util.HashMap<>();
		for (java.util.Map.Entry<String, FolderData> e : mgr.getFoldersByIdInternal().entrySet()) {
			if (e.getKey() == null || e.getValue() == null) continue;
			folders.put(e.getKey(), copyFolderData(e.getValue()));
		}

		String selectedId = selected != null ? selected.getId() : null;
		java.util.Set<String> multi = new java.util.HashSet<>(multiSelectedIds);
		String search = searchBox != null ? searchBox.getValue() : "";
		return new UndoState(waypoints, traps, clumps, groups, folders, selectedId, multi, listScroll, detailsScroll, search);
	}

	private void restoreUndoState(UndoState state) {
		if (state == null) {
			return;
		}
		closeContextMenu();
		GlassyDropdown.closeAnyMenu();

		wWaypointsClient.waypointManager.replaceAll(state.waypoints, state.trapsById, state.clumpsById, state.groupsById, state.foldersById);
		wWaypointsClient.saveWaypoints();

		listScroll = state.listScroll;
		detailsScroll = state.detailsScroll;
		if (searchBox != null) {
			searchBox.setValue(state.searchText != null ? state.searchText : "");
		}

		applySearchFilter();
		rebuildList();
		int contentHeight = listEntries.isEmpty() ? 0 : (listEntries.size() * listSpacing - listRowGap);
		listScroll = clampListScroll(listScroll, contentHeight);

		multiSelectedIds.clear();
		if (state.multiSelectedIds != null) {
			multiSelectedIds.addAll(state.multiSelectedIds);
		}

		if (state.selectedId != null) {
			Waypoint wp = wWaypointsClient.waypointManager.getById(state.selectedId);
			if (wp != null) {
				selectWaypoint(wp);
			} else {
				enterCreateMode(true);
			}
		} else {
			enterCreateMode(true);
		}
		updateActionButtons();
		requestRefresh();
	}

	private static Waypoint copyWaypoint(Waypoint src) {
		if (src == null) {
			return null;
		}
		BlockPos pos = new BlockPos(src.getX(), src.getY(), src.getZ());
		Waypoint dst = new Waypoint(src.getId(), pos, src.getName(), src.getColor(), src.getIconId(), src.isLocked(), src.getType());
		dst.setColorHsv(src.getHueDeg(), src.getSaturation(), src.getValue());
		dst.setDisplayMode(src.getDisplayMode());
		dst.setLabelType(src.getLabelType());
		dst.setIconLabelMode(src.getIconLabelMode());
		dst.setHidden(src.isHidden());

		if (src.hasOutlineOpacityPercentOverride()) dst.setOutlineOpacityPercentOverride(src.getOutlineOpacityPercentOverride());
		if (src.hasFillOpacityPercentOverride()) dst.setFillOpacityPercentOverride(src.getFillOpacityPercentOverride());
		if (src.hasOutlineThicknessOverride()) dst.setOutlineThicknessOverride(src.getOutlineThicknessOverride());
		if (src.hasIconScaleOverride()) dst.setIconScaleOverride(src.getIconScaleOverride());
		if (src.hasShowDistanceOverride()) dst.setShowDistanceOverride(src.getShowDistanceOverride());
		if (src.hasRenderThroughWallsOverride()) dst.setRenderThroughWallsOverride(src.getRenderThroughWallsOverride());
		if (src.hasLabelFadeRangeOverride()) dst.setLabelFadeRangeOverride(src.getLabelFadeStartBlocksOverride(), src.getLabelFadeEndBlocksOverride());

		dst.setAutoSupplyDrop(src.isAutoSupplyDrop());
		dst.setAutoPickWaypoint(src.isAutoPickWaypoint());
		dst.setDeathWaypoint(src.isDeathWaypoint());
		return dst;
	}

	private static com.wwaypoints.client.TrapData copyTrapData(com.wwaypoints.client.TrapData src) {
		com.wwaypoints.client.TrapData dst = new com.wwaypoints.client.TrapData(src.getTrapId());
		for (java.util.Map.Entry<com.wwaypoints.client.TrapPart, java.util.Set<BlockPos>> e : src.getPositionsByPartView().entrySet()) {
			com.wwaypoints.client.TrapPart part = e.getKey();
			if (part == null) continue;
			for (BlockPos pos : e.getValue()) {
				if (pos == null) continue;
				dst.assign(pos, part);
			}
		}
		return dst;
	}

	private static com.wwaypoints.client.ClumpData copyClumpData(com.wwaypoints.client.ClumpData src) {
		com.wwaypoints.client.ClumpData dst = new com.wwaypoints.client.ClumpData(src.getId());
		dst.setOpen(src.isOpen());
		for (com.wwaypoints.client.ClumpData.Member m : src.getMembersByPos().values()) {
			if (m == null || m.pos() == null) continue;
			BlockPos pos = new BlockPos(m.pos().getX(), m.pos().getY(), m.pos().getZ());
			dst.putMember(new com.wwaypoints.client.ClumpData.Member(pos, m.name(), m.color(), m.iconId()));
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

	private static final class UndoState {
		final List<Waypoint> waypoints;
		final java.util.Map<String, com.wwaypoints.client.TrapData> trapsById;
		final java.util.Map<String, com.wwaypoints.client.ClumpData> clumpsById;
		final java.util.Map<String, GroupData> groupsById;
		final java.util.Map<String, FolderData> foldersById;
		final String selectedId;
		final java.util.Set<String> multiSelectedIds;
		final double listScroll;
		final double detailsScroll;
		final String searchText;

		UndoState(
			List<Waypoint> waypoints,
			java.util.Map<String, com.wwaypoints.client.TrapData> trapsById,
			java.util.Map<String, com.wwaypoints.client.ClumpData> clumpsById,
			java.util.Map<String, GroupData> groupsById,
			java.util.Map<String, FolderData> foldersById,
			String selectedId,
			java.util.Set<String> multiSelectedIds,
			double listScroll,
			double detailsScroll,
			String searchText
		) {
			this.waypoints = waypoints != null ? waypoints : List.of();
			this.trapsById = trapsById != null ? trapsById : java.util.Map.of();
			this.clumpsById = clumpsById != null ? clumpsById : java.util.Map.of();
			this.groupsById = groupsById != null ? groupsById : java.util.Map.of();
			this.foldersById = foldersById != null ? foldersById : java.util.Map.of();
			this.selectedId = selectedId;
			this.multiSelectedIds = multiSelectedIds != null ? multiSelectedIds : java.util.Set.of();
			this.listScroll = listScroll;
			this.detailsScroll = detailsScroll;
			this.searchText = searchText;
		}
	}

	private static final class UndoHistory {
		final java.util.ArrayDeque<UndoState> undoStack;
		final java.util.ArrayDeque<UndoState> redoStack;

		UndoHistory(java.util.ArrayDeque<UndoState> undoStack, java.util.ArrayDeque<UndoState> redoStack) {
			this.undoStack = undoStack;
			this.redoStack = redoStack;
		}
	}

	private void deleteSelectionInternal(List<Waypoint> selection) {
		if (selection == null || selection.isEmpty()) {
			return;
		}
		if (blockIfPartyLinkReadOnlySelection(selection)) {
			return;
		}
		List<Waypoint> effective = filterPartyLinkMutableSelection(selection, true);
		if (effective.isEmpty()) {
			return;
		}
		pushUndoState();
		boolean removedSelected = selected != null && effective.stream().anyMatch(w -> w.getId().equals(selected.getId()));
		for (Waypoint waypoint : effective) {
			wWaypointsClient.waypointManager.removeWaypoint(waypoint);
		}
		wWaypointsClient.saveWaypoints();
		applySearchFilter();
		clearMultiSelection();
		rebuildList();
		updateActionButtons();
		if (removedSelected) {
			enterCreateMode(true);
		}
	}

	private void toggleLockSelection(List<Waypoint> selection) {
		if (selection == null || selection.isEmpty()) {
			return;
		}
		if (blockIfPartyLinkReadOnlySelection(selection)) {
			return;
		}
		List<Waypoint> effective = filterPartyLinkMutableSelection(selection, false);
		if (effective.isEmpty()) {
			return;
		}
		pushUndoState();
		boolean lock = effective.stream().anyMatch(w -> w != null && !w.isLocked());
		for (Waypoint waypoint : effective) {
			if (waypoint == null) {
				continue;
			}
			waypoint.setLocked(lock);
			if (lock && waypoint.getType() == Waypoint.Type.CLUMP) {
				wWaypointsClient.waypointManager.setClumpOpen(waypoint.getId(), false);
			}
		}
		wWaypointsClient.saveWaypoints();
		rebuildList();
		updateActionButtons();
	}

	private boolean isPartyLinkProtected(Waypoint waypoint, boolean deleting) {
		if (waypoint == null || !wWaypointsClient.isPartyLinkEnabled()) {
			return false;
		}
		if (wWaypointsClient.isPartyLinkFolder(waypoint)) {
			return true;
		}
		// Party Link members are now mutable/deletable; only the container folder is protected.
		return !deleting && (wWaypointsClient.isPartyLinkManagedWaypoint(waypoint) || wWaypointsClient.isInPartyLinkFolder(waypoint));
	}

	private boolean isPartyLinkProtected(Waypoint waypoint) {
		return isPartyLinkProtected(waypoint, false);
	}

	private boolean isPartyLinkFolderId(String folderId) {
		if (folderId == null || folderId.isBlank()) {
			return false;
		}
		Waypoint folder = wWaypointsClient.waypointManager.getById(folderId);
		return folder != null && wWaypointsClient.isPartyLinkFolder(folder);
	}

	private boolean shouldShowPartyLinkInUi() {
		// Party Link is Overworld-only, but servers like Hoplite can alias Overworld to custom ids (e.g. minecraft:game_world).
		// getActiveDimensionId() is already canonicalized, so rely on it for UI visibility gating.
		return "minecraft:overworld".equals(wWaypointsClient.getActiveDimensionId());
	}

	private boolean isNavigationInPartyLinkScope(WaypointMenuNavigation.State n) {
		if (n == null) {
			return false;
		}
		WaypointMenuNavigation.ScopeType type = n.activeType();
		String id = n.activeId();
		if (type == WaypointMenuNavigation.ScopeType.FOLDER) {
			return isPartyLinkFolderId(id);
		}
		if (type == WaypointMenuNavigation.ScopeType.GROUP) {
			String folderId = id != null ? wWaypointsClient.waypointManager.getFolderIdForWaypoint(id) : null;
			return isPartyLinkFolderId(folderId);
		}
		if (type == WaypointMenuNavigation.ScopeType.ITEM) {
			Waypoint wp = id != null ? wWaypointsClient.waypointManager.getById(id) : null;
			return isWaypointInPartyLinkScope(wp);
		}
		return false;
	}

	private boolean isPartyLinkDestination(String targetFolderId, String targetGroupId) {
		if (isPartyLinkFolderId(targetFolderId)) {
			return true;
		}
		if (targetGroupId == null || targetGroupId.isBlank()) {
			return false;
		}
		String groupFolderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(targetGroupId);
		return isPartyLinkFolderId(groupFolderId);
	}

	private boolean isPartyLinkReadOnlyActive() {
		return wWaypointsClient.getPartyLinkSync().isSessionActive() && wWaypointsClient.getPartyLinkSync().isPartyLinkEnabled()
			&& !wWaypointsClient.getPartyLinkSync().isPartyLinkSendEnabled();
	}

	private void showPartyLinkReadOnlyToast() {
		showStatusToast("Party Link is read-only (Send is OFF).");
	}

	private boolean isCurrentScopePartyLinkReadOnly() {
		return isPartyLinkReadOnlyActive() && isNavigationInPartyLinkScope(nav());
	}

	private boolean selectionTouchesReadOnlyPartyLink(Iterable<Waypoint> selection) {
		if (!isPartyLinkReadOnlyActive() || selection == null) {
			return false;
		}
		for (Waypoint waypoint : selection) {
			if (isWaypointInPartyLinkScope(waypoint)) {
				return true;
			}
		}
		return false;
	}

	private boolean blockIfPartyLinkReadOnlySelection(Iterable<Waypoint> selection) {
		if (!selectionTouchesReadOnlyPartyLink(selection)) {
			return false;
		}
		showPartyLinkReadOnlyToast();
		return true;
	}

	private boolean blockIfPartyLinkReadOnlyCurrentScope() {
		if (!isCurrentScopePartyLinkReadOnly()) {
			return false;
		}
		showPartyLinkReadOnlyToast();
		return true;
	}

	private boolean blockIfPartyLinkReadOnlyDestination(String targetFolderId, String targetGroupId) {
		if (!isPartyLinkReadOnlyActive() || !isPartyLinkDestination(targetFolderId, targetGroupId)) {
			return false;
		}
		showPartyLinkReadOnlyToast();
		return true;
	}

	private boolean isWaypointInPartyLinkScope(Waypoint waypoint) {
		if (waypoint == null || waypoint.getId() == null || waypoint.getId().isBlank()) {
			return false;
		}
		if (wWaypointsClient.isPartyLinkFolder(waypoint)) {
			return true;
		}
		String folderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(waypoint.getId());
		if (isPartyLinkFolderId(folderId)) {
			return true;
		}
		String groupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(waypoint.getId());
		while (groupId != null && !groupId.isBlank()) {
			String groupFolderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(groupId);
			if (isPartyLinkFolderId(groupFolderId)) {
				return true;
			}
			// Defensive: handle any unexpected subgroup nesting.
			groupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(groupId);
		}
		return false;
	}

	private void clearPartyLinkFromContext() {
		if (this.minecraft == null) {
			return;
		}
		if (isPartyLinkReadOnlyActive()) {
			showPartyLinkReadOnlyToast();
			return;
		}
		wWaypointsClient.getPartyLinkSync().requestClearImmediate(this.minecraft);
		closeContextMenu();
	}

	private List<Waypoint> filterPartyLinkMutableSelection(List<Waypoint> selection, boolean deleting) {
		List<Waypoint> out = new ArrayList<>();
		boolean blocked = false;
		for (Waypoint waypoint : selection) {
			if (waypoint == null) {
				continue;
			}
			if (isPartyLinkProtected(waypoint, deleting)) {
				blocked = true;
				continue;
			}
			out.add(waypoint);
		}
		if (blocked && out.isEmpty()) {
			showStatusToast(deleting
				? "Party Link folder cannot be deleted."
				: "Party Link folder cannot be locked.");
		} else if (blocked) {
			showStatusToast("Skipped Party Link folder.");
		}
		return out;
	}

	private void removeFromGroup(String groupId, List<Waypoint> selection) {
		if (groupId == null || selection.isEmpty()) {
			return;
		}
		if (blockIfPartyLinkReadOnlySelection(selection)) {
			return;
		}
		pushUndoState();
		for (Waypoint waypoint : selection) {
			wWaypointsClient.waypointManager.removeWaypointFromGroup(waypoint.getId());
		}
		wWaypointsClient.saveWaypoints();
		applySearchFilter();
		clearMultiSelection();
		rebuildList();
		updateActionButtons();
	}

	private void removeFromFolder(String folderId, List<Waypoint> selection) {
		if (folderId == null || selection.isEmpty()) {
			return;
		}
		if (blockIfPartyLinkReadOnlySelection(selection)) {
			return;
		}
		if (isPartyLinkFolderId(folderId)) {
			showStatusToast("Use Clear Party Link on the Party Link folder.");
			return;
		}
		if (isDeathsFolderId(folderId)) {
			showStatusToast("The Deaths folder is separate.");
			return;
		}
		pushUndoState();
		for (Waypoint waypoint : selection) {
			wWaypointsClient.waypointManager.removeWaypointFromFolder(waypoint.getId());
		}
		wWaypointsClient.saveWaypoints();
		applySearchFilter();
		clearMultiSelection();
		rebuildList();
		updateActionButtons();
	}

	private void createFolderFromContext() {
		if (blockIfPartyLinkReadOnlyCurrentScope()) {
			return;
		}
		pushUndoState();
		Waypoint folder = wWaypointsClient.waypointManager.createEmptyFolder("New Folder", currentColorRgb);
		folder.setColorHsv(currentHueDeg, currentSaturation, currentValue);
		wWaypointsClient.saveWaypoints();
		applySearchFilter();
		rebuildList();
		selectWaypoint(folder);
	}

	private void createQuickWaypointFromContext() {
		if (this.minecraft == null || this.minecraft.player == null) {
			return;
		}
		if (blockIfPartyLinkReadOnlyCurrentScope()) {
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		WwConfig.TypeDefaults d = quickDefaultsForType(Waypoint.Type.NORMAL);
		BlockPos pos = wWaypointsClient.standingWaypointPos(this.minecraft.player);
		Waypoint existing = wWaypointsClient.waypointManager.getWaypointAt(pos);
		if (existing != null) {
			selectWaypoint(existing);
			return;
		}
		pushUndoState();
		String name = nameField != null ? nameField.getValue().trim() : "";
		Waypoint.DisplayMode dm = d != null && d.displayMode != null ? d.displayMode : Waypoint.DisplayMode.BOTH;
		Waypoint.LabelType lt = d != null ? normalizeLabelType(d.labelType) : Waypoint.LabelType.INITIAL;
		String iconId = d != null ? d.iconId : DEFAULT_ICON_ID;
		if (lt == Waypoint.LabelType.ICON && isDefaultIconId(iconId)) {
			iconId = iconIdForWorldBlock(pos);
		}
		Waypoint created = wWaypointsClient.waypointManager.createWaypoint(pos, name, currentColorRgb, iconId, false, Waypoint.Type.NORMAL);
		created.setColorHsv(currentHueDeg, currentSaturation, currentValue);
		created.setDisplayMode(dm);
		created.setLabelType(lt);
		if (lt == Waypoint.LabelType.ICON) {
			created.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
		}
		if (d != null) {
			if (d.outlineOpacityPercent >= 0) created.setOutlineOpacityPercentOverride(d.outlineOpacityPercent);
			if (d.fillOpacityPercent >= 0) created.setFillOpacityPercentOverride(d.fillOpacityPercent);
			if (d.outlineThickness != null && Float.isFinite(d.outlineThickness)) created.setOutlineThicknessOverride(d.outlineThickness);
			if (d.iconScale != null && Float.isFinite(d.iconScale)) created.setIconScaleOverride(d.iconScale);
			if (cfg != null && d.showDistance != cfg.showDistance) created.setShowDistanceOverride(d.showDistance);
			if (cfg != null && d.blockThroughWalls != cfg.renderThroughWalls) created.setRenderThroughWallsOverride(d.blockThroughWalls);
			if (d.labelFadeStartBlocks != null && d.labelFadeEndBlocks != null && Float.isFinite(d.labelFadeStartBlocks) && Float.isFinite(d.labelFadeEndBlocks)) {
				float start = Math.max(0.0f, d.labelFadeStartBlocks);
				float end = Math.max(0.0f, d.labelFadeEndBlocks);
				if (start < end) {
					float tmp = start;
					start = end;
					end = tmp;
				}
				float defStart = globalLabelFadeStart();
				float defEnd = globalLabelFadeEnd();
				boolean matchesDefault = Math.abs(start - defStart) < 0.05f && Math.abs(end - defEnd) < 0.05f;
				if (!matchesDefault) {
					created.setLabelFadeRangeOverride(start, end);
				}
			}
		}
		Waypoint toSelect = created;
		maybeAddWaypointToActiveScope(created);
		boolean exitedDeaths = maybeExitDeathsFolderAfterWaypointCreated(created);
		boolean navChanged = maybeNavigateToContainerAfterWaypointCreated(created);
		wWaypointsClient.saveWaypoints();
		if (exitedDeaths || navChanged) {
			onNavigationChanged();
		} else {
			applySearchFilter();
		}
		selectWaypoint(toSelect);
	}

	private String commonGroupId(List<Waypoint> selection) {
		String groupId = null;
		for (Waypoint waypoint : selection) {
			String current = wWaypointsClient.waypointManager.getGroupIdForWaypoint(waypoint.getId());
			if (current == null) {
				return null;
			}
			if (groupId == null) {
				groupId = current;
			} else if (!groupId.equals(current)) {
				return null;
			}
		}
		return groupId;
	}

	private String commonFolderId(List<Waypoint> selection) {
		String folderId = null;
		for (Waypoint waypoint : selection) {
			String current = wWaypointsClient.waypointManager.getFolderIdForWaypoint(waypoint.getId());
			if (current == null) {
				return null;
			}
			if (folderId == null) {
				folderId = current;
			} else if (!folderId.equals(current)) {
				return null;
			}
		}
		return folderId;
	}

	private List<Waypoint> getMultiSelectedWaypoints() {
		List<Waypoint> out = new ArrayList<>();
		for (String id : multiSelectedIds) {
			Waypoint waypoint = wWaypointsClient.waypointManager.getById(id);
			if (waypoint != null) {
				out.add(waypoint);
			}
		}
		return out;
	}

	private List<MultiAction> getAvailableMultiActions() {
		return getAvailableMultiActions(getMultiSelectedWaypoints());
	}

	private List<MultiAction> getAvailableMultiActions(List<Waypoint> selection) {
		if (selection.isEmpty()) {
			return List.of();
		}
		if (selectionTouchesReadOnlyPartyLink(selection)) {
			return List.of();
		}
		if (selection.stream().anyMatch(w -> w != null && w.isDeathWaypoint())) {
			return List.of();
		}
		boolean allNormal = true;
		boolean allNormalOrClump = true;
		for (Waypoint waypoint : selection) {
			if (waypoint.getType() != Waypoint.Type.NORMAL) {
				allNormal = false;
			}
			if (waypoint.getType() != Waypoint.Type.NORMAL && waypoint.getType() != Waypoint.Type.CLUMP) {
				allNormalOrClump = false;
			}
		}
		List<MultiAction> actions = new ArrayList<>();
		if (selection.size() == 2 && allNormal) {
			BlockPos a = selection.get(0).getPosition();
			BlockPos b = selection.get(1).getPosition();
			int dx = a.getX() - b.getX();
			int dy = a.getY() - b.getY();
			int dz = a.getZ() - b.getZ();
			long distSq = (long) dx * (long) dx + (long) dy * (long) dy + (long) dz * (long) dz;
			if (distSq <= 32L * 32L) {
				actions.add(MultiAction.CONNECT);
			}
		}
		if (selection.size() >= 2 && allNormalOrClump) {
			actions.add(MultiAction.GROUP);
		}
		return actions;
	}

	private boolean isDeathsFolderId(String folderId) {
		if (folderId == null) {
			return false;
		}
		Waypoint folder = wWaypointsClient.waypointManager.getById(folderId);
		return folder != null && folder.getType() == Waypoint.Type.FOLDER && wWaypointsClient.isSystemDeathsFolder(folder);
	}

	private ListEntry entryAt(double mouseX, double mouseY) {
		if (!isMouseOverList(mouseX, mouseY)) {
			return null;
		}
		ensureLayoutCache();
		if (layoutRowTops == null) {
			return null;
		}
		for (int i = 0; i < listEntries.size(); i++) {
			ListEntry entry = listEntries.get(i);
			if (entry == null) {
				continue;
			}
			double y = layoutRowTops[i];
			if (y + listRowHeight < listTop || y > listTop + listHeight) {
				continue;
			}
			float reveal = layoutRowReveal != null && i < layoutRowReveal.length ? layoutRowReveal[i] : 1.0f;
			if (!entry.folderHeader && !entry.groupHeader && reveal < 0.35f) {
				continue;
			}
			if (mouseY >= y && mouseY <= y + listRowHeight) {
				return entry;
			}
		}
		return null;
	}

	private DropTarget resolveFolderReorderTarget(double mouseY) {
		if (listEntries.isEmpty()) {
			return null;
		}
		List<Integer> folderIndices = new ArrayList<>();
		for (int i = 0; i < listEntries.size(); i++) {
			ListEntry entry = listEntries.get(i);
			if (entry != null && entry.folderHeader) {
				folderIndices.add(i);
			}
		}
		if (folderIndices.isEmpty()) {
			return null;
		}
		int firstIdx = folderIndices.getFirst();
		int firstTop = rowTopForIndex(firstIdx);
		int topZone = folderTopDropZonePx();
		if (mouseY <= firstTop + topZone) {
			return new DropTarget(listEntries.get(firstIdx), false);
		}
		for (int idx : folderIndices) {
			int rowY = rowTopForIndex(idx);
			if (mouseY <= rowY + (listRowHeight / 2.0)) {
				return new DropTarget(listEntries.get(idx), false);
			}
		}
		int lastIdx = folderIndices.getLast();
		return new DropTarget(listEntries.get(lastIdx), true);
	}

	private DropTarget resolveDropTarget(double mouseX, double mouseY) {
		if (listEntries.isEmpty()) {
			return null;
		}
		if (draggingActive && dragSelectionHasFolder && isRootScope()) {
			int topZone = folderTopDropZonePx();
			if (!isMouseOverListExtendedTop(mouseX, mouseY, topZone)) {
				return null;
			}
			DropTarget folderTarget = resolveFolderReorderTarget(mouseY);
			if (folderTarget != null) {
				return folderTarget;
			}
		}
		if (!isMouseOverList(mouseX, mouseY)) {
			return null;
		}
		List<Integer> folderIndices = (draggingActive && isRootScope() && !dragSelectionHasFolder)
			? folderIndicesInList()
			: List.of();
		ListEntry entry = entryAt(mouseX, mouseY);
		if (entry == null && draggingActive && isRootScope() && !dragSelectionHasFolder) {
			if (isMouseInFolderSection(mouseY, folderIndices)) {
				DropTarget snapTarget = resolveNearestFolderDropTarget(mouseY, folderIndices);
				if (snapTarget != null) {
					return snapTarget;
				}
			}
		}
		if (entry != null) {
			int targetIndex = listEntries.indexOf(entry);
			int rowY = rowTopForIndex(targetIndex);
			boolean dropAfter = mouseY > rowY + (listRowHeight / 2.0);
			return new DropTarget(entry, dropAfter);
		}
		// If you're dragging into the empty area below the last row, treat it as a "drop to blank space"
		// (handled as a root-level drop), instead of snapping to the last entry (which can keep it in a folder/group).
		int lastIdx = listEntries.size() - 1;
		if (lastIdx >= 0) {
			int lastRowTop = rowTopForIndex(lastIdx);
			int lastRowBottom = lastRowTop + listRowHeight;
			if (mouseY > lastRowBottom) {
				return null;
			}
		}
		double relative = mouseY - listTop + listScroll;
		int index = (int) Math.floor(relative / listSpacing);
		if (index < 0) {
			return new DropTarget(listEntries.getFirst(), false);
		}
		if (index >= listEntries.size()) {
			return new DropTarget(listEntries.getLast(), true);
		}
		int rowY = rowTopForIndex(index);
		boolean dropAfter = mouseY > rowY + (listRowHeight / 2.0);
		return new DropTarget(listEntries.get(index), dropAfter);
	}

	private DropTarget resolveContainerBlockDropTarget(ListEntry containerEntry, double mouseY) {
		if (containerEntry == null) {
			return null;
		}
		int targetIndex = listEntries.indexOf(containerEntry);
		if (targetIndex < 0) {
			return null;
		}
		int baseIndent = containerEntry.indent;
		int endIndex = targetIndex;
		for (int i = targetIndex + 1; i < listEntries.size(); i++) {
			ListEntry entry = listEntries.get(i);
			if (entry == null || entry.indent <= baseIndent) {
				break;
			}
			endIndex = i;
		}
		double top = layoutRowTops != null && targetIndex < layoutRowTops.length
			? layoutRowTops[targetIndex]
			: rowTopForIndex(targetIndex);
		double bottom = layoutRowTops != null && endIndex < layoutRowTops.length
			? layoutRowTops[endIndex] + listRowHeight
			: rowTopForIndex(endIndex) + listRowHeight;
		boolean dropAfter = mouseY >= (top + bottom) / 2.0;
		return new DropTarget(containerEntry, dropAfter);
	}

	private ResolvedDropTarget computeDropTarget(double mouseX, double mouseY, boolean multiDragging) {
		DropTarget dropTarget = resolveDropTarget(mouseX, mouseY);
		if (multiDragging && dropTarget != null && dropTarget.entry != null && dropTarget.entry.waypoint != null) {
			if (dragSelectionIds.contains(dropTarget.entry.waypoint.getId())) {
				dropTarget = null;
			}
		}
		ListEntry hoveredContainer = resolveHoveredContainerEntry(mouseY);
		boolean customSort = isCustomSortOrder();
		boolean inMoveIntoZone = hoveredContainer != null
			&& (!customSort || isMouseInContainerMoveIntoZone(hoveredContainer, mouseX));

		DragIntentState dragState = dropTarget != null
			? resolveDragIntent(dropTarget, mouseX, mouseY, multiDragging)
			: new DragIntentState(DragIntent.NONE, null, false, null, 0);
		DragIntentState containerState = hoveredContainer != null
			? resolveContainerHoverIntent(hoveredContainer, mouseX, mouseY, multiDragging)
			: new DragIntentState(DragIntent.NONE, null, false, null, 0);

		boolean invalid = dragState.intent == DragIntent.INVALID || containerState.intent == DragIntent.INVALID;
		boolean greenActive = !invalid && inMoveIntoZone && containerState.intent == DragIntent.DROP_INTO;
		if (customSort && hoveredContainer != null && !greenActive) {
			DropTarget blockTarget = resolveContainerBlockDropTarget(hoveredContainer, mouseY);
			if (blockTarget != null && (dropTarget == null
				|| blockTarget.entry != dropTarget.entry
				|| blockTarget.dropAfter != dropTarget.dropAfter)) {
				dropTarget = blockTarget;
				dragState = resolveDragIntent(dropTarget, mouseX, mouseY, multiDragging);
				invalid = dragState.intent == DragIntent.INVALID || containerState.intent == DragIntent.INVALID;
				greenActive = !invalid && inMoveIntoZone && containerState.intent == DragIntent.DROP_INTO;
			}
		}
		DropMode mode;
		String invalidReason = containerState.invalidReason != null ? containerState.invalidReason : dragState.invalidReason;
		if (invalid) {
			mode = DropMode.INVALID;
		} else if (greenActive) {
			mode = DropMode.MOVE_INTO;
		} else if (dragState.intent == DragIntent.REORDER) {
			mode = DropMode.REORDER;
		} else {
			mode = DropMode.NONE;
		}

		return new ResolvedDropTarget(mode, dragState.target, dragState.rowY, hoveredContainer, invalidReason, greenActive);
	}

	private DragIntentState resolveDragIntent(DropTarget dropTarget, double mouseX, double mouseY, boolean multiDragging) {
		if (dropTarget == null || dropTarget.entry == null || dropTarget.entry.waypoint == null) {
			return new DragIntentState(DragIntent.NONE, dropTarget, false, null, 0);
		}
		if (draggingEntry == null || draggingEntry.waypoint == null) {
			return new DragIntentState(DragIntent.NONE, dropTarget, false, null, 0);
		}
		if (draggingEntry.waypoint.getId().equals(dropTarget.entry.waypoint.getId())) {
			return new DragIntentState(DragIntent.NONE, dropTarget, false, null, 0);
		}
		int targetIndex = listEntries.indexOf(dropTarget.entry);
		int rowY = targetIndex >= 0 ? rowTopForIndex(targetIndex) : (int) Math.round(mouseY - listRowHeight / 2.0);
		boolean headerTarget = dropTarget.entry.folderHeader || dropTarget.entry.groupHeader;
		boolean wantsMoveInto = headerTarget;
		if (headerTarget && isCustomSortOrder()) {
			wantsMoveInto = isMouseInContainerMoveIntoZone(dropTarget.entry, mouseX);
		}
		if (dragSelectionHasFolder && dropTarget.entry.folderHeader && dropTarget.dropAfter && targetIndex >= 0) {
			int baseIndent = dropTarget.entry.indent;
			int endIndex = targetIndex;
			for (int i = targetIndex + 1; i < listEntries.size(); i++) {
				ListEntry entry = listEntries.get(i);
				if (entry == null || entry.indent <= baseIndent) {
					break;
				}
				endIndex = i;
			}
			rowY = rowTopForIndex(endIndex);
		}
		if (dragSelectionInvalid) {
			return new DragIntentState(DragIntent.INVALID, dropTarget, false, "Not allowed.", rowY);
		}
		if (dragSelectionHasFolder) {
			if (dropTarget.entry.waypoint.getType() != Waypoint.Type.FOLDER) {
				return new DragIntentState(DragIntent.INVALID, dropTarget, false, "Folders only reorder with folders.", rowY);
			}
			wantsMoveInto = false;
		}
		if (dropTarget.entry.groupId != null && (dragSelectionHasGroup || dragSelectionHasFolder)) {
			return new DragIntentState(DragIntent.INVALID, dropTarget, false, "Groups cannot contain groups.", rowY);
		}
		if (!dragSelectionHasFolder && dropTarget.entry.folderHeader && isRootScope()) {
			if (isMouseInFolderSection(mouseY, folderIndicesInList())) {
				wantsMoveInto = true;
			} else if (!wantsMoveInto) {
				return new DragIntentState(DragIntent.INVALID, dropTarget, false, "Drop into the folder to move.", rowY);
			}
		}
		boolean moveIntoAllowed = wantsMoveInto && isMoveIntoAllowed(dropTarget.entry, draggingEntry.waypoint);
		boolean moveInto = wantsMoveInto && moveIntoAllowed;
		String invalidReason = dragDropInvalidReason(dropTarget.entry, multiDragging);
		DragIntent intent = invalidReason != null ? DragIntent.INVALID : DragIntent.REORDER;
		if (moveInto && invalidReason == null) {
			intent = DragIntent.DROP_INTO;
		}
		return new DragIntentState(intent, dropTarget, moveInto, invalidReason, rowY);
	}

	private boolean isMoveIntoAllowed(ListEntry target, Waypoint dragged) {
		if (target == null || dragged == null) {
			return false;
		}
		if (dragSelectionInvalid) {
			return false;
		}
		boolean multiDragging = dragSelectionIds.size() > 1;
		if (target.folderHeader) {
			if (multiDragging) {
				return !dragSelectionHasFolder;
			}
			return dragged.getType() != Waypoint.Type.FOLDER;
		}
		if (target.groupHeader) {
			if (multiDragging) {
				return dragSelectionHasLeaf && !dragSelectionHasGroup && !dragSelectionHasFolder;
			}
			return dragged.getType() == Waypoint.Type.NORMAL || dragged.getType() == Waypoint.Type.CLUMP;
		}
		return false;
	}

	private String dragDropInvalidReason(ListEntry dropTargetEntry, boolean multiDragging) {
		if (dragSelectionInvalid) {
			return "Not allowed.";
		}
		if (dragSelectionHasFolder) {
			return null;
		}
		if (dropTargetEntry == null || dropTargetEntry.waypoint == null) {
			return null;
		}
		if (draggingEntry == null || draggingEntry.waypoint == null) {
			return null;
		}
		boolean dragAnyDeath = false;
		boolean dragAllDeath = true;
		boolean dragIsGroupOrFolder = false;
		List<ListEntry> dragEntries = multiDragging ? getMultiDragEntriesInListOrder() : List.of(draggingEntry);
		for (ListEntry e : dragEntries) {
			if (e == null || e.waypoint == null) continue;
			boolean d = e.waypoint.isDeathWaypoint();
			dragAnyDeath |= d;
			dragAllDeath &= d;
			if (e.waypoint.getType() == Waypoint.Type.GROUP || e.waypoint.getType() == Waypoint.Type.FOLDER) {
				dragIsGroupOrFolder = true;
			}
		}

		String dropFolderId = dropTargetEntry.folderHeader ? dropTargetEntry.waypoint.getId() : dropTargetEntry.folderId;
		String dropGroupId = dropTargetEntry.groupHeader ? dropTargetEntry.waypoint.getId() : dropTargetEntry.groupId;
		boolean dropIsDeaths = dropFolderId != null && isDeathsFolderId(dropFolderId);

		if (dropIsDeaths) {
			if (!dragAllDeath || dragIsGroupOrFolder) {
				return "Deaths folder only holds death waypoints.";
			}
		} else if (dragAnyDeath) {
			return "Death waypoints stay in the Deaths folder.";
		}
		if (dragAnyDeath && dropGroupId != null) {
			return "Death waypoints cannot be grouped.";
		}
		return null;
	}

	private void registerDropSuccess(DragIntentState dragState, boolean multiDragging) {
		lastDropSuccessAtMs = System.currentTimeMillis();
		lastDropSuccessIds.clear();
		if (dragState != null && dragState.intent == DragIntent.DROP_INTO && dragState.target != null && dragState.target.entry != null) {
			lastDropSuccessIds.add(dragState.target.entry.waypoint.getId());
			return;
		}
		if (multiDragging) {
			for (String id : dragSelectionOrderedIds) {
				if (id != null) {
					lastDropSuccessIds.add(id);
				}
			}
		} else if (draggingEntry != null && draggingEntry.waypoint != null) {
			lastDropSuccessIds.add(draggingEntry.waypoint.getId());
		}
	}

	private void registerDropRejected(boolean multiDragging) {
		lastDropRejectedAtMs = System.currentTimeMillis();
		lastDropRejectedIds.clear();
		if (multiDragging) {
			for (String id : dragSelectionOrderedIds) {
				if (id != null) {
					lastDropRejectedIds.add(id);
				}
			}
		} else if (draggingEntry != null && draggingEntry.waypoint != null) {
			lastDropRejectedIds.add(draggingEntry.waypoint.getId());
		}
	}

	private void clearDragSelection() {
		dragSelectionOrderedIds.clear();
		dragSelectionIds.clear();
		dragSelectionHasFolder = false;
		dragSelectionHasGroup = false;
		dragSelectionHasLeaf = false;
		dragSelectionMixedContainers = false;
		dragSelectionGroupId = null;
		dragSelectionFolderId = null;
		dragSelectionMinIndent = 0;
		dragSelectionInvalid = false;
	}

	private boolean wasFolderOpenForDrag(String folderId) {
		if (folderId == null) {
			return false;
		}
		return !foldedFolderIds.contains(folderId) && !closingFolderIds.contains(folderId);
	}

	private boolean wasGroupOpenForDrag(String groupId) {
		if (groupId == null) {
			return false;
		}
		return !foldedGroupIds.contains(groupId) && !closingGroupIds.contains(groupId);
	}

	private void beginDragCollapseForSelection() {
		dragPriorFolderOpen.clear();
		dragPriorGroupOpen.clear();
		dragCollapsedFolderIds.clear();
		dragCollapsedGroupIds.clear();
		if (draggingEntry == null || draggingEntry.waypoint == null) {
			return;
		}
		List<ListEntry> dragEntries = dragSelectionIds.size() > 1 ? getMultiDragEntriesInListOrder() : List.of(draggingEntry);
		boolean needsRebuild = false;
		for (ListEntry entry : dragEntries) {
			if (entry == null || entry.waypoint == null) {
				continue;
			}
			String id = entry.waypoint.getId();
			if (entry.waypoint.getType() == Waypoint.Type.FOLDER) {
				boolean wasOpen = wasFolderOpenForDrag(id);
				dragPriorFolderOpen.put(id, wasOpen);
				dragCollapsedFolderIds.add(id);
				foldedFolderIds.add(id);
				closingFolderIds.remove(id);
				folderAnimTargets.remove(id);
				folderAnimProgress.put(id, 0.0f);
				needsRebuild |= wasOpen;
			} else if (entry.waypoint.getType() == Waypoint.Type.GROUP) {
				boolean wasOpen = wasGroupOpenForDrag(id);
				dragPriorGroupOpen.put(id, wasOpen);
				dragCollapsedGroupIds.add(id);
				foldedGroupIds.add(id);
				closingGroupIds.remove(id);
				groupAnimTargets.remove(id);
				groupAnimProgress.put(id, 0.0f);
				needsRebuild |= wasOpen;
			}
		}
		if (needsRebuild) {
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
	}

	private void restoreDragCollapsedContainers() {
		if (dragCollapsedFolderIds.isEmpty() && dragCollapsedGroupIds.isEmpty()) {
			return;
		}
		boolean needsRebuild = false;
		for (String id : new ArrayList<>(dragCollapsedFolderIds)) {
			boolean shouldOpen = dragPriorFolderOpen.getOrDefault(id, false);
			closingFolderIds.remove(id);
			if (shouldOpen) {
				foldedFolderIds.remove(id);
				setFolderAnimTarget(id, true);
				needsRebuild = true;
			} else {
				foldedFolderIds.add(id);
			}
		}
		for (String id : new ArrayList<>(dragCollapsedGroupIds)) {
			boolean shouldOpen = dragPriorGroupOpen.getOrDefault(id, false);
			closingGroupIds.remove(id);
			if (shouldOpen) {
				foldedGroupIds.remove(id);
				setGroupAnimTarget(id, true);
				needsRebuild = true;
			} else {
				foldedGroupIds.add(id);
			}
		}
		dragPriorFolderOpen.clear();
		dragPriorGroupOpen.clear();
		dragCollapsedFolderIds.clear();
		dragCollapsedGroupIds.clear();
		if (needsRebuild) {
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
	}

	private void captureDragSelection() {
		clearDragSelection();
		if (draggingEntry == null || draggingEntry.waypoint == null) {
			return;
		}
		boolean useMulti = multiSelectedIds.size() > 1 && multiSelectedIds.contains(draggingEntry.waypoint.getId());
		if (useMulti) {
			java.util.Set<String> selectedContainerIds = new java.util.HashSet<>();
			for (ListEntry entry : listEntries) {
				if (entry == null || entry.waypoint == null) continue;
				if (!multiSelectedIds.contains(entry.waypoint.getId())) continue;
				if (entry.folderHeader || entry.groupHeader) {
					selectedContainerIds.add(entry.waypoint.getId());
				}
			}
			java.util.ArrayDeque<DragContainerFrame> stack = new java.util.ArrayDeque<>();
			for (ListEntry entry : listEntries) {
				if (entry == null || entry.waypoint == null) continue;
				while (!stack.isEmpty() && entry.indent <= stack.peek().indent) {
					stack.pop();
				}
				boolean ancestorSelected = !stack.isEmpty() && stack.peek().selectedInChain;
				if (multiSelectedIds.contains(entry.waypoint.getId())) {
					if (!ancestorSelected) {
						addDragSelectionEntry(entry);
					}
				}
				if (entry.folderHeader || entry.groupHeader) {
					boolean selfSelected = selectedContainerIds.contains(entry.waypoint.getId());
					stack.push(new DragContainerFrame(entry.indent, ancestorSelected || selfSelected));
				}
			}
		} else {
			addDragSelectionEntry(draggingEntry);
		}
		if (dragSelectionOrderedIds.size() > 1) {
			if (dragSelectionHasFolder && (dragSelectionHasGroup || dragSelectionHasLeaf)) {
				dragSelectionInvalid = true;
			}
		}
	}

	private void addDragSelectionEntry(ListEntry entry) {
		if (entry == null || entry.waypoint == null) {
			return;
		}
		String id = entry.waypoint.getId();
		if (id == null || dragSelectionIds.contains(id)) {
			return;
		}
		dragSelectionOrderedIds.add(id);
		dragSelectionIds.add(id);
		dragSelectionMinIndent = dragSelectionOrderedIds.size() == 1
			? entry.indent
			: Math.min(dragSelectionMinIndent, entry.indent);

		Waypoint.Type type = entry.waypoint.getType();
		if (type == Waypoint.Type.FOLDER) {
			dragSelectionHasFolder = true;
		} else if (type == Waypoint.Type.GROUP) {
			dragSelectionHasGroup = true;
		} else if (type == Waypoint.Type.NORMAL || type == Waypoint.Type.CLUMP) {
			dragSelectionHasLeaf = true;
		}

		String parentGroupId = type == Waypoint.Type.GROUP ? null : entry.groupId;
		String parentFolderId = type == Waypoint.Type.FOLDER ? null : entry.folderId;

		if (dragSelectionGroupId == null) {
			dragSelectionGroupId = parentGroupId;
		} else if (!java.util.Objects.equals(dragSelectionGroupId, parentGroupId)) {
			dragSelectionMixedContainers = true;
			dragSelectionGroupId = null;
		}
		if (dragSelectionFolderId == null) {
			dragSelectionFolderId = parentFolderId;
		} else if (!java.util.Objects.equals(dragSelectionFolderId, parentFolderId)) {
			dragSelectionMixedContainers = true;
			dragSelectionFolderId = null;
		}
	}

	private DropTarget resolveEmptySpaceDropTargetForDrag() {
		if (draggingEntry == null || draggingEntry.waypoint == null || listEntries.isEmpty()) {
			return null;
		}
		boolean multiDragging = draggingActive && dragSelectionIds.size() > 1;

		java.util.Set<String> movingIds = new java.util.HashSet<>();
		if (multiDragging) {
			movingIds.addAll(dragSelectionIds);
		} else {
			movingIds.add(draggingEntry.waypoint.getId());
		}

		for (int i = listEntries.size() - 1; i >= 0; i--) {
			ListEntry entry = listEntries.get(i);
			if (entry == null || entry.waypoint == null) continue;
			if (entry.indent != 0) continue;
			if (movingIds.contains(entry.waypoint.getId())) continue;
			return new DropTarget(entry, true);
		}
		for (int i = listEntries.size() - 1; i >= 0; i--) {
			ListEntry entry = listEntries.get(i);
			if (entry == null || entry.waypoint == null) continue;
			if (movingIds.contains(entry.waypoint.getId())) continue;
			return new DropTarget(entry, true);
		}
		return null;
	}

	private boolean isMouseOverList(double mouseX, double mouseY) {
		return mouseX >= listLeft && mouseX <= listLeft + listWidth
			&& mouseY >= listTop && mouseY <= listTop + listHeight;
	}

	private boolean isDragStartAllowed(ListEntry entry, double mouseX) {
		if (entry == null) {
			return false;
		}
		int rightLimit = listLeft + listWidth - 28;
		return mouseX <= rightLimit;
	}

	private double clampListScroll(double value, int contentHeight) {
		int max = Math.max(0, contentHeight - listHeight + listScrollPadding);
		if (value < 0) {
			return 0;
		}
		if (value > max) {
			return max;
		}
		return value;
	}

	private boolean isDragOutOfContainer(double mouseX, int indent, boolean inContainer) {
		if (!inContainer) {
			return false;
		}
		if (indent <= 0) {
			return false;
		}
		int boundaryIndent = Math.max(0, indent - 1);
		int boundaryX = listLeft + listInnerPadding + boundaryIndent * 14 + 4;
		return mouseX < boundaryX;
	}

	private boolean isMouseInContainerMoveIntoZone(ListEntry entry, double mouseX) {
		if (entry == null) {
			return false;
		}
		int childIndent = entry.indent + 1;
		int thresholdX = listLeft + listInnerPadding + (childIndent * 14) - 2;
		return mouseX >= thresholdX;
	}

	private boolean handleDrop(ListEntry dragged, ListEntry target, boolean dropAfter, double mouseX, boolean allowMoveInto) {
		if (dragged == null || target == null) {
			return false;
		}
		if (dragged.waypoint.getId().equals(target.waypoint.getId())) {
			return false;
		}

		Waypoint draggedWaypoint = dragged.waypoint;
		Waypoint targetWaypoint = target.waypoint;
		String draggedGroupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(draggedWaypoint.getId());
		String draggedFolderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(draggedWaypoint.getId());
		String targetGroupId = target.groupId;
		String targetFolderId = target.folderId;
		if (!allowMoveInto) {
			String activeGroupId = null;
			String activeFolderId = null;
			WaypointMenuNavigation.State n = nav();
			if (n != null) {
				if (n.activeType() == WaypointMenuNavigation.ScopeType.GROUP) {
					activeGroupId = n.activeId();
				} else if (n.activeType() == WaypointMenuNavigation.ScopeType.FOLDER) {
					activeFolderId = n.activeId();
				}
			}
			if (target.groupHeader) {
				if (activeGroupId == null || !targetWaypoint.getId().equals(activeGroupId)) {
					targetGroupId = null;
				}
			} else if (targetGroupId != null) {
				if (activeGroupId == null || !targetGroupId.equals(activeGroupId)) {
					targetGroupId = null;
				}
			}
			if (target.folderHeader) {
				if (activeFolderId == null || !targetWaypoint.getId().equals(activeFolderId)) {
					targetFolderId = null;
				}
			} else if (targetFolderId != null) {
				if (activeFolderId == null || !targetFolderId.equals(activeFolderId)) {
					targetFolderId = null;
				}
			}
		}
		boolean forceRoot = isDragOutOfContainer(mouseX, dragged.indent, draggedGroupId != null || draggedFolderId != null);
		String targetTopId = targetFolderId != null ? targetFolderId : (targetGroupId != null ? targetGroupId : targetWaypoint.getId());
		if (forceRoot) {
			targetGroupId = null;
			targetFolderId = null;
		}

		boolean draggedIsDeath = draggedWaypoint.isDeathWaypoint();
		boolean draggedInDeathsFolder = draggedFolderId != null && isDeathsFolderId(draggedFolderId);
		boolean targetIsDeathsFolder = targetFolderId != null && isDeathsFolderId(targetFolderId);
		if (draggedIsDeath) {
			// Death waypoints are locked to the Deaths folder (no moving out / grouping) to avoid duplication.
			if (!draggedInDeathsFolder || !targetIsDeathsFolder || targetGroupId != null) {
				showStatusToast("Death waypoints stay in the Deaths folder.");
				return false;
			}
		} else {
			// Nothing else can be moved into the Deaths folder.
			if (targetIsDeathsFolder) {
				showStatusToast("The Deaths folder is separate.");
				return false;
			}
		}
		boolean movingIntoPartyLink = isPartyLinkDestination(targetFolderId, targetGroupId);
		boolean draggedInPartyLink = isWaypointInPartyLinkScope(draggedWaypoint);
		if (isPartyLinkReadOnlyActive() && (movingIntoPartyLink || draggedInPartyLink)) {
			showStatusToast("Party Link is read-only (Send is OFF).");
			return false;
		}
		if (movingIntoPartyLink && !draggedInPartyLink && draggedWaypoint.isLocked()) {
			showStatusToast("Locked waypoints cannot be moved into Party Link.");
			return false;
		}
		UndoState before = captureUndoState();
		boolean changed = false;

		if (draggedWaypoint.getType() == Waypoint.Type.FOLDER) {
			String folderTargetTopId = targetFolderId != null ? targetFolderId : (targetGroupId != null ? targetGroupId : targetWaypoint.getId());
			if (!draggedWaypoint.getId().equals(folderTargetTopId)) {
				changed = dropAfter
					? wWaypointsClient.waypointManager.moveWaypointAfter(draggedWaypoint.getId(), folderTargetTopId)
					: wWaypointsClient.waypointManager.moveWaypointBefore(draggedWaypoint.getId(), folderTargetTopId);
			}
		} else if (targetFolderId != null && draggedWaypoint.getType() == Waypoint.Type.GROUP) {
			Waypoint targetFolder = wWaypointsClient.waypointManager.getById(targetFolderId);
			if (targetFolder == null || targetFolder.getType() != Waypoint.Type.FOLDER) {
				return false;
			}
			String anchorId = targetGroupId != null ? targetGroupId : (target.folderHeader ? null : targetWaypoint.getId());
			if (draggedFolderId != null && draggedFolderId.equals(targetFolderId)) {
				if (anchorId != null) {
					changed = dropAfter
						? wWaypointsClient.waypointManager.moveFolderMemberAfter(targetFolderId, draggedWaypoint.getId(), anchorId)
						: wWaypointsClient.waypointManager.moveFolderMemberBefore(targetFolderId, draggedWaypoint.getId(), anchorId);
				}
			} else {
				if (draggedFolderId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromFolder(draggedWaypoint.getId());
					changed = true;
				}
				if (draggedGroupId != null) {
					// Should never happen, but keep invariants intact.
					wWaypointsClient.waypointManager.removeWaypointFromGroup(draggedWaypoint.getId());
					changed = true;
				}
				boolean added = wWaypointsClient.waypointManager.addMemberToFolder(targetFolder, draggedWaypoint);
				changed |= added;
				if (added && anchorId != null) {
					if (dropAfter) {
						wWaypointsClient.waypointManager.moveFolderMemberAfter(targetFolderId, draggedWaypoint.getId(), anchorId);
					} else {
						wWaypointsClient.waypointManager.moveFolderMemberBefore(targetFolderId, draggedWaypoint.getId(), anchorId);
					}
				}
			}
		} else if (targetGroupId != null) {
			Waypoint targetGroup = wWaypointsClient.waypointManager.getById(targetGroupId);
			if (targetGroup == null || targetGroup.getType() != Waypoint.Type.GROUP) {
				return false;
			}
			if (draggedWaypoint.getType() == Waypoint.Type.GROUP) {
				if (targetFolderId == null && draggedFolderId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromFolder(draggedWaypoint.getId());
					changed = true;
				}
				String groupTargetTopId = targetFolderId != null ? targetFolderId : (target.groupHeader ? targetWaypoint.getId() : targetGroupId);
				if (!draggedWaypoint.getId().equals(groupTargetTopId)) {
					changed |= dropAfter
						? wWaypointsClient.waypointManager.moveWaypointAfter(draggedWaypoint.getId(), groupTargetTopId)
						: wWaypointsClient.waypointManager.moveWaypointBefore(draggedWaypoint.getId(), groupTargetTopId);
				}
			} else {
				if (draggedGroupId != null && draggedGroupId.equals(targetGroupId)) {
					if (!target.groupHeader) {
						changed = dropAfter
							? wWaypointsClient.waypointManager.moveGroupMemberAfter(targetGroupId, draggedWaypoint.getId(), targetWaypoint.getId())
							: wWaypointsClient.waypointManager.moveGroupMemberBefore(targetGroupId, draggedWaypoint.getId(), targetWaypoint.getId());
					}
				} else {
				changed = wWaypointsClient.waypointManager.addMemberToGroup(targetGroup, draggedWaypoint);
				if (changed && !target.groupHeader) {
					if (dropAfter) {
						wWaypointsClient.waypointManager.moveGroupMemberAfter(targetGroupId, draggedWaypoint.getId(), targetWaypoint.getId());
					} else {
							wWaypointsClient.waypointManager.moveGroupMemberBefore(targetGroupId, draggedWaypoint.getId(), targetWaypoint.getId());
						}
					}
				}
			}
		} else if (targetFolderId != null) {
			if (draggedWaypoint.getType() == Waypoint.Type.FOLDER) {
				return false;
			}
			Waypoint targetFolder = wWaypointsClient.waypointManager.getById(targetFolderId);
			if (targetFolder == null || targetFolder.getType() != Waypoint.Type.FOLDER) {
				return false;
			}

			if (draggedFolderId != null && draggedFolderId.equals(targetFolderId)) {
				if (!target.folderHeader) {
					changed = dropAfter
						? wWaypointsClient.waypointManager.moveFolderMemberAfter(targetFolderId, draggedWaypoint.getId(), targetWaypoint.getId())
						: wWaypointsClient.waypointManager.moveFolderMemberBefore(targetFolderId, draggedWaypoint.getId(), targetWaypoint.getId());
				}
			} else {
				if (draggedGroupId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromGroup(draggedWaypoint.getId());
					changed = true;
				}
				if (draggedFolderId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromFolder(draggedWaypoint.getId());
					changed = true;
				}
				boolean added = wWaypointsClient.waypointManager.addMemberToFolder(targetFolder, draggedWaypoint);
				changed |= added;
				if (added && !target.folderHeader) {
					if (dropAfter) {
						wWaypointsClient.waypointManager.moveFolderMemberAfter(targetFolderId, draggedWaypoint.getId(), targetWaypoint.getId());
					} else {
						wWaypointsClient.waypointManager.moveFolderMemberBefore(targetFolderId, draggedWaypoint.getId(), targetWaypoint.getId());
					}
				}
			}
		} else {
			if (draggedGroupId != null) {
				wWaypointsClient.waypointManager.removeWaypointFromGroup(draggedWaypoint.getId());
				changed = true;
			}
			if (draggedFolderId != null) {
				wWaypointsClient.waypointManager.removeWaypointFromFolder(draggedWaypoint.getId());
				changed = true;
			}
			String anchorId = forceRoot ? targetTopId : targetWaypoint.getId();
			changed |= dropAfter
				? wWaypointsClient.waypointManager.moveWaypointAfter(draggedWaypoint.getId(), anchorId)
				: wWaypointsClient.waypointManager.moveWaypointBefore(draggedWaypoint.getId(), anchorId);
		}

		if (changed) {
			pushUndoState(before);
			if (!isCustomSortOrder() && minecraft != null && minecraft.player != null) {
				wWaypointsClient.waypointManager.applyWaypointMenuGroupMemberSortNow(minecraft.player.blockPosition());
			}
			wWaypointsClient.saveWaypoints();
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
		return changed;
	}

	private List<ListEntry> getMultiDragEntriesInListOrder() {
		if (dragSelectionOrderedIds.isEmpty()) {
			if (multiSelectedIds.size() <= 1) {
				return List.of();
			}
		}
		List<ListEntry> out = new ArrayList<>();
		if (!dragSelectionOrderedIds.isEmpty()) {
			for (String id : dragSelectionOrderedIds) {
				if (id == null) continue;
				for (ListEntry entry : listEntries) {
					if (entry == null || entry.waypoint == null) continue;
					if (id.equals(entry.waypoint.getId())) {
						out.add(entry);
						break;
					}
				}
			}
		} else {
			for (ListEntry entry : listEntries) {
				if (entry == null || entry.waypoint == null) {
					continue;
				}
				if (multiSelectedIds.contains(entry.waypoint.getId())) {
					out.add(entry);
				}
			}
		}
		return out;
	}

	private boolean handleDropMulti(ListEntry dragged, ListEntry target, boolean dropAfter, double mouseX, double mouseY, boolean allowMoveInto) {
		if (dragged == null || target == null || dragged.waypoint == null || target.waypoint == null) {
			return false;
		}
		if (dragSelectionIds.size() <= 1) {
			return handleDrop(dragged, target, dropAfter, mouseX, allowMoveInto);
		}
		if (dragSelectionInvalid) {
			return false;
		}
		if (dragSelectionIds.contains(target.waypoint.getId())) {
			return false;
		}

		List<ListEntry> draggedEntries = getMultiDragEntriesInListOrder();
		if (draggedEntries.size() <= 1) {
			return handleDrop(dragged, target, dropAfter, mouseX, allowMoveInto);
		}

		boolean headerTarget = target.folderHeader || target.groupHeader;
		boolean wantsMoveInto = headerTarget && allowMoveInto;

		if (dragSelectionHasFolder) {
			if (target.waypoint.getType() != Waypoint.Type.FOLDER) {
				return false;
			}
			if (wantsMoveInto) {
				return false;
			}
			UndoState before = captureUndoState();
			boolean changed = false;
			String anchorId = target.waypoint.getId();
			if (dropAfter) {
				for (ListEntry entry : draggedEntries) {
					if (entry == null || entry.waypoint == null) continue;
					String id = entry.waypoint.getId();
					changed |= wWaypointsClient.waypointManager.moveWaypointAfter(id, anchorId);
					anchorId = id;
				}
			} else {
				for (int i = draggedEntries.size() - 1; i >= 0; i--) {
					ListEntry entry = draggedEntries.get(i);
					if (entry == null || entry.waypoint == null) continue;
					String id = entry.waypoint.getId();
					changed |= wWaypointsClient.waypointManager.moveWaypointBefore(id, anchorId);
					anchorId = id;
				}
			}
			if (changed) {
				pushUndoState(before);
				if (!isCustomSortOrder() && minecraft != null && minecraft.player != null) {
					wWaypointsClient.waypointManager.applyWaypointMenuGroupMemberSortNow(minecraft.player.blockPosition());
				}
				wWaypointsClient.saveWaypoints();
				applySearchFilter();
				rebuildList();
				updateActionButtons();
			}
			return changed;
		}

		UndoState before = captureUndoState();
		boolean changed = false;

		String targetGroupId = target.groupId;
		String targetFolderId = target.folderId;
		if (!allowMoveInto) {
			String activeGroupId = null;
			String activeFolderId = null;
			WaypointMenuNavigation.State n = nav();
			if (n != null) {
				if (n.activeType() == WaypointMenuNavigation.ScopeType.GROUP) {
					activeGroupId = n.activeId();
				} else if (n.activeType() == WaypointMenuNavigation.ScopeType.FOLDER) {
					activeFolderId = n.activeId();
				}
			}
			if (target.groupHeader) {
				if (activeGroupId == null || !target.waypoint.getId().equals(activeGroupId)) {
					targetGroupId = null;
				}
			} else if (targetGroupId != null) {
				if (activeGroupId == null || !targetGroupId.equals(activeGroupId)) {
					targetGroupId = null;
				}
			}
			if (target.folderHeader) {
				if (activeFolderId == null || !target.waypoint.getId().equals(activeFolderId)) {
					targetFolderId = null;
				}
			} else if (targetFolderId != null) {
				if (activeFolderId == null || !targetFolderId.equals(activeFolderId)) {
					targetFolderId = null;
				}
			}
		}
		String targetTopId = targetFolderId != null ? targetFolderId : (targetGroupId != null ? targetGroupId : target.waypoint.getId());
		boolean forceRoot = isDragOutOfContainer(mouseX, dragSelectionMinIndent, dragSelectionGroupId != null || dragSelectionFolderId != null);
		if (forceRoot) {
			targetGroupId = null;
			targetFolderId = null;
		}

		boolean anyDeath = false;
		boolean allDeath = true;
		for (ListEntry entry : draggedEntries) {
			if (entry == null || entry.waypoint == null) continue;
			boolean isDeath = entry.waypoint.isDeathWaypoint();
			anyDeath |= isDeath;
			allDeath &= isDeath;
		}
		if (anyDeath) {
			boolean inDeaths = dragSelectionFolderId != null && isDeathsFolderId(dragSelectionFolderId);
			boolean targetIsDeaths = targetFolderId != null && isDeathsFolderId(targetFolderId);
			if (!allDeath || !inDeaths || !targetIsDeaths || targetGroupId != null) {
				showStatusToast("Death waypoints stay in the Deaths folder.");
				return false;
			}
		} else if (targetFolderId != null && isDeathsFolderId(targetFolderId)) {
			showStatusToast("The Deaths folder is separate.");
			return false;
		}
		boolean movingIntoPartyLink = isPartyLinkDestination(targetFolderId, targetGroupId);
		boolean sourceInPartyLink = false;
		for (ListEntry entry : draggedEntries) {
			if (entry != null && entry.waypoint != null && isWaypointInPartyLinkScope(entry.waypoint)) {
				sourceInPartyLink = true;
				break;
			}
		}
		if (isPartyLinkReadOnlyActive() && (movingIntoPartyLink || sourceInPartyLink)) {
			showStatusToast("Party Link is read-only (Send is OFF).");
			return false;
		}
		if (movingIntoPartyLink && !sourceInPartyLink) {
			for (ListEntry entry : draggedEntries) {
				if (entry == null || entry.waypoint == null) {
					continue;
				}
				if (entry.waypoint.isLocked()) {
					showStatusToast("Locked waypoints cannot be moved into Party Link.");
					return false;
				}
			}
		}

		if (targetGroupId != null) {
			for (ListEntry entry : draggedEntries) {
				Waypoint waypoint = entry.waypoint;
				if (waypoint == null) {
					continue;
				}
				if (waypoint.getType() == Waypoint.Type.GROUP || waypoint.getType() == Waypoint.Type.FOLDER) {
					return false;
				}
			}
			Waypoint targetGroup = wWaypointsClient.waypointManager.getById(targetGroupId);
			if (targetGroup == null || targetGroup.getType() != Waypoint.Type.GROUP) {
				return false;
			}
			for (ListEntry entry : draggedEntries) {
				Waypoint waypoint = entry.waypoint;
				if (waypoint == null || waypoint.getType() == Waypoint.Type.FOLDER) {
					continue;
				}
				changed |= wWaypointsClient.waypointManager.addMemberToGroup(targetGroup, waypoint);
			}
			if (!target.groupHeader) {
				String anchorId = target.waypoint.getId();
				if (dropAfter) {
					for (ListEntry entry : draggedEntries) {
						String id = entry.waypoint.getId();
						wWaypointsClient.waypointManager.moveGroupMemberAfter(targetGroupId, id, anchorId);
						anchorId = id;
					}
				} else {
					for (int i = draggedEntries.size() - 1; i >= 0; i--) {
						String id = draggedEntries.get(i).waypoint.getId();
						wWaypointsClient.waypointManager.moveGroupMemberBefore(targetGroupId, id, anchorId);
						anchorId = id;
					}
				}
			}
		} else if (targetFolderId != null) {
			Waypoint targetFolder = wWaypointsClient.waypointManager.getById(targetFolderId);
			if (targetFolder == null || targetFolder.getType() != Waypoint.Type.FOLDER) {
				return false;
			}
			for (ListEntry entry : draggedEntries) {
				Waypoint waypoint = entry.waypoint;
				if (waypoint == null || waypoint.getType() == Waypoint.Type.FOLDER) {
					continue;
				}
				String groupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(waypoint.getId());
				if (groupId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromGroup(waypoint.getId());
					changed = true;
				}
				String folderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(waypoint.getId());
				if (folderId != null && !folderId.equals(targetFolderId)) {
					wWaypointsClient.waypointManager.removeWaypointFromFolder(waypoint.getId());
					changed = true;
				}
				changed |= wWaypointsClient.waypointManager.addMemberToFolder(targetFolder, waypoint);
			}

			if (!target.folderHeader) {
				String anchorId = target.waypoint.getId();
				if (dropAfter) {
					for (ListEntry entry : draggedEntries) {
						String id = entry.waypoint.getId();
						wWaypointsClient.waypointManager.moveFolderMemberAfter(targetFolderId, id, anchorId);
						anchorId = id;
					}
				} else {
					for (int i = draggedEntries.size() - 1; i >= 0; i--) {
						String id = draggedEntries.get(i).waypoint.getId();
						wWaypointsClient.waypointManager.moveFolderMemberBefore(targetFolderId, id, anchorId);
						anchorId = id;
					}
				}
			}
		} else {
			for (ListEntry entry : draggedEntries) {
				Waypoint waypoint = entry.waypoint;
				if (waypoint == null || waypoint.getType() == Waypoint.Type.GROUP || waypoint.getType() == Waypoint.Type.FOLDER) {
					continue;
				}
				String groupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(waypoint.getId());
				if (groupId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromGroup(waypoint.getId());
					changed = true;
				}
				String folderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(waypoint.getId());
				if (folderId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromFolder(waypoint.getId());
					changed = true;
				}
			}

			String anchorId = forceRoot ? targetTopId : target.waypoint.getId();
			if (dropAfter) {
				for (ListEntry entry : draggedEntries) {
					String id = entry.waypoint.getId();
					changed |= wWaypointsClient.waypointManager.moveWaypointAfter(id, anchorId);
					anchorId = id;
				}
			} else {
				for (int i = draggedEntries.size() - 1; i >= 0; i--) {
					String id = draggedEntries.get(i).waypoint.getId();
					changed |= wWaypointsClient.waypointManager.moveWaypointBefore(id, anchorId);
					anchorId = id;
				}
			}
		}

		if (changed) {
			pushUndoState(before);
			if (!isCustomSortOrder() && minecraft != null && minecraft.player != null) {
				wWaypointsClient.waypointManager.applyWaypointMenuGroupMemberSortNow(minecraft.player.blockPosition());
			}
			wWaypointsClient.saveWaypoints();
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
		return changed;
	}

	private WaypointMenuNavigation.Entry parentNavigationEntry() {
		WaypointMenuNavigation.State n = nav();
		if (n == null) {
			return null;
		}
		List<WaypointMenuNavigation.Entry> stack = n.stack();
		if (stack.isEmpty()) {
			return null;
		}
		int parentIdx = stack.size() - 2;
		if (parentIdx < 0) {
			return null;
		}
		return stack.get(parentIdx);
	}

	private boolean moveDragSelectionToRootFromContainer() {
		if (!isRootScope()) {
			return false;
		}
		if (dragSelectionInvalid) {
			return false;
		}
		if (dragSelectionGroupId == null && dragSelectionFolderId == null) {
			return false;
		}
		List<ListEntry> draggedEntries = dragSelectionIds.size() > 1
			? getMultiDragEntriesInListOrder()
			: (draggingEntry != null ? List.of(draggingEntry) : List.of());
		if (draggedEntries.isEmpty()) {
			return false;
		}
		java.util.Set<String> movingIds = new java.util.HashSet<>();
		for (ListEntry entry : draggedEntries) {
			if (entry == null || entry.waypoint == null) continue;
			String id = entry.waypoint.getId();
			if (id != null) {
				movingIds.add(id);
			}
		}

		boolean anyDeath = false;
		boolean allDeath = true;
		for (ListEntry entry : draggedEntries) {
			if (entry == null || entry.waypoint == null) continue;
			boolean isDeath = entry.waypoint.isDeathWaypoint();
			anyDeath |= isDeath;
			allDeath &= isDeath;
		}
		if (anyDeath) {
			showStatusToast("Death waypoints stay in the Deaths folder.");
			return false;
		}

		UndoState before = captureUndoState();
		boolean changed = false;
		for (ListEntry entry : draggedEntries) {
			Waypoint waypoint = entry.waypoint;
			if (waypoint == null || waypoint.getType() == Waypoint.Type.FOLDER) {
				continue;
			}
			String id = waypoint.getId();
			String groupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(id);
			if (groupId != null) {
				wWaypointsClient.waypointManager.removeWaypointFromGroup(id);
				changed = true;
			}
			String folderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(id);
			if (folderId != null) {
				wWaypointsClient.waypointManager.removeWaypointFromFolder(id);
				changed = true;
			}
		}

		String anchorId = lastRootAnchorId(movingIds);
		if (anchorId != null) {
			for (ListEntry entry : draggedEntries) {
				if (entry == null || entry.waypoint == null) continue;
				String id = entry.waypoint.getId();
				changed |= wWaypointsClient.waypointManager.moveWaypointAfter(id, anchorId);
				anchorId = id;
			}
		}

		if (changed) {
			pushUndoState(before);
			if (!isCustomSortOrder() && minecraft != null && minecraft.player != null) {
				wWaypointsClient.waypointManager.applyWaypointMenuGroupMemberSortNow(minecraft.player.blockPosition());
			}
			wWaypointsClient.saveWaypoints();
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
		return changed;
	}

	private boolean moveDragSelectionToParent() {
		if (!isContainerScope()) {
			return false;
		}
		if (dragSelectionInvalid) {
			return false;
		}
		UndoState before = captureUndoState();
		List<ListEntry> draggedEntries = dragSelectionIds.size() > 1
			? getMultiDragEntriesInListOrder()
			: (draggingEntry != null ? List.of(draggingEntry) : List.of());
		if (draggedEntries.isEmpty()) {
			return false;
		}
		java.util.Set<String> movingIds = new java.util.HashSet<>();
		for (ListEntry entry : draggedEntries) {
			if (entry == null || entry.waypoint == null) continue;
			String id = entry.waypoint.getId();
			if (id != null) {
				movingIds.add(id);
			}
		}

		boolean anyDeath = false;
		boolean allDeath = true;
		for (ListEntry entry : draggedEntries) {
			if (entry == null || entry.waypoint == null) continue;
			boolean isDeath = entry.waypoint.isDeathWaypoint();
			anyDeath |= isDeath;
			allDeath &= isDeath;
		}

		WaypointMenuNavigation.Entry parent = parentNavigationEntry();
		String parentFolderId = parent != null && parent.type() == WaypointMenuNavigation.ScopeType.FOLDER ? parent.id() : null;
		boolean parentIsDeaths = parentFolderId != null && isDeathsFolderId(parentFolderId);
		boolean inDeaths = false;
		WaypointMenuNavigation.State n = nav();
		if (n != null && n.activeType() == WaypointMenuNavigation.ScopeType.FOLDER) {
			String activeFolderId = n.activeId();
			inDeaths = activeFolderId != null && isDeathsFolderId(activeFolderId);
		} else if (n != null && n.activeType() == WaypointMenuNavigation.ScopeType.GROUP) {
			String groupId = n.activeId();
			String groupFolderId = groupId != null ? wWaypointsClient.waypointManager.getFolderIdForWaypoint(groupId) : null;
			inDeaths = groupFolderId != null && isDeathsFolderId(groupFolderId);
		}

		if (anyDeath) {
			if (!allDeath || !inDeaths || !parentIsDeaths) {
				showStatusToast("Death waypoints stay in the Deaths folder.");
				return false;
			}
		} else if (parentIsDeaths) {
			showStatusToast("The Deaths folder is separate.");
			return false;
		}

		boolean changed = false;
		if (parentFolderId != null) {
			Waypoint parentFolder = wWaypointsClient.waypointManager.getById(parentFolderId);
			if (parentFolder == null || parentFolder.getType() != Waypoint.Type.FOLDER) {
				return false;
			}
			for (ListEntry entry : draggedEntries) {
				Waypoint waypoint = entry.waypoint;
				if (waypoint == null || waypoint.getType() == Waypoint.Type.FOLDER) {
					continue;
				}
				String id = waypoint.getId();
				String groupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(id);
				if (groupId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromGroup(id);
					changed = true;
				}
				String folderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(id);
				if (folderId != null && !folderId.equals(parentFolderId)) {
					wWaypointsClient.waypointManager.removeWaypointFromFolder(id);
					changed = true;
				}
				folderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(id);
				if (!parentFolderId.equals(folderId)) {
					changed |= wWaypointsClient.waypointManager.addMemberToFolder(parentFolder, waypoint);
				}
			}
			String anchorId = lastFolderAnchorId(parentFolderId, movingIds);
			if (anchorId != null) {
				for (ListEntry entry : draggedEntries) {
					if (entry == null || entry.waypoint == null) continue;
					String id = entry.waypoint.getId();
					wWaypointsClient.waypointManager.moveFolderMemberAfter(parentFolderId, id, anchorId);
					anchorId = id;
				}
			}
		} else {
			for (ListEntry entry : draggedEntries) {
				Waypoint waypoint = entry.waypoint;
				if (waypoint == null || waypoint.getType() == Waypoint.Type.FOLDER) {
					continue;
				}
				String id = waypoint.getId();
				String groupId = wWaypointsClient.waypointManager.getGroupIdForWaypoint(id);
				if (groupId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromGroup(id);
					changed = true;
				}
				String folderId = wWaypointsClient.waypointManager.getFolderIdForWaypoint(id);
				if (folderId != null) {
					wWaypointsClient.waypointManager.removeWaypointFromFolder(id);
					changed = true;
				}
			}
			String anchorId = lastRootAnchorId(movingIds);
			if (anchorId != null) {
				for (ListEntry entry : draggedEntries) {
					if (entry == null || entry.waypoint == null) continue;
					String id = entry.waypoint.getId();
					changed |= wWaypointsClient.waypointManager.moveWaypointAfter(id, anchorId);
					anchorId = id;
				}
			}
		}

		if (changed) {
			pushUndoState(before);
			if (!isCustomSortOrder() && minecraft != null && minecraft.player != null) {
				wWaypointsClient.waypointManager.applyWaypointMenuGroupMemberSortNow(minecraft.player.blockPosition());
			}
			wWaypointsClient.saveWaypoints();
			applySearchFilter();
			rebuildList();
			updateActionButtons();
		}
		return changed;
	}

	private void rebuildList() {
		listEntries.clear();
		listEntries.addAll(buildListEntries());
		int content = listEntries.isEmpty() ? 0 : (listEntries.size() * listSpacing - listRowGap);
		listScroll = clampListScroll(listScroll, content);
		liveRefreshHash = computeLiveListHash();
	}

	private ListEntry resolveHoveredContainerEntry(double mouseY) {
		if (layoutRowTops == null || listEntries.isEmpty()) {
			return null;
		}
		if (mouseY < listTop || mouseY > listTop + listHeight) {
			return null;
		}
		ListEntry best = null;
		int bestIndent = -1;
		for (int i = 0; i < listEntries.size(); i++) {
			ListEntry entry = listEntries.get(i);
			if (entry == null || (!entry.folderHeader && !entry.groupHeader)) {
				continue;
			}
			double top = layoutRowTops[i];
			if (layoutRowClipTops != null && i < layoutRowClipTops.length) {
				top = Math.max(top, layoutRowClipTops[i]);
			}
			int endIndex = i;
			for (int j = i + 1; j < listEntries.size(); j++) {
				ListEntry next = listEntries.get(j);
				if (next == null || next.indent <= entry.indent) {
					break;
				}
				endIndex = j;
			}
			double bottom = layoutRowTops[endIndex] + listRowHeight;
			if (layoutRowClipBottoms != null && endIndex < layoutRowClipBottoms.length) {
				bottom = Math.min(bottom, layoutRowClipBottoms[endIndex]);
			}
			if (mouseY >= top && mouseY <= bottom) {
				if (entry.indent > bestIndent) {
					bestIndent = entry.indent;
					best = entry;
				}
			}
		}
		return best;
	}

	private DragIntentState resolveContainerHoverIntent(ListEntry containerEntry, double mouseX, double mouseY, boolean multiDragging) {
		if (containerEntry == null || containerEntry.waypoint == null) {
			return new DragIntentState(DragIntent.NONE, null, false, null, 0);
		}
		if (!containerEntry.folderHeader && !containerEntry.groupHeader) {
			return new DragIntentState(DragIntent.NONE, null, false, null, 0);
		}
		String invalidReason = dragDropInvalidReason(containerEntry, multiDragging);
		boolean customSort = isCustomSortOrder();
		if (customSort && !isMouseInContainerMoveIntoZone(containerEntry, mouseX) && !dragSelectionInvalid && invalidReason == null) {
			return new DragIntentState(DragIntent.NONE, null, false, null, 0);
		}
		DropTarget target = new DropTarget(containerEntry, false);
		Waypoint dragged = draggingEntry != null ? draggingEntry.waypoint : null;
		boolean moveIntoAllowed = isMoveIntoAllowed(containerEntry, dragged);
		int index = listEntries.indexOf(containerEntry);
		int rowY = index >= 0 ? rowTopForIndex(index) : (int) Math.round(mouseY - listRowHeight / 2.0);
		if (invalidReason != null || !moveIntoAllowed) {
			String reason = invalidReason != null ? invalidReason : "Not allowed.";
			return new DragIntentState(DragIntent.INVALID, target, false, reason, rowY);
		}
		return new DragIntentState(DragIntent.DROP_INTO, target, true, null, rowY);
	}

	private void enterCreateMode(boolean fillFromPlayer) {
		clearMultiSelection();
		setPassiveSelectedId(null);
		selected = null;
		selectedSnapshot = null;
		dirty = false;
		createDraftTouched = false;
		editUndoCaptured = false;
		nameField.setValue("");

		createDraftDefaults = copyDefaults(quickDefaultsForType(Waypoint.Type.NORMAL));
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg != null && createDraftDefaults != null && !createDraftDefaults.overrideLabelStylist) {
			Waypoint.LabelType lt = (cfg.defaultLabelType != null && cfg.defaultLabelType != Waypoint.LabelType.NONE) ? cfg.defaultLabelType : Waypoint.LabelType.INITIAL;
			createDraftDefaults.labelType = lt;
			createDraftDefaults.showDistance = cfg.showDistance;
			createDraftDefaults.iconScale = null;
		}

		WwConfig.TypeDefaults d = createDraftDefaults;
		int rgb = (d != null && d.colorRule == WwConfig.DefaultColorRule.FIXED) ? d.fixedColorRgb : wWaypointsClient.pickNewWaypointColor(Waypoint.Type.NORMAL);
		float[] hsv = ColorUtil.rgbToHsv(rgb);
		setCurrentHsv(hsv[0], hsv[1], hsv[2], false);
		clearCreateCoordHints();
		suppressFieldUpdates = true;
		xField.setValue("");
		yField.setValue("");
		zField.setValue("");
		suppressFieldUpdates = false;

		if (fillFromPlayer && this.minecraft != null && this.minecraft.player != null) {
			BlockPos pos = wWaypointsClient.standingWaypointPos(this.minecraft.player);
			applyCreateCoordHints(pos);
		}

		updateActionButtons();
	}

	private void enterCreateModeAt(BlockPos pos) {
		enterCreateMode(false);
		if (pos == null) {
			return;
		}
		applyCreateCoordHints(pos);
	}

	private void enterCreateModeFromPreset(CreatePreset preset) {
		enterCreateMode(false);
		if (preset == null) {
			return;
		}
		suppressFieldUpdates = true;
		nameField.setValue(preset.name != null ? preset.name : "");
		xField.setValue(Integer.toString(preset.x));
		zField.setValue(Integer.toString(preset.z));
		if (preset.yAsHint) {
			yField.setValue("");
			if (this.minecraft != null && this.minecraft.player != null) {
				applyCreateCoordHints(wWaypointsClient.standingWaypointPos(this.minecraft.player));
			} else {
				applyCreateCoordHints(new BlockPos(preset.x, 64, preset.z));
			}
		} else {
			clearCreateCoordHints();
			int yy = preset.y != null ? preset.y : 64;
			yField.setValue(Integer.toString(yy));
		}
		suppressFieldUpdates = false;
		updateActionButtons();
	}

	private void clearCreateCoordHints() {
		createHintsActive = false;
		createHintX = null;
		createHintY = null;
		createHintZ = null;
		if (xField != null) xField.setSuggestion("");
		if (yField != null) yField.setSuggestion("");
		if (zField != null) zField.setSuggestion("");
	}

	private void applyCreateCoordHints(BlockPos pos) {
		if (pos == null || xField == null || yField == null || zField == null) {
			return;
		}
		createHintsActive = true;
		String nextX = Integer.toString(pos.getX());
		String nextY = Integer.toString(pos.getY());
		String nextZ = Integer.toString(pos.getZ());
		createHintX = nextX;
		createHintY = nextY;
		createHintZ = nextZ;
	}

	private void primaryAction() {
		if (selected == null) {
			createWaypoint();
			return;
		}
		enterCreateMode(true);
		updateActionButtons();
	}

	private void selectWaypoint(Waypoint waypoint) {
		if (waypoint == null) {
			enterCreateMode(false);
			rebuildList();
			return;
		}
		if (wWaypointsClient.isPartyLinkFolder(waypoint)) {
			setPassiveSelectedId(waypoint.getId());
			selected = null;
			selectedSnapshot = null;
			dirty = false;
			editUndoCaptured = false;
			updateActionButtons();
			rebuildList();
			return;
		}
		setPassiveSelectedId(null);
		selected = waypoint;
		selectedSnapshot = SelectedSnapshot.from(waypoint);
		dirty = false;
		editUndoCaptured = false;

		clearCreateCoordHints();

		suppressFieldUpdates = true;
		nameField.setValue(waypoint.getName() == null ? "" : waypoint.getName());

		if (waypoint.getType() == Waypoint.Type.GROUP) {
			double[] avg = groupAverage(waypoint.getId());
			if (avg != null) {
				xField.setValue(Integer.toString((int) Math.round(avg[0])));
				yField.setValue(Integer.toString((int) Math.round(avg[1])));
				zField.setValue(Integer.toString((int) Math.round(avg[2])));
			} else {
				xField.setValue(Integer.toString(waypoint.getX()));
				yField.setValue(Integer.toString(waypoint.getY()));
				zField.setValue(Integer.toString(waypoint.getZ()));
			}
		} else if (waypoint.getType() == Waypoint.Type.CLUMP) {
			double[] avg = wWaypointsClient.waypointManager.clumpAverage(waypoint.getId());
			if (avg != null) {
				xField.setValue(Integer.toString((int) Math.round(avg[0])));
				yField.setValue(Integer.toString((int) Math.round(avg[1])));
				zField.setValue(Integer.toString((int) Math.round(avg[2])));
			} else {
				xField.setValue(Integer.toString(waypoint.getX()));
				yField.setValue(Integer.toString(waypoint.getY()));
				zField.setValue(Integer.toString(waypoint.getZ()));
			}
		} else {
			xField.setValue(Integer.toString(waypoint.getX()));
			yField.setValue(Integer.toString(waypoint.getY()));
			zField.setValue(Integer.toString(waypoint.getZ()));
		}
		suppressFieldUpdates = false;

		setCurrentHsv(waypoint.getHueDeg(), waypoint.getSaturation(), waypoint.getValue(), false);

		updateActionButtons();
		rebuildList();
	}

	private String formatWaypointLabel(Waypoint waypoint) {
		if (waypoint.getType() == Waypoint.Type.GROUP) {
			String name = waypoint.getName() != null ? waypoint.getName().trim() : "";
			return name.isEmpty() ? "Group" : name;
		}
		if (waypoint.getType() == Waypoint.Type.FOLDER) {
			String name = waypoint.getName() != null ? waypoint.getName().trim() : "";
			return name.isEmpty() ? "Folder" : name;
		}
		if (waypoint.getType() == Waypoint.Type.CLUMP) {
			return wWaypointsClient.waypointManager.getClumpDisplayName(waypoint);
		}

		String coords = waypoint.getX() + ", " + waypoint.getY() + ", " + waypoint.getZ();
		String name = waypoint.getName() != null ? waypoint.getName().trim() : "";
		if (name.isEmpty()) {
			return "(" + coords + ")";
		}
		return name + " (" + coords + ")";
	}

	private int groupMemberCount(String groupId) {
		if (groupId == null) {
			return 0;
		}
		GroupData data = wWaypointsClient.waypointManager.getGroupData(groupId);
		if (data == null) {
			return 0;
		}
		int count = 0;
		for (String memberId : data.getMemberIds()) {
			if (memberId != null && wWaypointsClient.waypointManager.getById(memberId) != null) {
				count++;
			}
		}
		return count;
	}

	private double[] groupAverage(String groupId) {
		if (groupId == null || groupId.isBlank()) {
			return null;
		}
		List<Waypoint> members = wWaypointsClient.waypointManager.getGroupMembers(groupId);
		if (members == null || members.isEmpty()) {
			return null;
		}
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		int maxZ = Integer.MIN_VALUE;
		boolean any = false;
		for (Waypoint wp : members) {
			if (wp == null || wp.getType() == Waypoint.Type.GROUP) continue;
			BlockPos p = wp.getPosition();
			minX = Math.min(minX, p.getX());
			minY = Math.min(minY, p.getY());
			minZ = Math.min(minZ, p.getZ());
			maxX = Math.max(maxX, p.getX());
			maxY = Math.max(maxY, p.getY());
			maxZ = Math.max(maxZ, p.getZ());
			any = true;
		}
		if (!any) {
			return null;
		}
		double centerX = (minX + maxX) / 2.0;
		double centerY = (minY + maxY) / 2.0;
		double centerZ = (minZ + maxZ) / 2.0;
		return new double[] { centerX, centerY, centerZ };
	}

	private String ellipsizeToWidth(String text, int maxWidthPx) {
		if (text == null) {
			return "";
		}
		if (maxWidthPx <= 0) {
			return "";
		}
		if (this.font == null || this.font.width(text) <= maxWidthPx) {
			return text;
		}
		String ellipsis = "...";
		int ellW = this.font.width(ellipsis);
		if (ellW >= maxWidthPx) {
			// Best-effort fall back without ellipsis if there's no room.
			return text;
		}
		String base = this.font.plainSubstrByWidth(text, Math.max(0, maxWidthPx - ellW));
		if (base == null || base.isEmpty()) {
			return ellipsis;
		}
		return base + ellipsis;
	}

	private String formatEntryLabel(ListEntry entry) {
		return formatWaypointLabel(entry.waypoint);
	}

	private boolean isPartyLinkFolderEntry(ListEntry entry) {
		return entry != null
			&& entry.folderHeader
			&& entry.waypoint != null
			&& wWaypointsClient.isPartyLinkFolder(entry.waypoint);
	}

	private int partyLinkMemberAreaWidth(List<PartyLinkSync.SessionMemberBadge> members) {
		if (members == null || members.isEmpty()) {
			return 0;
		}
		int count = Math.min(3, members.size());
		return count * PARTY_MEMBER_ICON_SIZE + Math.max(0, count - 1) * PARTY_MEMBER_ICON_GAP;
	}

	private int partyLinkInviteAreaWidth(boolean visible) {
		return visible ? (PARTY_LINK_INVITE_BUTTON_SIZE + PARTY_LINK_INVITE_BUTTON_GAP) : 0;
	}

	private boolean isPartyLinkInviteButtonHit(double mouseX) {
		return partyLinkInviteButtonVisible
			&& partyLinkInviteButtonSize > 0
			&& mouseX >= partyLinkInviteButtonX
			&& mouseX <= (partyLinkInviteButtonX + partyLinkInviteButtonSize);
	}

	private Waypoint.LabelType getCurrentEditLabelType() {
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			return anchor.getLabelType();
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		return d != null ? normalizeLabelType(d.labelType) : Waypoint.LabelType.INITIAL;
	}

	private Waypoint.DisplayMode getCurrentEditDisplayMode() {
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			return normalizeDisplayMode(anchor.getDisplayMode());
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		return normalizeDisplayMode(d != null ? d.displayMode : null);
	}

	private boolean isCurrentNameBlank() {
		String raw;
		if (nameField != null) {
			raw = nameField.getValue();
		} else if (selected != null) {
			raw = selected.getName();
		} else {
			raw = "";
		}
		return raw == null || raw.trim().isEmpty();
	}

	private void setEditLabelType(Waypoint.LabelType type) {
		Waypoint.LabelType next = (type != null && type != Waypoint.LabelType.NONE) ? type : Waypoint.LabelType.INITIAL;
		List<Waypoint> bulkSelection = currentBulkEditSelection();
		if (!bulkSelection.isEmpty() && currentBulkEditCollection() != null) {
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			pushUndoState();
			for (Waypoint waypoint : bulkSelection) {
				if (waypoint == null) {
					continue;
				}
				waypoint.setLabelType(next);
				if (next == Waypoint.LabelType.ICON) {
					waypoint.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
					String currentIconId = waypoint.getIconId();
					if (waypoint.getType() == Waypoint.Type.CLUMP) {
						ClumpIconChoice choice = mostCommonBlockIconForClump(waypoint.getId(), currentIconId);
						if (choice != null && isDefaultIconId(currentIconId)) {
							waypoint.setIconId(choice.iconId);
						}
						wWaypointsClient.waypointManager.syncClumpMembersAppearance(waypoint.getId(), waypoint.getColor(), waypoint.getIconId());
					} else if (isDefaultIconId(currentIconId)) {
						waypoint.setIconId(iconIdForWorldBlock(waypoint.getPosition()));
					}
				}
			}
			markDirty();
		} else if (selected != null) {
			if (isSelectedLockedIncludingContainers()) {
				updateActionButtons();
				return;
			}
			if (selected.getLabelType() != next) {
				pushUndoState();
			}
			selected.setLabelType(next);
			// 0.0.6+: Icon labels are always "block icon" (no per-waypoint mode toggle).
			if (next == Waypoint.LabelType.ICON) {
				selected.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
				String currentIconId = selected.getIconId();
				if (selected.getType() == Waypoint.Type.CLUMP) {
					ClumpIconChoice choice = mostCommonBlockIconForClump(selected.getId(), currentIconId);
					if (choice != null && isDefaultIconId(currentIconId)) {
						selected.setIconId(choice.iconId);
						wWaypointsClient.waypointManager.syncClumpMembersAppearance(selected.getId(), selected.getColor(), selected.getIconId());
					}
				} else if (isDefaultIconId(currentIconId)) {
					selected.setIconId(iconIdForWorldBlock(selected.getPosition()));
				}
			}
			markDirty();
		} else {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null) {
				d.labelType = next;
			}
			if (next == Waypoint.LabelType.ICON && isDefaultIconId(getCurrentEditIconId())) {
				BlockPos pos = readPosFromFields();
				if (pos == null && this.minecraft != null && this.minecraft.player != null) {
					pos = wWaypointsClient.standingWaypointPos(this.minecraft.player);
				}
				if (d != null) {
					d.iconId = iconIdForWorldBlock(pos);
				}
			}
		}
		updateActionButtons();
	}

	private void setEditDisplayMode(Waypoint.DisplayMode mode) {
		Waypoint.DisplayMode next = normalizeDisplayMode(mode);
		List<Waypoint> bulkSelection = currentBulkEditSelection();
		if (!bulkSelection.isEmpty() && currentBulkEditCollection() != null) {
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			pushUndoState();
			for (Waypoint waypoint : bulkSelection) {
				if (waypoint == null) {
					continue;
				}
				waypoint.setDisplayMode(next);
				if (next.includesLabel() && waypoint.getLabelType() == Waypoint.LabelType.NONE) {
					waypoint.setLabelType(Waypoint.LabelType.INITIAL);
				}
			}
			markDirty();
		} else if (selected != null) {
			if (isSelectedLockedIncludingContainers()) {
				updateActionButtons();
				return;
			}
			if (selected.getDisplayMode() != next) {
				pushUndoState();
			}
			selected.setDisplayMode(next);
			if (next.includesLabel() && selected.getLabelType() == Waypoint.LabelType.NONE) {
				selected.setLabelType(Waypoint.LabelType.INITIAL);
			}
			markDirty();
		} else {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null) {
				d.displayMode = next;
				if (next.includesLabel() && (d.labelType == null || d.labelType == Waypoint.LabelType.NONE)) {
					d.labelType = Waypoint.LabelType.INITIAL;
				}
			}
		}
		updateActionButtons();
	}

	private static Waypoint.DisplayMode normalizeDisplayMode(Waypoint.DisplayMode mode) {
		Waypoint.DisplayMode dm = mode != null ? mode : Waypoint.DisplayMode.BOTH;
		if (!dm.includesLabel() && !dm.includesBlock()) {
			return Waypoint.DisplayMode.BOTH;
		}
		return dm;
	}

	private static Waypoint.LabelType normalizeLabelType(Waypoint.LabelType type) {
		return (type != null && type != Waypoint.LabelType.NONE) ? type : Waypoint.LabelType.INITIAL;
	}

	private static Waypoint.DisplayMode displayModeFromBooleans(boolean labelEnabled, boolean blockEnabled) {
		if (labelEnabled && blockEnabled) {
			return Waypoint.DisplayMode.BOTH;
		}
		if (labelEnabled) {
			return Waypoint.DisplayMode.LABEL_ONLY;
		}
		if (blockEnabled) {
			return Waypoint.DisplayMode.BLOCK_ONLY;
		}
		return Waypoint.DisplayMode.HIDDEN;
	}

	private Component blockToggleLabel() {
		return onOffLabel("Block", getCurrentEditDisplayMode().includesBlock());
	}

	private Component labelToggleLabel() {
		return onOffLabel("Label", getCurrentEditDisplayMode().includesLabel());
	}

	private void toggleBlockEnabled() {
		Waypoint.DisplayMode dm = getCurrentEditDisplayMode();
		boolean labelEnabled = dm.includesLabel();
		boolean blockEnabled = dm.includesBlock();
		if (blockEnabled) {
			// Turning Block OFF. If it was the last enabled mode, swap to Label-only.
			setEditDisplayMode(Waypoint.DisplayMode.LABEL_ONLY);
			return;
		}
		// Turning Block ON.
		setEditDisplayMode(labelEnabled ? Waypoint.DisplayMode.BOTH : Waypoint.DisplayMode.BLOCK_ONLY);
	}

	private void toggleLabelEnabled() {
		Waypoint.DisplayMode dm = getCurrentEditDisplayMode();
		boolean labelEnabled = dm.includesLabel();
		boolean blockEnabled = dm.includesBlock();
		if (labelEnabled) {
			// Turning Label OFF. If it was the last enabled mode, swap to Block-only.
			setEditDisplayMode(Waypoint.DisplayMode.BLOCK_ONLY);
			return;
		}
		// Turning Label ON.
		setEditDisplayMode(blockEnabled ? Waypoint.DisplayMode.BOTH : Waypoint.DisplayMode.LABEL_ONLY);
	}

	private boolean isBlockEnabled() {
		return getCurrentEditDisplayMode().includesBlock();
	}

	private boolean isLabelEnabled() {
		return getCurrentEditDisplayMode().includesLabel();
	}

	private boolean getCurrentEditRenderThroughWallsEffective() {
		boolean global = wWaypointsClient.getConfig().renderThroughWalls;
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			return anchor.hasRenderThroughWallsOverride()
				? Boolean.TRUE.equals(anchor.getRenderThroughWallsOverride())
				: global;
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		return d != null ? d.blockThroughWalls : global;
	}

	private boolean getCurrentEditShowDistanceEffective() {
		boolean global = wWaypointsClient.getConfig().showDistance;
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			return anchor.hasShowDistanceOverride()
				? Boolean.TRUE.equals(anchor.getShowDistanceOverride())
				: global;
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		return d != null ? d.showDistance : global;
	}

	private float globalLabelFadeStart() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null || cfg.labelFadeStartBlocks == null || !Float.isFinite(cfg.labelFadeStartBlocks)) {
			return 0.0f;
		}
		return Math.max(0.0f, cfg.labelFadeStartBlocks);
	}

	private float globalLabelFadeEnd() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null || cfg.labelFadeEndBlocks == null || !Float.isFinite(cfg.labelFadeEndBlocks)) {
			return 0.0f;
		}
		return Math.max(0.0f, cfg.labelFadeEndBlocks);
	}

	private float defaultLabelFadeStartForSelected() {
		Waypoint anchor = currentEditAnchor();
		if (anchor == null) {
			return globalLabelFadeStart();
		}
		if (anchor.isAutoSupplyDrop()) {
			return (float) WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_START_BLOCKS;
		}
		if (anchor.isDeathWaypoint()) {
			return (float) WaypointFadeDefaults.DEATH_LABEL_FADE_START_BLOCKS;
		}
		return globalLabelFadeStart();
	}

	private float defaultLabelFadeEndForSelected() {
		Waypoint anchor = currentEditAnchor();
		if (anchor == null) {
			return globalLabelFadeEnd();
		}
		if (anchor.isAutoSupplyDrop()) {
			return (float) WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_END_BLOCKS;
		}
		if (anchor.isDeathWaypoint()) {
			return (float) WaypointFadeDefaults.DEATH_LABEL_FADE_END_BLOCKS;
		}
		return globalLabelFadeEnd();
	}

	private Float getCurrentEditLabelFadeStartEffective() {
		Waypoint anchor = currentEditAnchor();
		if (anchor == null) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null && d.labelFadeStartBlocks != null && Float.isFinite(d.labelFadeStartBlocks)) {
				return Math.max(0.0f, d.labelFadeStartBlocks);
			}
			return globalLabelFadeStart();
		}
		if (anchor.getType() == Waypoint.Type.GROUP) {
			return 0.0f;
		}
		if (anchor.hasLabelFadeRangeOverride()) {
			return anchor.getLabelFadeStartBlocksOverride();
		}
		return defaultLabelFadeStartForSelected();
	}

	private Float getCurrentEditLabelFadeEndEffective() {
		Waypoint anchor = currentEditAnchor();
		if (anchor == null) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null && d.labelFadeEndBlocks != null && Float.isFinite(d.labelFadeEndBlocks)) {
				return Math.max(0.0f, d.labelFadeEndBlocks);
			}
			return globalLabelFadeEnd();
		}
		if (anchor.getType() == Waypoint.Type.GROUP) {
			return 0.0f;
		}
		if (anchor.hasLabelFadeRangeOverride()) {
			return anchor.getLabelFadeEndBlocksOverride();
		}
		return defaultLabelFadeEndForSelected();
	}

	private void setCurrentEditLabelFadeRange(Float startBlocks, Float endBlocks) {
		float start = startBlocks != null ? startBlocks : 0.0f;
		float end = endBlocks != null ? endBlocks : 0.0f;
		start = Math.max(0.0f, start);
		end = Math.max(0.0f, end);
		if (start < end) {
			float tmp = start;
			start = end;
			end = tmp;
		}

		float defStart = defaultLabelFadeStartForSelected();
		float defEnd = defaultLabelFadeEndForSelected();
		boolean matchesDefault = Math.abs(start - defStart) < 0.05f && Math.abs(end - defEnd) < 0.05f;
		List<Waypoint> bulkSelection = currentBulkEditSelection();
		EditCollection bulkCollection = currentBulkEditCollection();
		if (bulkCollection != null) {
			if (bulkCollection != EditCollection.WAYPOINTS || isCurrentEditLocked()) {
				return;
			}
			pushUndoStateForEditIfNeeded("label-fade");
			for (Waypoint waypoint : bulkSelection) {
				if (waypoint == null || waypoint.getType() == Waypoint.Type.GROUP || waypoint.getType() == Waypoint.Type.FOLDER) {
					continue;
				}
				if (matchesDefault) {
					waypoint.clearLabelFadeRangeOverride();
				} else {
					waypoint.setLabelFadeRangeOverride(start, end);
				}
			}
			wWaypointsClient.saveWaypoints();
			updateActionButtons();
			return;
		}

		if (selected == null) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d == null) {
				return;
			}
			if (matchesDefault) {
				d.labelFadeStartBlocks = null;
				d.labelFadeEndBlocks = null;
			} else {
				d.labelFadeStartBlocks = start;
				d.labelFadeEndBlocks = end;
			}
			updateActionButtons();
			return;
		}

		if (selected.getType() == Waypoint.Type.GROUP || selected.getType() == Waypoint.Type.FOLDER || isSelectedLockedIncludingContainers()) {
			return;
		}
		pushUndoStateForEditIfNeeded("label-fade");
		if (matchesDefault) {
			selected.clearLabelFadeRangeOverride();
		} else {
			selected.setLabelFadeRangeOverride(start, end);
		}
		wWaypointsClient.saveWaypoints();
		updateActionButtons();
	}

	private Component labelFadeRangeLabel() {
		Waypoint anchor = currentEditAnchor();
		if (anchor != null && anchor.getType() == Waypoint.Type.GROUP) {
			return Component.literal("Label Fade Range: N/A");
		}
		if (!isLabelEnabled()) {
			return Component.literal("Label Fade Range: Disabled");
		}
		float start = getCurrentEditLabelFadeStartEffective();
		float end = getCurrentEditLabelFadeEndEffective();
		if (anchor == null) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			boolean overridden = d != null && d.labelFadeStartBlocks != null && d.labelFadeEndBlocks != null;
			if (!overridden) {
				float ds = defaultLabelFadeStartForSelected();
				float de = defaultLabelFadeEndForSelected();
				return Component.literal(String.format(Locale.ROOT, "Label Fade Range: Default (%.1f \u2192 %.1f)", ds, de));
			}
			return Component.literal(String.format(Locale.ROOT, "Label Fade Range: %.1f \u2192 %.1f", start, end));
		}
		boolean overridden = anchor.hasLabelFadeRangeOverride();
		if (!overridden) {
			float ds = defaultLabelFadeStartForSelected();
			float de = defaultLabelFadeEndForSelected();
			return Component.literal(String.format(Locale.ROOT, "Label Fade Range: Default (%.1f → %.1f)", ds, de));
		}
		return Component.literal(String.format(Locale.ROOT, "Label Fade Range: %.1f → %.1f", start, end));
	}

	private void setCurrentHsv(float hueDeg, float saturation, float value, boolean applyToSelected) {
		currentHueDeg = hueDeg;
		currentSaturation = Mth.clamp(saturation, 0.0f, 1.0f);
		currentValue = Mth.clamp(value, 0.0f, 1.0f);
		currentColorRgb = ColorUtil.hsvToRgb(currentHueDeg, currentSaturation, currentValue) & 0xFFFFFF;
		if (applyToSelected && currentEditAnchor() != null) {
			List<Waypoint> bulkSelection = currentBulkEditSelection();
			EditCollection bulkCollection = currentBulkEditCollection();
			if (bulkCollection != null) {
				if (isCurrentEditLocked()) {
					updateActionButtons();
					return;
				}
				pushUndoStateForEditIfNeeded("color");
				for (Waypoint waypoint : bulkSelection) {
					if (waypoint == null) {
						continue;
					}
					waypoint.setColorHsv(currentHueDeg, currentSaturation, currentValue);
					if (waypoint.getType() == Waypoint.Type.CLUMP) {
						wWaypointsClient.waypointManager.syncClumpMembersAppearance(waypoint.getId(), waypoint.getColor(), waypoint.getIconId());
					}
				}
				markDirty();
				rebuildList();
				updateActionButtons();
				return;
			}
			if (isSelectedLockedIncludingContainers()) {
				updateActionButtons();
				return;
			}
			pushUndoStateForEditIfNeeded("color");
			selected.setColorHsv(currentHueDeg, currentSaturation, currentValue);
			if (selected.getType() == Waypoint.Type.CLUMP) {
				wWaypointsClient.waypointManager.syncClumpMembersAppearance(selected.getId(), selected.getColor(), selected.getIconId());
			}
			markDirty();
			rebuildList();
			updateActionButtons();
			return;
		}
	}

	private Component iconLabel() {
		String iconId = getCurrentEditIconId();
		String iconName = WaypointIcons.displayName(iconId);
		return Component.literal("Icon: " + iconName);
	}

	private static boolean isHiddenInList(Waypoint waypoint) {
		// Legacy fallback: older saves may still use displayMode HIDDEN; treat as hidden and migrate on save.
		return wWaypointsClient.waypointManager.isHiddenIncludingGroup(
			waypoint,
			wWaypointsClient.getWaypointMenuNavigationForCurrentContext()
		);
	}

	private static int brightenColor(int argb, float amount) {
		amount = Mth.clamp(amount, 0.0f, 1.0f);
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		r = Math.min(255, Math.round(r + (255 - r) * amount));
		g = Math.min(255, Math.round(g + (255 - g) * amount));
		b = Math.min(255, Math.round(b + (255 - b) * amount));
		return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
	}

	private boolean isSelectedLockedIncludingContainers() {
		return isWaypointLockedIncludingContainers(selected);
	}

	private Component lockedEditTooltip() {
		if (selected != null && isPartyLinkReadOnlyActive() && isWaypointInPartyLinkScope(selected)) {
			return Component.literal("Party Link is read-only (Send is OFF).");
		}
		Waypoint owner = selected != null ? wWaypointsClient.waypointManager.lockedContainerFor(selected) : null;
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

	private void toggleIcon() {
		if (getCurrentEditLabelType() != Waypoint.LabelType.ICON) {
			return;
		}
		if (this.minecraft == null) {
			return;
		}
		Waypoint anchor = currentEditAnchor();
		this.minecraft.setScreen(new IconPickerScreen(this, this::setEditIconId, anchor == null, anchor != null ? anchor.getId() : null));
	}

	private void setEditIconId(String iconId) {
		if (iconId == null || iconId.isBlank()) {
			return;
		}
		List<Waypoint> bulkSelection = currentBulkEditSelection();
		if (!bulkSelection.isEmpty() && currentBulkEditCollection() != null) {
			if (isCurrentEditLocked()) {
				return;
			}
			pushUndoStateForEditIfNeeded("icon");
			for (Waypoint waypoint : bulkSelection) {
				if (waypoint == null) {
					continue;
				}
				waypoint.setIconId(iconId);
				if (waypoint.getType() == Waypoint.Type.CLUMP) {
					wWaypointsClient.waypointManager.syncClumpMembersAppearance(waypoint.getId(), waypoint.getColor(), waypoint.getIconId());
				}
			}
			markDirty();
		} else if (selected != null) {
			if (isSelectedLockedIncludingContainers()) {
				return;
			}
			pushUndoStateForEditIfNeeded("icon");
			selected.setIconId(iconId);
			if (selected.getType() == Waypoint.Type.CLUMP) {
				wWaypointsClient.waypointManager.syncClumpMembersAppearance(selected.getId(), selected.getColor(), selected.getIconId());
			}
			markDirty();
		} else {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null) {
				d.iconId = iconId;
			}
		}
		updateActionButtons();
	}

	private boolean hasValidCoordinates() {
		try {
			String xRaw = coordValueOrHint(xField, createHintX);
			String yRaw = coordValueOrHint(yField, createHintY);
			String zRaw = coordValueOrHint(zField, createHintZ);
			if (xRaw.isBlank() || yRaw.isBlank() || zRaw.isBlank()) {
				return false;
			}
			Integer.parseInt(xRaw);
			Integer.parseInt(yRaw);
			Integer.parseInt(zRaw);
			return true;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	private String coordValueOrHint(EditBox field, String hint) {
		if (field == null) {
			return "";
		}
		String v = field.getValue();
		if (v != null && !v.isBlank()) {
			return v.trim();
		}
		if (selected == null && createHintsActive && hint != null && !hint.isBlank()) {
			return hint;
		}
		return "";
	}

	private BlockPos readPosFromFields() {
		if (!hasValidCoordinates()) {
			return null;
		}
		try {
			int x = Integer.parseInt(coordValueOrHint(xField, createHintX));
			int y = Integer.parseInt(coordValueOrHint(yField, createHintY));
			int z = Integer.parseInt(coordValueOrHint(zField, createHintZ));
			return new BlockPos(x, y, z);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private void applyCustomizeLayoutForSelectedType(Waypoint.Type selectedType) {
		hsvSquareX = baseHsvSquareX;
		hsvHueX = baseHsvHueX;
		customizeSettingsX = baseCustomizeSettingsX;
		customizeSettingsW = baseCustomizeSettingsW;
		detailsScrollLeft = baseDetailsScrollLeft;
		detailsScrollWidth = baseDetailsScrollWidth;
	}

	private void updateActionButtons() {
		boolean hasSelection = selected != null;
		EditCollection bulkCollection = currentBulkEditCollection();
		boolean bulkEditing = bulkCollection != null;
		boolean selectionLocked = bulkEditing
			? currentBulkEditSelection().stream().anyMatch(this::isWaypointLockedIncludingContainers)
			: (hasSelection && isSelectedLockedIncludingContainers());
		boolean currentScopePartyLinkReadOnly = isCurrentScopePartyLinkReadOnly();
		boolean multiEditing = multiSelectedIds.size() > 1;
		Waypoint.Type selectedType = hasSelection ? selected.getType() : null;
		applyCustomizeLayoutForSelectedType(selectedType);
		Waypoint.LabelType labelType = getCurrentEditLabelType();
		Waypoint.DisplayMode displayMode = getCurrentEditDisplayMode();
		boolean labelEnabled = displayMode.includesLabel();
		boolean blockEnabled = displayMode.includesBlock();
		boolean groupSelected = bulkCollection == EditCollection.GROUPS || selectedType == Waypoint.Type.GROUP;
		boolean folderSelected = bulkCollection == EditCollection.FOLDERS || selectedType == Waypoint.Type.FOLDER;
		boolean showBlockSection = !groupSelected && !folderSelected;
		WwConfig cfg = wWaypointsClient.getConfig();
		WwConfig.PerWaypointEditorCustomization qc = cfg != null ? cfg.perWaypointEditor : null;
		boolean showQuickShowDistance = qc == null || qc.quickShowDistance;
		boolean showQuickLabelFadeRange = qc == null || qc.quickLabelFadeRange == null || qc.quickLabelFadeRange;
		boolean showQuickLabelScale = qc == null || qc.quickLabelScale;
		boolean showQuickRenderThroughWalls = qc == null || qc.quickBlockThroughWalls;
		boolean showQuickOutlineThickness = qc == null || qc.quickOutlineThickness;
		boolean anyEnabled = labelEnabled || blockEnabled;
		boolean validCoords = hasValidCoordinates();
		boolean showCoords = !bulkEditing && (selectedType == null || selectedType == Waypoint.Type.NORMAL || selectedType == Waypoint.Type.CLUMP);
		boolean coordsEditable = !bulkEditing && (selectedType == null || selectedType == Waypoint.Type.NORMAL);
		xField.visible = showCoords;
		yField.visible = showCoords;
		zField.visible = showCoords;
		xField.active = showCoords && coordsEditable && !selectionLocked;
		yField.active = showCoords && coordsEditable && !selectionLocked;
		zField.active = showCoords && coordsEditable && !selectionLocked;
		if (copyCoordsButton != null) {
			boolean showCopy = hasSelection && !multiEditing && (selectedType == Waypoint.Type.NORMAL || selectedType == Waypoint.Type.CLUMP);
			copyCoordsButton.visible = showCopy;
			copyCoordsButton.active = showCopy;
		}
		nameField.visible = !multiEditing;
		nameField.active = !multiEditing && !selectionLocked;

		int btnH = createButton != null ? createButton.getHeight() : 20;
		int actionGap = 8;
		if (hasSelection || bulkEditing) {
			createButton.setMessage(Component.literal("New Waypoint"));
			createButton.active = true;
			deleteButton.visible = true;
			deleteButton.active = !selectionLocked;
			deleteButton.setX(detailsLeft);
			deleteButton.setY(createButton.getY());

			int newW = Math.min(80, detailsWidth);
			int deleteW = Math.max(0, detailsWidth - newW - actionGap);
			deleteButton.setWidth(deleteW);
			deleteButton.setHeight(btnH);
			createButton.setX(detailsLeft + deleteW + actionGap);
			createButton.setWidth(newW);
		} else {
			createButton.setMessage(Component.literal("Create Waypoint"));
			createButton.active = validCoords && anyEnabled && !currentScopePartyLinkReadOnly;
			deleteButton.visible = false;
			deleteButton.active = false;
			createButton.setX(detailsLeft);
			createButton.setWidth(detailsWidth);
		}

		if (multiEditing && !bulkEditing) {
			createButton.visible = false;
			createButton.active = false;
			deleteButton.visible = false;
			deleteButton.active = false;

			if (blockHeaderWidget != null) {
				blockHeaderWidget.visible = false;
				blockHeaderWidget.active = false;
			}
			if (blockToggleRow != null) {
				blockToggleRow.visible = false;
				blockToggleRow.active = false;
			}
			if (throughWallsRow != null) {
				throughWallsRow.visible = false;
				throughWallsRow.active = false;
			}
			if (outlineThicknessSlider != null) {
				outlineThicknessSlider.visible = false;
				outlineThicknessSlider.active = false;
			}
			if (settingsGroupSpacer != null) {
				settingsGroupSpacer.visible = false;
				settingsGroupSpacer.active = false;
			}
			if (labelHeaderWidget != null) {
				labelHeaderWidget.visible = false;
				labelHeaderWidget.active = false;
			}
			if (labelToggleRow != null) {
				labelToggleRow.visible = false;
				labelToggleRow.active = false;
			}
			if (labelTypeDropdown != null) {
				labelTypeDropdown.visible = false;
				labelTypeDropdown.active = false;
			}
			if (iconButton != null) {
				iconButton.visible = false;
				iconButton.active = false;
			}
			if (labelFadeRangeSlider != null) {
				labelFadeRangeSlider.visible = false;
				labelFadeRangeSlider.active = false;
			}
			if (showDistanceRow != null) {
				showDistanceRow.visible = false;
				showDistanceRow.active = false;
			}
			if (iconScaleSlider != null) {
				iconScaleSlider.visible = false;
				iconScaleSlider.active = false;
			}
			if (openClumpToggleButton != null) {
				openClumpToggleButton.visible = false;
				openClumpToggleButton.active = false;
			}
			if (deleteOnArrivalToggleButton != null) {
				deleteOnArrivalToggleButton.visible = false;
				deleteOnArrivalToggleButton.active = false;
			}
			if (propertiesHeaderWidget != null) {
				propertiesHeaderWidget.visible = false;
				propertiesHeaderWidget.active = false;
			}
			if (groupCollapseDistanceSlider != null) {
				groupCollapseDistanceSlider.visible = false;
				groupCollapseDistanceSlider.active = false;
			}

			snapshotDetailsDesiredVisibility();
			layoutDetailsScrollWidgets();
			return;
		}

		if (bulkEditing) {
			createButton.visible = true;
			createButton.active = true;
			deleteButton.visible = true;
			deleteButton.active = !selectionLocked;
		} else {
			createButton.visible = true;
		}

		if (folderSelected) {
			if (blockHeaderWidget != null) {
				blockHeaderWidget.visible = false;
				blockHeaderWidget.active = false;
			}
			if (blockToggleRow != null) {
				blockToggleRow.visible = false;
				blockToggleRow.active = false;
			}
			if (throughWallsRow != null) {
				throughWallsRow.visible = false;
				throughWallsRow.active = false;
			}
			if (outlineThicknessSlider != null) {
				outlineThicknessSlider.visible = false;
				outlineThicknessSlider.active = false;
			}
			if (settingsGroupSpacer != null) {
				settingsGroupSpacer.visible = false;
				settingsGroupSpacer.active = false;
			}
			if (labelHeaderWidget != null) {
				labelHeaderWidget.visible = false;
				labelHeaderWidget.active = false;
			}
			if (labelToggleRow != null) {
				labelToggleRow.visible = false;
				labelToggleRow.active = false;
			}
			if (labelTypeDropdown != null) {
				labelTypeDropdown.visible = false;
				labelTypeDropdown.active = false;
			}
			if (iconButton != null) {
				iconButton.visible = false;
				iconButton.active = false;
			}
			if (labelFadeRangeSlider != null) {
				labelFadeRangeSlider.visible = false;
				labelFadeRangeSlider.active = false;
			}
			if (showDistanceRow != null) {
				showDistanceRow.visible = false;
				showDistanceRow.active = false;
			}
			if (iconScaleSlider != null) {
				iconScaleSlider.visible = false;
				iconScaleSlider.active = false;
			}
			if (openClumpToggleButton != null) {
				openClumpToggleButton.visible = false;
				openClumpToggleButton.active = false;
			}
			if (deleteOnArrivalToggleButton != null) {
				deleteOnArrivalToggleButton.visible = false;
				deleteOnArrivalToggleButton.active = false;
			}
			if (propertiesHeaderWidget != null) {
				propertiesHeaderWidget.visible = false;
				propertiesHeaderWidget.active = false;
			}
			if (groupCollapseDistanceSlider != null) {
				groupCollapseDistanceSlider.visible = false;
				groupCollapseDistanceSlider.active = false;
			}

			snapshotDetailsDesiredVisibility();
			layoutDetailsScrollWidgets();
			return;
		}

		if (blockHeaderWidget != null) {
			blockHeaderWidget.active = showBlockSection;
			blockHeaderWidget.visible = showBlockSection;
		}
		if (blockToggleRow != null) {
			blockToggleRow.active = showBlockSection;
			blockToggleRow.visible = showBlockSection;
		}
		if (settingsGroupSpacer != null) {
			settingsGroupSpacer.active = showBlockSection;
			settingsGroupSpacer.visible = showBlockSection;
		}
		if (propertiesHeaderWidget != null) {
			propertiesHeaderWidget.visible = true;
			propertiesHeaderWidget.active = false;
		}
		if (labelHeaderWidget != null) {
			labelHeaderWidget.active = true;
			labelHeaderWidget.visible = true;
		}
		if (labelToggleRow != null) {
			labelToggleRow.active = true;
			labelToggleRow.visible = true;
		}
		if (labelTypeDropdown != null) {
			labelTypeDropdown.setValue(normalizeLabelType(labelType));
			labelTypeDropdown.visible = true;
			labelTypeDropdown.active = labelEnabled;
		}

		boolean clumpSelected = bulkEditing ? bulkSelectionAllType(Waypoint.Type.CLUMP) : selected != null && selected.getType() == Waypoint.Type.CLUMP;
		openClumpToggleButton.visible = clumpSelected;
		openClumpToggleButton.active = clumpSelected && !selectionLocked;
		openClumpToggleButton.setMessage(openClumpLabel());

		boolean deleteOnArrivalSelected = bulkEditing
			? bulkSelectionAllType(Waypoint.Type.NORMAL) && currentBulkEditSelection().stream().allMatch(this::supportsDeleteOnArrival)
			: selectedSupportsDeleteOnArrival();
		deleteOnArrivalToggleButton.visible = deleteOnArrivalSelected;
		deleteOnArrivalToggleButton.active = deleteOnArrivalSelected && (selected != null || bulkEditing) && !selectionLocked;
		deleteOnArrivalToggleButton.setMessage(deleteOnArrivalLabel());
		boolean showCollapseDistance = groupSelected;
		groupCollapseDistanceSlider.visible = showCollapseDistance;
		groupCollapseDistanceSlider.active = showCollapseDistance && !selectionLocked;
		if (showCollapseDistance) {
			groupCollapseDistanceSlider.refresh();
		}

		boolean showProperties = showCollapseDistance || clumpSelected || deleteOnArrivalSelected;
		if (propertiesHeaderWidget != null) {
			propertiesHeaderWidget.visible = showProperties;
			propertiesHeaderWidget.active = false;
		}

		boolean showIconMode = labelType == Waypoint.LabelType.ICON;
		iconButton.visible = showIconMode;
		iconButton.active = showIconMode && labelEnabled;
		iconButton.setMessage(iconLabel());

		boolean showBlockSettings = !groupSelected && showQuickRenderThroughWalls;
		if (throughWallsRow != null) {
			throughWallsRow.visible = showBlockSettings;
			throughWallsRow.active = showBlockSettings && blockEnabled;
		}

		boolean showBlockThickness = !groupSelected && showQuickOutlineThickness;
		outlineThicknessSlider.visible = showBlockThickness;
		outlineThicknessSlider.active = showBlockThickness && blockEnabled;
		outlineThicknessSlider.refresh();

		boolean showIconScale = !groupSelected && showQuickLabelScale;
		iconScaleSlider.visible = showIconScale;
		iconScaleSlider.active = showIconScale && labelEnabled;
		iconScaleSlider.refresh();

		if (showDistanceRow != null) {
			showDistanceRow.visible = showQuickShowDistance;
			showDistanceRow.active = showQuickShowDistance && labelEnabled && !selectionLocked;
		}

		if (labelFadeRangeSlider != null) {
			boolean showFade = showQuickLabelFadeRange && !groupSelected;
			labelFadeRangeSlider.visible = showFade;
			labelFadeRangeSlider.active = showFade && labelEnabled && !selectionLocked;
		}

		if (selectionLocked) {
			for (AbstractWidget widget : detailsScrollWidgets) {
				if (widget == null || !widget.visible) {
					continue;
				}
				if (widget == createButton || widget == deleteButton) {
					continue;
				}
				widget.active = false;
			}
		}
		if (clearUnlockedButton != null && wWaypointsClient.isPartyLinkEnabled()) {
			boolean syncBusy = isPartySyncBusy();
			clearUnlockedButton.setMessage(Component.literal(syncBusy ? "Syncing..." : "Sync"));
			clearUnlockedButton.active = true;
			lastPartySyncBusyState = syncBusy;
		}
		if (partyClearButton != null) {
			partyClearButton.active = !isPartyLinkReadOnlyActive();
		}

		layoutPropertiesWidgets();
		snapshotDetailsDesiredVisibility();
		layoutDetailsScrollWidgets();
		updateBackButtonState();
	}

	private boolean isPartySyncBusy() {
		var sync = wWaypointsClient.getPartyLinkSync();
		return sync != null && sync.isSessionActive() && sync.isManualSyncActive();
	}

	private void onCoordsChanged() {
		if (suppressFieldUpdates) {
			return;
		}
		if (selected == null) {
			boolean anyCoords = (xField != null && !xField.getValue().isBlank())
				|| (yField != null && !yField.getValue().isBlank())
				|| (zField != null && !zField.getValue().isBlank());
			if (anyCoords) {
				createDraftTouched = true;
			}
			updateActionButtons();
			return;
		}
		if (selected == null || selected.getType() != Waypoint.Type.NORMAL) {
			updateActionButtons();
			return;
		}
		if (isSelectedLockedIncludingContainers()) {
			suppressFieldUpdates = true;
			if (xField != null) xField.setValue(Integer.toString(selected.getX()));
			if (yField != null) yField.setValue(Integer.toString(selected.getY()));
			if (zField != null) zField.setValue(Integer.toString(selected.getZ()));
			suppressFieldUpdates = false;
			updateActionButtons();
			return;
		}

		BlockPos newPos = readPosFromFields();
		if (newPos == null) {
			updateActionButtons();
			return;
		}

		Waypoint occupied = wWaypointsClient.waypointManager.getWaypointAt(newPos);
		if (occupied != null && !occupied.getId().equals(selected.getId())) {
			updateActionButtons();
			return;
		}

		if (!newPos.equals(selected.getPosition())) {
			pushUndoStateForEditIfNeeded("coords");
			selected.setPosition(newPos);
		}
		markDirty();
		updateActionButtons();
	}

	private void markDirty() {
		dirty = true;
		lastDirtyAtMs = System.currentTimeMillis();
	}

	private void maybeAutoSave() {
		if (!dirty || currentEditAnchor() == null) {
			return;
		}
		if (System.currentTimeMillis() - lastDirtyAtMs < 250) {
			return;
		}
		wWaypointsClient.saveWaypoints();
		dirty = false;
		updateActionButtons();
	}

	private Component openClumpLabel() {
		if (isBulkEditActive()) {
			if (!bulkSelectionAllType(Waypoint.Type.CLUMP)) {
				return onOffLabel("Edit Clump", false);
			}
			if (isCurrentEditLocked()) {
				return onOffLabel("Edit Clump", false);
			}
			boolean open = currentBulkEditSelection().stream().allMatch(waypoint -> wWaypointsClient.waypointManager.isClumpOpen(waypoint.getId()));
			return onOffLabel("Edit Clump", open);
		}
		if (selected == null || selected.getType() != Waypoint.Type.CLUMP) {
			return onOffLabel("Edit Clump", false);
		}
		if (isSelectedLockedIncludingContainers()) {
			return onOffLabel("Edit Clump", false);
		}
		boolean open = wWaypointsClient.waypointManager.isClumpOpen(selected.getId());
		return onOffLabel("Edit Clump", open);
	}

	private void toggleOpenClump() {
		if (isBulkEditActive()) {
			if (!bulkSelectionAllType(Waypoint.Type.CLUMP)) {
				return;
			}
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			boolean open = currentBulkEditSelection().stream().allMatch(waypoint -> wWaypointsClient.waypointManager.isClumpOpen(waypoint.getId()));
			pushUndoState();
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (waypoint != null) {
					wWaypointsClient.waypointManager.setClumpOpen(waypoint.getId(), !open);
				}
			}
			wWaypointsClient.saveWaypoints();
			openClumpToggleButton.setMessage(openClumpLabel());
			updateActionButtons();
			return;
		}
		if (selected == null || selected.getType() != Waypoint.Type.CLUMP) {
			return;
		}
		if (isSelectedLockedIncludingContainers()) {
			if (isPartyLinkReadOnlyActive() && isWaypointInPartyLinkScope(selected)) {
				showPartyLinkReadOnlyToast();
			}
			updateActionButtons();
			return;
		}
		boolean open = wWaypointsClient.waypointManager.isClumpOpen(selected.getId());
		pushUndoState();
		wWaypointsClient.waypointManager.setClumpOpen(selected.getId(), !open);
		wWaypointsClient.saveWaypoints();
		openClumpToggleButton.setMessage(openClumpLabel());
		updateActionButtons();
	}

	private boolean selectedSupportsDeleteOnArrival() {
		return supportsDeleteOnArrival(selected);
	}

	private boolean effectiveDeleteOnArrivalForWaypoint(Waypoint waypoint) {
		if (!supportsDeleteOnArrival(waypoint) || waypoint == null) {
			return true;
		}
		if (waypoint.isDeathWaypoint()) {
			return waypoint.isDeleteOnArrival();
		}
		if (waypoint.hasDeleteOnArrivalOverride()) {
			return waypoint.isDeleteOnArrival();
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return true;
		}
		if (waypoint.isAutoSupplyDrop()) {
			return cfg.hopliteSupplyDropDeleteOnArrivalDefault == null || cfg.hopliteSupplyDropDeleteOnArrivalDefault;
		}
		return cfg.hopliteAutoPickDeleteOnArrivalDefault == null || cfg.hopliteAutoPickDeleteOnArrivalDefault;
	}

	private boolean effectiveDeleteOnArrivalForSelected() {
		if (isBulkEditActive()) {
			List<Waypoint> selection = currentBulkEditSelection();
			if (selection.isEmpty() || !selection.stream().allMatch(this::supportsDeleteOnArrival)) {
				return true;
			}
			return selection.stream().allMatch(this::effectiveDeleteOnArrivalForWaypoint);
		}
		return effectiveDeleteOnArrivalForWaypoint(selected);
	}

	private Component deleteOnArrivalLabel() {
		return onOffLabel("Delete on arrival", effectiveDeleteOnArrivalForSelected());
	}

	private void toggleDeleteOnArrival() {
		if (isBulkEditActive()) {
			List<Waypoint> selection = currentBulkEditSelection();
			if (selection.isEmpty() || !selection.stream().allMatch(this::supportsDeleteOnArrival)) {
				return;
			}
			if (isCurrentEditLocked()) {
				return;
			}
			boolean next = !effectiveDeleteOnArrivalForSelected();
			pushUndoState();
			for (Waypoint waypoint : selection) {
				if (waypoint == null) {
					continue;
				}
				waypoint.setDeleteOnArrivalOverride(next);
				if (!waypoint.isAutoPickWaypoint() && wWaypointsClient.isAutoPickWaypoint(waypoint)) {
					waypoint.setAutoPickWaypoint(true);
				}
			}
			wWaypointsClient.saveWaypoints();
			deleteOnArrivalToggleButton.setMessage(deleteOnArrivalLabel());
			updateActionButtons();
			return;
		}
		if (!selectedSupportsDeleteOnArrival() || selected == null) {
			return;
		}
		if (isSelectedLockedIncludingContainers()) {
			return;
		}
		boolean next = !effectiveDeleteOnArrivalForSelected();
		pushUndoState();
		selected.setDeleteOnArrivalOverride(next);
		// Persist legacy auto-pick detection (so per-waypoint properties serialize correctly).
		if (!selected.isAutoPickWaypoint() && wWaypointsClient.isAutoPickWaypoint(selected)) {
			selected.setAutoPickWaypoint(true);
		}
		wWaypointsClient.saveWaypoints();
		deleteOnArrivalToggleButton.setMessage(deleteOnArrivalLabel());
		updateActionButtons();
	}

	private Component groupCollapseDistanceLabel(float value) {
		float global = wWaypointsClient.getConfig().groupCollapseDistance;
		Waypoint anchor = currentEditAnchor();
		boolean overridden = anchor != null && anchor.getType() == Waypoint.Type.GROUP && anchor.hasGroupCollapseDistanceOverride();
		if (!overridden) {
			return Component.literal(String.format(Locale.ROOT, "Collapse Distance: Default (%.0f)", global));
		}
		return Component.literal(String.format(Locale.ROOT, "Collapse Distance: %.0f", value));
	}

	private float getSelectedGroupCollapseDistance() {
		float global = wWaypointsClient.getConfig().groupCollapseDistance;
		Waypoint anchor = currentEditAnchor();
		if (anchor == null || anchor.getType() != Waypoint.Type.GROUP) {
			return global;
		}
		return anchor.hasGroupCollapseDistanceOverride() ? anchor.getGroupCollapseDistanceOverride() : global;
	}

	private void setSelectedGroupCollapseDistance(float value) {
		if (isBulkEditActive()) {
			if (currentBulkEditCollection() != EditCollection.GROUPS) {
				return;
			}
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			float global = wWaypointsClient.getConfig().groupCollapseDistance;
			float v = (Float.isFinite(value)) ? Math.max(0.0f, Math.min(128.0f, value)) : global;
			pushUndoStateForEditIfNeeded("group-collapse");
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (waypoint == null) {
					continue;
				}
				if (Math.abs(v - global) < 0.0001f) {
					waypoint.clearGroupCollapseDistanceOverride();
				} else {
					waypoint.setGroupCollapseDistanceOverride(v);
				}
			}
			wWaypointsClient.saveWaypoints();
			updateActionButtons();
			return;
		}
		if (selected == null || selected.getType() != Waypoint.Type.GROUP) {
			return;
		}
		if (isSelectedLockedIncludingContainers()) {
			updateActionButtons();
			return;
		}
		float global = wWaypointsClient.getConfig().groupCollapseDistance;
		float v = (Float.isFinite(value)) ? Math.max(0.0f, Math.min(128.0f, value)) : global;
		pushUndoStateForEditIfNeeded("group-collapse");
		if (Math.abs(v - global) < 0.0001f) {
			selected.clearGroupCollapseDistanceOverride();
		} else {
			selected.setGroupCollapseDistanceOverride(v);
		}
		wWaypointsClient.saveWaypoints();
		updateActionButtons();
	}

	private Component outlineThicknessLabel(float value) {
		float global = wWaypointsClient.getConfig().outlineThickness;
		WwConfig.TypeDefaults d = createDraftDefaults();
		Waypoint anchor = currentEditAnchor();
		boolean overridden = anchor != null ? anchor.hasOutlineThicknessOverride() : (d != null && d.outlineThickness != null);
		if (!overridden) {
			return Component.literal(String.format(Locale.ROOT, "Outline Thickness: Default (%.1f)", global));
		}
		return Component.literal(String.format(Locale.ROOT, "Outline Thickness: %.1f", value));
	}

	private Component labelScaleOverrideLabel(float value) {
		float global = wWaypointsClient.getConfig().iconScale;
		WwConfig.TypeDefaults d = createDraftDefaults();
		Waypoint anchor = currentEditAnchor();
		boolean overridden = anchor != null ? anchor.hasIconScaleOverride() : (d != null && d.iconScale != null);
		if (!overridden) {
			return Component.literal(String.format(Locale.ROOT, "Label Scale: Default (%.1f)", global));
		}
		return Component.literal(String.format(Locale.ROOT, "Label Scale: %.1f", value));
	}

	private void toggleShowDistance() {
		WwConfig cfg = wWaypointsClient.getConfig();
		boolean global = cfg != null && cfg.showDistance;
		boolean cur;
		if (isBulkEditActive()) {
			List<Waypoint> selection = currentBulkEditSelection();
			cur = !selection.isEmpty() && selection.stream().allMatch(waypoint ->
				waypoint.hasShowDistanceOverride() ? Boolean.TRUE.equals(waypoint.getShowDistanceOverride()) : global
			);
		} else {
			cur = selected != null
				? (selected.hasShowDistanceOverride() ? Boolean.TRUE.equals(selected.getShowDistanceOverride()) : global)
				: getCurrentEditShowDistanceEffective();
		}
		boolean next = !cur;
		if (isBulkEditActive()) {
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			pushUndoState();
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (waypoint == null) {
					continue;
				}
				if (next == global) {
					waypoint.clearShowDistanceOverride();
				} else {
					waypoint.setShowDistanceOverride(next);
				}
			}
			wWaypointsClient.saveWaypoints();
		} else if (selected != null) {
			if (isSelectedLockedIncludingContainers()) {
				updateActionButtons();
				return;
			}
			pushUndoState();
			if (next == global) {
				selected.clearShowDistanceOverride();
			} else {
				selected.setShowDistanceOverride(next);
			}
			wWaypointsClient.saveWaypoints();
		}
		if (selected == null) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null) {
				d.showDistance = next;
			}
		}
		updateActionButtons();
	}

	private void toggleRenderThroughBlocks() {
		WwConfig cfg = wWaypointsClient.getConfig();
		boolean global = cfg != null && cfg.renderThroughWalls;
		boolean cur;
		if (isBulkEditActive()) {
			List<Waypoint> selection = currentBulkEditSelection();
			cur = !selection.isEmpty() && selection.stream().allMatch(waypoint ->
				waypoint.hasRenderThroughWallsOverride() ? Boolean.TRUE.equals(waypoint.getRenderThroughWallsOverride()) : global
			);
		} else {
			cur = selected != null
				? (selected.hasRenderThroughWallsOverride() ? Boolean.TRUE.equals(selected.getRenderThroughWallsOverride()) : global)
				: getCurrentEditRenderThroughWallsEffective();
		}
		boolean next = !cur;
		if (isBulkEditActive()) {
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			pushUndoState();
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (waypoint == null) {
					continue;
				}
				if (next == global) {
					waypoint.clearRenderThroughWallsOverride();
				} else {
					waypoint.setRenderThroughWallsOverride(next);
				}
			}
			wWaypointsClient.saveWaypoints();
		} else if (selected != null) {
			if (isSelectedLockedIncludingContainers()) {
				updateActionButtons();
				return;
			}
			pushUndoState();
			if (next == global) {
				selected.clearRenderThroughWallsOverride();
			} else {
				selected.setRenderThroughWallsOverride(next);
			}
			wWaypointsClient.saveWaypoints();
		}
		if (selected == null) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null) {
				d.blockThroughWalls = next;
			}
		}
		updateActionButtons();
	}

	private float getSelectedOutlineThickness() {
		float global = wWaypointsClient.getConfig().outlineThickness;
		Waypoint anchor = currentEditAnchor();
		if (anchor == null) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			return (d != null && d.outlineThickness != null && Float.isFinite(d.outlineThickness)) ? d.outlineThickness : global;
		}
		return anchor.hasOutlineThicknessOverride() ? anchor.getOutlineThicknessOverride() : global;
	}

	private void setSelectedOutlineThickness(float value) {
		float global = wWaypointsClient.getConfig().outlineThickness;
		if (selected == null && !isBulkEditActive()) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null) {
				d.outlineThickness = Math.abs(value - global) < 0.0001f ? null : value;
			}
			return;
		}
		if (isBulkEditActive()) {
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			pushUndoStateForEditIfNeeded("outline-thickness");
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (waypoint == null) {
					continue;
				}
				if (Math.abs(value - global) < 0.0001f) {
					waypoint.clearOutlineThicknessOverride();
				} else {
					waypoint.setOutlineThicknessOverride(value);
				}
			}
			wWaypointsClient.saveWaypoints();
			return;
		}
		if (isSelectedLockedIncludingContainers()) {
			updateActionButtons();
			return;
		}
		pushUndoStateForEditIfNeeded("outline-thickness");
		if (Math.abs(value - global) < 0.0001f) {
			selected.clearOutlineThicknessOverride();
		} else {
			selected.setOutlineThicknessOverride(value);
		}
		wWaypointsClient.saveWaypoints();
	}

	private float getSelectedIconScale() {
		float global = wWaypointsClient.getConfig().iconScale;
		Waypoint anchor = currentEditAnchor();
		if (anchor == null) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			return (d != null && d.iconScale != null && Float.isFinite(d.iconScale)) ? d.iconScale : global;
		}
		return anchor.hasIconScaleOverride() ? anchor.getIconScaleOverride() : global;
	}

	private void setSelectedIconScale(float value) {
		float global = wWaypointsClient.getConfig().iconScale;
		if (selected == null && !isBulkEditActive()) {
			WwConfig.TypeDefaults d = createDraftDefaults();
			if (d != null) {
				d.iconScale = Math.abs(value - global) < 0.0001f ? null : value;
			}
			return;
		}
		if (isBulkEditActive()) {
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			pushUndoStateForEditIfNeeded("icon-scale");
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (waypoint == null) {
					continue;
				}
				if (Math.abs(value - global) < 0.0001f) {
					waypoint.clearIconScaleOverride();
				} else {
					waypoint.setIconScaleOverride(value);
				}
			}
			wWaypointsClient.saveWaypoints();
			return;
		}
		if (isSelectedLockedIncludingContainers()) {
			updateActionButtons();
			return;
		}
		pushUndoStateForEditIfNeeded("icon-scale");
		if (Math.abs(value - global) < 0.0001f) {
			selected.clearIconScaleOverride();
		} else {
			selected.setIconScaleOverride(value);
		}
		wWaypointsClient.saveWaypoints();
	}

	private static boolean isDefaultIconId(String iconId) {
		return iconId == null || iconId.isBlank() || DEFAULT_ICON_ID.equals(iconId);
	}

	private String iconIdForWorldBlock(BlockPos pos) {
		if (pos == null || this.minecraft == null || this.minecraft.level == null) {
			return DEFAULT_ICON_ID;
		}
		net.minecraft.world.level.block.state.BlockState state = this.minecraft.level.getBlockState(pos);
		var fluid = state.getFluidState();
		if (fluid != null && !fluid.isEmpty()) {
			if (fluid.is(net.minecraft.world.level.material.Fluids.WATER) || fluid.is(net.minecraft.world.level.material.Fluids.FLOWING_WATER)) {
				var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.WATER_BUCKET);
				return id != null ? id.toString() : "minecraft:water_bucket";
			}
			if (fluid.is(net.minecraft.world.level.material.Fluids.LAVA) || fluid.is(net.minecraft.world.level.material.Fluids.FLOWING_LAVA)) {
				var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.LAVA_BUCKET);
				return id != null ? id.toString() : "minecraft:lava_bucket";
			}
		}
		net.minecraft.world.item.Item item = state.getBlock().asItem();
		if (item == null || item == net.minecraft.world.item.Items.AIR) {
			return com.wwaypoints.client.WaypointIcons.fallbackIconId();
		}
		var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
		return id != null ? id.toString() : DEFAULT_ICON_ID;
	}

	private ClumpIconChoice mostCommonBlockIconForClump(String clumpId, String currentIconId) {
		if (clumpId == null || this.minecraft == null || this.minecraft.level == null) {
			return null;
		}
		com.wwaypoints.client.ClumpData data = wWaypointsClient.waypointManager.getClumpData(clumpId);
		if (data == null || data.size() <= 0) {
			return null;
		}

		java.util.HashMap<String, Integer> counts = new java.util.HashMap<>();
		int bestCount = 0;
		java.util.ArrayList<String> bestIds = new java.util.ArrayList<>();
		boolean containsCurrent = false;

		for (com.wwaypoints.client.ClumpData.Member member : data.getMembersByPos().values()) {
			if (member == null) continue;
			String iconId = iconIdForWorldBlock(member.pos());
			if (iconId == null || iconId.isBlank()) continue;
			if (iconId.equals(currentIconId)) {
				containsCurrent = true;
			}
			int next = counts.getOrDefault(iconId, 0) + 1;
			counts.put(iconId, next);
			if (next > bestCount) {
				bestCount = next;
				bestIds.clear();
				bestIds.add(iconId);
			} else if (next == bestCount) {
				boolean already = false;
				for (String id : bestIds) {
					if (id.equals(iconId)) {
						already = true;
						break;
					}
				}
				if (!already) {
					bestIds.add(iconId);
				}
			}
		}

		if (bestIds.isEmpty()) {
			return null;
		}
		String picked = bestIds.size() == 1
			? bestIds.getFirst()
			: bestIds.get(net.minecraft.util.RandomSource.create().nextInt(bestIds.size()));
		return new ClumpIconChoice(picked, containsCurrent);
	}

	private record ClumpIconChoice(String iconId, boolean containsCurrent) {
	}

	private static Component onOffLabel(String label, boolean enabled) {
		return Component.literal(label + ": ")
			.append(Component.literal(enabled ? "ON" : "OFF").withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
	}

	private void createWaypoint() {
		if (blockIfPartyLinkReadOnlyCurrentScope()) {
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		boolean usingDraft = createDraftDefaults != null;
		WwConfig.TypeDefaults d = usingDraft ? createDraftDefaults : copyDefaults(quickDefaultsForType(Waypoint.Type.NORMAL));
		BlockPos pos = readPosFromFields();
		if (pos == null) {
			return;
		}

		Waypoint existing = wWaypointsClient.waypointManager.getWaypointAt(pos);
		if (existing != null) {
			selectWaypoint(existing);
			return;
		}

		pushUndoState();
		Waypoint absorbed = wWaypointsClient.waypointManager.tryAbsorbIntoAdjacentOpenClump(pos, nameField.getValue() != null ? nameField.getValue().trim() : "");
		if (absorbed != null) {
			wWaypointsClient.saveWaypoints();
			closeAfterCreate();
			return;
		}

		String name = nameField.getValue() != null ? nameField.getValue().trim() : "";
		Waypoint.DisplayMode dm = d != null && d.displayMode != null ? d.displayMode : Waypoint.DisplayMode.BOTH;
		boolean overrideLabelStylist = d != null && d.overrideLabelStylist;
		boolean allowLabelOverrides = usingDraft || overrideLabelStylist;
		Waypoint.LabelType lt = usingDraft
			? (d != null ? normalizeLabelType(d.labelType) : Waypoint.LabelType.INITIAL)
			: ((!overrideLabelStylist && cfg != null) ? normalizeLabelType(cfg.defaultLabelType) : (d != null ? normalizeLabelType(d.labelType) : Waypoint.LabelType.INITIAL));
		String iconId = d != null ? d.iconId : DEFAULT_ICON_ID;
		if (lt == Waypoint.LabelType.ICON && isDefaultIconId(iconId)) {
			iconId = iconIdForWorldBlock(pos);
		}
		Waypoint created = wWaypointsClient.waypointManager.createWaypoint(pos, name, currentColorRgb, iconId, false, Waypoint.Type.NORMAL);
		created.setColorHsv(currentHueDeg, currentSaturation, currentValue);
		created.setDisplayMode(dm);
		created.setLabelType(lt);
		if (lt == Waypoint.LabelType.ICON) {
			created.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
		}
		if (d != null) {
			if (d.outlineOpacityPercent >= 0) created.setOutlineOpacityPercentOverride(d.outlineOpacityPercent);
			if (d.fillOpacityPercent >= 0) created.setFillOpacityPercentOverride(d.fillOpacityPercent);
			if (d.outlineThickness != null && Float.isFinite(d.outlineThickness)) created.setOutlineThicknessOverride(d.outlineThickness);
			if (allowLabelOverrides && d.iconScale != null && Float.isFinite(d.iconScale)) created.setIconScaleOverride(d.iconScale);
			if (allowLabelOverrides && cfg != null && d.showDistance != cfg.showDistance) created.setShowDistanceOverride(d.showDistance);
			if (cfg != null && d.blockThroughWalls != cfg.renderThroughWalls) created.setRenderThroughWallsOverride(d.blockThroughWalls);
		}
		maybeAddWaypointToActiveScope(created);
		maybeExitDeathsFolderAfterWaypointCreated(created);
		maybeNavigateToContainerAfterWaypointCreated(created);

		wWaypointsClient.saveWaypoints();
		closeAfterCreate();
	}

	private void closeAfterCreate() {
		closeScreen();
	}

	@Override
	public void onClose() {
		closeScreen();
	}

	private void flushPendingDeleteAnimation() {
		if (pendingDeleteSelection == null || pendingDeleteSelection.isEmpty()) {
			pendingDeleteCommitAtMs = 0L;
			deleteAnimStartAtMs.clear();
			pendingDeleteSelection = null;
			return;
		}
		java.util.List<Waypoint> toDelete = pendingDeleteSelection;
		pendingDeleteSelection = null;
		pendingDeleteCommitAtMs = 0L;
		deleteAnimStartAtMs.clear();
		deleteSelectionInternal(toDelete);
	}

	private void closeScreen() {
		flushPendingDeleteAnimation();
		if (this.minecraft != null) {
			wWaypointsClient.onWaypointMenuClosed(this.minecraft);
			this.minecraft.setScreen(null);
		}
	}

	private void deleteSelected() {
		if (selected == null) {
			return;
		}
		deleteSelection(List.of(selected));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event == null) {
			return false;
		}
		if (isUiInputBlockedNow()) {
			// Prevent double-actions during short confirm/commit animations.
			return true;
		}
		event = new MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (GlassyDropdown.handleGlobalClick(event)) {
			return true;
		}
		if (contextMenuOpen) {
			if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && handleContextMenuClick(event.x(), event.y())) {
				return true;
			}
			boolean overAny = isMouseOverContextMenu(event.x(), event.y());
			if (!overAny) {
				closeContextMenu();
				return true; // capture click (no click-through)
			}
			if (isMouseOverContextMenu(event.x(), event.y())) {
				return true;
			}
		}

		boolean handled = false;
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
			if (isMouseOverList(event.x(), event.y())) {
				ListEntry entry = entryAt(event.x(), event.y());
				if (entry == null) {
					clearMultiSelection();
					if (selected != null) {
						enterCreateMode(false);
					}
				} else if (multiSelectedIds.isEmpty() || !multiSelectedIds.contains(entry.waypoint.getId())) {
					clearMultiSelection();
					selectWaypoint(entry.waypoint);
				}
				openContextMenu(entry, (int) event.x(), (int) event.y());
				return true;
			}
		}
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			boolean allowDetailsEditing = (multiSelectedIds.size() <= 1 || isBulkEditActive()) && !isCurrentEditLocked();
			if (allowDetailsEditing) {
				if (blockOpacityControlsEnabled() && isMouseOverOutlineOpacityHeader(event.x(), event.y())) {
					outlineOpacityHeaderDrag = true;
					updateOutlineOpacityFromHeader(event.y(), false);
					return true;
				}
				if (blockOpacityControlsEnabled() && isMouseOverFillOpacityHeader(event.x(), event.y())) {
					fillOpacityHeaderDrag = true;
					updateFillOpacityFromHeader(event.y(), false);
					return true;
				}
				if (isMouseOverHsvSquare(event.x(), event.y())) {
					hsvDragSv = true;
					updateHsvFromSquare(event.x(), event.y(), selected != null || isBulkEditActive());
					return true;
				}
				if (isMouseOverHsvHue(event.x(), event.y())) {
					hsvDragHue = true;
					updateHueFromSlider(event.y(), selected != null || isBulkEditActive());
					return true;
				}
			}

			ListEntry entry = entryAt(event.x(), event.y());
			if (entry == null && isMouseOverList(event.x(), event.y())) {
				pendingMultiSelectClick = false;
				pendingMultiSelectId = null;
				clearTextInputFocus();
				pendingListBlankClick = true;
				pendingListBlankX = (int) event.x();
				pendingListBlankY = (int) event.y();
				draggingEntry = null;
				draggingActive = false;
				return true;
			}
			if (entry != null) {
				pendingListBlankClick = false;
				clearTextInputFocus();
				boolean startDrag = onListEntryClick(entry, event.x());
				if (doubleClick && !isShiftDown() && !isOverFoldControl(entry, event.x())) {
					draggingEntry = null;
					draggingActive = false;
					pendingMultiSelectClick = false;
					pendingMultiSelectId = null;
					handled = handleListEntryDoubleClick(entry);
					return handled || super.mouseClicked(event, doubleClick);
				}
				if (startDrag && !doubleClick && isDragStartAllowed(entry, event.x())) {
					draggingEntry = entry;
					draggingActive = false;
					draggingStartX = (int) event.x();
					draggingStartY = (int) event.y();
				} else {
					draggingEntry = null;
					draggingActive = false;
				}
				handled = true;
			}
		}
		return handled || super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (event == null) {
			return false;
		}
		event = new MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		deltaX = deltaX / screenScale;
		deltaY = deltaY / screenScale;
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			boolean allowDetailsEditing = (multiSelectedIds.size() <= 1 || isBulkEditActive()) && !isCurrentEditLocked();
			if (allowDetailsEditing) {
				if (outlineOpacityHeaderDrag) {
					updateOutlineOpacityFromHeader(event.y(), false);
					return true;
				}
				if (fillOpacityHeaderDrag) {
					updateFillOpacityFromHeader(event.y(), false);
					return true;
				}
				if (hsvDragSv) {
					updateHsvFromSquare(event.x(), event.y(), selected != null || isBulkEditActive());
					return true;
				}
				if (hsvDragHue) {
					updateHueFromSlider(event.y(), selected != null || isBulkEditActive());
					return true;
				}
			} else {
				outlineOpacityHeaderDrag = false;
				fillOpacityHeaderDrag = false;
				hsvDragSv = false;
				hsvDragHue = false;
			}
			if (pendingListBlankClick) {
				int dist = Math.abs((int) event.x() - pendingListBlankX) + Math.abs((int) event.y() - pendingListBlankY);
				if (dist > 3) {
					pendingListBlankClick = false;
					startMarqueeSelection(pendingListBlankX, pendingListBlankY);
					updateMarquee(event.x(), event.y());
					return true;
				}
			}
		}
		if (marqueeActive) {
			updateMarquee(event.x(), event.y());
			return true;
		}
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingEntry != null) {
			if (!draggingActive) {
				int dist = Math.abs((int) event.x() - draggingStartX) + Math.abs((int) event.y() - draggingStartY);
				if (dist > 3) {
					draggingActive = true;
					pendingMultiSelectClick = false;
					pendingMultiSelectId = null;
					dragSortWarningShown = false;
					int index = listEntries.indexOf(draggingEntry);
					int rowY = index >= 0 ? rowTopForIndex(index) : (int) Math.round(event.y() - listRowHeight / 2.0);
					int rowX = listLeft;
					dragClickOffsetX = (int) Math.round(event.x() - rowX);
					dragClickOffsetY = (int) Math.round(event.y() - rowY);
					captureDragSelection();
					beginDragCollapseForSelection();
				}
			}
			if (draggingActive) {
				return true;
			}
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event == null) {
			return false;
		}
		event = new MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		boolean allowDetailsEditing = (multiSelectedIds.size() <= 1 || isBulkEditActive()) && !isCurrentEditLocked();
		if (allowDetailsEditing) {
			if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && fillOpacityHeaderDrag) {
				fillOpacityHeaderDrag = false;
				updateFillOpacityFromHeader(event.y(), true);
				return true;
			}
			if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && outlineOpacityHeaderDrag) {
				outlineOpacityHeaderDrag = false;
				updateOutlineOpacityFromHeader(event.y(), true);
				return true;
			}
			if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && (hsvDragSv || hsvDragHue)) {
				hsvDragSv = false;
				hsvDragHue = false;
				return true;
			}
		} else {
			outlineOpacityHeaderDrag = false;
			fillOpacityHeaderDrag = false;
			hsvDragSv = false;
			hsvDragHue = false;
		}
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && pendingListBlankClick) {
			pendingListBlankClick = false;
			enterCreateMode(true);
			return true;
		}
		if (marqueeActive && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			finishMarqueeSelection();
			return true;
		}
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingEntry != null) {
			if (draggingActive) {
				boolean multiDragging = dragSelectionIds.size() > 1;
				if (isDragEligibleForDimensionDrop() && isDragOverDimensionButton(event.x(), event.y())) {
					DimensionOption dimTarget = dragDropConvertTarget();
					if (dimTarget != null) {
						copyWaypointToConvertedDimensionAndNavigate(draggingEntry.waypoint, dimTarget);
					}
					restoreDragCollapsedContainers();
					draggingEntry = null;
					draggingActive = false;
					clearDragSelection();
					dragSortWarningShown = false;
					return true;
				}
				boolean backDrop = isBackDropTarget(event.x(), event.y());
				if (backDrop) {
					boolean changed = moveDragSelectionToParent();
					if (changed) {
						registerDropSuccess(null, multiDragging);
						goBackNavigation();
					} else {
						registerDropRejected(multiDragging);
					}
					restoreDragCollapsedContainers();
					draggingEntry = null;
					draggingActive = false;
					clearDragSelection();
					dragSortWarningShown = false;
					return true;
				}
				ensureLayoutCache();
				ResolvedDropTarget resolved = currentDropTarget != null
					? currentDropTarget
					: computeDropTarget(event.x(), event.y(), multiDragging);
				DropTarget dropTarget = resolved != null ? resolved.target : null;
				boolean greenActive = resolved != null && resolved.greenActive;
				DropMode dropMode = greenActive ? DropMode.MOVE_INTO : (resolved != null ? resolved.mode : DropMode.NONE);
				DragIntent dragIntent = switch (dropMode) {
					case MOVE_INTO -> DragIntent.DROP_INTO;
					case REORDER -> DragIntent.REORDER;
					case INVALID -> DragIntent.INVALID;
					default -> DragIntent.NONE;
				};
				DragIntentState dragState = new DragIntentState(dragIntent, dropTarget, dropMode == DropMode.MOVE_INTO,
					resolved != null ? resolved.invalidReason : null, resolved != null ? resolved.rowY : 0);
				boolean changed = false;
				if (dropTarget != null) {
					if (dragState.intent == DragIntent.REORDER && !dragSelectionHasFolder) {
						warnSortOverrideIfNeeded();
					}
					if (dragState.intent != DragIntent.INVALID && dragState.intent != DragIntent.NONE) {
						changed = handleDropMulti(draggingEntry, dropTarget.entry, dropTarget.dropAfter, event.x(), event.y(), greenActive);
					}
				} else if (isRootScope() && isEmptyListSpaceDrop(event.x(), event.y())
					&& (dragSelectionGroupId != null || dragSelectionFolderId != null)) {
					changed = moveDragSelectionToRootFromContainer();
					if (!changed) {
						registerDropRejected(multiDragging);
					}
				} else if (isContainerScope() && isEmptyListSpaceDrop(event.x(), event.y())) {
					if (isCustomSortOrder()) {
						DropTarget emptyTarget = resolveEmptySpaceDropTargetForDrag();
						if (emptyTarget != null) {
							dragState = resolveDragIntent(emptyTarget, event.x(), event.y(), multiDragging);
							if (dragState.intent == DragIntent.REORDER && !dragSelectionHasFolder) {
								warnSortOverrideIfNeeded();
							}
							if (dragState.intent != DragIntent.INVALID && dragState.intent != DragIntent.NONE) {
								double safeX = listLeft + listInnerPadding + (dragSelectionMinIndent * 14) + 8;
								changed = handleDropMulti(draggingEntry, emptyTarget.entry, emptyTarget.dropAfter, safeX, event.y(), dragState.intent == DragIntent.DROP_INTO);
							}
						}
					}
				} else {
					if (isContainerScope() && !isMouseOverList(event.x(), event.y())) {
						// Ignore drops outside the list while inside a container.
					} else {
					DropTarget emptyTarget = resolveEmptySpaceDropTargetForDrag();
					if (emptyTarget != null) {
						// Dropped outside list area: treat it like dropping after the last top-level item,
						// and force root so members pop out of groups/folders.
						dragState = resolveDragIntent(emptyTarget, 0.0, listTop + listHeight, multiDragging);
						if (dragState.intent == DragIntent.REORDER && !dragSelectionHasFolder) {
							warnSortOverrideIfNeeded();
						}
						if (dragState.intent != DragIntent.INVALID && dragState.intent != DragIntent.NONE) {
							changed = handleDropMulti(draggingEntry, emptyTarget.entry, emptyTarget.dropAfter, 0.0, listTop + listHeight, dragState.intent == DragIntent.DROP_INTO);
						}
					}
					}
				}
				if (changed) {
					registerDropSuccess(dragState, multiDragging);
				} else if (dragState.intent == DragIntent.INVALID) {
					registerDropRejected(multiDragging);
				}
				restoreDragCollapsedContainers();
			}
			draggingEntry = null;
			draggingActive = false;
			clearDragSelection();
			dragSortWarningShown = false;
		}
		if (pendingMultiSelectClick && !draggingActive) {
			pendingMultiSelectClick = false;
			String id = pendingMultiSelectId;
			pendingMultiSelectId = null;
			clearMultiSelection();
			if (id != null) {
				Waypoint wp = wWaypointsClient.waypointManager.getById(id);
				if (wp != null) {
					selectWaypoint(wp);
				}
			}
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		mouseX = mouseX / screenScale;
		mouseY = mouseY / screenScale;
		if (GlassyDropdown.handleGlobalScroll(mouseX, mouseY, deltaY)) {
			return true;
		}
		if (contextMenuOpen) {
			closeContextMenu();
			return true;
		}
		if (isMouseOverList(mouseX, mouseY)) {
			ensureLayoutCache();
			int contentHeight = (int) Math.round(layoutContentHeight);
			double next = clampListScroll(listScroll - deltaY * 12.0, contentHeight);
			if (next != listScroll) {
				listScroll = next;
				if (marqueeActive) {
					updateMarquee(mouseX, mouseY);
				}
				return true;
			}
		} else if (isMouseOverDetailsScrollArea(mouseX, mouseY)) {
			double maxScroll = Math.max(0.0, detailsScrollContentHeight - (detailsScrollBottom - detailsScrollTop));
			double next = clamp(detailsScroll - deltaY * 12.0, 0.0, maxScroll);
			if (next != detailsScroll) {
				detailsScroll = next;
				updateDetailsScrollPositions();
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
	}

	private boolean isMouseOverDetailsScrollArea(double mouseX, double mouseY) {
		if (detailsScrollWidgets.isEmpty()) {
			return false;
		}
		int right = detailsScrollLeft + Math.max(0, detailsScrollWidth);
		return mouseX >= detailsScrollLeft && mouseX <= right && mouseY >= detailsScrollTop && mouseY <= detailsScrollBottom;
	}

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	private void registerDetailsScrollWidget(net.minecraft.client.gui.components.AbstractWidget widget, DetailsColumn column) {
		if (widget == null) {
			return;
		}
		detailsScrollWidgets.add(widget);
		detailsScrollColumns.put(widget, column != null ? column : DetailsColumn.LABEL);
		detailsScrollBaseY.put(widget, detailsScrollTop);
		detailsScrollDesiredVisible.put(widget, widget.visible);
		detailsScrollDesiredActive.put(widget, widget.active);
	}

	private void layoutPropertiesWidgets() {
		int x = propertiesPanelLeft;
		int w = Math.max(0, propertiesPanelWidth);
		int y = propertiesPanelTop;
		int gap = Math.max(0, settingsRowGap);

		propertiesPanelBottom = propertiesPanelTop;

		boolean any = (propertiesHeaderWidget != null && propertiesHeaderWidget.visible)
			|| (groupCollapseDistanceSlider != null && groupCollapseDistanceSlider.visible)
			|| (openClumpToggleButton != null && openClumpToggleButton.visible)
			|| (deleteOnArrivalToggleButton != null && deleteOnArrivalToggleButton.visible);

		if (!any || w <= 0) {
			if (propertiesHeaderWidget != null) {
				propertiesHeaderWidget.setX(x);
				propertiesHeaderWidget.setY(y);
				propertiesHeaderWidget.setWidth(w);
			}
			if (groupCollapseDistanceSlider != null) {
				groupCollapseDistanceSlider.setX(x);
				groupCollapseDistanceSlider.setY(y);
				groupCollapseDistanceSlider.setWidth(w);
			}
			if (openClumpToggleButton != null) {
				openClumpToggleButton.setX(x);
				openClumpToggleButton.setY(y);
				openClumpToggleButton.setWidth(w);
			}
			if (deleteOnArrivalToggleButton != null) {
				deleteOnArrivalToggleButton.setX(x);
				deleteOnArrivalToggleButton.setY(y);
				deleteOnArrivalToggleButton.setWidth(w);
			}
			return;
		}

		if (propertiesHeaderWidget != null) {
			propertiesHeaderWidget.setX(x);
			propertiesHeaderWidget.setY(y);
			propertiesHeaderWidget.setWidth(w);
			y += propertiesHeaderWidget.getHeight() + Math.max(4, gap);
		}

		if (groupCollapseDistanceSlider != null && groupCollapseDistanceSlider.visible) {
			groupCollapseDistanceSlider.setX(x);
			groupCollapseDistanceSlider.setY(y);
			groupCollapseDistanceSlider.setWidth(w);
			y += groupCollapseDistanceSlider.getHeight() + gap;
		}
		if (openClumpToggleButton != null && openClumpToggleButton.visible) {
			openClumpToggleButton.setX(x);
			openClumpToggleButton.setY(y);
			openClumpToggleButton.setWidth(w);
			y += openClumpToggleButton.getHeight() + gap;
		}
		if (deleteOnArrivalToggleButton != null && deleteOnArrivalToggleButton.visible) {
			deleteOnArrivalToggleButton.setX(x);
			deleteOnArrivalToggleButton.setY(y);
			deleteOnArrivalToggleButton.setWidth(w);
			y += deleteOnArrivalToggleButton.getHeight() + gap;
		}

		propertiesPanelBottom = Math.max(propertiesPanelTop, y - gap);
	}

	private void snapshotDetailsDesiredVisibility() {
		for (net.minecraft.client.gui.components.AbstractWidget widget : detailsScrollWidgets) {
			detailsScrollDesiredVisible.put(widget, widget.visible);
			detailsScrollDesiredActive.put(widget, widget.active);
		}
	}

	private void layoutDetailsScrollWidgets() {
		if (detailsScrollWidgets.isEmpty()) {
			return;
		}
		int blockY = detailsScrollTop;
		int labelY = detailsScrollTop;
		int gap = Math.max(0, settingsRowGap);
		for (net.minecraft.client.gui.components.AbstractWidget widget : detailsScrollWidgets) {
			boolean desiredVisible = detailsScrollDesiredVisible.getOrDefault(widget, widget.visible);
			if (!desiredVisible) {
				continue;
			}
			DetailsColumn col = detailsScrollColumns.getOrDefault(widget, DetailsColumn.LABEL);
			if (col == DetailsColumn.BLOCK) {
				detailsScrollBaseY.put(widget, blockY);
				blockY += widget.getHeight() + gap;
			} else if (col == DetailsColumn.FULL) {
				int y = Math.max(blockY, labelY);
				detailsScrollBaseY.put(widget, y);
				blockY = y + widget.getHeight() + gap;
				labelY = blockY;
			} else {
				detailsScrollBaseY.put(widget, labelY);
				labelY += widget.getHeight() + gap;
			}
		}
		int yEnd = Math.max(blockY, labelY);
		detailsScrollContentHeight = Math.max(0, yEnd - gap - detailsScrollTop);
		double maxScroll = Math.max(0.0, detailsScrollContentHeight - (detailsScrollBottom - detailsScrollTop));
		detailsScroll = clamp(detailsScroll, 0.0, maxScroll);
		updateDetailsScrollPositions();
	}

	private void updateDetailsScrollPositions() {
		if (detailsScrollWidgets.isEmpty()) {
			return;
		}
		for (net.minecraft.client.gui.components.AbstractWidget widget : detailsScrollWidgets) {
			Integer baseY = detailsScrollBaseY.get(widget);
			if (baseY == null) {
				continue;
			}
			int y = (int) Math.round(baseY - detailsScroll);
			widget.setY(y);
			boolean inViewport = y + widget.getHeight() >= detailsScrollTop && y <= detailsScrollBottom;
			boolean desiredVisible = detailsScrollDesiredVisible.getOrDefault(widget, widget.visible);
			boolean desiredActive = detailsScrollDesiredActive.getOrDefault(widget, widget.active);
			widget.visible = desiredVisible && inViewport;
			widget.active = desiredActive && inViewport;
		}
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE && GlassyDropdown.isAnyMenuOpen()) {
			GlassyDropdown.closeAnyMenu();
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE && contextMenuOpen) {
			closeContextMenu();
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE && selected == null && isCreateDraftInProgress() && this.minecraft != null) {
			this.minecraft.setScreen(new CreateExitConfirmScreen(this));
			return true;
		}
		if (event != null && isCtrlHeld()) {
			if (event.key() == GLFW.GLFW_KEY_V) {
				if (tryPasteCoordsIntoCreateDraftFromClipboard()) {
					return true;
				}
				if (tryPasteCoordsIntoSelectedNormalFromClipboard()) {
					return true;
				}
				if (!isAnyTextInputFocused() && tryPasteImportFromClipboard()) {
					return true;
				}
			}
			if (!isAnyTextInputFocused()) {
				if (event.key() == GLFW.GLFW_KEY_A) {
					selectAllInScope();
					return true;
				}
				if (event.key() == GLFW.GLFW_KEY_X) {
					if (cutSelectionToClipboard()) {
						return true;
					}
				}
				if (event.key() == GLFW.GLFW_KEY_C) {
					if (copySelectionToClipboard()) {
						return true;
					}
				}
				if (event.key() == GLFW.GLFW_KEY_Z) {
					if (!undoRedoHeld) {
						undoRedoHeld = true;
						if (isShiftHeld()) {
							redo();
						} else {
							undo();
						}
					}
					return true;
				}
			}
		}
		if (super.keyPressed(event)) {
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_DELETE) {
			List<Waypoint> sel = !multiSelectedIds.isEmpty() ? getMultiSelectedWaypoints() : (selected != null ? List.of(selected) : List.of());
			deleteSelection(sel);
			return true;
		}
		return false;
	}

	@Override
	public boolean keyReleased(net.minecraft.client.input.KeyEvent event) {
		if (event != null) {
			int key = event.key();
			if (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL) {
				undoRedoHeld = false;
			}
		}
		return super.keyReleased(event);
	}

	private boolean isCreateDraftInProgress() {
		if (selected != null || !createDraftTouched) {
			return false;
		}
		if (nameField != null && !nameField.getValue().isBlank()) {
			return true;
		}
		if (xField != null && !xField.getValue().isBlank()) {
			return true;
		}
		if (yField != null && !yField.getValue().isBlank()) {
			return true;
		}
		return zField != null && !zField.getValue().isBlank();
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		int tooltipMouseX = mouseX;
		int tooltipMouseY = mouseY;
		int mx = (int) Math.round(mouseX / screenScale);
		int my = (int) Math.round(mouseY / screenScale);

		WwConfig cfg = wWaypointsClient.getConfig();
		boolean overlayOpen = contextMenuOpen || GlassyDropdown.isAnyMenuOpen();
		updateFoldAnimations();
		updateFolderToggleButtonState();

		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);
		int darkness = cfg != null ? Math.max(0, Math.min(100, cfg.menuBackgroundDarknessPercent)) : 60;
		int alpha = (int) Math.round((darkness / 100.0) * 255.0);
		guiGraphics.fill(0, 0, this.width, this.height, (alpha << 24));

		int panelRight = windowLeft + windowWidth;
		int panelBottom = windowTop + windowHeight;
		guiGraphics.fill(windowLeft - 4, windowTop - 4, panelRight + 4, panelBottom + 4, 0x55000000);
		guiGraphics.fill(windowLeft, windowTop, panelRight, panelBottom, 0xC0101010);
		guiGraphics.fill(windowLeft, windowTop, panelRight, windowTop + 24, 0x80202020);
		guiGraphics.drawCenteredString(this.font, this.title, windowLeft + windowWidth / 2, windowTop + 8, 0xFFFFFFFF);

		guiGraphics.fill(listLeft - 6, listTop - 10, listLeft + listWidth + 6, listTop + listHeight + 6, 0x2B000000);
		int detailsBgTop = Math.max(windowTop + 24, detailsTop);
		guiGraphics.fill(detailsLeft - 6, detailsBgTop, detailsLeft + detailsWidth + 6, panelBottom - 12, 0x2B000000);
		// Create mode subtle panel tint for quick mode recognition (kept extremely low opacity).
		if (selected == null && !isBulkEditActive()) {
			guiGraphics.fill(detailsLeft - 6, detailsBgTop, detailsLeft + detailsWidth + 6, panelBottom - 12, 0x081A6FB3);
		}

		renderCustomizeLayout(guiGraphics);

		if (multiSelectedIds.size() <= 1 || isBulkEditActive()) {
			renderHsvPicker(guiGraphics, mx, my);
		}

		java.util.Map<net.minecraft.client.gui.components.AbstractWidget, Boolean> prevDetailsVisible = new java.util.IdentityHashMap<>();
		for (net.minecraft.client.gui.components.AbstractWidget widget : detailsScrollWidgets) {
			prevDetailsVisible.put(widget, widget.visible);
			widget.visible = false;
		}
		int renderMx = draggingActive ? -99999 : mx;
		int renderMy = draggingActive ? -99999 : my;
		super.render(guiGraphics, renderMx, renderMy, delta);
		for (net.minecraft.client.gui.components.AbstractWidget widget : detailsScrollWidgets) {
			Boolean v = prevDetailsVisible.get(widget);
			widget.visible = v != null ? v : widget.visible;
		}
		renderFolderToggleIcon(guiGraphics);
		if (!overlayOpen) {
			renderHoverOutlines(guiGraphics, mx, my);
		}
		renderNamePlaceholder(guiGraphics);
		renderCreateCoordHints(guiGraphics);

		renderDetailsScrollWidgets(guiGraphics, mx, my, delta);

		renderList(guiGraphics, mx, my);
		renderDetailsScrollbar(guiGraphics);
		renderStatusToast(guiGraphics);

		String title = "Waypoint List";
		guiGraphics.drawString(this.font, Component.literal(title), listLeft, sectionTitleY, 0xFFEAEAEA, false);
		String crumb = navigationCrumbText();
		if (crumb != null && !crumb.isBlank()) {
			int x = listLeft + this.font.width(title) + 10;
			int maxW = Math.max(0, listWidth - (x - listLeft) - 4);
			if (maxW > 30) {
				guiGraphics.drawString(this.font, Component.literal(ellipsizeToWidth(crumb, maxW)), x, sectionTitleY, 0xFF8FA0B3, false);
			}
		}
		renderPartyLinkSessionState(guiGraphics);
		renderModeHint(guiGraphics);
		if (!overlayOpen) {
			renderCustomizeTooltips(guiGraphics, mx, my, tooltipMouseX, tooltipMouseY);
		}

		// Render any popups/menus last so nothing can overlap them.
		if (contextMenuOpen) {
			renderContextMenu(guiGraphics, mx, my);
		}
		GlassyDropdown.renderGlobalMenu(guiGraphics, mx, my);
		guiGraphics.pose().popMatrix();
	}

	private void renderCustomizeLayout(GuiGraphics guiGraphics) {
		if (guiGraphics == null) {
			return;
		}
		EditCollection bulkCollection = currentBulkEditCollection();
		if (multiSelectedIds.size() > 1 && bulkCollection == null) {
			return;
		}
		if (customizeHeaderY > 0) {
			boolean folderCollection = bulkCollection == EditCollection.FOLDERS || (selected != null && selected.getType() == Waypoint.Type.FOLDER);
			String label = folderCollection ? "Folder Color:" : "Customize:";
			guiGraphics.drawString(this.font, Component.literal(label), detailsLeft, customizeHeaderY, 0xFF8FA0B3, false);
		}
		boolean anyProperties = (propertiesHeaderWidget != null && propertiesHeaderWidget.visible)
			|| (groupCollapseDistanceSlider != null && groupCollapseDistanceSlider.visible)
			|| (openClumpToggleButton != null && openClumpToggleButton.visible)
			|| (deleteOnArrivalToggleButton != null && deleteOnArrivalToggleButton.visible);
		if (anyProperties && propertiesPanelWidth > 0 && propertiesPanelBottom > propertiesPanelTop) {
			WwUiStyle.drawPanelContainer(
				guiGraphics,
				propertiesPanelLeft - 2,
				propertiesPanelTop - 2,
				propertiesPanelWidth + 4,
				(propertiesPanelBottom - propertiesPanelTop) + 4
			);
		}
		boolean anyDetails = false;
		for (net.minecraft.client.gui.components.AbstractWidget widget : detailsScrollWidgets) {
			if (widget == null) continue;
			if (detailsScrollDesiredVisible.getOrDefault(widget, widget.visible)) {
				anyDetails = true;
				break;
			}
		}
		if (anyDetails && detailsScrollWidth > 0 && detailsScrollBottom > detailsScrollTop) {
			WwUiStyle.drawPanelContainer(
				guiGraphics,
				detailsScrollLeft - 2,
				detailsScrollTop - 2,
				detailsScrollWidth + 4,
				(detailsScrollBottom - detailsScrollTop) + 4
			);
		}
		boolean folderCollection = bulkCollection == EditCollection.FOLDERS || (selected != null && selected.getType() == Waypoint.Type.FOLDER);
		boolean showDivider = anyDetails && !folderCollection;
		if (showDivider && customizeSettingsW > 0 && customizeSettingsX > 0 && detailsScrollBottom > detailsScrollTop) {
			int sepX = customizeSettingsX - 6;
			int y0 = Math.max(detailsTop, hsvSquareY);
			int y1 = detailsScrollBottom;
			guiGraphics.fill(sepX, y0, sepX + 1, y1, 0x22FFFFFF);
		}
	}

	private void renderFolderToggleIcon(GuiGraphics guiGraphics) {
		if (guiGraphics == null || folderToggleButton == null || !folderToggleButton.visible) {
			return;
		}
		int x = folderToggleButton.getX();
		int y = folderToggleButton.getY();
		int w = folderToggleButton.getWidth();
		int h = folderToggleButton.getHeight();
		boolean enabled = folderToggleButton.active;
		if (!isRootScope() && isFolderScopeWithGroups()) {
			String glyph = isFolderToggleOpen() ? "v" : ">";
			int textX = x + (w - this.font.width(glyph)) / 2;
			int textY = y + (h - this.font.lineHeight) / 2 + 1;
			guiGraphics.drawString(this.font, Component.literal(glyph), textX, textY, enabled ? 0xFFE6E6E6 : 0xFF8A8A8A, false);
			return;
		}
		Identifier icon = folderToggleIconTexture();
		int iconW = Math.max(1, Math.min(16, w - 8));
		int iconH = Math.max(1, Math.min(16, h - 8));
		int iconX = x + (w - iconW) / 2;
		int iconY = y + (h - iconH) / 2;
		blitTintedScaledFolderIcon(guiGraphics, icon, iconX, iconY, iconW, iconH, enabled ? 0xFFFFFFFF : 0xFF8A8A8A);
	}

	private void renderHoverOutlines(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		if (guiGraphics == null) {
			return;
		}
		int thickness = screenScale < 1.0f ? Math.max(1, (int) Math.ceil(1.0f / screenScale)) : 1;
		if (draggingActive && isBackDropTarget(mouseX, mouseY) && backButton != null) {
			renderThickOutline(guiGraphics, backButton.getX() - 1, backButton.getY() - 1, backButton.getWidth() + 2, backButton.getHeight() + 2, GlassyTheme.ACCENT, thickness);
		}
		if (draggingActive) {
			if (isDragEligibleForDimensionDrop() && isDragOverDimensionButton(mouseX, mouseY) && dimensionButton != null) {
				renderThickOutline(guiGraphics, dimensionButton.getX() - 1, dimensionButton.getY() - 1, dimensionButton.getWidth() + 2, dimensionButton.getHeight() + 2, GlassyTheme.ACCENT, thickness);
			}
			return;
		}
		for (var child : this.children()) {
			if (!(child instanceof AbstractWidget widget)) {
				continue;
			}
			if (!widget.visible || !widget.active) {
				continue;
			}
			if (!widget.isMouseOver(mouseX, mouseY)) {
				continue;
			}
			// Row widgets already render their own hover/pressed background; avoid extra outlines that
			// make the panel feel like a stack of detached boxes.
			if (widget instanceof ToggleRowWidget
				|| widget instanceof SectionHeaderWidget
				|| widget instanceof SpacerWidget
				|| widget instanceof IconPickerRowWidget
				|| widget == labelTypeDropdown
				|| widget == outlineThicknessSlider
				|| widget == iconScaleSlider
				|| widget == groupCollapseDistanceSlider
			) {
				continue;
			}
			renderThickOutline(guiGraphics, widget.getX() - 1, widget.getY() - 1, widget.getWidth() + 2, widget.getHeight() + 2, GlassyTheme.ACCENT_DIM, thickness);
		}
	}

	private static void renderThickOutline(GuiGraphics guiGraphics, int x, int y, int w, int h, int color, int thickness) {
		if (guiGraphics == null || w <= 0 || h <= 0) {
			return;
		}
		int t = Math.max(1, thickness);
		int x2 = x + w;
		int y2 = y + h;
		guiGraphics.fill(x, y, x2, Math.min(y2, y + t), color);
		guiGraphics.fill(x, Math.max(y, y2 - t), x2, y2, color);
		guiGraphics.fill(x, y, Math.min(x2, x + t), y2, color);
		guiGraphics.fill(Math.max(x, x2 - t), y, x2, y2, color);
	}

	private void renderDetailsScrollWidgets(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		if (detailsScrollWidgets.isEmpty() || detailsScrollWidth <= 0 || detailsScrollBottom <= detailsScrollTop) {
			return;
		}
		int clipLeft = detailsScrollLeft;
		int clipTop = detailsScrollTop;
		int clipRight = detailsScrollLeft + Math.max(0, detailsScrollWidth);
		int clipBottom = detailsScrollBottom;
		guiGraphics.enableScissor(sc(clipLeft), sc(clipTop), scCeil(clipRight), scCeil(clipBottom));
		renderDetailsRowDividers(guiGraphics);
		for (net.minecraft.client.gui.components.AbstractWidget widget : detailsScrollWidgets) {
			if (widget != null && widget.visible) {
				widget.render(guiGraphics, mouseX, mouseY, delta);
			}
		}
		guiGraphics.disableScissor();
	}

	private void renderDetailsRowDividers(GuiGraphics guiGraphics) {
		if (guiGraphics == null || detailsScrollWidth <= 0) {
			return;
		}
		// Draw subtle 1px dividers between visible rows. Row widgets do their own backgrounds.
		for (net.minecraft.client.gui.components.AbstractWidget widget : detailsScrollWidgets) {
			if (widget == null || !widget.visible) {
				continue;
			}
			if (widget instanceof SpacerWidget || widget instanceof SectionHeaderWidget) {
				continue;
			}
			int x = widget.getX();
			int y = widget.getY();
			int w = widget.getWidth();
			int h = widget.getHeight();
			if (w <= 0 || h <= 0) {
				continue;
			}
			WwUiStyle.drawRowDivider(guiGraphics, x + 1, y + h - 1, w - 2);
		}
	}

	private void renderCreateCoordHints(GuiGraphics guiGraphics) {
		if (guiGraphics == null || this.font == null || selected != null || !createHintsActive) {
			return;
		}
		if (xField == null || yField == null || zField == null || !xField.visible) {
			return;
		}
		renderCenteredHint(guiGraphics, xField, createHintX);
		renderCenteredHint(guiGraphics, yField, createHintY);
		renderCenteredHint(guiGraphics, zField, createHintZ);
	}

	private void renderCenteredHint(GuiGraphics guiGraphics, EditBox field, String hint) {
		if (guiGraphics == null || this.font == null || field == null || hint == null || hint.isBlank()) {
			return;
		}
		String v = field.getValue();
		if (v != null && !v.isBlank()) {
			return;
		}
		int innerX = field.getX() + (field.isBordered() ? 4 : 0);
		int innerW = field.getInnerWidth();
		int x = innerX + Math.max(0, (innerW - this.font.width(hint)) / 2);
		int y = field.isBordered() ? field.getY() + (field.getHeight() - 8) / 2 : field.getY();
		guiGraphics.drawString(this.font, Component.literal(hint), x, y, HINT_TEXT_RGB, false);
	}

	private void renderStatusToast(GuiGraphics guiGraphics) {
		if (statusToastText == null || statusToastText.isBlank()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now > statusToastUntilMs) {
			statusToastText = null;
			return;
		}
		int w = this.font.width(statusToastText) + 10;
		int h = 14;

		int x0 = windowLeft + 8;
		int y0 = windowTop + 26;
		if (clearUnlockedButton != null && clearUnlockedButton.visible) {
			x0 = clearUnlockedButton.getX() + (clearUnlockedButton.getWidth() - w) / 2;
			y0 = clearUnlockedButton.getY() - h - 6;
		}

		int minX = windowLeft + 8;
		int maxX = windowLeft + windowWidth - 8 - w;
		int minY = windowTop + 8;
		int maxY = windowTop + windowHeight - 8 - h;
		x0 = Mth.clamp(x0, minX, Math.max(minX, maxX));
		y0 = Mth.clamp(y0, minY, Math.max(minY, maxY));

		guiGraphics.fill(x0, y0, x0 + w, y0 + h, 0x80202020);
		guiGraphics.drawString(this.font, Component.literal(statusToastText), x0 + 5, y0 + 3, 0xFFBFC7D0, false);
	}

	private void renderCustomizeTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY, int tooltipMouseX, int tooltipMouseY) {
		if (guiGraphics == null) {
			return;
		}
		for (PartyLinkFaceHover hover : partyLinkFaceHovers) {
			if (hover != null && hover.contains(mouseX, mouseY)) {
				guiGraphics.setTooltipForNextFrame(hover.tooltip(), tooltipMouseX, tooltipMouseY);
				return;
			}
		}
		if (backButton != null && backButton.visible && backButton.isMouseOver(mouseX, mouseY)) {
			String label = (draggingActive && isBackDropTarget(mouseX, mouseY)) ? "Move back" : "Back";
			guiGraphics.setTooltipForNextFrame(Component.literal(label), tooltipMouseX, tooltipMouseY);
			return;
		}
		if (folderToggleButton != null && folderToggleButton.visible && folderToggleButton.isMouseOver(mouseX, mouseY)) {
			String label = folderToggleButton.active
				? (isFolderToggleOpen() ? "Close all" : "Open all")
				: "Search is active";
			guiGraphics.setTooltipForNextFrame(Component.literal(label), tooltipMouseX, tooltipMouseY);
			return;
		}
		if (selected != null && isCurrentEditLocked() && (multiSelectedIds.size() <= 1 || isBulkEditActive())) {
			for (AbstractWidget widget : detailsScrollWidgets) {
				if (widget == null || !widget.visible || widget.active) {
					continue;
				}
				if (widget == createButton || widget == deleteButton) {
					continue;
				}
				if (widget.isMouseOver(mouseX, mouseY)) {
					guiGraphics.setTooltipForNextFrame(lockedEditTooltip(), tooltipMouseX, tooltipMouseY);
					return;
				}
			}
			if (isMouseOverHsvSquare(mouseX, mouseY) || isMouseOverHsvHue(mouseX, mouseY)
				|| isMouseOverOutlineOpacityHeader(mouseX, mouseY) || isMouseOverFillOpacityHeader(mouseX, mouseY)) {
				guiGraphics.setTooltipForNextFrame(lockedEditTooltip(), tooltipMouseX, tooltipMouseY);
				return;
			}
		}
		if (iconButton != null && iconButton.visible && iconButton.isHovered()) {
			guiGraphics.setTooltipForNextFrame(Component.literal("Choose which block icon to render."), tooltipMouseX, tooltipMouseY);
			return;
		}
		if (showDistanceRow != null && showDistanceRow.visible && showDistanceRow.isHovered()) {
			guiGraphics.setTooltipForNextFrame(Component.literal("Show Distance: shows compact distance below labels (e.g. \"1.0K\")."), tooltipMouseX, tooltipMouseY);
			return;
		}
		if (throughWallsRow != null && throughWallsRow.visible && throughWallsRow.isHovered()) {
			guiGraphics.setTooltipForNextFrame(Component.literal("Render Through Walls: when ON, this waypoint renders through walls."), tooltipMouseX, tooltipMouseY);
			return;
		}
		if (labelTypeDropdown != null && labelTypeDropdown.visible && labelTypeDropdown.isHovered()) {
			guiGraphics.setTooltipForNextFrame(Component.literal("Label Type: Initial, Text, or Icon."), tooltipMouseX, tooltipMouseY);
			return;
		}
		for (AbstractWidget widget : detailsScrollWidgets) {
			if (widget == null || !widget.visible) {
				continue;
			}
			if (!widget.isMouseOver(mouseX, mouseY)) {
				continue;
			}
			if (widget instanceof AbstractSliderButton || widget instanceof GlassyRangeSlider) {
				guiGraphics.setTooltipForNextFrame(SLIDER_RIGHT_CLICK_HINT, tooltipMouseX, tooltipMouseY);
				return;
			}
		}
	}

	private static boolean isMouseOverRect(double mouseX, double mouseY, int x, int y, int w, int h) {
		return w > 0 && h > 0 && mouseX >= x && mouseX <= (x + w) && mouseY >= y && mouseY <= (y + h);
	}

	private static final class SpacerWidget extends AbstractWidget {
		private SpacerWidget(int x, int y, int w, int h) {
			super(x, y, w, h, Component.empty());
			this.active = false;
		}

		@Override
		protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		}

		@Override
		protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput narrationElementOutput) {
		}
	}

	private final class SectionHeaderWidget extends AbstractWidget {
		private final String title;

		private SectionHeaderWidget(int x, int y, int w, int h, String title) {
			super(x, y, w, h, Component.empty());
			this.title = title != null ? title : "";
			this.active = false;
		}

		@Override
		protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			WwUiStyle.drawSectionHeader(guiGraphics, getX(), getY(), getWidth(), getHeight(), title);
		}

		@Override
		protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput narrationElementOutput) {
		}
	}

	private final class ToggleRowWidget extends AbstractWidget {
		private final String label;
		private final BooleanSupplier isEnabled;
		private final Runnable onToggle;
		private boolean pressedVisual;
		private boolean animInit;
		private float onVisualRaw;
		private float pressVisualRaw;
		private long lastAnimMs;

		private ToggleRowWidget(int x, int y, int w, int h, String label, BooleanSupplier isEnabled, Runnable onToggle) {
			super(x, y, w, h, Component.empty());
			this.label = label != null ? label : "";
			this.isEnabled = isEnabled != null ? isEnabled : () -> false;
			this.onToggle = onToggle;
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && active && visible && event.button() == 0 && isMouseOver(event.x(), event.y())) {
				pressedVisual = true;
				pressVisualRaw = 1.0f;
				if (onToggle != null) {
					onToggle.run();
				}
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
			if (event != null && event.button() == 0) {
				pressedVisual = false;
			}
			return super.mouseReleased(event);
		}

		@Override
		protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			int x = getX();
			int y = getY();
			int w = getWidth();
			int h = getHeight();

			boolean hovered = isHovered;
			boolean on = isEnabled.getAsBoolean();

			WwUiStyle.drawRowBackground(guiGraphics, x, y, w, h, hovered, pressedVisual, active);

			int segmentW = Math.min(92, Math.max(72, w / 4));
			int segmentH = Math.max(14, h - 10);
			int segmentX = x + w - 8 - segmentW;
			int segmentY = y + ((h - segmentH) / 2) - 3;

			// Avoid drawing a hard divider line next to the segment (it reads as a stray 1px seam).
			long now = System.currentTimeMillis();
			if (!animInit) {
				animInit = true;
				onVisualRaw = on ? 1.0f : 0.0f;
				pressVisualRaw = pressedVisual ? 1.0f : 0.0f;
				lastAnimMs = now;
			} else {
				long elapsedMs = now - lastAnimMs;
				if (elapsedMs < 0L) elapsedMs = 0L;
				lastAnimMs = now;
				float dt = elapsedMs / 1000.0f;
				float target = on ? 1.0f : 0.0f;
				float duration = 0.10f;
				float step = duration <= 0.0f ? 1.0f : (dt / duration);
				step = Mth.clamp(step, 0.0f, 1.0f);
				onVisualRaw = onVisualRaw + (target - onVisualRaw) * step;
				if (pressedVisual) {
					pressVisualRaw = 1.0f;
				} else {
					float pressDuration = 0.035f;
					float pressStep = pressDuration <= 0.0f ? 1.0f : (dt / pressDuration);
					pressStep = Mth.clamp(pressStep, 0.0f, 1.0f);
					pressVisualRaw = pressVisualRaw + (0.0f - pressVisualRaw) * pressStep;
				}
			}
			float onVisual = Mth.clamp(onVisualRaw, 0.0f, 1.0f);
			float onVisualEased = on ? easeOutCubic(onVisual) : easeInCubic(onVisual);
			float pressDepth = easeOutCubic(Mth.clamp(pressVisualRaw, 0.0f, 1.0f));
			WwUiStyle.drawToggleSegmentAnimated(guiGraphics, segmentX, segmentY, segmentW, segmentH, onVisualEased, pressDepth, hovered, active);

			String stateText = on ? "ON" : "OFF";

			Component left = active
				? Component.literal(label + ": ").append(Component.literal(stateText).withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED))
				: Component.literal(label + ": " + stateText).withStyle(ChatFormatting.GRAY);
			int leftX = x + 10;
			int leftY = y + Math.max(0, (h - WaypointListScreen.this.font.lineHeight) / 2) - 1;
			int maxLeftW = Math.max(0, segmentX - leftX - 8);
			if (WaypointListScreen.this.font.width(left) <= maxLeftW) {
				guiGraphics.drawString(WaypointListScreen.this.font, left, leftX, leftY, 0xFFFFFFFF, false);
			} else {
				String s = left.getString();
				String ellipsis = "...";
				if (WaypointListScreen.this.font.width(s) > maxLeftW && maxLeftW > WaypointListScreen.this.font.width(ellipsis)) {
					s = WaypointListScreen.this.font.plainSubstrByWidth(s, maxLeftW - WaypointListScreen.this.font.width(ellipsis)) + ellipsis;
				}
				guiGraphics.drawString(WaypointListScreen.this.font, Component.literal(s), leftX, leftY, 0xFFFFFFFF, false);
			}
		}

		@Override
		protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput narrationElementOutput) {
		}
	}

	private final class IconPickerRowWidget extends AbstractWidget {
		private final Runnable onClick;
		private boolean pressedVisual;

		private IconPickerRowWidget(int x, int y, int w, int h, Component message, Runnable onClick) {
			super(x, y, w, h, message != null ? message : Component.empty());
			this.onClick = onClick;
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && active && visible && event.button() == 0 && isMouseOver(event.x(), event.y())) {
				pressedVisual = true;
				if (onClick != null) {
					onClick.run();
				}
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
			if (event != null && event.button() == 0) {
				pressedVisual = false;
			}
			return super.mouseReleased(event);
		}

		@Override
		protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			int x = getX();
			int y = getY();
			int w = getWidth();
			int h = getHeight();

			WwUiStyle.drawRowBackground(guiGraphics, x, y, w, h, isHovered, pressedVisual, active);

			// Right caret segment.
			int segW = 26;
			int segX = x + w - segW;
			guiGraphics.fill(segX, y, x + w, y + h, 0x18000000);
			guiGraphics.fill(segX + 1, y + 1, x + w - 1, y + 2, 0x18FFFFFF);
			WwUiStyle.drawDropdownCaret(guiGraphics, segX, y, segW, h, active);

			// Icon + text.
			int iconX = x + 10;
			int iconY = y + (h - 16) / 2;
			try {
				WaypointIcons.renderIcon(guiGraphics, getCurrentEditIconId(), iconX, iconY);
			} catch (Exception ignored) {
			}

			int textX = iconX + 18 + 6;
			int textW = Math.max(0, segX - 8 - textX);
			Component msg = getMessage();
			String raw = msg != null ? msg.getString() : "";
			String trimmed = ellipsizeToWidth(raw, textW);
			int color = active ? GlassyTheme.TEXT : GlassyTheme.TEXT_SUBTLE;
			int textY = y + Math.max(0, (h - WaypointListScreen.this.font.lineHeight) / 2) - 1;
			guiGraphics.drawString(WaypointListScreen.this.font, Component.literal(trimmed), textX, textY, color, false);
		}

		@Override
		protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput narrationElementOutput) {
		}
	}

	private void renderDetailsScrollbar(GuiGraphics guiGraphics) {
		if (detailsScrollWidgets.isEmpty() || detailsScrollWidth <= 0) {
			return;
		}
		int viewportH = detailsScrollBottom - detailsScrollTop;
		if (viewportH <= 0 || detailsScrollContentHeight <= viewportH) {
			return;
		}

		int trackX = detailsScrollLeft + detailsScrollWidth + 2;
		int trackTop = detailsScrollTop;
		int trackBottom = detailsScrollBottom;
		int trackH = trackBottom - trackTop;
		int thumbH = Math.max(18, (int) Math.round((double) viewportH / (double) detailsScrollContentHeight * trackH));
		double maxScroll = Math.max(1.0, detailsScrollContentHeight - viewportH);
		int thumbY = trackTop + (int) Math.round((detailsScroll / maxScroll) * (trackH - thumbH));

		guiGraphics.fill(trackX, trackTop, trackX + 2, trackBottom, 0x3FFFFFFF);
		guiGraphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xB0FFFFFF);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return true;
	}

	private void renderModeHeaderBar(GuiGraphics guiGraphics, boolean createMode, String helperText) {
		String title = createMode ? "Create waypoint" : currentEditHeaderTitle();
		// Use wWaypoints' existing blue accent for create mode; keep edit mode calmer and not warning-like.
		int titleColor = createMode ? GlassyTheme.ACCENT : 0xFFC98A3D;
		int subtitleColor = GlassyTheme.TEXT_SUBTLE;
		int separatorColor = 0x35FFFFFF;
		float titleScale = 1.08f;

		int x = detailsLeft;
		int y = modeHintY;
		int padX = 10;
		int titleX = x + padX;
		int titleY = y + 3;

		Component titleComponent = Component.literal(title).withStyle(net.minecraft.network.chat.Style.EMPTY.withBold(true));
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().translate(titleX, titleY);
		guiGraphics.pose().scale(titleScale, titleScale);
		guiGraphics.drawString(this.font, titleComponent, 0, 0, titleColor, false);
		guiGraphics.pose().popMatrix();

		int scaledTitleH = Math.round(this.font.lineHeight * titleScale);
		int subtitleY = titleY + scaledTitleH + 4;
		guiGraphics.drawString(this.font, Component.literal(helperText), titleX, subtitleY, subtitleColor, false);

		// Single consistent separator under the header region (same for both modes).
		int sepY = y + modeHintHeight - 1;
		guiGraphics.fill(x, sepY, x + detailsWidth, sepY + 1, separatorColor);
	}

	private void renderModeHint(GuiGraphics guiGraphics) {
		EditCollection bulkCollection = currentBulkEditCollection();
		if (multiSelectedIds.size() > 1 && bulkCollection == null) {
			return;
		}
		boolean createMode = selected == null && bulkCollection == null;
		String helperText = createMode
			? "Fill details then press Create"
			: (bulkCollection != null ? "Changes apply to all selected items" : "Changes save automatically");
		renderModeHeaderBar(guiGraphics, createMode, helperText);
	}

	private String currentEditHeaderTitle() {
		EditCollection bulkCollection = currentBulkEditCollection();
		if (bulkCollection != null) {
			return "Edit " + bulkCollection.pluralLabel;
		}
		Waypoint waypoint = selected;
		if (waypoint == null) {
			return "Edit waypoint";
		}
		return switch (waypoint.getType()) {
			case CLUMP -> "Edit clump";
			case GROUP -> "Edit group";
			case FOLDER -> "Edit folder";
			case NORMAL, TRAP -> "Edit waypoint";
		};
	}

	private void renderPartyLinkSessionState(GuiGraphics guiGraphics) {
		// Party Link session state now renders inline on the folder row instead of a detached badge.
	}

	private void renderNamePlaceholder(GuiGraphics guiGraphics) {
		if (guiGraphics == null || this.font == null || nameField == null || !nameField.visible) {
			return;
		}
		if (nameField.isFocused()) {
			return;
		}
		String v = nameField.getValue();
		if (v != null && !v.isBlank()) {
			return;
		}
		String placeholder = "Name";
		int innerX = nameField.getX() + (nameField.isBordered() ? 4 : 0);
		int innerW = nameField.getInnerWidth();
		int x = innerX + Math.max(0, (innerW - this.font.width(placeholder)) / 2);
		int y = nameField.isBordered() ? nameField.getY() + (nameField.getHeight() - 8) / 2 : nameField.getY();
		guiGraphics.drawString(this.font, Component.literal(placeholder), x, y, HINT_TEXT_RGB, false);
	}

	private void renderHsvPicker(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		if (multiSelectedIds.size() > 1 && !isBulkEditActive()) {
			outlineOpacityHeaderW = 0;
			outlineOpacityHeaderH = 0;
			fillOpacityHeaderW = 0;
			fillOpacityHeaderH = 0;
			return;
		}
		if (hsvSquareSize <= 0) {
			return;
		}
		int x = hsvSquareX;
		int y = hsvSquareY;
		int size = hsvSquareSize;
		int hueX = hsvHueX;
		int hueY = hsvHueY;
		int hueW = Math.max(10, hsvHueWidth);

		// SV square
		int hueRgb = ColorUtil.hsvToRgb(currentHueDeg, 1.0f, 1.0f) & 0xFFFFFF;
		guiGraphics.fill(x, y, x + size, y + size, 0xFF000000 | hueRgb);

		int strips = Math.min(64, size);
		int stripW = Math.max(1, size / strips);
		for (int i = 0; i < strips; i++) {
			int x0 = x + i * stripW;
			int x1 = (i == strips - 1) ? (x + size) : Math.min(x + size, x0 + stripW);
			float t = strips <= 1 ? 1.0f : (float) i / (float) (strips - 1);
			int a = Mth.clamp(Math.round(255.0f * (1.0f - t)), 0, 255);
			guiGraphics.fill(x0, y, x1, y + size, (a << 24) | 0xFFFFFF);
		}
		guiGraphics.fillGradient(x, y, x + size, y + size, 0x00000000, 0xFF000000);
		guiGraphics.renderOutline(x, y, size, size, 0x80FFFFFF);

		// Hue slider (vertical)
		int[] hueStops = new int[] {
			0xFFFF0000, // red
			0xFFFFFF00, // yellow
			0xFF00FF00, // green
			0xFF00FFFF, // cyan
			0xFF0000FF, // blue
			0xFFFF00FF, // magenta
			0xFFFF0000  // red
		};
		int segH = Math.max(1, size / 6);
		for (int i = 0; i < 6; i++) {
			int y0 = hueY + i * segH;
			int y1 = (i == 5) ? (hueY + size) : Math.min(hueY + size, y0 + segH);
			guiGraphics.fillGradient(hueX, y0, hueX + hueW, y1, hueStops[i], hueStops[i + 1]);
		}
		guiGraphics.renderOutline(hueX, hueY, hueW, size, 0x80FFFFFF);

		EditCollection bulkCollection = currentBulkEditCollection();
		boolean showOpacityControls = bulkCollection != null
			? bulkCollection == EditCollection.WAYPOINTS
			: (selected == null || (selected.getType() != Waypoint.Type.GROUP && selected.getType() != Waypoint.Type.FOLDER));
		if (showOpacityControls) {
			// Opacity sliders (vertical): transparent -> current color, with checkerboard background.
			int pickerGap = 6;
			int opacityGap = 4;
			int opacityY = hueY;
			int opacityW = hueW;
			int opacityH = size;
			int fillOpacityX = hueX + hueW + pickerGap;
			int outlineOpacityX = fillOpacityX + opacityW + opacityGap;

			fillOpacityHeaderX = fillOpacityX;
			fillOpacityHeaderY = opacityY;
			fillOpacityHeaderW = opacityW;
			fillOpacityHeaderH = opacityH;
			outlineOpacityHeaderX = outlineOpacityX;
			outlineOpacityHeaderY = opacityY;
			outlineOpacityHeaderW = opacityW;
			outlineOpacityHeaderH = opacityH;

			int c0 = 0xFF2A2A2A;
			int c1 = 0xFF3A3A3A;
			drawOpacitySlider(guiGraphics, fillOpacityX, opacityY, opacityW, opacityH, c0, c1, currentColorRgb & 0xFFFFFF);
			drawOpacitySlider(guiGraphics, outlineOpacityX, opacityY, opacityW, opacityH, c0, c1, currentColorRgb & 0xFFFFFF);

			// Handles
			drawOpacityHandle(guiGraphics, fillOpacityX, opacityY, opacityW, opacityH, getFillOpacityHeaderPercent());
			drawOpacityHandle(guiGraphics, outlineOpacityX, opacityY, opacityW, opacityH, getOutlineOpacityHeaderPercent());

			if (!blockOpacityControlsEnabled()) {
				int x0 = fillOpacityX;
				int x1 = outlineOpacityX + opacityW;
				guiGraphics.fill(x0, opacityY, x1, opacityY + opacityH, 0x80101010);
				guiGraphics.renderOutline(x0, opacityY, Math.max(0, x1 - x0), opacityH, 0x30FFFFFF);
			}

			if (isMouseOverFillOpacityHeader(mouseX, mouseY)) {
				String msg = blockOpacityControlsEnabled() ? "Fill opacity" : "Fill opacity (locked)";
				guiGraphics.drawString(this.font, Component.literal(msg), fillOpacityX, opacityY - 10, 0xFF8FA0B3, false);
			} else if (isMouseOverOutlineOpacityHeader(mouseX, mouseY)) {
				String msg = blockOpacityControlsEnabled() ? "Outline opacity" : "Outline opacity (locked)";
				guiGraphics.drawString(this.font, Component.literal(msg), outlineOpacityX, opacityY - 10, 0xFF8FA0B3, false);
			}
		} else {
			outlineOpacityHeaderW = 0;
			outlineOpacityHeaderH = 0;
			fillOpacityHeaderW = 0;
			fillOpacityHeaderH = 0;
		}

		// Current selection markers
		int selX = x + Math.round(Mth.clamp(currentSaturation, 0.0f, 1.0f) * (size - 1));
		int selY = y + Math.round(Mth.clamp(1.0f - currentValue, 0.0f, 1.0f) * (size - 1));
		guiGraphics.fill(selX - 3, selY - 3, selX + 4, selY + 4, 0xFFFFFFFF);
		guiGraphics.fill(selX - 2, selY - 2, selX + 3, selY + 3, 0xFF000000);

		float hueNorm = (currentHueDeg % 360.0f) / 360.0f;
		if (hueNorm < 0.0f) hueNorm += 1.0f;
		int markerY = hueY + Math.round(hueNorm * (size - 1));
		guiGraphics.fill(hueX - 2, markerY - 1, hueX + hueW + 2, markerY + 2, 0xFFFFFFFF);

		// Hover hints
		if (isMouseOverHsvSquare(mouseX, mouseY)) {
			guiGraphics.drawString(this.font, Component.literal("Pick S/V"), x, y - 10, 0xFF8FA0B3, false);
		} else if (isMouseOverHsvHue(mouseX, mouseY)) {
			guiGraphics.drawString(this.font, Component.literal("Pick Hue"), hueX, hueY - 10, 0xFF8FA0B3, false);
		}
	}

	private static void drawOpacitySlider(GuiGraphics guiGraphics, int x, int y, int w, int h, int c0, int c1, int rgb) {
		if (guiGraphics == null || w <= 0 || h <= 0) {
			return;
		}
		int cell = 4;
		int cols = (w + cell - 1) / cell;
		int rows = (h + cell - 1) / cell;
		for (int row = 0; row < rows; row++) {
			for (int col = 0; col < cols; col++) {
				int cx0 = x + col * cell;
				int cy0 = y + row * cell;
				int cx1 = Math.min(cx0 + cell, x + w);
				int cy1 = Math.min(cy0 + cell, y + h);
				guiGraphics.fill(cx0, cy0, cx1, cy1, (row + col) % 2 == 0 ? c0 : c1);
			}
		}

		int denom = Math.max(1, h - 1);
		for (int i = 0; i < h; i++) {
			float t = 1.0f - (i / (float) denom);
			int a = Mth.clamp(Math.round(t * 255.0f), 0, 255);
			guiGraphics.fill(x, y + i, x + w, y + i + 1, (a << 24) | rgb);
		}
		guiGraphics.renderOutline(x, y, w, h, 0x80FFFFFF);
	}

	private static void drawOpacityHandle(GuiGraphics guiGraphics, int x, int y, int w, int h, int pct) {
		if (guiGraphics == null || w <= 0 || h <= 0) {
			return;
		}
		int clamped = Mth.clamp(pct, 0, 100);
		float norm = 1.0f - (clamped / 100.0f);
		int handleY = y + Math.round(norm * (h - 1));
		int handleH = 7;
		int handleY0 = Mth.clamp(handleY - handleH / 2, y, y + h - handleH);
		// Keep the handle fully inside the picker gutter so it doesn't appear clipped on the right.
		int pad = 1;
		guiGraphics.fill(x - pad, handleY0, x + w + pad, handleY0 + handleH, 0xFF101010);
		guiGraphics.renderOutline(x - pad, handleY0, w + pad * 2, handleH, 0x90FFFFFF);
	}

	private boolean isMouseOverHsvSquare(double mouseX, double mouseY) {
		return mouseX >= hsvSquareX && mouseX <= hsvSquareX + hsvSquareSize
			&& mouseY >= hsvSquareY && mouseY <= hsvSquareY + hsvSquareSize;
	}

	private boolean isMouseOverHsvHue(double mouseX, double mouseY) {
		return mouseX >= hsvHueX && mouseX <= hsvHueX + hsvHueWidth
			&& mouseY >= hsvHueY && mouseY <= hsvHueY + hsvSquareSize;
	}

	private boolean isMouseOverOutlineOpacityHeader(double mouseX, double mouseY) {
		if (outlineOpacityHeaderW <= 0 || outlineOpacityHeaderH <= 0) {
			return false;
		}
		return mouseX >= outlineOpacityHeaderX && mouseX <= (outlineOpacityHeaderX + outlineOpacityHeaderW)
			&& mouseY >= outlineOpacityHeaderY && mouseY <= (outlineOpacityHeaderY + outlineOpacityHeaderH);
	}

	private boolean isMouseOverFillOpacityHeader(double mouseX, double mouseY) {
		if (fillOpacityHeaderW <= 0 || fillOpacityHeaderH <= 0) {
			return false;
		}
		return mouseX >= fillOpacityHeaderX && mouseX <= (fillOpacityHeaderX + fillOpacityHeaderW)
			&& mouseY >= fillOpacityHeaderY && mouseY <= (fillOpacityHeaderY + fillOpacityHeaderH);
	}

	private void updateFillOpacityFromHeader(double mouseY, boolean forceSave) {
		if (fillOpacityHeaderH <= 0) {
			return;
		}
		double t = 1.0 - ((mouseY - fillOpacityHeaderY) / Math.max(1.0, fillOpacityHeaderH));
		int pct = Mth.clamp((int) Math.round(t * 100.0), 0, 100);
		int global = wWaypointsClient.getConfig().fillOpacityPercent;
		if (isShiftHeld() && Math.abs(pct - global) <= 6) {
			pct = global;
		}
		setFillOpacityHeaderPercent(pct, forceSave);
	}

	private void updateOutlineOpacityFromHeader(double mouseY, boolean forceSave) {
		if (outlineOpacityHeaderH <= 0) {
			return;
		}
		double t = 1.0 - ((mouseY - outlineOpacityHeaderY) / Math.max(1.0, outlineOpacityHeaderH));
		int pct = Mth.clamp((int) Math.round(t * 100.0), 0, 100);
		int global = wWaypointsClient.getConfig().outlineOpacityPercent;
		if (isShiftHeld() && Math.abs(pct - global) <= 6) {
			pct = global;
		}
		setOutlineOpacityHeaderPercent(pct, forceSave);
	}

	private boolean isShiftHeld() {
		if (this.minecraft == null) {
			return false;
		}
		Window window = this.minecraft.getWindow();
		return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT)
			|| InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	private boolean isCtrlHeld() {
		if (this.minecraft == null) {
			return false;
		}
		Window window = this.minecraft.getWindow();
		return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)
			|| InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL);
	}

	private boolean blockOpacityControlsEnabled() {
		Waypoint.DisplayMode dm = getCurrentEditDisplayMode();
		if (!dm.includesBlock()) {
			return false;
		}
		EditCollection bulkCollection = currentBulkEditCollection();
		if (bulkCollection != null) {
			return bulkCollection == EditCollection.WAYPOINTS;
		}
		Waypoint.Type type = selected != null ? selected.getType() : Waypoint.Type.NORMAL;
		return type != Waypoint.Type.GROUP && type != Waypoint.Type.FOLDER;
	}

	private int getFillOpacityHeaderPercent() {
		int global = wWaypointsClient.getConfig().fillOpacityPercent;
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			return anchor.hasFillOpacityPercentOverride() ? anchor.getFillOpacityPercentOverride() : global;
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		return (d != null && d.fillOpacityPercent >= 0) ? d.fillOpacityPercent : global;
	}

	private int getOutlineOpacityHeaderPercent() {
		int global = wWaypointsClient.getConfig().outlineOpacityPercent;
		Waypoint anchor = currentEditAnchor();
		if (anchor != null) {
			return anchor.hasOutlineOpacityPercentOverride() ? anchor.getOutlineOpacityPercentOverride() : global;
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		return (d != null && d.outlineOpacityPercent >= 0) ? d.outlineOpacityPercent : global;
	}

	private void setFillOpacityHeaderPercent(int value, boolean forceSave) {
		int global = wWaypointsClient.getConfig().fillOpacityPercent;
		int pct = Mth.clamp(value, 0, 100);
		long now = System.currentTimeMillis();
		if (isBulkEditActive()) {
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			pushUndoStateForEditIfNeeded("fill-opacity");
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (waypoint == null) {
					continue;
				}
				if (pct == global) {
					waypoint.clearFillOpacityPercentOverride();
				} else {
					waypoint.setFillOpacityPercentOverride(pct);
				}
			}
			if (forceSave || now - lastFillOpacitySaveAtMs > 250L) {
				lastFillOpacitySaveAtMs = now;
				wWaypointsClient.saveWaypoints();
			}
			return;
		}
		if (selected != null) {
			pushUndoStateForEditIfNeeded("fill-opacity");
			if (pct == global) {
				selected.clearFillOpacityPercentOverride();
			} else {
				selected.setFillOpacityPercentOverride(pct);
			}
			if (forceSave || now - lastFillOpacitySaveAtMs > 250L) {
				lastFillOpacitySaveAtMs = now;
				wWaypointsClient.saveWaypoints();
			}
			return;
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		if (d != null) {
			d.fillOpacityPercent = pct == global ? -1 : pct;
		}
	}

	private void setOutlineOpacityHeaderPercent(int value, boolean forceSave) {
		int global = wWaypointsClient.getConfig().outlineOpacityPercent;
		int pct = Mth.clamp(value, 0, 100);
		long now = System.currentTimeMillis();
		if (isBulkEditActive()) {
			if (isCurrentEditLocked()) {
				updateActionButtons();
				return;
			}
			pushUndoStateForEditIfNeeded("outline-opacity");
			for (Waypoint waypoint : currentBulkEditSelection()) {
				if (waypoint == null) {
					continue;
				}
				if (pct == global) {
					waypoint.clearOutlineOpacityPercentOverride();
				} else {
					waypoint.setOutlineOpacityPercentOverride(pct);
				}
			}
			if (forceSave || now - lastOutlineOpacitySaveAtMs > 250L) {
				lastOutlineOpacitySaveAtMs = now;
				wWaypointsClient.saveWaypoints();
			}
			return;
		}
		if (selected != null) {
			pushUndoStateForEditIfNeeded("outline-opacity");
			if (pct == global) {
				selected.clearOutlineOpacityPercentOverride();
			} else {
				selected.setOutlineOpacityPercentOverride(pct);
			}
			if (forceSave || now - lastOutlineOpacitySaveAtMs > 250L) {
				lastOutlineOpacitySaveAtMs = now;
				wWaypointsClient.saveWaypoints();
			}
			return;
		}
		WwConfig.TypeDefaults d = createDraftDefaults();
		if (d != null) {
			d.outlineOpacityPercent = pct == global ? -1 : pct;
		}
	}

	private void updateHsvFromSquare(double mouseX, double mouseY, boolean applyToSelected) {
		float s = (float) ((mouseX - hsvSquareX) / Math.max(1.0, hsvSquareSize));
		float v = 1.0f - (float) ((mouseY - hsvSquareY) / Math.max(1.0, hsvSquareSize));
		setCurrentHsv(currentHueDeg, Mth.clamp(s, 0.0f, 1.0f), Mth.clamp(v, 0.0f, 1.0f), applyToSelected);
	}

	private void updateHueFromSlider(double mouseY, boolean applyToSelected) {
		float t = (float) ((mouseY - hsvHueY) / Math.max(1.0, hsvSquareSize));
		float hue = Mth.clamp(t, 0.0f, 1.0f) * 360.0f;
		setCurrentHsv(hue, currentSaturation, currentValue, applyToSelected);
	}

	private int scaleAlpha(int argb, float scale) {
		int a = (argb >>> 24) & 0xFF;
		int scaled = Math.max(0, Math.min(255, Math.round(a * scale)));
		return (scaled << 24) | (argb & 0xFFFFFF);
	}

	private void renderList(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		partyLinkFaceHovers.clear();
		partyLinkInviteButtonVisible = false;
		partyLinkInviteButtonActive = false;
		partyLinkInviteButtonX = -1;
		partyLinkInviteButtonY = -1;
		partyLinkInviteButtonSize = 0;
		int clipLeft = listLeft;
		int clipTop = listTop;
		int clipRight = listLeft + listWidth;
		int clipBottom = listTop + listHeight;
		guiGraphics.enableScissor(sc(clipLeft), sc(clipTop), scCeil(clipRight), scCeil(clipBottom));
		try {
			ensureLayoutCache();
			int contentHeight = (int) Math.round(layoutContentHeight);
			double clamped = clampListScroll(listScroll, contentHeight);
			if (clamped != listScroll) {
				listScroll = clamped;
				ensureLayoutCache();
			}

			boolean multiDragging = draggingActive
				&& draggingEntry != null
				&& draggingEntry.waypoint != null
				&& dragSelectionIds.size() > 1;

			ResolvedDropTarget resolved = draggingActive ? computeDropTarget(mouseX, mouseY, multiDragging) : null;
			currentDropTarget = draggingActive ? resolved : null;
			DropTarget dropTarget = resolved != null ? resolved.target : null;
			ListEntry hoveredContainer = resolved != null ? resolved.containerEntry : null;
			boolean sortAllowsPrecision = isCustomSortOrder();
			boolean reorderAllowedBySort = sortAllowsPrecision || (dragSelectionHasFolder && isRootScope());
			boolean sortedMode = !sortAllowsPrecision;
			boolean greenActive = resolved != null && resolved.greenActive;
			DropMode dropMode = greenActive ? DropMode.MOVE_INTO : (resolved != null ? resolved.mode : DropMode.NONE);
			ListEntry dropTargetEntry = dropTarget != null ? dropTarget.entry : null;
			ListEntry blockTargetEntry = hoveredContainer != null ? hoveredContainer : dropTargetEntry;
			boolean targetIsContainer = blockTargetEntry != null && (blockTargetEntry.folderHeader || blockTargetEntry.groupHeader);
			boolean showInvalid = dropMode == DropMode.INVALID;
			boolean showDropInto = greenActive;
			boolean showDropIntoIntentOnly = showDropInto && sortedMode;
			boolean blockInvalid = showInvalid && targetIsContainer;
			boolean blockMoveInto = !blockInvalid && showDropInto && targetIsContainer;
			boolean blockHighlightActive = blockInvalid || blockMoveInto;
			boolean showPreciseInvalid = sortAllowsPrecision && showInvalid && targetIsContainer && !blockHighlightActive;
			boolean showPreciseMoveInto = sortAllowsPrecision && showDropInto && targetIsContainer && !blockHighlightActive;
			boolean showMoveIntoLine = sortAllowsPrecision && showDropInto && dropTargetEntry != null && !blockInvalid;
			boolean showInsertionLine = (
				dropMode == DropMode.REORDER
					&& dropTargetEntry != null
					&& reorderAllowedBySort
					&& !blockInvalid
					&& (!blockHighlightActive || sortAllowsPrecision)
				) || showMoveIntoLine;
			long nowMs = System.currentTimeMillis();
			if (blockHighlightActive && layoutRowTops != null && blockTargetEntry != null) {
				int targetIndex = listEntries.indexOf(blockTargetEntry);
				if (targetIndex >= 0 && targetIndex < listEntries.size()) {
					int baseIndent = blockTargetEntry.indent;
					int endIndex = targetIndex;
					for (int i = targetIndex + 1; i < listEntries.size(); i++) {
						ListEntry entry = listEntries.get(i);
						if (entry == null || entry.indent <= baseIndent) {
							break;
						}
						endIndex = i;
					}
					double top = layoutRowTops[targetIndex];
					double bottom = layoutRowTops[endIndex] + listRowHeight;
					int y0 = (int) Math.max(top, listTop);
					int y1 = (int) Math.min(bottom, listTop + listHeight);
					if (y1 > y0) {
						int baseColor = blockInvalid ? 0x663B0E0E : 0x663A4C3C;
						guiGraphics.fill(listLeft + 1, y0, listLeft + listWidth - 1, y1, baseColor);
						double headerBottom = top + listRowHeight;
						int hy0 = (int) Math.max(top, listTop);
						int hy1 = (int) Math.min(headerBottom, listTop + listHeight);
						if (hy1 > hy0) {
							int baseAlpha = (baseColor >>> 24) & 0xFF;
							int headerAlpha = Math.min(0xFF, baseAlpha + 0x22);
							int headerColor = (headerAlpha << 24) | (baseColor & 0xFFFFFF);
							guiGraphics.fill(listLeft + 1, hy0, listLeft + listWidth - 1, hy1, headerColor);
						}
					}
				}
			}
			if (DEBUG_FOLDER_TOP_DROP && draggingActive && dragSelectionHasFolder && isRootScope() && layoutRowTops != null) {
				List<Integer> folderIndices = folderIndicesInList();
				if (!folderIndices.isEmpty()) {
					int firstIdx = folderIndices.getFirst();
					double top = layoutRowTops[firstIdx];
					int zone = folderTopDropZonePx();
					int y0 = (int) Math.max(listTop, top - zone);
					int y1 = (int) Math.min(listTop + listHeight, top + zone);
					if (y1 > y0) {
						guiGraphics.fill(listLeft + 1, y0, listLeft + listWidth - 1, y1, 0x2222FF22);
						if (mouseY <= top + zone) {
							guiGraphics.drawString(this.font, Component.literal("TOP DROP ACTIVE"), listLeft + 6, y0 + 2, 0xFFBFFFBF, false);
						}
					}
				}
			}
			if (DEBUG_DROP_TARGET && draggingActive && resolved != null) {
				String label = resolved.greenActive ? "DROP MODE: INTO" : "DROP MODE: REORDER";
				guiGraphics.drawString(this.font, Component.literal(label), mouseX + 12, mouseY + 12, 0xFFB7E8FF, false);
			}

			if (layoutRowTops != null) {
				for (int i = 0; i < listEntries.size(); i++) {
					ListEntry entry = listEntries.get(i);
					if (entry == null) {
						continue;
					}
					double baseY = layoutRowTops[i];
					if (baseY + listRowHeight < listTop || baseY > listTop + listHeight) {
						continue;
					}

					float entryAnim = layoutRowReveal != null && i < layoutRowReveal.length ? layoutRowReveal[i] : 1.0f;
					if (!entry.folderHeader && !entry.groupHeader && entryAnim <= 0.0f) {
						continue;
					}
					int animOffset = (int) Math.round((1.0f - entryAnim) * 6.0f);
					int drawY = (int) Math.round(baseY - animOffset);
					boolean hovered = !blockHighlightActive
						&& isMouseOverList(mouseX, mouseY)
						&& mouseY >= drawY && mouseY <= drawY + listRowHeight;
					boolean isSelected = (selected != null && selected.getId().equals(entry.waypoint.getId()))
						|| (passiveSelectedId != null && passiveSelectedId.equals(entry.waypoint.getId()));
					boolean isMulti = multiSelectedIds.contains(entry.waypoint.getId());
					boolean isDragging = draggingActive && draggingEntry != null && (multiDragging
						? multiSelectedIds.contains(entry.waypoint.getId())
						: draggingEntry.waypoint.getId().equals(entry.waypoint.getId()));
					boolean isDropTarget = dropTargetEntry != null && dropTargetEntry.waypoint.getId().equals(entry.waypoint.getId());
					boolean showInvalidRow = showInvalid && !blockHighlightActive;
					boolean showDropIntoRow = showDropInto && !blockHighlightActive;
					boolean inMarquee = marqueeDragging && rowIntersectsMarquee(drawY);

					boolean dropSuccess = (nowMs - lastDropSuccessAtMs) < 260L && lastDropSuccessIds.contains(entry.waypoint.getId());
					boolean dropRejected = (nowMs - lastDropRejectedAtMs) < 280L && lastDropRejectedIds.contains(entry.waypoint.getId());
					int rowOffsetX = 0;
					if (dropRejected) {
						double t = (nowMs - lastDropRejectedAtMs) / 280.0;
						double amp = Math.max(0.0, 4.0 * (1.0 - t));
						rowOffsetX = (int) Math.round(Math.sin(t * Math.PI * 6.0) * amp);
					}

					int rowLeft = listLeft + rowOffsetX;
					int rowRight = rowLeft + listWidth;

					double clipRowTop = layoutRowClipTops != null && i < layoutRowClipTops.length ? layoutRowClipTops[i] : clipTop;
					double clipRowBottom = layoutRowClipBottoms != null && i < layoutRowClipBottoms.length ? layoutRowClipBottoms[i] : clipBottom;
					if (clipRowBottom <= clipRowTop) {
						continue;
					}
					int rowClipTop = (int) Math.max(clipRowTop, clipTop);
					int rowClipBottom = (int) Math.min(clipRowBottom, clipBottom);
					boolean clippedRow = rowClipTop > clipTop || rowClipBottom < clipBottom;
					if (clippedRow) {
						guiGraphics.enableScissor(sc(clipLeft), sc(rowClipTop), scCeil(clipRight), scCeil(rowClipBottom));
					}

					if (isDragging) {
						int placeholderBg = scaleAlpha(0x0C000000, entryAnim);
						guiGraphics.fill(rowLeft + 4, drawY + 2, rowRight - 4, drawY + listRowHeight - 2, placeholderBg);
						if (clippedRow) {
							guiGraphics.disableScissor();
						}
						continue;
					}

					Long deleteStart = pendingDeleteCommitAtMs > 0L && entry.waypoint != null ? deleteAnimStartAtMs.get(entry.waypoint.getId()) : null;
					boolean deleting = deleteStart != null;
					float deleteEase = 0.0f;
					float deleteScale = 1.0f;
					int deleteOverlay = 0;
					if (deleting) {
						float t = (nowMs - deleteStart) / 160.0f;
						t = Mth.clamp(t, 0.0f, 1.0f);
						deleteEase = easeInCubic(t);
						deleteScale = 1.0f - (0.08f * deleteEase);
						int overlayAlpha = Math.max(0, Math.min(255, Math.round(210.0f * deleteEase)));
						deleteOverlay = (overlayAlpha << 24) | 0x101010;
						float cx = rowLeft + (listWidth / 2.0f);
						float cy = drawY + (listRowHeight / 2.0f);
						guiGraphics.pose().pushMatrix();
						guiGraphics.pose().translate(cx, cy);
						guiGraphics.pose().scale(deleteScale, deleteScale);
						guiGraphics.pose().translate(-cx, -cy);
					}

					int bg = 0;
					if (showPreciseInvalid && isDropTarget) {
						bg = 0x1F3B0E0E;
					} else if (showPreciseMoveInto && isDropTarget) {
						bg = 0x1C2A3D33;
					} else if (showInvalidRow && isDropTarget) {
						bg = 0x663B0E0E;
					} else if (showDropIntoRow && isDropTarget) {
						bg = showDropIntoIntentOnly ? 0x1F2C3C31 : 0x263A4C3C;
					} else if (isSelected) {
						bg = 0x50335468;
					} else if (inMarquee) {
						bg = 0x3530627A;
			} else if (hovered) {
				bg = 0x2A2A2A2A;
			} else if (isMulti) {
				bg = 0x3330577A;
			}
			if (bg != 0) {
				guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + listRowHeight, scaleAlpha(bg, entryAnim));
			}
			if (dropSuccess) {
				double t = (nowMs - lastDropSuccessAtMs) / 260.0;
				int alpha = (int) Math.round(70 * Math.max(0.0, 1.0 - t));
				int glow = (alpha << 24) | 0x4C9AFF;
				guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + listRowHeight, scaleAlpha(glow, entryAnim));
			}
			boolean dimConvertHighlight = lastDimConvertHighlightId != null
				&& lastDimConvertHighlightId.equals(entry.waypoint.getId())
				&& (nowMs - lastDimConvertHighlightAtMs) < 2000L;
			if (dimConvertHighlight) {
				double t = (nowMs - lastDimConvertHighlightAtMs) / 2000.0;
				int alpha = (int) Math.round(80 * Math.max(0.0, 1.0 - t));
				int glow = (alpha << 24) | 0xB8FF6A;
				guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + listRowHeight, scaleAlpha(glow, entryAnim));
			}
			if (dropRejected) {
				int border = scaleAlpha(0xB0333333, entryAnim);
				guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + 1, border);
				guiGraphics.fill(rowLeft + 1, drawY + listRowHeight - 1, rowRight - 1, drawY + listRowHeight, border);
			}
					if (showPreciseInvalid && isDropTarget) {
						int border = scaleAlpha(0x805A2A2A, entryAnim);
						guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + 1, border);
						guiGraphics.fill(rowLeft + 1, drawY + listRowHeight - 1, rowRight - 1, drawY + listRowHeight, border);
					} else if (showPreciseMoveInto && isDropTarget) {
						int border = scaleAlpha(0x706FB0A0, entryAnim);
						guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + 1, border);
						guiGraphics.fill(rowLeft + 1, drawY + listRowHeight - 1, rowRight - 1, drawY + listRowHeight, border);
					} else if (showDropIntoRow && isDropTarget && !showDropIntoIntentOnly) {
						int border = scaleAlpha(0x6A7FB0A0, entryAnim);
						guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + 1, border);
						guiGraphics.fill(rowLeft + 1, drawY + listRowHeight - 1, rowRight - 1, drawY + listRowHeight, border);
					}

			int indentPixels = entry.indent * 14;

			int stripeColor = 0xFF000000 | (entry.waypoint.getColor() & 0xFFFFFF);
			if (isMulti && !isSelected) {
				stripeColor = 0xFF4C9AFF;
			}
			int stripeX0 = rowLeft + 2 + indentPixels;
			guiGraphics.fill(stripeX0, drawY + 4, stripeX0 + 2, drawY + listRowHeight - 4, scaleAlpha(stripeColor, entryAnim));
			if (isMulti) {
				int borderColor = scaleAlpha(0xFF4C9AFF, entryAnim);
				guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + 1, borderColor);
				guiGraphics.fill(rowLeft + 1, drawY + listRowHeight - 1, rowRight - 1, drawY + listRowHeight, borderColor);
				guiGraphics.fill(rowLeft + 1, drawY, rowLeft + 3, drawY + listRowHeight, borderColor);
				guiGraphics.fill(rowRight - 3, drawY, rowRight - 1, drawY + listRowHeight, borderColor);
			}

			int textX = rowLeft + listInnerPadding + indentPixels;

			boolean filterActive = searchBox != null && !searchBox.getValue().isBlank();
				if (entry.folderHeader) {
					String folderId = entry.waypoint != null ? entry.waypoint.getId() : null;
					boolean folded = (folderId != null && !filterActive && (foldedFolderIds.contains(folderId) || closingFolderIds.contains(folderId)))
						|| isHiddenInList(entry.waypoint);
					Identifier icon = folderIconTexture(folderId, folded);
					int tintArgb = 0xFF000000 | (entry.waypoint.getColor() & 0xFFFFFF);
					if (showDropIntoRow && isDropTarget) {
						tintArgb = brightenColor(tintArgb, 0.35f);
					}
					tintArgb = scaleAlpha(tintArgb, entryAnim);
				int iconW = Math.max(1, FOLDER_FOLD_BUTTON_W);
				int iconH = Math.max(1, FOLDER_FOLD_BUTTON_W);
				int iconX = textX;
				int iconY = drawY + (listRowHeight - iconH) / 2;
				blitTintedScaledFolderIcon(guiGraphics, icon, iconX, iconY, iconW, iconH, tintArgb);
				textX += FOLDER_FOLD_BUTTON_W + FOLDER_ICON_TEXT_GAP;
				} else if (entry.groupHeader) {
					String groupId = entry.waypoint != null ? entry.waypoint.getId() : null;
					boolean folded = (groupId != null && !filterActive && (foldedGroupIds.contains(groupId) || closingGroupIds.contains(groupId)))
						|| isHiddenInList(entry.waypoint);
					String glyph = folded ? ">" : "v";
					int glyphColor = showDropIntoRow && isDropTarget ? 0xFFEAF6FF : 0xFFB8B8B8;
					guiGraphics.drawString(this.font, Component.literal(glyph), textX, drawY + 7, scaleAlpha(glyphColor, entryAnim), false);
					textX += GROUP_FOLD_BUTTON_W;
				}

			Waypoint.LabelType lt = entry.waypoint.getLabelType();
			if (lt == Waypoint.LabelType.NONE) {
				lt = Waypoint.LabelType.INITIAL;
			}
			if (entry.waypoint.getType() != Waypoint.Type.FOLDER && lt == Waypoint.LabelType.INITIAL) {
				WwConfig cfg = wWaypointsClient.getConfig();
				String letter = entry.waypoint.getFirstLetterOrW();
				if (cfg != null && cfg.initialAlwaysCapitalize && letter != null && !letter.isEmpty()) {
					letter = letter.toUpperCase(Locale.ROOT);
				}
				if (letter == null) {
					letter = "";
				}
				int boxSize = 14;
				int boxX = textX;
				int boxY = drawY + Math.max(0, (listRowHeight - boxSize) / 2);
				guiGraphics.fill(boxX, boxY, boxX + boxSize, boxY + boxSize, scaleAlpha(0x20101010, entryAnim));
				int outlineColor = scaleAlpha(0xFF000000 | (entry.waypoint.getColor() & 0xFFFFFF), entryAnim);
				guiGraphics.renderOutline(boxX, boxY, boxSize, boxSize, outlineColor);
				int ly = boxY + Math.max(0, (boxSize - this.font.lineHeight) / 2) + 1;
				guiGraphics.drawCenteredString(this.font, Component.literal(letter), boxX + (boxSize / 2), ly, scaleAlpha(0xFFFFFFFF, entryAnim));
				textX += 18;
			}

			if (entry.waypoint.getType() != Waypoint.Type.FOLDER && entry.waypoint.getLabelType() == Waypoint.LabelType.ICON && entry.waypoint.getIconLabelMode() == Waypoint.IconLabelMode.BLOCK) {
				int iconFadeMaskRgb = bg != 0 ? bg : 0x14101010;
				renderAnimatedRowIcon(guiGraphics, entry.waypoint.getIconId(), textX, drawY + 3, entryAnim, clippedRow, iconFadeMaskRgb);
				textX += 18;
			}

			String label = formatEntryLabel(entry);
			boolean partyLinkFolderEntry = isPartyLinkFolderEntry(entry);
			PartyLinkSync partySync = wWaypointsClient.getPartyLinkSync();
			String sessionTag = "";
			int sessionTagColor = 0xFF7EDC98;
			String sendingTag = "";
			int sendingTagColor = 0xFF8FCBFF;
			float sendingTagAlpha = 1.0f;
			List<PartyLinkSync.SessionMemberBadge> sessionMembers = List.of();
			boolean showInviteButton = false;
			boolean inviteButtonActive = false;
			long inviteCooldownRemainingMs = 0L;
			if (partyLinkFolderEntry) {
				if (partySync != null && partySync.isSessionActive()) {
					String statusLabel = partySync.getSessionStatusLabel();
					if (statusLabel != null && !statusLabel.isBlank() && !"Connected".equalsIgnoreCase(statusLabel.trim())) {
						String countdownTag = "Sending".equalsIgnoreCase(statusLabel.trim())
							? partySync.getSessionStatusCountdownTag()
							: "";
						sessionTag = countdownTag != null && !countdownTag.isBlank()
							? countdownTag
							: ("[" + statusLabel + "]");
						sessionTagColor = partySync.getSessionStatusColor();
					}
					sessionMembers = partySync.getSessionMemberBadges(3);
					showInviteButton = partySync.shouldShowInviteButton();
					inviteCooldownRemainingMs = partySync.getInviteCooldownRemainingMs();
					inviteButtonActive = showInviteButton && inviteCooldownRemainingMs <= 0L;
				}
			} else if (partySync != null) {
				PartyLinkSync.WaypointSendVisual sendVisual = partySync.getWaypointSendVisual(entry.waypoint);
				if (sendVisual != null) {
					sendingTag = sendVisual.label();
					sendingTagColor = sendVisual.color();
					sendingTagAlpha = sendVisual.alpha();
				}
			}

			int memberAreaWidth = partyLinkMemberAreaWidth(sessionMembers);
			int inviteAreaWidth = partyLinkInviteAreaWidth(showInviteButton);
			int contentRightX = rowRight - 8;
			int inviteAreaStartX = showInviteButton ? (contentRightX - inviteAreaWidth) : contentRightX;
			int memberAreaStartX = showInviteButton ? (inviteAreaStartX - memberAreaWidth) : (contentRightX - memberAreaWidth);
			int markerX = rowRight - (PARTY_MARKER_ICON_SIZE + 8);
			int markerY = drawY + Math.max(0, (listRowHeight - PARTY_MARKER_ICON_SIZE) / 2);
			boolean showEditorMarker = !partyLinkFolderEntry && shouldShowPartyEditorMarker(entry.waypoint);
			boolean locked = entry.waypoint.isLocked();
			boolean showLock = !partyLinkFolderEntry && locked && !showEditorMarker;

			int labelRightLimit = rowRight - 6;
			if (memberAreaWidth > 0 || showInviteButton) {
				labelRightLimit = inviteAreaStartX - 8;
			}
			if (showEditorMarker || showLock) {
				labelRightLimit = Math.min(labelRightLimit, markerX - 6);
			}

			int tagWidth = sessionTag.isEmpty() ? 0 : this.font.width(" " + sessionTag);
			int sendingTagWidth = sendingTag.isEmpty() ? 0 : this.font.width(" " + sendingTag);
			label = ellipsizeToWidth(label, Math.max(0, labelRightLimit - textX - tagWidth - sendingTagWidth));

			boolean hidden = isHiddenInList(entry.waypoint);
			int textColor = hidden ? 0xFF8FA0B3 : 0xFFE6E6E6;
			int labelY = drawY + 7;
			guiGraphics.drawString(this.font, Component.literal(label), textX, labelY, scaleAlpha(textColor, entryAnim), false);
			int suffixX = textX + this.font.width(label);
			if (!sessionTag.isEmpty()) {
				guiGraphics.drawString(this.font, Component.literal(" " + sessionTag), suffixX, labelY, scaleAlpha(sessionTagColor, entryAnim), false);
				suffixX += this.font.width(" " + sessionTag);
			}
			if (!sendingTag.isEmpty()) {
				guiGraphics.drawString(
					this.font,
					Component.literal(" " + sendingTag),
					suffixX,
					labelY,
					scaleAlpha(sendingTagColor, entryAnim * sendingTagAlpha),
					false
				);
				suffixX += this.font.width(" " + sendingTag);
			}
			if (partyLinkFolderEntry && showInviteButton) {
				int buttonSize = PARTY_LINK_INVITE_BUTTON_SIZE;
				int buttonX = inviteAreaStartX + PARTY_LINK_INVITE_BUTTON_GAP;
				int buttonY = drawY + Math.max(0, (listRowHeight - buttonSize) / 2);
				int plusColor = inviteButtonActive ? 0xFFFFFFFF : 0xFF8E97A1;
				guiGraphics.pose().pushMatrix();
				float plusScale = 1.6F;
				float centerX = buttonX + (buttonSize / 2.0F);
				float centerY = buttonY + (buttonSize / 2.0F);
				guiGraphics.pose().translate(centerX, centerY);
				guiGraphics.pose().scale(plusScale, plusScale);
				int plusDrawX = -Math.max(1, this.font.width("+") / 2);
				int plusDrawY = -Math.max(1, this.font.lineHeight / 2) + 1;
				guiGraphics.drawString(this.font, Component.literal("+"), plusDrawX, plusDrawY, scaleAlpha(plusColor, entryAnim), false);
				guiGraphics.pose().popMatrix();
				partyLinkInviteButtonVisible = true;
				partyLinkInviteButtonActive = inviteButtonActive;
				partyLinkInviteButtonX = buttonX;
				partyLinkInviteButtonY = buttonY;
				partyLinkInviteButtonSize = buttonSize;
				String inviteTooltip = inviteButtonActive
					? "Invite party members"
					: ("Invite cooldown (" + Math.max(1L, (long) Math.ceil(inviteCooldownRemainingMs / 1000.0)) + "s)");
				partyLinkFaceHovers.add(new PartyLinkFaceHover(buttonX, buttonY, buttonSize, buttonSize, Component.literal(inviteTooltip)));
			}
			if (hidden && label != null && !label.isEmpty()) {
				int labelW = this.font.width(label);
				int strikeY = labelY + Math.max(1, this.font.lineHeight / 2);
				int strikeX0 = textX;
				int strikeX1 = Math.min(labelRightLimit, textX + labelW);
				if (strikeX1 > strikeX0) {
					guiGraphics.fill(strikeX0, strikeY, strikeX1, strikeY + 1, scaleAlpha(0xFF5A6068, entryAnim));
				}
			}
					if (showDropIntoRow && isDropTarget && !showDropIntoIntentOnly) {
						String arrow = ">";
						int arrowX = rowRight - 10;
						if (memberAreaWidth > 0 && arrowX > memberAreaStartX - 10) {
							arrowX = memberAreaStartX - 10;
						}
						if ((showEditorMarker || showLock) && arrowX > markerX - 10) {
							arrowX = markerX - 10;
						}
						guiGraphics.drawString(this.font, Component.literal(arrow), arrowX, drawY + 7, scaleAlpha(0xFFB9E6C8, entryAnim), false);
					}
					boolean drewEditorMarker = false;
					if (showEditorMarker) {
						drewEditorMarker = renderPartyEditorMarker(guiGraphics, entry.waypoint, markerX, markerY, PARTY_MARKER_ICON_SIZE, entryAnim);
						if (drewEditorMarker) {
							partyLinkFaceHovers.add(new PartyLinkFaceHover(
								markerX,
								markerY,
								PARTY_MARKER_ICON_SIZE,
								PARTY_MARKER_ICON_SIZE,
								buildPartyEditorMarkerTooltip(entry.waypoint)
							));
						}
					}
					if (!drewEditorMarker && showLock) {
						renderLockIcon(guiGraphics, markerX, markerY, PARTY_MARKER_ICON_SIZE, PARTY_MARKER_ICON_SIZE, entry.waypoint.getColor(), entryAnim);
					}
					if (partyLinkFolderEntry && !sessionMembers.isEmpty()) {
						renderPartyLinkMemberBadges(guiGraphics, sessionMembers, memberAreaStartX + memberAreaWidth, drawY + (listRowHeight / 2), entryAnim);
					}
					if (deleting) {
						// Fade-out by covering with the list background color (keeps changes localized and avoids touching all draw calls).
						if (deleteOverlay != 0) {
							guiGraphics.fill(rowLeft + 1, drawY, rowRight - 1, drawY + listRowHeight, deleteOverlay);
						}
						guiGraphics.pose().popMatrix();
					}
					if (clippedRow) {
						guiGraphics.disableScissor();
					}
				}

				if (showInsertionLine && dropTarget != null && resolved != null) {
					int lineY = dropTarget.dropAfter ? (resolved.rowY + listRowHeight) : resolved.rowY;
					if (showMoveIntoLine && dropTarget.entry != null && (dropTarget.entry.folderHeader || dropTarget.entry.groupHeader) && layoutRowTops != null) {
						int targetIndex = listEntries.indexOf(dropTarget.entry);
						if (targetIndex >= 0 && targetIndex < listEntries.size()) {
							int baseIndent = dropTarget.entry.indent;
							int endIndex = targetIndex;
							for (int i = targetIndex + 1; i < listEntries.size(); i++) {
								ListEntry entry = listEntries.get(i);
								if (entry == null || entry.indent <= baseIndent) {
									break;
								}
								endIndex = i;
							}
							lineY = (int) Math.round(layoutRowTops[endIndex] + listRowHeight);
						}
					}
					int lineX0 = listLeft + 6;
					int lineX1 = listLeft + listWidth - 6;
					guiGraphics.fill(lineX0, lineY, lineX1, lineY + 1, 0xFF8AD7FF);
					guiGraphics.fill(lineX0, lineY - 1, lineX1, lineY, 0x804C9AFF);
				}

				if (marqueeDragging) {
					renderMarquee(guiGraphics);
				}

				if (draggingActive && draggingEntry != null) {
					renderDragPreview(guiGraphics, mouseX, mouseY, draggingEntry, multiDragging, showInvalid);
				}
			}

			if (listEntries.isEmpty()) {
				guiGraphics.drawString(this.font, Component.literal("No waypoints yet"), listLeft + 8, listTop + 6, 0xFFAAAAAA, false);
			}
		} finally {
			guiGraphics.disableScissor();
		}
		renderListScrollbar(guiGraphics);
	}

	private void renderAnimatedRowIcon(GuiGraphics guiGraphics, String iconId, int x, int y, float entryAnim, boolean clippedRow, int fadeMaskRgb) {
		if (guiGraphics == null) {
			return;
		}
		float t = Mth.clamp(entryAnim, 0.0f, 1.0f);
		if (t <= 0.0f) {
			return;
		}
		// Item icons are rendered through a different pipeline and can visually pop during row reveal.
		// Keep the icon tied to the row animation by easing scale and masking until it is nearly fully revealed.
		float eased = easeOutCubic(t);
		float scale = 0.88f + (0.12f * eased);
		guiGraphics.pose().pushMatrix();
		float cx = x + 8.0f;
		float cy = y + 8.0f;
		guiGraphics.pose().translate(cx, cy);
		guiGraphics.pose().scale(scale, scale);
		guiGraphics.pose().translate(-cx, -cy);
		int iconArgb = scaleAlpha(0xFFFFFFFF, t);
		try {
			WaypointIcons.renderIcon(guiGraphics, iconId, x, y, 16, iconArgb);
		} catch (Exception ignored) {
		}
		guiGraphics.pose().popMatrix();
		int maskAlpha = Math.max(0, Math.min(255, Math.round((1.0f - t) * 160.0f)));
		if (maskAlpha > 0) {
			guiGraphics.fill(x, y, x + 16, y + 16, (maskAlpha << 24) | (fadeMaskRgb & 0x00FFFFFF));
		}
	}

	private void renderDragPreview(GuiGraphics guiGraphics, double mouseX, double mouseY, ListEntry entry, boolean multiDragging, boolean showInvalid) {
		if (guiGraphics == null || entry == null || entry.waypoint == null) {
			return;
		}
		if (multiDragging) {
			int count = dragSelectionIds.isEmpty() ? multiSelectedIds.size() : dragSelectionIds.size();
			String badge = "x" + count;
			int badgeSize = Math.max(18, this.font.width(badge) + 10);
			int badgeX = (int) Math.round(mouseX - (badgeSize / 2.0));
			int badgeY = (int) Math.round(mouseY - (badgeSize / 2.0));
			int badgeBg = showInvalid ? 0xFF6A2A2A : 0xFF2B3C4F;
			guiGraphics.fill(badgeX, badgeY, badgeX + badgeSize, badgeY + badgeSize, badgeBg);
			guiGraphics.renderOutline(badgeX, badgeY, badgeSize, badgeSize, 0xFF7FA9D4);
			int textY = badgeY + Math.max(0, (badgeSize - this.font.lineHeight) / 2) + 1;
			guiGraphics.drawCenteredString(this.font, Component.literal(badge), badgeX + (badgeSize / 2), textY, 0xFFE6F1FF);
			return;
		}

		int indentPixels = entry.indent * 14;
		String label = formatEntryLabel(entry);
		int maxLabelW = Math.min(listWidth - 40, 240);
		label = ellipsizeToWidth(label, maxLabelW);
		int labelW = this.font.width(label);

		int contentX = listInnerPadding + indentPixels;
		int extra = 0;
		if (entry.folderHeader) {
			extra += FOLDER_FOLD_BUTTON_W + FOLDER_ICON_TEXT_GAP;
		} else if (entry.groupHeader) {
			extra += GROUP_FOLD_BUTTON_W;
		}
		Waypoint.LabelType lt = entry.waypoint.getLabelType();
		if (lt == Waypoint.LabelType.NONE) {
			lt = Waypoint.LabelType.INITIAL;
		}
		boolean showInitial = entry.waypoint.getType() != Waypoint.Type.FOLDER && lt == Waypoint.LabelType.INITIAL;
		boolean showIcon = entry.waypoint.getType() != Waypoint.Type.FOLDER
			&& lt == Waypoint.LabelType.ICON
			&& entry.waypoint.getIconLabelMode() == Waypoint.IconLabelMode.BLOCK;
		if (showInitial || showIcon) {
			extra += 18;
		}
		int previewW = Math.max(80, contentX + extra + labelW + 10);
		int clampOffsetX = (int) Math.min(dragClickOffsetX, Math.max(6, previewW - 6));
		int previewX = (int) Math.round(mouseX - clampOffsetX);
		int previewY = (int) Math.round(mouseY - dragClickOffsetY);
		int previewH = listRowHeight;
		int textX = previewX + contentX;

		guiGraphics.fill(previewX + 2, previewY + 2, previewX + previewW + 2, previewY + previewH + 2, 0x66000000);
		guiGraphics.fill(previewX, previewY, previewX + previewW, previewY + previewH, 0xCC1B232B);
		guiGraphics.fill(previewX, previewY, previewX + previewW, previewY + 1, 0x805D86A8);
		guiGraphics.fill(previewX, previewY + previewH - 1, previewX + previewW, previewY + previewH, 0x805D86A8);

		int stripeX0 = previewX + 2 + indentPixels;
		int stripeColor = 0xFF000000 | (entry.waypoint.getColor() & 0xFFFFFF);
		guiGraphics.fill(stripeX0, previewY + 4, stripeX0 + 2, previewY + previewH - 4, stripeColor);

		if (entry.folderHeader) {
			Identifier icon = FOLDER_OPEN_ICON_TEX;
			int tintArgb = brightenColor(0xFF000000 | (entry.waypoint.getColor() & 0xFFFFFF), 0.2f);
			int iconW = Math.max(1, Math.min(FOLDER_FOLD_BUTTON_W, previewH - 6));
			int iconH = iconW;
			int iconX = textX + 1;
			int iconY = previewY + (previewH - iconH) / 2;
			blitTintedScaledFolderIcon(guiGraphics, icon, iconX, iconY, iconW, iconH, tintArgb);
			textX += FOLDER_FOLD_BUTTON_W + FOLDER_ICON_TEXT_GAP;
		} else if (entry.groupHeader) {
			String glyph = ">";
			guiGraphics.drawString(this.font, Component.literal(glyph), textX, previewY + 7, 0xFFB8B8B8, false);
			textX += GROUP_FOLD_BUTTON_W;
		}

		if (showInitial) {
			WwConfig cfg = wWaypointsClient.getConfig();
			String letter = entry.waypoint.getFirstLetterOrW();
			if (cfg != null && cfg.initialAlwaysCapitalize && letter != null && !letter.isEmpty()) {
				letter = letter.toUpperCase(Locale.ROOT);
			}
			if (letter == null) {
				letter = "";
			}
			int boxSize = 14;
			int boxX = textX;
			int boxY = previewY + Math.max(0, (previewH - boxSize) / 2);
			guiGraphics.fill(boxX, boxY, boxX + boxSize, boxY + boxSize, 0x20101010);
			int outlineColor = 0xFF000000 | (entry.waypoint.getColor() & 0xFFFFFF);
			guiGraphics.renderOutline(boxX, boxY, boxSize, boxSize, outlineColor);
			int ly = boxY + Math.max(0, (boxSize - this.font.lineHeight) / 2) + 1;
			guiGraphics.drawCenteredString(this.font, Component.literal(letter), boxX + (boxSize / 2), ly, 0xFFFFFFFF);
			textX += 18;
		} else if (showIcon) {
			int iconX = textX;
			int iconY = previewY + 3;
			// Item icons are deferred through the GUI render state, so list scissor will not clip them reliably.
			// Only enqueue the drag-preview icon while the full 16x16 box remains inside the visible list viewport.
			if (isRectFullyInsideListViewport(iconX, iconY, 16, 16)) {
				try {
					WaypointIcons.renderIcon(guiGraphics, entry.waypoint.getIconId(), iconX, iconY);
				} catch (Exception ignored) {
				}
			}
			textX += 18;
		}

		int labelY = previewY + 7;
		guiGraphics.drawString(this.font, Component.literal(label), textX, labelY, 0xFFE6E6E6, false);

		if (showInvalid) {
			int border = 0xFF7A2A2A;
			guiGraphics.fill(previewX, previewY, previewX + previewW, previewY + 1, border);
			guiGraphics.fill(previewX, previewY + previewH - 1, previewX + previewW, previewY + previewH, border);
		}
	}

	private boolean isRectFullyInsideListViewport(int x, int y, int w, int h) {
		return x >= listLeft
			&& y >= listTop
			&& x + w <= listLeft + listWidth
			&& y + h <= listTop + listHeight;
	}

	private boolean shouldShowPartyEditorMarker(Waypoint waypoint) {
		if (waypoint == null) {
			return false;
		}
		// Marker is only shown for items currently inside the Party Link folder scope.
		if (!wWaypointsClient.isInPartyLinkFolder(waypoint)) {
			return false;
		}
		if (waypoint.getPartyLastEditAtMs() <= 0L) {
			return false;
		}
		return (waypoint.getPartyLastEditorUuid() != null && !waypoint.getPartyLastEditorUuid().isBlank())
			|| (waypoint.getPartyLastEditorName() != null && !waypoint.getPartyLastEditorName().isBlank())
			|| (waypoint.getPartyLastEditorNode() != null && !waypoint.getPartyLastEditorNode().isBlank());
	}

	private void renderPartyLinkMemberBadges(
		GuiGraphics guiGraphics,
		List<PartyLinkSync.SessionMemberBadge> members,
		int rightX,
		int centerY,
		float alpha
	) {
		if (guiGraphics == null || members == null || members.isEmpty()) {
			return;
		}
		PartyLinkSync partySync = wWaypointsClient.getPartyLinkSync();
		int count = Math.min(3, members.size());
		int totalWidth = partyLinkMemberAreaWidth(members);
		int startX = rightX - totalWidth;
		for (int i = 0; i < count; i++) {
			PartyLinkSync.SessionMemberBadge badge = members.get(i);
			if (badge == null) {
				continue;
			}
			PlayerSkin skin = resolvePartyMemberSkin(badge);
			if (skin == null) {
				continue;
			}
			int x = startX + i * (PARTY_MEMBER_ICON_SIZE + PARTY_MEMBER_ICON_GAP);
			int y = centerY - (PARTY_MEMBER_ICON_SIZE / 2);
			int outlineColor = badge.local()
				? resolveLocalPartyLinkBadgeOutline(partySync)
				: partyLinkMemberOutlineColor(badge.state());
			guiGraphics.fill(
				x - PARTY_MEMBER_OUTLINE_PAD,
				y - PARTY_MEMBER_OUTLINE_PAD,
				x + PARTY_MEMBER_ICON_SIZE + PARTY_MEMBER_OUTLINE_PAD,
				y + PARTY_MEMBER_ICON_SIZE + PARTY_MEMBER_OUTLINE_PAD,
				scaleAlpha(0x66000000, alpha)
			);
			guiGraphics.renderOutline(
				x - PARTY_MEMBER_OUTLINE_PAD,
				y - PARTY_MEMBER_OUTLINE_PAD,
				PARTY_MEMBER_ICON_SIZE + PARTY_MEMBER_OUTLINE_PAD * 2,
				PARTY_MEMBER_ICON_SIZE + PARTY_MEMBER_OUTLINE_PAD * 2,
				scaleAlpha(outlineColor, alpha)
			);
			guiGraphics.renderOutline(
				x - PARTY_MEMBER_OUTLINE_PAD + 1,
				y - PARTY_MEMBER_OUTLINE_PAD + 1,
				PARTY_MEMBER_ICON_SIZE + (PARTY_MEMBER_OUTLINE_PAD - 1) * 2,
				PARTY_MEMBER_ICON_SIZE + (PARTY_MEMBER_OUTLINE_PAD - 1) * 2,
				scaleAlpha(outlineColor, alpha)
			);
			PlayerFaceRenderer.draw(guiGraphics, skin, x, y, PARTY_MEMBER_ICON_SIZE, scaleAlpha(0xFFFFFFFF, alpha));
			partyLinkFaceHovers.add(new PartyLinkFaceHover(
				x - PARTY_MEMBER_OUTLINE_PAD,
				y - PARTY_MEMBER_OUTLINE_PAD,
				PARTY_MEMBER_ICON_SIZE + PARTY_MEMBER_OUTLINE_PAD * 2,
				PARTY_MEMBER_ICON_SIZE + PARTY_MEMBER_OUTLINE_PAD * 2,
				buildPartyLinkMemberTooltip(badge, partySync)
			));
		}
	}

	private Component buildPartyLinkMemberTooltip(PartyLinkSync.SessionMemberBadge badge, PartyLinkSync partySync) {
		String name = badge != null && badge.name() != null && !badge.name().isBlank() ? badge.name() : "Unknown";
		String status = partyLinkMemberStatusLabel(badge, partySync);
		ChatFormatting statusColor = partyLinkMemberStatusColor(badge, partySync);
		return Component.empty()
			.append(Component.literal(name).withStyle(ChatFormatting.WHITE))
			.append(Component.literal(" [" + status + "]").withStyle(statusColor));
	}

	private String partyLinkMemberStatusLabel(PartyLinkSync.SessionMemberBadge badge, PartyLinkSync partySync) {
		if (badge == null) {
			return "Unknown";
		}
		if (badge.local()) {
			if (partySync != null) {
				String status = partySync.getSessionStatusLabel();
				if (status != null && !status.isBlank()) {
					if ("Connected".equalsIgnoreCase(status)) {
						return "Active";
					}
					return status;
				}
			}
			return "Active";
		}
		return switch (badge.state()) {
			case AWAITING_ACK, PROBE_PENDING -> "Awaiting reply";
			case OFFLINE_CONFIRMED -> "Offline";
			case LEFT_SESSION -> "Left Party Link";
			default -> "Active";
		};
	}

	private ChatFormatting partyLinkMemberStatusColor(PartyLinkSync.SessionMemberBadge badge, PartyLinkSync partySync) {
		if (badge == null) {
			return ChatFormatting.GRAY;
		}
		if (badge.local()) {
			int outline = resolveLocalPartyLinkBadgeOutline(partySync);
			if (outline == PARTY_MEMBER_RATE_LIMITED_OUTLINE) {
				return ChatFormatting.GOLD;
			}
			if (outline == PARTY_MEMBER_INACTIVE_OUTLINE) {
				return ChatFormatting.RED;
			}
			if (outline == PARTY_MEMBER_AWAITING_OUTLINE) {
				return ChatFormatting.YELLOW;
			}
			return ChatFormatting.GREEN;
		}
		return switch (badge.state()) {
			case AWAITING_ACK, PROBE_PENDING -> ChatFormatting.YELLOW;
			case OFFLINE_CONFIRMED -> ChatFormatting.RED;
			case LEFT_SESSION -> ChatFormatting.GRAY;
			default -> ChatFormatting.GREEN;
		};
	}

	private int partyLinkMemberOutlineColor(PartyLinkSync.SessionMemberState state) {
		if (state == null) {
			return PARTY_MEMBER_INACTIVE_OUTLINE;
		}
		return switch (state) {
			case AWAITING_ACK, PROBE_PENDING -> PARTY_MEMBER_AWAITING_OUTLINE;
			case OFFLINE_CONFIRMED -> PARTY_MEMBER_INACTIVE_OUTLINE;
			case LEFT_SESSION -> 0xFF6A6F77;
			default -> PARTY_MEMBER_ACTIVE_OUTLINE;
		};
	}

	private int resolveLocalPartyLinkBadgeOutline(PartyLinkSync partySync) {
		if (partySync == null) {
			return PARTY_MEMBER_LOCAL_OUTLINE;
		}
		if (partySync.isLocallyRateLimited()) {
			return PARTY_MEMBER_RATE_LIMITED_OUTLINE;
		}
		if (partySync.hasVisibleDeliveryActivity() || partySync.isManualSyncStalled()) {
			return PARTY_MEMBER_AWAITING_OUTLINE;
		}
		return PARTY_MEMBER_LOCAL_OUTLINE;
	}

	private PlayerSkin resolvePartyMemberSkin(PartyLinkSync.SessionMemberBadge badge) {
		Minecraft mc = this.minecraft;
		if (badge == null || mc == null) {
			return null;
		}
		var partySync = wWaypointsClient.getPartyLinkSync();
		if (partySync == null) {
			return null;
		}
		String node = badge.nodeId();
		UUID uuid = parseUuidOrNull(badge.uuid());
		String storedName = badge.name();
		UUID localUuid = resolveLocalUuid(mc);
		String canonicalName = (node != null && !node.isBlank())
			? partySync.resolveKnownPeerName(node)
			: "";
		String displayHint = (node != null && !node.isBlank())
			? partySync.resolveKnownPeerDisplayHint(node)
			: "";
		if (partySync.isLikelyLocalNode(node) && localUuid != null) {
			uuid = localUuid;
			if (storedName == null || storedName.isBlank()) {
				storedName = mc.getUser() != null ? mc.getUser().getName() : "";
			}
			canonicalName = storedName;
		}
		if (uuid == null && node != null && !node.isBlank()) {
			partySync.requestActorDependencyForMarker(node);
			uuid = parseUuidOrNull(partySync.resolveKnownPeerUuid(node));
		}
		if (uuid == null) {
			return null;
		}
		boolean localEditor = localUuid != null && localUuid.equals(uuid);
		PlayerSkin cached = editorSkinByUuid.get(uuid);
		if (cached != null) {
			if (!isLikelyDefaultRemoteSkin(cached, uuid, mc)) {
				return cached;
			}
			editorSkinByUuid.remove(uuid);
		}
		String lookupName = (canonicalName != null && !canonicalName.isBlank())
			? canonicalName
			: ((storedName != null && !storedName.isBlank())
				? storedName
				: (displayHint != null && !displayHint.isBlank() ? displayHint : null));
		partySync.maybeWarmPeerSkinFromMojang(node, uuid.toString(), lookupName != null ? lookupName : "");
		String textureValue = partySync.resolveKnownPeerSkinValue(node, uuid.toString());
		String textureSignature = partySync.resolveKnownPeerSkinSignature(node, uuid.toString());
		boolean authoritativeTexture = textureValue != null && !textureValue.isBlank();
		if (localEditor) {
			requestEditorSkinLookup(mc, uuid, lookupName, textureValue, textureSignature, true);
			return null;
		}
		requestEditorSkinLookup(mc, uuid, lookupName, textureValue, textureSignature, localEditor);
		if (authoritativeTexture) {
			return null;
		}
		return null;
	}

	private boolean renderPartyEditorMarker(GuiGraphics guiGraphics, Waypoint waypoint, int x, int y, int size, float alpha) {
		if (guiGraphics == null || waypoint == null || size <= 0) {
			return false;
		}
		PlayerSkin skin = resolvePartyEditorSkin(waypoint);
		if (skin == null) {
			return false;
		}
		int faceTint = scaleAlpha(0xFFFFFFFF, alpha);
		PlayerFaceRenderer.draw(guiGraphics, skin, x, y, size, faceTint);
		return true;
	}

	private Component buildPartyEditorMarkerTooltip(Waypoint waypoint) {
		if (waypoint == null) {
			return Component.literal("Unknown: [Updated]");
		}
		String name = waypoint.getPartyLastEditorName();
		if (name == null || name.isBlank()) {
			name = "Unknown";
		}
		String changeSummary = waypoint.getPartyLastChangeSummary();
		if (changeSummary == null || changeSummary.isBlank()) {
			changeSummary = "Updated";
		}
		Component prefix = Component.literal(name + ": ");
		Component open = Component.literal("[").withColor(0xFFAAB3BC);
		Component body = Component.literal(changeSummary).withColor(resolvePartyChangeSummaryColor(waypoint, changeSummary));
		Component close = Component.literal("]").withColor(0xFFAAB3BC);
		return Component.empty().append(prefix).append(open).append(body).append(close);
	}

	private int resolvePartyChangeSummaryColor(Waypoint waypoint, String changeSummary) {
		String summary = changeSummary != null ? changeSummary.trim() : "";
		String normalized = summary.toLowerCase(Locale.ROOT);
		if (normalized.contains("changed color")) {
			int rgb = 0xFF000000 | (waypoint != null ? waypoint.getColor() : 0xFFFFFF);
			return brightenPartyTooltipColor(rgb);
		}
		if (normalized.startsWith("created")
			|| normalized.startsWith("added")
			|| normalized.startsWith("shown")
			|| normalized.startsWith("enabled")) {
			return 0xFF7EDC98;
		}
		if (normalized.startsWith("disabled")
			|| normalized.startsWith("hidden")
			|| normalized.startsWith("removed")) {
			return 0xFFFF7A7A;
		}
		if (normalized.contains("coordinates")) {
			return 0xFF7DDCFF;
		}
		if (normalized.contains("label type")
			|| normalized.contains("label icon")
			|| normalized.contains("icon label mode")
			|| normalized.contains("changed icon")) {
			return 0xFFFFD27A;
		}
		if (normalized.contains("changed name")
			|| normalized.contains("moved to")
			|| normalized.contains("group")
			|| normalized.contains("collapse distance")) {
			return 0xFFF7E48D;
		}
		if (normalized.contains("render through walls")) {
			return normalized.startsWith("enabled") ? 0xFF7EDC98 : 0xFFFF7A7A;
		}
		return 0xFFE6E6E6;
	}

	private int brightenPartyTooltipColor(int argb) {
		int a = (argb >>> 24) & 0xFF;
		int r = (argb >>> 16) & 0xFF;
		int g = (argb >>> 8) & 0xFF;
		int b = argb & 0xFF;
		int max = Math.max(r, Math.max(g, b));
		int minBrightness = 170;
		if (max <= 0) {
			return (a << 24) | (minBrightness << 16) | (minBrightness << 8) | minBrightness;
		}
		if (max >= minBrightness) {
			return argb;
		}
		float scale = minBrightness / (float) max;
		r = Math.min(255, Math.round(r * scale));
		g = Math.min(255, Math.round(g * scale));
		b = Math.min(255, Math.round(b * scale));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private PlayerSkin resolvePartyEditorSkin(Waypoint waypoint) {
		Minecraft mc = this.minecraft;
		if (waypoint == null || mc == null) {
			return null;
		}
		var partySync = wWaypointsClient.getPartyLinkSync();
		if (partySync == null) {
			return null;
		}
		String node = waypoint.getPartyLastEditorNode();
		UUID uuid = parseUuidOrNull(waypoint.getPartyLastEditorUuid());
		String storedName = waypoint.getPartyLastEditorName();
		UUID localUuid = resolveLocalUuid(mc);
		String canonicalName = (node != null && !node.isBlank())
			? partySync.resolveKnownPeerName(node)
			: "";
		String displayHint = (node != null && !node.isBlank())
			? partySync.resolveKnownPeerDisplayHint(node)
			: "";
		if (partySync != null && partySync.isLikelyLocalNode(node)) {
			if (localUuid != null) {
				String localName = (mc.getUser() != null && mc.getUser().getName() != null && !mc.getUser().getName().isBlank())
					? mc.getUser().getName()
					: storedName;
				waypoint.setPartyLastEditor(node, localUuid.toString(), localName, waypoint.getPartyLastEditAtMs());
				uuid = localUuid;
				canonicalName = localName;
			}
		}
		if (uuid == null) {
			if (node != null && !node.isBlank()) {
				partySync.requestActorDependencyForMarker(node);
				String knownUuid = partySync.resolveKnownPeerUuid(node);
				uuid = parseUuidOrNull(knownUuid);
				if (uuid != null) {
					waypoint.setPartyLastEditor(
						node,
						uuid.toString(),
						(canonicalName != null && !canonicalName.isBlank()) ? canonicalName : waypoint.getPartyLastEditorName(),
						waypoint.getPartyLastEditAtMs()
					);
				}
			}
		}
		if (uuid == null) {
			return null;
		}
		boolean localEditor = localUuid != null && localUuid.equals(uuid);
		PlayerSkin cached = editorSkinByUuid.get(uuid);
		if (cached != null) {
			if (!isLikelyDefaultRemoteSkin(cached, uuid, mc)) {
				return cached;
			}
			editorSkinByUuid.remove(uuid);
		}
		String lookupName = (canonicalName != null && !canonicalName.isBlank())
			? canonicalName
			: ((storedName != null && !storedName.isBlank())
				? storedName
				: (displayHint != null && !displayHint.isBlank() ? displayHint : null));
		// Pull real textures by UUID when possible so receiver markers never depend on nick/disguise skins.
		partySync.maybeWarmPeerSkinFromMojang(node, uuid.toString(), lookupName != null ? lookupName : "");
		String textureValue = partySync.resolveKnownPeerSkinValue(node, uuid.toString());
		String textureSignature = partySync.resolveKnownPeerSkinSignature(node, uuid.toString());
		boolean authoritativeTexture = textureValue != null && !textureValue.isBlank();
		if (localEditor) {
			requestEditorSkinLookup(mc, uuid, lookupName, textureValue, textureSignature, true);
			return null;
		}
		// Resolve by UUID first to avoid nick/display-name collisions that map to the wrong account.
		requestEditorSkinLookup(mc, uuid, lookupName, textureValue, textureSignature, localEditor);
		if (authoritativeTexture) {
			return null;
		}
		// Never render the local player's potentially nick/disguise-modified tablist skin for Party Link markers.
		// We'll show the cached/lookup skin (real UUID) once it resolves, otherwise render nothing.
		return null;
	}

	private void requestEditorSkinLookup(
		Minecraft mc,
		UUID lookupUuid,
		String lookupName,
		String textureValue,
		String textureSignature,
		boolean localEditor
	) {
		if (mc == null || lookupUuid == null || editorSkinLookupInFlight.contains(lookupUuid)) {
			return;
		}
		editorSkinLookupInFlight.add(lookupUuid);
		// GameProfile name must never be null; UUID is the identity key for skin lookup.
		String profileName = isLikelyMinecraftName(lookupName) ? lookupName : lookupUuid.toString();
		if (profileName == null || profileName.isBlank()) {
			profileName = "player";
		}
		// Mojang authlib 7+ PropertyMap is immutable (it copies into ImmutableMultimap in ctor).
		// If we want to inject textures (from Party Link actor data), we must pre-build the map.
		Multimap<String, Property> props = LinkedHashMultimap.create();
		if (textureValue != null && !textureValue.isBlank()) {
			Property textures = (textureSignature != null && !textureSignature.isBlank())
				? new Property("textures", textureValue, textureSignature)
				: new Property("textures", textureValue);
			props.put("textures", textures);
		}
		PropertyMap properties = props.isEmpty() ? PropertyMap.EMPTY : new PropertyMap(props);
		GameProfile profile = new GameProfile(lookupUuid, profileName, properties);
		mc.getSkinManager().get(profile).whenComplete((opt, err) -> {
			mc.execute(() -> {
				editorSkinLookupInFlight.remove(lookupUuid);
				if (err != null || opt == null || opt.isEmpty()) {
					return;
				}
				PlayerSkin resolved = opt.get();
				if (resolved == null) {
					return;
				}
				if (!isLikelyDefaultRemoteSkin(resolved, lookupUuid, mc)) {
					editorSkinByUuid.put(lookupUuid, resolved);
					refreshRequested = true;
				}
			});
		});
	}

	private static UUID resolveLocalUuid(Minecraft mc) {
		if (mc == null) {
			return null;
		}
		if (mc.getUser() != null && mc.getUser().getProfileId() != null) {
			UUID fromUser = parseUuidOrNull(mc.getUser().getProfileId().toString());
			if (fromUser != null) {
				return fromUser;
			}
		}
		if (mc.player != null && mc.player.getUUID() != null) {
			return mc.player.getUUID();
		}
		return null;
	}

	private boolean isLikelyDefaultRemoteSkin(PlayerSkin skin, UUID uuid, Minecraft mc) {
		if (skin == null) {
			return true;
		}
		if (uuid == null) {
			return false;
		}
		try {
			PlayerSkin fallback = DefaultPlayerSkin.get(uuid);
			if (fallback != null && fallback.body() != null && skin.body() != null && fallback.body().equals(skin.body())) {
				// Keep local/default-player legit skin rendering untouched.
				if (mc != null && mc.player != null && uuid.equals(mc.player.getUUID())) {
					return false;
				}
				return true;
			}
		} catch (Throwable ignored) {
		}
		return false;
	}

	private static boolean isLikelyMinecraftName(String raw) {
		if (raw == null || raw.isBlank()) {
			return false;
		}
		String trimmed = raw.trim();
		if (trimmed.length() < 3 || trimmed.length() > 16) {
			return false;
		}
		for (int i = 0; i < trimmed.length(); i++) {
			char c = trimmed.charAt(i);
			if (!(c == '_' || Character.isLetterOrDigit(c))) {
				return false;
			}
		}
		return true;
	}

	private static UUID parseUuidOrNull(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String trimmed = raw.trim();
		try {
			return UUID.fromString(trimmed);
		} catch (Exception ignored) {
		}
		String undashed = trimmed.replace("-", "");
		if (undashed.length() == 32) {
			String dashed = undashed.replaceFirst(
				"([0-9a-fA-F]{8})([0-9a-fA-F]{4})([0-9a-fA-F]{4})([0-9a-fA-F]{4})([0-9a-fA-F]{12})",
				"$1-$2-$3-$4-$5"
			);
			try {
				return UUID.fromString(dashed);
			} catch (Exception ignored) {
			}
		}
		return null;
	}

	private Identifier folderIconTexture(String folderId, boolean folded) {
		if (folderId == null) {
			return folded ? FOLDER_CLOSED_ICON_TEX : FOLDER_OPEN_ICON_TEX;
		}
		float progress = getFolderAnimProgressEased(folderId);
		if (progress <= 0.15f) {
			return FOLDER_CLOSED_ICON_TEX;
		}
		if (progress >= 0.85f) {
			return FOLDER_OPEN_ICON_TEX;
		}
		return FOLDER_HALF_ICON_TEX;
	}

	private boolean isFolderToggleAnimating() {
		if (folderToggleAnimTargetOpen == null) {
			return false;
		}
		Boolean expectedTarget = folderToggleAnimTargetOpen;
		folderToggleAnimFolderIds.removeIf(id -> !expectedTarget.equals(folderAnimTargets.get(id)));
		folderToggleAnimGroupIds.removeIf(id -> !expectedTarget.equals(groupAnimTargets.get(id)));
		if (folderToggleAnimFolderIds.isEmpty() && folderToggleAnimGroupIds.isEmpty()) {
			clearFolderToggleAnimationTracking();
			return false;
		}
		return true;
	}

	private Identifier folderToggleIconTexture() {
		if (isFolderToggleAnimating()) {
			return FOLDER_HALF_ICON_TEX;
		}
		return isFolderToggleOpen() ? FOLDER_OPEN_ICON_TEX : FOLDER_CLOSED_ICON_TEX;
	}

	private void setFolderToggleAnimationTracking(Set<String> folderIds, Set<String> groupIds, boolean open) {
		folderToggleAnimFolderIds.clear();
		folderToggleAnimGroupIds.clear();
		if (folderIds != null) {
			folderToggleAnimFolderIds.addAll(folderIds);
		}
		if (groupIds != null) {
			folderToggleAnimGroupIds.addAll(groupIds);
		}
		if (folderToggleAnimFolderIds.isEmpty() && folderToggleAnimGroupIds.isEmpty()) {
			folderToggleAnimTargetOpen = null;
			return;
		}
		folderToggleAnimTargetOpen = open;
	}

	private void clearFolderToggleAnimationTracking() {
		folderToggleAnimFolderIds.clear();
		folderToggleAnimGroupIds.clear();
		folderToggleAnimTargetOpen = null;
	}

	private static void blitTintedScaledIcon(
		GuiGraphics guiGraphics,
		Identifier texture,
		int x,
		int y,
		int drawW,
		int drawH,
		int textureSize,
		int tintArgb
	) {
		if (guiGraphics == null || texture == null || drawW <= 0 || drawH <= 0 || textureSize <= 0) {
			return;
		}
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().translate(x, y);
		guiGraphics.pose().scale(drawW / (float) textureSize, drawH / (float) textureSize);
		guiGraphics.blit(
			RenderPipelines.GUI_TEXTURED,
			texture,
			0,
			0,
			0.0f,
			0.0f,
			textureSize,
			textureSize,
			textureSize,
			textureSize,
			tintArgb
		);
		guiGraphics.pose().popMatrix();
	}

	private static void blitTintedScaledFolderIcon(
		GuiGraphics guiGraphics,
		Identifier texture,
		int x,
		int y,
		int drawW,
		int drawH,
		int tintArgb
	) {
		if (guiGraphics == null || texture == null || drawW <= 0 || drawH <= 0) {
			return;
		}
		blitTintedScaledIcon(guiGraphics, texture, x, y, drawW, drawH, FOLDER_ICON_TEX_SIZE, tintArgb);
	}

	private static void blitTintedScaledLockIcon(
		GuiGraphics guiGraphics,
		Identifier texture,
		int x,
		int y,
		int drawW,
		int drawH,
		int tintArgb
	) {
		if (guiGraphics == null || texture == null || drawW <= 0 || drawH <= 0) {
			return;
		}
		blitTintedScaledIcon(guiGraphics, texture, x, y, drawW, drawH, LOCK_ICON_TEX_SIZE, tintArgb);
	}

	private static void renderLockIcon(GuiGraphics guiGraphics, int x, int y, int w, int h, int tintRgb, float alpha) {
		if (guiGraphics == null || w <= 0 || h <= 0) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return;
		}
		if (lockIconPresent == null || !lockIconPresent) {
			try {
				lockIconPresent = mc.getResourceManager().getResource(LOCK_ICON_TEX).isPresent();
			} catch (Throwable t) {
				lockIconPresent = false;
			}
		}
		if (!lockIconPresent) {
			return;
		}

		int rgb = tintRgb & 0xFFFFFF;
		int a = Math.max(0, Math.min(255, Math.round(255.0f * alpha)));
		int argb = (a << 24) | rgb;
		blitTintedScaledLockIcon(guiGraphics, LOCK_ICON_TEX, x, y, w, h, argb);
	}

	private void renderListScrollbar(GuiGraphics guiGraphics) {
		ensureLayoutCache();
		int contentHeight = (int) Math.round(layoutContentHeight);
		int scrollHeight = contentHeight + listScrollPadding;
		if (scrollHeight <= listHeight) {
			return;
		}
		int trackX = listLeft + listWidth - 4;
		int trackTop = listTop + 2;
		int trackBottom = listTop + listHeight - 2;
		int trackHeight = trackBottom - trackTop;
		int thumbHeight = Math.max(22, (int) Math.round((double) listHeight / (double) scrollHeight * trackHeight));
		int maxScroll = Math.max(1, scrollHeight - listHeight);
		int thumbY = trackTop + (int) Math.round((listScroll / maxScroll) * (trackHeight - thumbHeight));

		guiGraphics.fill(trackX, trackTop, trackX + 2, trackBottom, 0x3FFFFFFF);
		guiGraphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbHeight, 0xB0FFFFFF);
	}

	private void openContextMenu(ListEntry entry, int mouseX, int mouseY) {
		List<Waypoint> selection = getContextSelection(entry);
		contextMenuActions.clear();
		contextMenuEntry = entry;
		boolean hasSelection = !selection.isEmpty();
		boolean readOnlyPartyScope = isCurrentScopePartyLinkReadOnly();
		boolean readOnlyPartySelection = selectionTouchesReadOnlyPartyLink(selection);

		if (entry == null && !hasSelection) {
			boolean root = nav() == null || nav().activeType() == WaypointMenuNavigation.ScopeType.ROOT;
			if (!readOnlyPartyScope) {
				contextMenuActions.add(new ContextAction("Create Waypoint", false, this::createQuickWaypointFromContext));
			}
			if (root && !readOnlyPartyScope) {
				contextMenuActions.add(new ContextAction("New Folder", false, this::createFolderFromContext));
			}
			contextMenuActions.add(new ContextAction("Use template...", false, this::openTemplatePicker));
		}

		if (entry != null && entry.waypoint.getType() == Waypoint.Type.GROUP) {
			// Group rows are always expanded now.
			if (canCreateTemplateFromGroup(entry.waypoint)) {
				contextMenuActions.add(new ContextAction("Create template", false, () -> createTemplateFromGroup(entry.waypoint)));
			}
		} else if (hasSelection) {
			Waypoint teleportTarget = getTeleportContextTarget(entry, selection);
			if (teleportTarget != null && canTeleportFromContextMenu()) {
				contextMenuActions.add(new ContextAction("Teleport", false, () -> teleportToWaypoint(teleportTarget)));
			}
			if (selection.size() == 1 && entry != null && entry.waypoint != null && !readOnlyPartySelection
				&& !wWaypointsClient.waypointManager.isLockedIncludingContainers(entry.waypoint)) {
				String convertLabel = conversionLabelForWaypoint(entry.waypoint);
				DimensionOption convertTarget = conversionTargetForWaypoint(entry.waypoint);
				if (convertLabel != null && convertTarget != null) {
					contextMenuActions.add(new ContextAction(convertLabel, false, () -> copyWaypointToConvertedDimensionAndNavigate(entry.waypoint, convertTarget)));
				}
			}
		}

		if (hasSelection) {
			boolean anyHideable = selection.stream().anyMatch(WaypointListScreen::isHideableInList);
			if (anyHideable && !readOnlyPartySelection) {
				boolean allHidden = selection.stream().filter(WaypointListScreen::isHideableInList).allMatch(WaypointListScreen::isHiddenInList);
				contextMenuActions.add(new ContextAction(allHidden ? "Unhide" : "Hide", false, () -> setHidden(selection, !allHidden)));
			}

			boolean anyPartyProtectedForLock = selection.stream().anyMatch(this::isPartyLinkProtected);
			if (!anyPartyProtectedForLock && !readOnlyPartySelection) {
				boolean allLocked = selection.stream().allMatch(Waypoint::isLocked);
				contextMenuActions.add(new ContextAction(allLocked ? "Unlock" : "Lock", false, () -> toggleLockSelection(selection)));
			}

			List<MultiAction> actions = getAvailableMultiActions(selection);
			for (MultiAction action : actions) {
				contextMenuActions.add(new ContextAction(action.label, false, () -> applyMultiAction(action, selection)));
			}

			boolean allClumps = selection.size() >= 2 && selection.stream().allMatch(w -> w != null && w.getType() == Waypoint.Type.CLUMP);
			boolean anyInPartyFolder = selection.stream().anyMatch(this::isPartyLinkSelectionScope);
			if (allClumps && !anyInPartyFolder && !readOnlyPartySelection) {
				contextMenuActions.add(new ContextAction("Combine clumps", false, () -> combineSelectedClumps(selection)));
			}

			String groupId = commonGroupId(selection);
			if (groupId != null && !readOnlyPartySelection) {
				contextMenuActions.add(new ContextAction("Remove from Group", false, CONTEXT_ACTION_ORANGE, () -> removeFromGroup(groupId, selection)));
			}
			String folderId = commonFolderId(selection);
			if (folderId != null && !readOnlyPartySelection) {
				if (!isDeathsFolderId(folderId) && !isPartyLinkFolderId(folderId)) {
					contextMenuActions.add(new ContextAction("Remove from Folder", false, CONTEXT_ACTION_ORANGE, () -> removeFromFolder(folderId, selection)));
				}
			}

			String deleteLabel = selection.size() > 1 ? "Delete Selected" : "Delete Waypoint";
			if (selection.size() == 1 && entry != null && entry.waypoint.getType() == Waypoint.Type.GROUP) {
				deleteLabel = "Delete Group";
			}
			if (selection.size() == 1 && entry != null && entry.waypoint.getType() == Waypoint.Type.FOLDER) {
				deleteLabel = "Delete Folder";
			}
			boolean anyPartyProtectedForDelete = selection.stream().anyMatch(wp -> isPartyLinkProtected(wp, true));
			if (!anyPartyProtectedForDelete && !readOnlyPartySelection) {
				contextMenuActions.add(new ContextAction(deleteLabel, true, () -> deleteSelection(selection)));
			}
			if (selection.size() == 1 && entry != null && entry.waypoint != null && wWaypointsClient.isPartyLinkFolder(entry.waypoint) && !isPartyLinkReadOnlyActive()) {
				contextMenuActions.add(new ContextAction("Clear Party Link", true, this::clearPartyLinkFromContext));
			}
		}
		if (contextMenuActions.isEmpty()) {
			return;
		}

		contextMenuX = mouseX;
		contextMenuY = mouseY;
		contextMenuOpen = true;
	}

	private boolean canTeleportFromContextMenu() {
		if (this.minecraft == null || this.minecraft.player == null || this.minecraft.player.connection == null) {
			return false;
		}
		return canTeleportWithCurrentPlayer(this.minecraft.player);
	}

	private static boolean canTeleportWithCurrentPlayer(net.minecraft.client.player.LocalPlayer player) {
		if (player == null) {
			return false;
		}
		net.minecraft.server.permissions.PermissionSet perms = player.permissions();
		boolean hasOp = player.canUseGameMasterBlocks()
			|| (perms != null && perms.hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER));
		return hasOp && (player.isCreative() || player.isSpectator());
	}

	private static Waypoint getTeleportContextTarget(ListEntry entry, List<Waypoint> selection) {
		if (selection == null || selection.isEmpty()) return null;
		// Disable teleport if multi-select is active with 2+ waypoints (right-click should not teleport).
		if (selection.size() > 1) return null;
		Waypoint only = selection.getFirst();
		return isTeleportableInList(only) ? only : null;
	}

	private void teleportToWaypoint(Waypoint waypoint) {
		if (waypoint == null || this.minecraft == null || this.minecraft.player == null || this.minecraft.player.connection == null) {
			return;
		}
		BlockPos pos = waypoint.getPosition();
		if (pos == null) return;
		DimensionOption targetDimension = getMenuDimensionForActions();
		String dimensionId = targetDimension != null ? targetDimension.dimensionId : null;

		if (waypoint.getType() == Waypoint.Type.CLUMP) {
			double[] avg = wWaypointsClient.waypointManager != null ? wWaypointsClient.waypointManager.clumpAverage(waypoint.getId()) : null;
			double x = avg != null ? (avg[0] + 0.5) : (pos.getX() + 0.5);
			double y = avg != null ? avg[1] : pos.getY();
			double z = avg != null ? (avg[2] + 0.5) : (pos.getZ() + 0.5);
			// Bump Y by +1 so the player doesn't end up inside the clump blocks.
			String command = String.format(Locale.US, "tp %.3f %.3f %.3f", x, y + 1.0, z);
			if (dimensionId != null && !dimensionId.isBlank()) {
				command = "execute in " + dimensionId + " run " + command;
			}
			this.minecraft.player.connection.sendCommand(command);
			return;
		}

		int x = pos.getX();
		int y = pos.getY() + 1;
		int z = pos.getZ();
		String command = "tp " + x + " " + y + " " + z;
		if (dimensionId != null && !dimensionId.isBlank()) {
			command = "execute in " + dimensionId + " run " + command;
		}
		this.minecraft.player.connection.sendCommand(command);
	}

	private static boolean isTeleportableInList(Waypoint waypoint) {
		if (waypoint == null) {
			return false;
		}
		return waypoint.getType() == Waypoint.Type.NORMAL || waypoint.getType() == Waypoint.Type.CLUMP;
	}

	private static boolean isHideableInList(Waypoint waypoint) {
		if (waypoint == null) {
			return false;
		}
		return waypoint.getType() == Waypoint.Type.NORMAL
			|| waypoint.getType() == Waypoint.Type.CLUMP
			|| waypoint.getType() == Waypoint.Type.GROUP
			|| waypoint.getType() == Waypoint.Type.FOLDER;
	}

	private void setHidden(List<Waypoint> selection, boolean hidden) {
		if (selection == null || selection.isEmpty()) {
			return;
		}
		if (blockIfPartyLinkReadOnlySelection(selection)) {
			return;
		}
		boolean changed = false;
		for (Waypoint wp : selection) {
			if (!isHideableInList(wp)) continue;
			boolean curHidden = wp.isHidden() || wp.getDisplayMode() == Waypoint.DisplayMode.HIDDEN;
			if (curHidden != hidden) {
				changed = true;
				break;
			}
		}
		if (!changed) {
			return;
		}

		pushUndoState();
		changed = false;
		boolean foldChanged = false;
		for (Waypoint wp : selection) {
			if (!isHideableInList(wp)) continue;
			if (hidden) {
				if (!wp.isHidden()) {
					wp.setHidden(true);
					changed = true;
				}
				if (wp.getType() == Waypoint.Type.GROUP) {
					if (!foldedGroupIds.contains(wp.getId())) {
						foldedGroupIds.add(wp.getId());
						foldChanged = true;
					}
				} else if (wp.getType() == Waypoint.Type.FOLDER) {
					if (!foldedFolderIds.contains(wp.getId())) {
						foldedFolderIds.add(wp.getId());
						foldChanged = true;
					}
				}
			} else {
				if (wp.isHidden()) {
					wp.setHidden(false);
					changed = true;
				}
				if (wp.getDisplayMode() == Waypoint.DisplayMode.HIDDEN) {
					wp.setDisplayMode(wp.getType() == Waypoint.Type.GROUP ? Waypoint.DisplayMode.LABEL_ONLY : Waypoint.DisplayMode.BOTH);
					changed = true;
				}
				if (wp.getType() == Waypoint.Type.GROUP) {
					if (foldedGroupIds.remove(wp.getId())) {
						foldChanged = true;
					}
				} else if (wp.getType() == Waypoint.Type.FOLDER) {
					if (foldedFolderIds.remove(wp.getId())) {
						foldChanged = true;
					}
				}
			}
		}
		if (!changed && !foldChanged) {
			return;
		}
		if (foldChanged) {
			persistFoldedGroupsForCurrentContext();
			persistFoldedFoldersForCurrentContext();
		}
		markDirty();
		wWaypointsClient.saveWaypoints();
		refreshWaypointsList();
		requestRefresh();
	}

	private void openTemplatePicker() {
		if (this.minecraft == null) {
			return;
		}
		this.minecraft.setScreen(new TemplateEditorScreen(this, this::refreshWaypointsList));
	}

	private void createTemplateFromGroup(Waypoint group) {
		if (this.minecraft == null || group == null) {
			return;
		}
		final int mx = contextMenuX;
		final int my = contextMenuY;
		String base = group.getName() != null ? stripTrailingCountSuffix(group.getName().trim()) : "";
		if (base.isBlank()) {
			base = "Group";
		}
		this.minecraft.setScreen(new TemplateCreateScreen(this, base, entered -> {
			String name = wWaypointsClient.createTemplateFromGroup(group, entered);
			if (name != null && !name.isBlank()) {
				showStatusToastAtMouse("Template saved: " + name, mx, my);
			}
		}));
	}

	private static String stripTrailingCountSuffix(String name) {
		if (name == null) return "";
		String n = name.trim();
		if (!n.endsWith(")")) return n;
		int open = n.lastIndexOf('(');
		if (open < 0) return n;
		String inner = n.substring(open + 1, n.length() - 1).trim();
		if (inner.isEmpty()) return n;
		for (int i = 0; i < inner.length(); i++) {
			if (!Character.isDigit(inner.charAt(i))) return n;
		}
		String before = n.substring(0, open).trim();
		return before.isEmpty() ? n : before;
	}

	private void refreshWaypointsList() {
		applySearchFilter();
		rebuildList();
		updateActionButtons();
	}

	private boolean canCreateTemplateFromGroup(Waypoint group) {
		if (group == null || group.getType() != Waypoint.Type.GROUP || this.minecraft == null || this.minecraft.player == null) {
			return false;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		double cutoff = cfg != null ? Math.max(0.0, cfg.groupCollapseDistance) : 0.0;
		if (group.hasGroupCollapseDistanceOverride()) {
			cutoff = Math.max(0.0, group.getGroupCollapseDistanceOverride());
		}
		if (cutoff <= 0.0) {
			return false;
		}
		GroupData data = wWaypointsClient.waypointManager.getGroupData(group.getId());
		if (data == null || data.size() <= 0) {
			return false;
		}
		double px = this.minecraft.player.getX();
		double py = this.minecraft.player.getY();
		double pz = this.minecraft.player.getZ();
		double cutoffSq = cutoff * cutoff;
		for (String memberId : data.getMemberIds()) {
			Waypoint wp = wWaypointsClient.waypointManager.getById(memberId);
			if (wp == null || wp.getType() == Waypoint.Type.GROUP) continue;
			BlockPos p = wp.getPosition();
			double dx = (p.getX() + 0.5) - px;
			double dy = (p.getY() + 0.5) - py;
			double dz = (p.getZ() + 0.5) - pz;
			double distSq = dx * dx + dy * dy + dz * dz;
			if (distSq <= cutoffSq) {
				return true;
			}
		}
		return false;
	}

	private void closeContextMenu() {
		contextMenuOpen = false;
		contextMenuEntry = null;
		contextMenuActions.clear();
	}

	private List<Waypoint> getContextSelection(ListEntry entry) {
		if (!multiSelectedIds.isEmpty()) {
			return getMultiSelectedWaypoints();
		}
		if (entry != null) {
			return List.of(entry.waypoint);
		}
		if (selected != null) {
			return List.of(selected);
		}
		return List.of();
	}

	private boolean handleContextMenuClick(double mouseX, double mouseY) {
		if (!contextMenuOpen || contextMenuActions.isEmpty()) {
			return false;
		}
		int menuX = contextMenuLeft();
		int menuY = contextMenuTop();
		int width = contextMenuWidth();
		int height = contextMenuHeight();
		if (mouseX < menuX || mouseX > menuX + width || mouseY < menuY || mouseY > menuY + height) {
			return false;
		}
		int rowIndex = (int) ((mouseY - menuY - contextPad) / contextRowHeight);
		if (rowIndex < 0 || rowIndex >= contextMenuActions.size()) {
			return true;
		}
		ContextAction action = contextMenuActions.get(rowIndex);
		action.action.run();
		closeContextMenu();
		return true;
	}

	private boolean isMouseOverContextMenu(double mouseX, double mouseY) {
		if (!contextMenuOpen || contextMenuActions.isEmpty()) {
			return false;
		}
		int menuX = contextMenuLeft();
		int menuY = contextMenuTop();
		int width = contextMenuWidth();
		int height = contextMenuHeight();
		return mouseX >= menuX && mouseX <= menuX + width && mouseY >= menuY && mouseY <= menuY + height;
	}

	private void renderContextMenu(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		if (!contextMenuOpen || contextMenuActions.isEmpty()) {
			return;
		}
		guiGraphics.pose().pushMatrix();
		int menuX = contextMenuLeft();
		int menuY = contextMenuTop();
		int width = contextMenuWidth();
		int height = contextMenuHeight();
		guiGraphics.fill(menuX, menuY, menuX + width, menuY + height, 0xE0101010);
		guiGraphics.fill(menuX, menuY, menuX + width, menuY + 1, 0xFF4C9AFF);
		guiGraphics.fill(menuX, menuY + height - 1, menuX + width, menuY + height, 0xFF4C9AFF);

		int rowY = menuY + contextPad;
		for (int i = 0; i < contextMenuActions.size(); i++) {
			ContextAction action = contextMenuActions.get(i);
			boolean hovered = mouseX >= menuX && mouseX <= menuX + width && mouseY >= rowY && mouseY <= rowY + contextRowHeight;
			if (hovered) {
				guiGraphics.fill(menuX + 1, rowY, menuX + width - 1, rowY + contextRowHeight, 0x2A4C9AFF);
			}
			int color = action.colorOverride != -1 ? action.colorOverride : (action.destructive ? 0xFFDD6B6B : 0xFFE6E6E6);
			guiGraphics.drawString(this.font, Component.literal(action.label), menuX + contextHpad, rowY + 5, color, false);
			rowY += contextRowHeight;
		}
		guiGraphics.pose().popMatrix();
	}

	private int contextMenuWidth() {
		int width = 0;
		for (ContextAction action : contextMenuActions) {
			width = Math.max(width, this.font.width(action.label));
		}
		return Math.max(140, width + contextHpad * 2);
	}

	private int contextMenuHeight() {
		return contextPad * 2 + contextMenuActions.size() * contextRowHeight;
	}

	private int contextMenuLeft() {
		int width = contextMenuWidth();
		int minX = windowLeft + 6;
		int maxX = windowLeft + windowWidth - width - 6;
		return Math.min(Math.max(contextMenuX, minX), Math.max(minX, maxX));
	}

	private int contextMenuTop() {
		int height = contextMenuHeight();
		int minY = windowTop + 6;
		int maxY = windowTop + windowHeight - height - 6;
		return Math.min(Math.max(contextMenuY, minY), Math.max(minY, maxY));
	}

	private void renderActionCenter(GuiGraphics guiGraphics) {
		int panelX = listLeft;
		int panelY = actionRowY - 6;
		int panelW = listWidth;
		int panelH = actionRowHeight + 12;
		guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0x2A000000);
		guiGraphics.drawString(this.font, Component.literal("Selection Actions"), panelX + 6, panelY + 2, 0xFFBFC7D0, false);
		int count = multiSelectedIds.size();
		if (count > 0) {
			String countLabel = count + " selected";
			int w = this.font.width(countLabel);
			int pillX = panelX + panelW - w - 12;
			guiGraphics.fill(pillX, panelY + 1, pillX + w + 8, panelY + 11, 0x384C9AFF);
			guiGraphics.drawString(this.font, Component.literal(countLabel), pillX + 4, panelY + 2, 0xFFBFE3FF, false);
		} else {
			String hint = "Shift or drag to multi-select";
			int w = this.font.width(hint);
			guiGraphics.drawString(this.font, Component.literal(hint), panelX + panelW - w - 6, panelY + 2, 0xFF6A7683, false);
		}
	}

	private boolean rowIntersectsMarquee(int rowY) {
		int minX = Math.min(marqueeStartX, marqueeEndX);
		int maxX = Math.max(marqueeStartX, marqueeEndX);
		int minY = Math.min(marqueeStartY, marqueeEndY);
		int maxY = Math.max(marqueeStartY, marqueeEndY);
		int rowLeft = listLeft;
		int rowRight = listLeft + listWidth;
		int rowBottom = rowY + listRowHeight;
		return maxX >= rowLeft && minX <= rowRight && maxY >= rowY && minY <= rowBottom;
	}

	private void renderMarquee(GuiGraphics guiGraphics) {
		int minX = Math.min(marqueeStartX, marqueeEndX);
		int maxX = Math.max(marqueeStartX, marqueeEndX);
		int minY = Math.min(marqueeStartY, marqueeEndY);
		int maxY = Math.max(marqueeStartY, marqueeEndY);

		minX = Math.max(minX, listLeft);
		maxX = Math.min(maxX, listLeft + listWidth);
		minY = Math.max(minY, listTop);
		maxY = Math.min(maxY, listTop + listHeight);

		guiGraphics.fill(minX, minY, maxX, maxY, 0x20358AD6);
		guiGraphics.fill(minX, minY, maxX, minY + 1, 0xFF4C9AFF);
		guiGraphics.fill(minX, maxY - 1, maxX, maxY, 0xFF4C9AFF);
		guiGraphics.fill(minX, minY, minX + 1, maxY, 0xFF4C9AFF);
		guiGraphics.fill(maxX - 1, minY, maxX, maxY, 0xFF4C9AFF);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private enum DimensionOption {
		OVERWORLD("Overworld", new ItemStack(Items.GRASS_BLOCK), "minecraft:overworld"),
		NETHER("Nether", new ItemStack(Items.NETHERRACK), "minecraft:the_nether"),
		END("End", new ItemStack(Items.END_STONE), "minecraft:the_end");

		final String label;
		final ItemStack icon;
		final String dimensionId;

		DimensionOption(String label, ItemStack icon, String dimensionId) {
			this.label = label;
			this.icon = icon;
			this.dimensionId = dimensionId;
		}

		Component buttonLabel() {
			// Prefix spaces so the rendered icon doesn't overlap the text.
			return Component.literal("   " + label);
		}

		static DimensionOption fromDimensionId(String id) {
			if ("minecraft:the_nether".equals(id)) return NETHER;
			if ("minecraft:the_end".equals(id)) return END;
			return OVERWORLD;
		}
	}

	private enum MultiAction {
		CONNECT("Connect Waypoints"),
		GROUP("Group Waypoints");

		private final String label;

		MultiAction(String label) {
			this.label = label;
		}
	}

	private enum EditCollection {
		WAYPOINTS("waypoint", "waypoints"),
		GROUPS("group", "groups"),
		FOLDERS("folder", "folders");

		private final String singularLabel;
		private final String pluralLabel;

		EditCollection(String singularLabel, String pluralLabel) {
			this.singularLabel = singularLabel;
			this.pluralLabel = pluralLabel;
		}
	}

	private enum DragIntent {
		NONE,
		REORDER,
		DROP_INTO,
		INVALID
	}

	private enum DropMode {
		NONE,
		REORDER,
		MOVE_INTO,
		INVALID
	}

	private static final class ListEntry {
		private final Waypoint waypoint;
		private final String groupId;
		private final String folderId;
		private final int indent;
		private final boolean groupHeader;
		private final boolean folderHeader;

		private ListEntry(Waypoint waypoint, String groupId, String folderId, int indent, boolean groupHeader, boolean folderHeader) {
			this.waypoint = waypoint;
			this.groupId = groupId;
			this.folderId = folderId;
			this.indent = indent;
			this.groupHeader = groupHeader;
			this.folderHeader = folderHeader;
		}
	}

	private static final class ContextAction {
		private final String label;
		private final boolean destructive;
		private final int colorOverride;
		private final Runnable action;

		private ContextAction(String label, boolean destructive, Runnable action) {
			this(label, destructive, -1, action);
		}

		private ContextAction(String label, boolean destructive, int colorOverride, Runnable action) {
			this.label = label;
			this.destructive = destructive;
			this.colorOverride = colorOverride;
			this.action = action;
		}
	}

	private static final class DragContainerFrame {
		private final int indent;
		private final boolean selectedInChain;

		private DragContainerFrame(int indent, boolean selectedInChain) {
			this.indent = indent;
			this.selectedInChain = selectedInChain;
		}
	}

	private static final class DropTarget {
		private final ListEntry entry;
		private final boolean dropAfter;

		private DropTarget(ListEntry entry, boolean dropAfter) {
			this.entry = entry;
			this.dropAfter = dropAfter;
		}
	}

	private record DragIntentState(DragIntent intent, DropTarget target, boolean moveInto, String invalidReason, int rowY) {
	}

	private record ResolvedDropTarget(DropMode mode, DropTarget target, int rowY, ListEntry containerEntry, String invalidReason, boolean greenActive) {
	}

	private static final class CreateExitConfirmScreen extends Screen {
		private static final int PANEL_W = 420;
		private static final int PANEL_H = 176;
		private static final int HEADER_H = 24;
		private static final int PAD = 12;

		private final WaypointListScreen parent;
		private float screenScale = 1.0f;
		private int panelX;
		private int panelY;
		private int panelW;
		private int panelH;
		private int buttonGroupTop;

		private CreateExitConfirmScreen(WaypointListScreen parent) {
			super(Component.literal("Waypoint not created"));
			this.parent = parent;
		}

		@Override
		protected void init() {
			this.clearWidgets();
			Minecraft mc = Minecraft.getInstance();
			float baseScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
			int actualW = mc.getWindow().getGuiScaledWidth();
			int actualH = mc.getWindow().getGuiScaledHeight();
			final float TARGET_W = 980f;
			final float TARGET_H = 620f;
			float fitW = (float) actualW / TARGET_W;
			float fitH = (float) actualH / TARGET_H;
			float fitScale = Math.min(1.0f, Math.min(fitW, fitH));
			screenScale = Math.min(baseScale, fitScale);
			screenScale = Mth.clamp(screenScale, 0.25f, baseScale);
			this.width = Math.max(1, Math.round(actualW / screenScale));
			this.height = Math.max(1, Math.round(actualH / screenScale));

			panelW = Math.min(PANEL_W, Math.max(280, this.width - 48));
			panelH = Math.min(PANEL_H, Math.max(160, this.height - 48));
			panelX = (this.width - panelW) / 2;
			panelY = (this.height - panelH) / 2;

			int btnH = 20;
			int gap = 6;
			int btnW = panelW - PAD * 2;
			int btnX = panelX + PAD;
			int buttonsH = (btnH * 3) + (gap * 2);
			buttonGroupTop = panelY + panelH - PAD - buttonsH;
			int btnY = buttonGroupTop;

			GlassyButton create = new GlassyButton(btnX, btnY, btnW, btnH, Component.literal("Create waypoint"), () -> {
				closeToParent();
				if (parent != null) {
					parent.primaryAction();
				}
			}, true, GlassyButton.Style.PRIMARY);
			addRenderableWidget(create);

			GlassyButton cont = new GlassyButton(btnX, btnY + btnH + gap, btnW, btnH, Component.literal("Continue editing"), () -> {
				closeToParent();
			}, true);
			addRenderableWidget(cont);

			GlassyButton close = new GlassyButton(btnX, btnY + (btnH + gap) * 2, btnW, btnH, Component.literal("Close"), () -> {
				if (mc != null) {
					wWaypointsClient.onWaypointMenuClosed(mc);
					mc.setScreen(null);
				}
			}, true, GlassyButton.Style.DANGER);
			addRenderableWidget(close);
		}

		@Override
		public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
			if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
				Minecraft mc = Minecraft.getInstance();
				if (mc != null) {
					wWaypointsClient.onWaypointMenuClosed(mc);
					mc.setScreen(null);
				}
				return true;
			}
			return super.keyPressed(event);
		}

		@Override
		public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
			mouseX = (int) Math.round(mouseX / screenScale);
			mouseY = (int) Math.round(mouseY / screenScale);
			guiGraphics.pose().pushMatrix();
			guiGraphics.pose().scale(screenScale, screenScale);

			guiGraphics.fill(0, 0, this.width, this.height, GlassyTheme.OVERLAY_DIM);
			WwUiStyle.drawPanelContainer(guiGraphics, panelX, panelY, panelW, panelH);
			guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + HEADER_H, 0x80202020);

			int titleY = panelY + Math.max(0, (HEADER_H - this.font.lineHeight) / 2);
			guiGraphics.drawCenteredString(this.font, this.title, panelX + panelW / 2, titleY, 0xFFE6E6E6);

			int bodyTop = panelY + HEADER_H + 10;
			int bodyBottom = Math.max(bodyTop, buttonGroupTop - 10);
			int lineGap = 2;
			int totalTextH = (this.font.lineHeight * 2) + lineGap;
			int ty = bodyTop + Math.max(0, (bodyBottom - bodyTop - totalTextH) / 2);

			guiGraphics.drawCenteredString(this.font, Component.literal("You didn't finish creating your waypoint."), panelX + panelW / 2, ty, 0xFFB0B0B0);
			ty += this.font.lineHeight + lineGap;
			guiGraphics.drawCenteredString(this.font, Component.literal("What would you like to do?"), panelX + panelW / 2, ty, 0xFFB0B0B0);

			super.render(guiGraphics, mouseX, mouseY, delta);
			guiGraphics.pose().popMatrix();
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null) {
				event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null) {
				event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
			}
			return super.mouseDragged(event, dragX / screenScale, dragY / screenScale);
		}

		@Override
		public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
			if (event != null) {
				event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
			}
			return super.mouseReleased(event);
		}

		@Override
		public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
			return super.mouseScrolled(mouseX / screenScale, mouseY / screenScale, deltaX, deltaY);
		}

		@Override
		public void onClose() {
			closeToParent();
		}

		private void closeToParent() {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null) {
				mc.setScreen(parent);
			}
		}
	}

	private final class PercentSlider extends AbstractSliderButton {
		private final IntSupplier getter;
		private final IntConsumer setter;
		private final IntFunction<Component> label;
		private final IntSupplier defaultGetter;
		private final double defaultValue01;
		private double animValue;

		private PercentSlider(int x, int y, int width, int height, IntSupplier getter, IntConsumer setter, IntFunction<Component> label, IntSupplier defaultGetter) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.label = label;
			this.defaultGetter = defaultGetter;

			int initial = clampPercent(getter != null ? getter.getAsInt() : 0);
			this.value = initial / 100.0;
			this.animValue = this.value;

			int def = defaultGetter != null ? clampPercent(defaultGetter.getAsInt()) : -1;
			this.defaultValue01 = def >= 0 ? (def / 100.0) : Double.NaN;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			int pct = clampPercent((int) Math.round(this.value * 100.0));
			this.setMessage(label.apply(pct));
		}

		@Override
		protected void applyValue() {
			int pct = clampPercent((int) Math.round(this.value * 100.0));
			setter.accept(pct);
			updateMessage();
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				int initialPct = clampPercent(getter != null ? getter.getAsInt() : 0);
				int defaultPct = defaultGetter != null ? clampPercent(defaultGetter.getAsInt()) : initialPct;
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Percent"),
					Integer.toString(initialPct),
					Integer.toString(defaultPct),
					false,
					NumericInputScreen.intFilter(),
					s -> {
						try {
							int v = Integer.parseInt(s);
							if (v < 0 || v > 100) {
								return "Value outside allowed range (0-100).";
							}
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					},
					s -> {
						try {
							int v = Integer.parseInt(s);
							v = clampPercent(v);
							this.value = v / 100.0;
							applyValue();
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}
				));
				return true;
			}
			if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y()) && Double.isFinite(defaultValue01) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null && this.active && this.visible && event.button() == 0 && Double.isFinite(defaultValue01) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				return true;
			}
			return super.mouseDragged(event, dragX, dragY);
		}

		@Override
		public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			double speed = this.isHovered ? 0.55 : 0.30;
			this.animValue = Mth.lerp(speed, this.animValue, this.value);
			renderGlassySlider(guiGraphics, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.animValue, defaultValue01, this.getMessage(), this.active, this.isHovered);
		}

		private static int clampPercent(int v) {
			if (v < 0) return 0;
			if (v > 100) return 100;
			return v;
		}

		private void refresh() {
			int pct = clampPercent(getter.getAsInt());
			this.value = pct / 100.0;
			this.animValue = this.value;
			updateMessage();
		}
	}

	private final class RangedFloatSlider extends AbstractSliderButton {
		private final Supplier<Float> getter;
		private final Consumer<Float> setter;
		private final float min;
		private final float max;
		private final float step;
		private final java.util.function.Function<Float, Component> label;
		private final boolean allowTypedOutsideRange;
		private final double defaultValue01;
		private final float defaultValue;
		private double animValue;

		private RangedFloatSlider(
			int x,
			int y,
			int width,
			int height,
			Supplier<Float> getter,
			Consumer<Float> setter,
			float min,
			float max,
			float step,
			java.util.function.Function<Float, Component> label,
			float defaultValue
		) {
			this(x, y, width, height, getter, setter, min, max, step, label, defaultValue, false);
		}

		private RangedFloatSlider(
			int x,
			int y,
			int width,
			int height,
			Supplier<Float> getter,
			Consumer<Float> setter,
			float min,
			float max,
			float step,
			java.util.function.Function<Float, Component> label,
			float defaultValue,
			boolean allowTypedOutsideRange
		) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.min = min;
			this.max = max;
			this.step = step <= 0 ? 0.5f : step;
			this.label = label;
			this.allowTypedOutsideRange = allowTypedOutsideRange;
			this.defaultValue = defaultValue;

			float initial = clamp(getter.get());
			this.value = (initial - this.min) / (this.max - this.min);
			this.animValue = this.value;
			this.defaultValue01 = Float.isFinite(defaultValue) ? ((clamp(defaultValue) - this.min) / Math.max(0.0001f, (this.max - this.min))) : Double.NaN;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			if (allowTypedOutsideRange) {
				float got = getter != null ? getter.get() : Float.NaN;
				float knob = clamp(got);
				this.value = (knob - this.min) / (this.max - this.min);
				this.setMessage(label.apply(got));
				return;
			}
			this.setMessage(label.apply(getRounded()));
		}

		@Override
		protected void applyValue() {
			setter.accept(getRounded());
			updateMessage();
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				float got = getter != null ? getter.get() : Float.NaN;
				String initial = Float.isFinite(got) ? String.format(Locale.ROOT, "%.3f", got) : "";
				String def = Float.isFinite(defaultValue) ? String.format(Locale.ROOT, "%.3f", defaultValue) : "";
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Value"),
					initial,
					def,
					false,
					NumericInputScreen.floatFilter(),
					allowTypedOutsideRange ? null : (s -> {
						try {
							float v = Float.parseFloat(s);
							if (!Float.isFinite(v)) {
								return "Invalid number.";
							}
							if (v < min || v > max) {
								return "Value outside allowed range.";
							}
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}),
					s -> {
						try {
							float raw = Float.parseFloat(s);
							if (!Float.isFinite(raw)) {
								return "Invalid number.";
							}
							float next;
							if (allowTypedOutsideRange) {
								next = raw;
							} else {
								float stepped = Math.round(raw / step) * step;
								next = clamp(stepped);
							}
							setter.accept(next);
							refresh();
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}
				));
				return true;
			}
			if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y()) && Double.isFinite(defaultValue01) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null && this.active && this.visible && event.button() == 0 && Double.isFinite(defaultValue01) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				return true;
			}
			return super.mouseDragged(event, dragX, dragY);
		}

		@Override
		public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			double speed = this.isHovered ? 0.55 : 0.30;
			this.animValue = Mth.lerp(speed, this.animValue, this.value);
			renderGlassySlider(guiGraphics, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.animValue, defaultValue01, this.getMessage(), this.active, this.isHovered);
		}

		private float getRounded() {
			float raw = this.min + (float) this.value * (this.max - this.min);
			float snapped = Math.round(raw / step) * step;
			return clamp(snapped);
		}

		private float clamp(Float v) {
			float f = v != null ? v : min;
			if (f < min) return min;
			if (f > max) return max;
			return f;
		}

		private void refresh() {
			float got = getter.get();
			float clamped = clamp(got);
			this.value = (clamped - this.min) / (this.max - this.min);
			this.animValue = this.value;
			updateMessage();
		}
	}

	private static void renderGlassySlider(
		GuiGraphics guiGraphics,
		int x,
		int y,
		int w,
		int h,
		double value,
		double defaultValue01,
		Component message,
		boolean active,
		boolean hovered
	) {
		WwUiStyle.drawRowBackground(guiGraphics, x, y, w, h, hovered, false, active);

		int pad = 10;
		int trackH = 3;
		int trackX0 = x + pad;
		int trackX1 = x + w - pad;
		int trackY = y + h - 7;
		int trackBg = active ? 0x30FFFFFF : 0x14FFFFFF;
		guiGraphics.fill(trackX0, trackY, trackX1, trackY + trackH, trackBg);

		int knobW = 6;
		int knobH = 7;
		int knobHalf = knobW / 2;
		double clampedValue = Mth.clamp(value, 0.0, 1.0);
		int centerMin = trackX0 + knobHalf;
		int centerMax = trackX1 - knobHalf;
		int centerX = (int) Math.round(Mth.lerp(clampedValue, centerMin, Math.max(centerMin, centerMax)));

		if (Double.isFinite(defaultValue01)) {
			int notchX = (int) Math.round(Mth.lerp(Mth.clamp(defaultValue01, 0.0, 1.0), centerMin, Math.max(centerMin, centerMax)));
			guiGraphics.fill(notchX, trackY - 4, notchX + 1, trackY + trackH + 4, active ? 0x80FFFFFF : 0x40FFFFFF);
		}

		int knobX = centerX - knobHalf;
		int knobY = trackY - 2;

		int fillX = knobX + knobW / 2;
		if (fillX > trackX0) {
			int fill = active ? GlassyTheme.ACCENT_DIM : 0x204C9AFF;
			guiGraphics.fill(trackX0, trackY, Math.min(fillX, trackX1), trackY + trackH, fill);
		}

		int knob;
		if (!active) {
			knob = 0x40FFFFFF;
		} else if (hovered) {
			knob = 0xFF69B0FF;
		} else {
			knob = GlassyTheme.ACCENT;
		}
		guiGraphics.fill(knobX, knobY, knobX + knobW, knobY + knobH, knob);
		guiGraphics.renderOutline(knobX, knobY, knobW, knobH, active ? 0x60FFFFFF : 0x20FFFFFF);

		if (message != null) {
			int color = active ? GlassyTheme.TEXT : 0xFF6C7A8B;
			var font = Minecraft.getInstance().font;
			guiGraphics.drawCenteredString(font, message, x + w / 2, y + 4, color);
		}
	}

	private static final class SelectedSnapshot {
		private final String name;
		private final BlockPos pos;
		private final int color;

		private SelectedSnapshot(String name, BlockPos pos, int color) {
			this.name = name;
			this.pos = pos;
			this.color = color;
		}

		private static SelectedSnapshot from(Waypoint waypoint) {
			String name = waypoint.getName() != null ? waypoint.getName() : "";
			BlockPos pos = waypoint.getPosition();
			int color = waypoint.getColor();
			return new SelectedSnapshot(name, pos, color);
		}
	}

}
