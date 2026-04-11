package com.wwaypoints.client;

import java.util.ArrayList;
import java.util.List;

public class WwConfig {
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

	public enum TrapRenderMode {
		OUTLINE,
		FILLED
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

	/**
	 * Legacy config field (no longer user-configurable via UI).
	 * Rendering uses a very large hard cap in {@link com.wwaypoints.client.WaypointWorldRenderer} for sanity/perf.
	 */
	public double maxWaypointRenderDistance = 16384.0;
	public double maxTrapRenderDistance = 128.0;
	public int trapRevealRadius = 32;
	public boolean trapInternalsOnlyInsideReveal = true;
	public TrapRenderMode trapRenderMode = TrapRenderMode.OUTLINE;
	public float trapOpacity = 0.35f;

	public WaypointRenderMode waypointRenderMode = null;
	public boolean renderThroughWalls = false;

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

	/**
	 * Feature tags are always-on when their feature is enabled (e.g. Death Waypoints / Hoplite).
	 * They are not user-hideable or user-editable.
	 */
	/** Master switch for all Hoplite-related features. */
	public boolean hopliteEnabled = true;
	/** Hoplite Party Link sync over /pc chat payloads. */
	public boolean partyLinkEnabled = false;
	/** Party Link: send local updates to party chat payloads. */
	public boolean partyLinkSendEnabled = true;
	/** Party Link: legacy receive toggle (kept for migration, always treated as ON). */
	public boolean partyLinkReceiveEnabled = true;
	public enum PartyLinkCooldownMode {
		NON,
		VIP,
		VIP_FAST,
		/** Legacy config compatibility only; treated as NON. */
		CUSTOM
	}
	/** Party Link send pacing profile. */
	public PartyLinkCooldownMode partyLinkCooldownMode = PartyLinkCooldownMode.NON;
	/** Party Link custom send pacing in ms when cooldown mode is CUSTOM (0-5000). */
	public int partyLinkCustomCooldownMs = 3050;
	/** Party Link rank mode for send-rate pacing. false=NON, true=VIP. Legacy migration field. */
	public boolean partyLinkRankVip = false;
	/** Party Link: hide outgoing payload command previews in chat. */
	public boolean partyLinkHidePayloads = true;
	/** Party Link: show live payload send progress in chat overlay. */
	public boolean partyLinkPayloadProgress = false;
	/** Party Link: play sounds for inbound sync/control events. */
	public boolean partyLinkReceiveSoundNotifications = true;
	/**
	 * Party Link: include lightweight nick-signature reinforcement in identity frames.
	 * Forced ON (the UI toggle was removed); this legacy config field is kept for migration.
	 */
	public boolean partyLinkNickSignature = true;
	/** Deprecated (removed UI/feature): kept for config migration compatibility. */
	public boolean partyLinkHideBackgroundSync = true;
	/** Deprecated (removed UI/feature): kept for config migration compatibility. */
	public boolean partyLinkReceiveChatNotifications = false;
	/** Party Link: legacy receive notify toggle (migration compatibility). */
	public boolean partyLinkReceiveNotifications = true;
	/** Party Link mode: false=MANUAL (default), true=AUTO. */
	public boolean partyLinkAutoMode = false;

	public enum DefaultColorRule {
		FIXED,
		RANDOM,
		INHERIT
	}

	public static final class TypeDefaults {
		public Waypoint.DisplayMode displayMode = Waypoint.DisplayMode.BOTH;
		public Waypoint.LabelType labelType = Waypoint.LabelType.INITIAL;
		public DefaultColorRule colorRule = DefaultColorRule.RANDOM;
		/** Used when {@link #colorRule} is FIXED. */
		public int fixedColorRgb = 0xFFFFFF;
		/** Default block icon id when using ICON labels (e.g. "minecraft:grass_block"). */
		public String iconId = "minecraft:grass_block";

		/**
		 * When OFF (default), label-related defaults pull from the Label Stylist for:
		 * Label type, Total scale, and Show distance.
		 */
		public boolean overrideLabelStylist = false;

		public boolean showDistance = true;
		public boolean blockThroughWalls = false;

		/** UI state: when ON, show niche defaults. */
		public boolean extraOptions = false;

		/** -1 means "use global default". */
		public int outlineOpacityPercent = -1;
		/** -1 means "use global default". */
		public int fillOpacityPercent = -1;
		/** Null means "use global default". */
		public Float outlineThickness = null;
		/** Null means "use global default". */
		public Float iconScale = null;
		/** Null means "use global default". */
		public Float labelEyeOffset = null;
		/** Null means "use global default". */
		public Float labelFadeStartBlocks = null;
		/** Null means "use global default". */
		public Float labelFadeEndBlocks = null;
	}

	public TypeDefaults singleWaypointDefaults = defaultSingleWaypointDefaults();
	public TypeDefaults clumpDefaults = defaultClumpDefaults();
	public TypeDefaults groupDefaults = defaultGroupDefaults();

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
		public boolean quickShowDistance = false;
		public Boolean quickLabelFadeRange = false;
		public boolean quickLabelScale = false;
		public boolean quickBlockThroughWalls = true;
		public boolean quickOutlineOpacity = true;
		public boolean quickFillOpacity = true;
		public boolean quickOutlineThickness = false;
	}

	public PerWaypointEditorCustomization perWaypointEditor = new PerWaypointEditorCustomization();

	/** 0-100; how dark the menu backdrop is behind wWaypoints screens. */
	public int menuBackgroundDarknessPercent = 50;

	/** Last folder used by Import/Export screen native dialogs. */
	public String importExportLastFolder = "";

	/** Waypoints menu list ordering. When null/missing, defaults to PROXIMITY. */
	public WaypointMenuSortOrder waypointMenuSortOrder = null;

	/** 0-100; label background opacity */
	public int labelOpacityPercent = 50;

	private static TypeDefaults defaultSingleWaypointDefaults() {
		TypeDefaults d = new TypeDefaults();
		d.displayMode = Waypoint.DisplayMode.BOTH;
		d.labelType = Waypoint.LabelType.INITIAL;
		d.colorRule = DefaultColorRule.RANDOM;
		d.showDistance = true;
		d.blockThroughWalls = false;
		return d;
	}

	private static TypeDefaults defaultClumpDefaults() {
		TypeDefaults d = defaultSingleWaypointDefaults();
		d.displayMode = Waypoint.DisplayMode.BOTH;
		return d;
	}

	private static TypeDefaults defaultGroupDefaults() {
		TypeDefaults d = defaultSingleWaypointDefaults();
		d.displayMode = Waypoint.DisplayMode.LABEL_ONLY;
		d.labelType = Waypoint.LabelType.TEXT;
		d.colorRule = DefaultColorRule.RANDOM;
		return d;
	}

	public static HopliteAppearance defaultHopliteSupplyDropAppearance() {
		HopliteAppearance a = new HopliteAppearance();
		a.displayMode = Waypoint.DisplayMode.LABEL_ONLY;
		a.labelType = Waypoint.LabelType.TEXT;
		a.colorRule = DefaultColorRule.FIXED;
		a.fixedColorRgb = 0xFFAA00;
		a.iconId = "minecraft:grass_block";
		a.showDistance = true;
		a.blockThroughWalls = false;
		a.labelFadeStartBlocks = (float) WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_START_BLOCKS;
		a.labelFadeEndBlocks = (float) WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_END_BLOCKS;
		a.outlineOpacityPercent = 0;
		a.fillOpacityPercent = 0;
		return a;
	}

	public static HopliteAppearance defaultHopliteAutoPickAppearance() {
		HopliteAppearance a = new HopliteAppearance();
		a.displayMode = Waypoint.DisplayMode.BOTH;
		a.labelType = Waypoint.LabelType.ICON;
		a.colorRule = DefaultColorRule.FIXED;
		a.fixedColorRgb = 0x8B5A2B;
		a.iconId = "wwaypoints:autopick";
		a.showDistance = true;
		a.blockThroughWalls = true;
		a.labelFadeStartBlocks = (float) WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_START_BLOCKS;
		a.labelFadeEndBlocks = (float) WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_END_BLOCKS;
		return a;
	}

	public static HopliteAppearance defaultDeathWaypointAppearance() {
		HopliteAppearance a = new HopliteAppearance();
		a.displayMode = Waypoint.DisplayMode.LABEL_ONLY;
		a.labelType = Waypoint.LabelType.INITIAL;
		a.colorRule = DefaultColorRule.FIXED;
		a.fixedColorRgb = 0xC8C8C8;
		a.iconId = "minecraft:grass_block";
		a.showDistance = true;
		a.blockThroughWalls = false;
		a.labelFadeStartBlocks = (float) WaypointFadeDefaults.DEATH_LABEL_FADE_START_BLOCKS;
		a.labelFadeEndBlocks = (float) WaypointFadeDefaults.DEATH_LABEL_FADE_END_BLOCKS;
		a.outlineOpacityPercent = 0;
		a.fillOpacityPercent = 0;
		return a;
	}
	/** Label background padding in pixels */
	public float labelBgPad = 1.0f;
	/** Scale multiplier for main label content (text/icon) inside the label box. */
	public float labelContentScale = 1.0f;
	/** Scale multiplier for distance text inside the distance box. */
	public float distanceContentScale = 0.80f;
	/** Label height above waypoint, in blocks */
	public float labelEyeOffset = 2.6000001f;
	/** Group member render distance cutoff, in blocks */
	public float groupCollapseDistance = 32.0f;

	/** When enabled, labels show distance below the label (e.g. "1.0K"). */
	public boolean showDistance = true;

	/** When OFF, distance text fades out within 16 blocks instead of always staying fully visible. */
	public boolean alwaysShowDistance = true;

	/**
	 * When the Hide Waypoints keybind is active, only render waypoints within this many blocks.
	 * 0 = hide everything.
	 */
	public int hideWaypointsDistanceThreshold = 0;

	/** When creating a new clump, set its "Edit Clump" state (open/closed) to this value. */
	public boolean clumpEditDefault = true;

	public enum RandomColorsMode {
		OFF,
		ON,
		CLUMPS_ONLY
	}

	/** Controls how colors are chosen for newly created waypoints/clumps. */
	public RandomColorsMode randomColorsMode = RandomColorsMode.ON;

	/** Saved preview color from Label Stylist (0xRRGGBB). -1 means unset (use white). */
	public int labelStylistPreviewColorRgb = 0xFFFFFF;

	/**
	 * When enabled, waypoint-related screens ignore Minecraft's GUI scale and use the configured scale instead.
	 * Default OFF: screens follow Minecraft's GUI scale.
	 */
	public boolean ignoreMinecraftGuiScale = true;
	/**
	 * Desired GUI scale to use for waypoint screens when {@link #ignoreMinecraftGuiScale} is ON.
	 * Range: 1 - 5 (smaller = more screen space).
	 */
	public float waypointMenuGuiScale = 2.0f;

	/** Hoplite: auto-create a temporary waypoint from "supply drop" chat messages. */
	public boolean hopliteAutoSupplyDropWaypoints = true;

	/** Hoplite: Trapper Auto Pickaxe creates/updates a waypoint at the mining endpoint. */
	public boolean hopliteAutoPickCreatesWaypoint = true;

	/**
	 * When ON (default), sneak targeting for Quick Waypoint / clump painting ignores foliage blocks
	 * like short grass, tall grass, and flowers (so the block behind is targeted instead).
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

	/** When ON (default), placing a sign opens the sign editor GUI. */
	public boolean signGuiPopup = true;

	/**
	 * When ON, enables toggle-sneak improvements such as preserving toggle-sneak while screens are open and
	 * improved right click interactions while toggle-sneaking.
	 */
	public boolean toggleSneakImprovements = true;

	/**
	 * When ON, pressing the normal Sneak key while Toggle Sneak is enabled will cancel Toggle Sneak on release.
	 * Default OFF.
	 */
	public boolean sneakKeybindOverrides = false;

	/**
	 * When ON (default), show a persistent "Toggle Sneak Enabled" indicator above the hotbar while crawling with Toggle Sneak enabled.
	 */
	public boolean crawlToggleSneakIndicator = true;

	/**
	 * Vanilla behavior: effects given with hideParticles=true also hide their HUD icon.
	 * When ON (default), always show effect icons on the HUD regardless of hideParticles.
	 */
	public boolean showHiddenPotionEffectsOnHud = true;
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

	/** Controls how aggressively waypoint visuals shrink with distance. */
	public double waypointScaleExponent = 0.10;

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
	public int fillOpacityPercent = 25;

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
	public float debugLabelEyeOffset = 2.6000001f;
	public float debugLabelYawOffset = 0.0f;
	public float debugLabelPitchOffset = 0.0f;
	public int debugLabelOverlapFrontBgOpacity = 128;
	public float debugLabelOverlapFrontBgPad = 0.0f;
	public int debugLabelOverlapBackBgOpacity = 87;
	public float debugLabelOverlapBackScale = 0.88f;
	public int debugLabelOverlapBackDimAlpha = 66;
}
