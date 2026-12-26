package com.wwaypoints.client;

import com.wwaypoints.client.label.compose.IconElement;
import com.wwaypoints.client.label.compose.LabelComposition;
import com.wwaypoints.client.label.compose.LabelCompositions;
import com.wwaypoints.client.label.preset.BuiltInPresets;
import com.wwaypoints.client.label.preset.LabelGlobals;
import com.wwaypoints.client.sharing.ReceivedLabelAppearance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModConfig {
	public enum WaypointMenuSortOrder {
		PROXIMITY,
		ALPHABETICAL,
		CUSTOM
	}

	public enum WaypointRenderMode {
		ALL,
		LABELS_ONLY,
		BLOCKS_ONLY,
		NONE
	}

	public enum LabelStyle {
		TEXT,
		ICON
	}

	public enum LabelBillboardMode {
		CAMERA,
		FIXED
	}

	public enum LabelItemTransform {
		GUI,
		FIXED,
		GROUND
	}

	public enum UiAnimationMode {
		ALL,
		REDUCED,
		NONE
	}

	/**
	 * Legacy config field (no longer user-configurable via UI).
	 * Rendering uses a very large hard cap in {@link com.wwaypoints.client.WaypointWorldRenderer} for sanity/perf.
	 */
	public double maxWaypointRenderDistance = 16384.0;
	public WaypointRenderMode waypointRenderMode = null;
	public boolean renderThroughWalls = false;
	/** When ON, block highlights use the target block's voxel model instead of a full cube. */
	public boolean useBlockModel = true;

	public LabelStyle labelStyle = LabelStyle.TEXT;
	public boolean colorLabels = false;

	/** Default label type for newly created waypoints. */
	public Waypoint.LabelType defaultLabelType = Waypoint.LabelType.INITIAL;
	/** Default icon label mode for newly created waypoints. */
	public Waypoint.IconLabelMode defaultIconLabelMode = Waypoint.IconLabelMode.BLOCK;

	/** When ON (default), initial labels force-uppercase the displayed letter. */
	public boolean initialAlwaysCapitalize = true;
	/** When ON (default), initial labels use a square background instead of a rectangle. */
	public boolean initialSquareBackground = true;

	/** Fallback icon id used when an ICON label can't resolve its icon (e.g. "minecraft:grass_block"). */
	public String labelIconFallbackId = "minecraft:grass_block";

	/**
	 * Label stylist preview name for TEXT labels.
	 * Empty means "use built-in sample name".
	 */
	public String labelTextDefaultName = "";

	/** Pinned block icons for the icon picker UI (item ids, e.g. "minecraft:grass_block"). */
	public List<String> pinnedBlockIcons = new ArrayList<>();
	/** Pinned custom icon filenames for the custom icon picker UI. */
	public List<String> pinnedCustomIcons = new ArrayList<>();

	/**
	 * Feature tags are always-on when their feature is enabled (e.g. Death Waypoints / Hoplite).
	 * They are not user-hideable or user-editable.
	 */
	/** Master switch for all Hoplite-related features. */
	public boolean hopliteEnabled = true;
	public boolean hoplitePartyManagement = true;
	public boolean hopliteNewWaypointsToParty = true;
	public boolean hopliteAllowPartyWarp = true;
	/** Remembered color for the local player's transient username folder in Party Folders. */
	public int hoplitePartyPersonalFolderColor = 0xB15AE9;
	public String hopliteLinkedPartyId = "";
	/** Account-scoped links; the legacy scalar remains for read compatibility only. */
	public Map<String, String> hopliteLinkedPartyIds = new HashMap<>();
	public enum DefaultColorRule {
		FIXED,
		RANDOM,
		INHERIT
	}

	/** Retired creation preferences are round-tripped for existing settings exports only. */
	@com.google.gson.annotations.SerializedName("singleWaypointDefaults")
	public com.google.gson.JsonElement legacySingleWaypointDefaults;
	@com.google.gson.annotations.SerializedName("clumpDefaults")
	public com.google.gson.JsonElement legacyClumpDefaults;
	@com.google.gson.annotations.SerializedName("groupDefaults")
	public com.google.gson.JsonElement legacyGroupDefaults;
	@com.google.gson.annotations.SerializedName("defaultsMode")
	public com.google.gson.JsonElement legacyDefaultsMode;

	public static final class HopliteAppearance {
		public Waypoint.DisplayMode displayMode = Waypoint.DisplayMode.BOTH;
		public Waypoint.LabelType labelType = Waypoint.LabelType.INITIAL;
		public DefaultColorRule colorRule = DefaultColorRule.FIXED;
		public int fixedColorRgb = 0xFFFFFF;
		public String iconId = "minecraft:grass_block";

		public boolean showDistance = true;
		public boolean blockThroughWalls = false;

		/** Null means "use built-in default for this special waypoint type". */
		public Float labelFadeStartBlocks = null;
		/** Null means "use built-in default for this special waypoint type". */
		public Float labelFadeEndBlocks = null;

		public int outlineOpacityPercent = -1;
		public int fillOpacityPercent = -1;
		public Float outlineThickness = null;
		public Float iconScale = null;
		public LabelComposition labelComposition = null;
		public LabelGlobals labelGlobals = null;
		public String customIconFile = "";
		public String waypointName = "";
	}

	public HopliteAppearance hopliteSupplyDropAppearance = defaultHopliteSupplyDropAppearance();
	public HopliteAppearance hopliteAutoPickAppearance = defaultHopliteAutoPickAppearance();

	/** Appearance defaults for auto-created death waypoints. */
	public HopliteAppearance deathWaypointAppearance = defaultDeathWaypointAppearance();

	/**
	 * Default behavior for newly created death waypoints.
	 * When null/missing, defaults to ON (preserves legacy behavior).
	 */
	public Boolean deathWaypointDeleteOnArrivalDefault = null;

	/**
	 * Default behavior for newly created Hoplite auto supply drop waypoints.
	 * When null/missing, defaults to ON (preserves legacy behavior).
	 */
	public Boolean hopliteSupplyDropDeleteOnArrivalDefault = null;

	/**
	 * Default behavior for newly created Hoplite auto pick waypoints.
	 * When null/missing, defaults to ON (preserves legacy behavior).
	 */
	public Boolean hopliteAutoPickDeleteOnArrivalDefault = null;

	public static final class PerWaypointEditorCustomization {
		public Boolean quickLabelFadeRange = false;
		public boolean quickBlockThroughWalls = true;
		public boolean quickOutlineOpacity = true;
		public boolean quickFillOpacity = true;
		public boolean quickOutlineThickness = false;
	}

	public PerWaypointEditorCustomization perWaypointEditor = new PerWaypointEditorCustomization();

	/** 0-100; how dark the menu backdrop is behind wWaypoints screens. */
	public int menuBackgroundDarknessPercent = 50;

	/** Controls UI motion. ALL is the default, REDUCED keeps legacy motion, NONE snaps UI changes. */
	public UiAnimationMode uiAnimationMode = UiAnimationMode.ALL;
	public NotificationPreferences notificationPreferences = new NotificationPreferences();
	/** Retired section-collapse keys, round-tripped for compatibility; settings sections stay expanded. */
	public java.util.Set<String> collapsedSettingsSections = new java.util.LinkedHashSet<>();
	/** Local label appearance preference for received waypoints and shared folder members. */
	public ReceivedLabelAppearance receivedLabelAppearance = ReceivedLabelAppearance.EXACT;

	/** Last folder used by Import/Export screen native dialogs. */
	public String importExportLastFolder = "";

	/** Waypoints menu list ordering. When null/missing, defaults to PROXIMITY. */
	public WaypointMenuSortOrder waypointMenuSortOrder = null;

	/** 0-100; label background opacity */
	public int labelOpacityPercent = 50;

	public static HopliteAppearance defaultHopliteSupplyDropAppearance() {
		HopliteAppearance a = new HopliteAppearance();
		a.displayMode = Waypoint.DisplayMode.LABEL_ONLY;
		a.labelType = Waypoint.LabelType.STYLIST;
		a.colorRule = DefaultColorRule.FIXED;
		a.fixedColorRgb = 0xFFAA00;
		a.iconId = "minecraft:grass_block";
		a.customIconFile = "supply_drop.png";
		a.waypointName = "Supply Drop <#>";
		a.showDistance = true;
		a.blockThroughWalls = false;
		a.labelFadeStartBlocks = (float) WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_START_BLOCKS;
		a.labelFadeEndBlocks = (float) WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_END_BLOCKS;
		a.outlineOpacityPercent = 0;
		a.fillOpacityPercent = 0;
		a.labelComposition = defaultSpecialIconComposition(IconElement.Source.CUSTOM, "minecraft:grass_block", "supply_drop.png");
		a.labelGlobals = defaultSpecialIconGlobals(a.labelFadeStartBlocks, a.labelFadeEndBlocks);
		return a;
	}

	public static HopliteAppearance defaultHopliteAutoPickAppearance() {
		HopliteAppearance a = new HopliteAppearance();
		a.displayMode = Waypoint.DisplayMode.BOTH;
		a.labelType = Waypoint.LabelType.STYLIST;
		a.colorRule = DefaultColorRule.FIXED;
		a.fixedColorRgb = 0x8B5A2B;
		a.iconId = "wwaypoints:autopick";
		a.customIconFile = "autopick.png";
		a.waypointName = "AutoPick";
		a.showDistance = true;
		a.blockThroughWalls = true;
		a.labelFadeStartBlocks = (float) WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_START_BLOCKS;
		a.labelFadeEndBlocks = (float) WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_END_BLOCKS;
		a.labelComposition = defaultSpecialIconComposition(IconElement.Source.CUSTOM, "minecraft:grass_block", "autopick.png");
		a.labelGlobals = defaultSpecialIconGlobals(a.labelFadeStartBlocks, a.labelFadeEndBlocks);
		return a;
	}

	public static HopliteAppearance defaultDeathWaypointAppearance() {
		HopliteAppearance a = new HopliteAppearance();
		a.displayMode = Waypoint.DisplayMode.LABEL_ONLY;
		a.labelType = Waypoint.LabelType.STYLIST;
		a.colorRule = DefaultColorRule.FIXED;
		a.fixedColorRgb = 0xC8C8C8;
		a.iconId = "minecraft:grass_block";
		a.waypointName = "\u2620 <status> Death";
		a.showDistance = true;
		a.blockThroughWalls = false;
		a.labelFadeStartBlocks = (float) WaypointFadeDefaults.DEATH_LABEL_FADE_START_BLOCKS;
		a.labelFadeEndBlocks = (float) WaypointFadeDefaults.DEATH_LABEL_FADE_END_BLOCKS;
		a.outlineOpacityPercent = 0;
		a.fillOpacityPercent = 0;
		a.labelComposition = defaultSpecialIconComposition(IconElement.Source.FIRST_LETTER, "minecraft:grass_block", "");
		a.labelGlobals = defaultSpecialIconGlobals(a.labelFadeStartBlocks, a.labelFadeEndBlocks);
		return a;
	}

	private static LabelComposition defaultSpecialIconComposition(IconElement.Source source, String iconId, String customIconFile) {
		LabelComposition comp = BuiltInPresets.compositionFor("builtin.icon");
		if (comp == null) {
			comp = LabelCompositions.defaultComposition();
		}
		if (comp.icon != null) {
			comp.icon.source = source != null ? source : IconElement.Source.FIRST_LETTER;
			comp.icon.iconId = iconId != null && !iconId.isBlank() ? iconId : "minecraft:grass_block";
			comp.icon.customIconFile = customIconFile != null ? customIconFile : "";
			comp.icon.capitalizeInitial = true;
		}
		return comp;
	}

	private static LabelGlobals defaultSpecialIconGlobals(Float fadeStart, Float fadeEnd) {
		LabelGlobals globals = BuiltInPresets.globalsFor("builtin.icon");
		if (globals == null) {
			globals = new LabelGlobals();
		}
		globals.labelFadeStartBlocks = fadeStart;
		globals.labelFadeEndBlocks = fadeEnd;
		return globals;
	}
	/** Label background padding in pixels */
	public float labelBgPad = 1.0f;
	/** Scale multiplier for main label content (text/icon) inside the label box. */
	public float labelContentScale = 1.0f;
	/** Scale multiplier for distance text inside the distance box. */
	public float distanceContentScale = 1.0f;
	/** Label height above waypoint, in blocks */
	public float labelEyeOffset = 2.5f;
	/** Group member render distance cutoff, in blocks */
	public float groupCollapseDistance = 32.0f;

	/** When enabled, labels show distance below the label (e.g. "1.0K"). */
	public boolean showDistance = true;

	/** When OFF, distance text fades out within 16 blocks instead of always staying fully visible. */
	public boolean alwaysShowDistance = true;

	/**
	 * Legacy hide-waypoints threshold. Kept for old config compatibility.
	 * Use {@link #hideWaypointCycleThresholds} for the keybind cycle.
	 * 0 = hide everything.
	 */
	public int hideWaypointsDistanceThreshold = 0;
	/**
	 * Hide Waypoints keybind cycle.
	 * -1 = show all, 0 = hide all, positive values = show within that many blocks.
	 */
	public int[] hideWaypointCycleThresholds = new int[]{-1, 0};

	/** Retired clump preference, preserved only for settings round trips. */
	@com.google.gson.annotations.SerializedName("clumpEditDefault")
	public com.google.gson.JsonElement legacyClumpEditDefault;

	public enum RandomColorsMode {
		OFF,
		ON,
		CLUMPS_ONLY
	}

	/** Controls how colors are chosen for newly created waypoints/clumps. */
	public RandomColorsMode randomColorsMode = RandomColorsMode.ON;

	/** Saved preview color from Label Stylist (0xRRGGBB). -1 means unset (use white). */
	public int labelStylistPreviewColorRgb = 0x4CA2FF;

	/** The label composition used for the Label Composer. Null until first use. */
	public LabelComposition defaultLabelComposition = null;
	/** Client-wide My Presets entry currently edited by the Label Stylist. */
	public String activeLabelPresetId = "";

	public boolean ensureLabelComposition() {
		if (this.defaultLabelComposition == null) {
			this.defaultLabelComposition = LabelCompositions.fromLegacy(this);
			return true;
		} else {
			return false;
		}
	}

	/**
	 * Legacy storage flag. Waypoint-related screens now always use the configured,
	 * resolution-aware menu scale.
	 */
	public boolean ignoreMinecraftGuiScale = true;
	/**
	 * Reference GUI scale preset for waypoint screens.
	 * 1 = Small, 2 = Medium, 3 = Large.
	 */
	public float waypointMenuGuiScale = 2.0f;
	public boolean matchOneClientTheme = true;

	/** Hoplite: auto-create a temporary waypoint from "supply drop" chat messages. */
	public boolean hopliteAutoSupplyDropWaypoints = true;

	/** Hoplite: Trapper Auto Pickaxe creates/updates a waypoint at the mining endpoint. */
	public boolean hopliteAutoPickCreatesWaypoint = true;

	/**
	 * Legacy storage flag. Sneak targeting for Quick Waypoint / clump painting now always ignores
	 * foliage blocks like short grass, tall grass, and flowers.
	 */
	public Boolean targetIgnoresFoliage = null;

	/** When ON, dying creates a temporary waypoint at your death location. */
	public boolean deathWaypoints = false;

	/** Maximum number of death waypoints to keep per-dimension (range: 1 - 32). */
	public int deathWaypointLimit = 8;

	/**
	 * Tracks death waypoints that were automatically hidden when {@link #deathWaypoints} was turned OFF,
	 * so we can unhide them when it is turned back ON.
	 */
	public java.util.ArrayList<String> deathWaypointsAutoHiddenIds = new java.util.ArrayList<>();

	/**
	 * Fade out waypoints/labels when you're very close.
	 * Value is the distance (blocks) where fade starts; at 0 blocks it's fully invisible.
	 */
	public float waypointFadeOutRange = 1.5f;

	/**
	 * Legacy label fade setting.
	 * Replaced by {@link #labelFadeStartBlocks} + {@link #labelFadeEndBlocks}.
	 */
	public float labelFadeOutRange = 1.0f;

	/**
	 * Label fade start distance in blocks (fully visible at/after this distance).
	 * When null/missing, derived from {@link #labelFadeOutRange} for migration.
	 */
	public Float labelFadeStartBlocks = null;

	/**
	 * Label fade end distance in blocks (fully invisible at/before this distance).
	 * When null/missing, derived from {@link #labelFadeOutRange} for migration.
	 */
	public Float labelFadeEndBlocks = null;

	/** When ON, Label Stylist dragging ignores horizontal movement. */
	public boolean labelStylistAlwaysCenterHorizontally = true;

	/** When ON, closing the Label Stylist recenters the full composition. */
	public boolean labelStylistCenterWhenDone = true;

	/** Controls how aggressively waypoint visuals shrink with distance. */
	public double waypointScaleExponent = 0.30;
	/** Distance (blocks) at which the label renders at its baseline 1.0× size. */
	public double labelScaleRefDistance = 5.0;
	/** Hard cap on rendered label icon size in pixels (clamps close-up growth). */
	public int labelIconMaxPx = 32;
	/** Floor on rendered label icon size in pixels (prevents far labels disappearing). */
	public int labelIconMinPx = 4;
	/**
	 * Size-adaptive floor: labels never shrink below this fraction of their natural composition
	 * height. Lets tiny waypoints stay readable far away while big waypoints can still shrink.
	 * 0.0 = disabled (only absolute labelIconMinPx applies); 1.0 = labels never shrink at all.
	 */
	public double labelMinScaleFraction = 0.0;
	/** Size-adaptive curve strength: bigger compositions shrink more aggressively at distance. */
	public double labelSizeAdaptStrength = 0.15;
	/** When ON, the distance scale never exceeds 1.0× (Xaero-style flat close-up). */
	public boolean labelScaleNearClamp = false;

	/** Saved tuning slots for /wwscale overlay (A/B/C/D). Each slot stores all six scale knobs. */
	public ScaleSlot[] scaleSlots = new ScaleSlot[]{ new ScaleSlot(), new ScaleSlot(), new ScaleSlot(), new ScaleSlot() };

	/** Save migration version applied to this config. 0/missing means pre-0.6.0 data may still need migration. */
	public int saveMigrationVersion = 0;
	/** Raw pre-0.6.0 Colored Labels value, captured before config normalization clears colorLabels. */
	public Boolean legacyColorLabelsForPresetMigration = null;

	/** One-shot migration flag: when false, the preset store gets cleared and reseeded with Small/Medium/Big. */
	public boolean presetsMigratedToSizes = false;
	/** Second one-shot migration: reinstalls Small/Medium/Big with per-preset scale curves. */
	public boolean presetsMigratedToPerPresetCurves = false;
	/** Targeted, NON-destructive migration: updates only scale-curve fields on built-in-tagged presets. */
	public boolean scaleCurvesTunedV3 = false;
	/** V4 retune: curves now compensate for typical per-element scales of each preset. */
	public boolean scaleCurvesTunedV4 = false;
	/** V5 retune: migration now matches presets by NAME too (builtInId is stripped on Use). */
	public boolean scaleCurvesTunedV5 = false;
	/** V6 migration: installs anchor arrays on Small/Medium/Big presets. */
	public boolean scaleAnchorsInstalledV1 = false;
	/** V7 migration: re-applies anchors with user-tuned shipping values. */
	public boolean scaleAnchorsInstalledV2 = false;
	/** Migration flag: anchor system switched from target-px to percent multiplier. */
	public boolean universalAnchorPercentMigrated = false;

	/**
	 * Universal scale curve: target rendered label height (px) at each of the 7 distance buckets
	 * defined by {@link #UNIVERSAL_ANCHOR_DISTANCES}. ONE table, applies to every label. The
	 * renderer scales each label so its total rendered height matches this target — composition
	 * element scales then control proportions within the label only.
	 */
	public static final int[] UNIVERSAL_ANCHOR_DISTANCES = new int[]{1, 5, 20, 100, 1000, 10000, 100000};
	/** Stored as percent: 100 = 1.0× multiplier on natural label size at that distance. */
	public int[] universalAnchorSizes = new int[]{100, 50, 30, 20, 15, 10, 10};

	public static class ScaleSlot {
		public boolean filled = false;
		public double exp = 0.14;
		public double refDistance = 50.0;
		public int maxPx = 26;
		public int minPx = 6;
		public double sizeAdaptStrength = 0.0;
		public boolean nearClamp = false;
	}

	/**
	 * When enabled, waypoint label scaling ignores in-session FOV changes (e.g., zoom mods) so waypoints can be zoomed.
	 * Default OFF: behavior follows current FOV.
	 */
	public boolean ignoreFov = false;
	/** Baseline FOV (degrees) used when {@link #ignoreFov} is ON. */
	public float ignoreFovBaselineDeg = 70.0f;

	/** 0-100 */
	public int outlineOpacityPercent = 100;
	/** 0-100 */
	public int fillOpacityPercent = 10;

	/** Line width, in pixels-ish. */
	public float outlineThickness = 2.0f;

	/** Label icon scale multiplier. */
	public float iconScale = 1.0f;

	/** When enabled, render a drop shadow behind world label text. */
	public Boolean labelTextShadow = true;
	/** 0-100; shadow opacity relative to main text alpha. */
	public int labelTextShadowOpacityPercent = 70;
	/** Multiply RGB by this for colored-mode shadow. */
	public float labelTextShadowDarkenMul = 0.30f;

	// DEBUG LABELS (tuning for icon billboards)
	/** Unlocks advanced label-tuning controls; does not affect rendering. */
	public boolean debugLabels = false;
	public boolean debugLabelScaleWithDistance = true;
	public boolean debugLabelUseConjugateRotation = false;
	public LabelBillboardMode debugLabelBillboardMode = LabelBillboardMode.CAMERA;
	public LabelItemTransform debugLabelItemTransform = LabelItemTransform.GUI;
	public float debugLabelBaseScale = 0.0025f;
	public float debugLabelScaleMin = 0.0f;
	public float debugLabelScaleMax = 0.0f;
	public float debugLabelDistanceMin = 5.0f;
	public float debugLabelDistanceMax = 2048.0f;
	public float debugLabelDistanceExponent = 1.0f;
	public float debugLabelIconSizePixels = 16.0f;
	public int debugLabelBgOpacity = 140;
	public float debugLabelBgPad = 2.0f;
	public float debugLabelEyeOffset = 2.5f;
	public float debugLabelYawOffset = 0.0f;
	public float debugLabelPitchOffset = 0.0f;
	public int debugLabelOverlapFrontBgOpacity = 128;
	public float debugLabelOverlapFrontBgPad = 0.0f;
	public int debugLabelOverlapBackBgOpacity = 87;
	public float debugLabelOverlapBackScale = 0.88f;
	public int debugLabelOverlapBackDimAlpha = 66;
}
