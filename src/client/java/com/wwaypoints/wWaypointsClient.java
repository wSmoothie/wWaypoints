package com.wwaypoints;

import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.screen.WaypointListScreen;
import com.wwaypoints.client.screen.WaypointListScreen.CreatePreset;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.GroupData;
import com.wwaypoints.client.FolderData;
import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.WaypointWorldRenderer;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.client.WwConfigStorage;
import com.wwaypoints.client.ClumpData;
import com.wwaypoints.client.WaypointTemplates;
import com.wwaypoints.client.WaypointIcons;
import com.wwaypoints.client.WaypointFadeDefaults;
import com.wwaypoints.client.PartyLinkSync;
import com.wwaypoints.client.screen.PartyLinkEnableConfirmScreen;
import com.wwaypoints.client.mixin.RenderSetupAccessor;
import com.wwaypoints.client.mixin.RenderTypeAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Mth;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

public class wWaypointsClient implements ClientModInitializer {
	private static final Logger LOGGER = LoggerFactory.getLogger("wWaypoints");
	private static final int DEFAULT_NORMAL_COLOR = 0xFFFFFF;
	private static final int DEFAULT_CLUMP_COLOR_OFF = 0x000000;
	private static final String DEFAULT_ICON_ID = "minecraft:grass_block";
	private static final String CHAT_ADD_COMMAND = "wwp_add";
	private static final String DEV_NOTES_TEXT =
		"Purpose: finalize a clean default label setup. Labels now support TEXT or ICON style, include overlap clipping so back labels don’t bleed through, add a full RGB color picker, add optional Color Labels backgrounds, and add group collapse markers beyond the group distance. K opens settings.";
	private static final String DEV_NOTES_TEXT_V2 =
		"Purpose: fix label rendering defaults. Labels now render in-world (xray-style) by default, support per-waypoint label types (None/Text/Icon), and the waypoint menu includes an integrated HSV picker for colors. K opens settings.";
	private static String currentWorldId = "default";
	private static String currentDimensionId = "minecraft:overworld";
	private static String activeDimensionId = "minecraft:overworld";
	private static boolean menuDimensionOverrideActive;
	private static WwConfig config;
	private static KeyMapping createWaypointKey;
	private static KeyMapping openWaypointMenuKey;
	private static KeyMapping openWaypointSettingsKey;
	private static KeyMapping toggleSneakKey;
	private static KeyMapping hideWaypointsKey;
	private static KeyMapping clearUnlockedKey;
	private static KeyMapping signGuiPopupToggleKey;
	private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("wwaypoints", "wwaypoints"));
	private static final KeyMapping.Category KEY_CATEGORY_EXTRAS = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("wwaypoints", "extras"));
	
	public static final WaypointManager waypointManager = new WaypointManager();
	private static final PartyLinkSync partyLinkSync = new PartyLinkSync();
	private static final long PARTY_LINK_AUTO_LOG_INTERVAL_MS = 30_000L;
	private static long lastPartyLinkAutoLogAtMs;

	private static final java.util.Map<String, java.util.Set<String>> FOLDED_GROUP_IDS_BY_CONTEXT = new java.util.HashMap<>();
	private static final java.util.Map<String, java.util.Set<String>> FOLDED_FOLDER_IDS_BY_CONTEXT = new java.util.HashMap<>();
	private static final java.util.Map<String, com.wwaypoints.client.WaypointMenuNavigation.State> WAYPOINT_MENU_NAV_BY_CONTEXT = new java.util.HashMap<>();

	// Session-only cache for quick-waypoint toggles (not persisted).
	private static final java.util.Map<QuickWaypointKey, QuickWaypointSnapshot> QUICK_WAYPOINT_SESSION_CACHE = new java.util.HashMap<>();
	private static volatile boolean toggleSneakEnabled;
	private static boolean toggleSneakNormalKeyWasDown;
	private static boolean toggleSneakCancelArmed;

	private static final Random RANDOM_COLOR_RNG = new Random();

	private static final Pattern XYZ_ONLY = Pattern.compile("^\\s*([+-]?\\d+)\\s+([+-]?\\d+)\\s+([+-]?\\d+)\\s*$");
	// Require an explicit separator so we don't accidentally match things like "x2" in chat.
	private static final Pattern LABEL_X = Pattern.compile("(?i)\\bx\\s*[:=]\\s*([+-]?\\d+)");
	private static final Pattern LABEL_Y = Pattern.compile("(?i)\\by\\s*[:=]\\s*([+-]?\\d+)");
	private static final Pattern LABEL_Z = Pattern.compile("(?i)\\bz\\s*[:=]\\s*([+-]?\\d+)");
	private static final Pattern TRIPLE_INT = Pattern.compile("([+-]?\\d+)\\s*[ ,/|;]+\\s*([+-]?\\d+)\\s*[ ,/|;]+\\s*([+-]?\\d+)");
	private static final Pattern DOUBLE_INT = Pattern.compile("([+-]?\\d+)\\s*[ ,/|;]+\\s*([+-]?\\d+)");

	private static final int HOPLITE_SUPPLY_DROP_Y = 64;
	private static final int HOPLITE_SUPPLY_COLOR = 0xFFAA00;
	private static final double HOPLITE_SUPPLY_DELETE_DIST_SQ = 10.0 * 10.0;

	private static final int DEATH_WAYPOINT_COLOR = 0xC8C8C8;
	private static final double DEATH_WAYPOINT_DELETE_DIST_SQ = 5.0 * 5.0;
	private static final String LATEST_DEATH_WAYPOINT_NAME = "\u2620 Latest Death";
	private static final String OLD_DEATH_WAYPOINT_NAME = "\u2620 Old Death";
	private static final String DEATHS_FOLDER_NAME = "Deaths";
	private static final String DEATHS_FOLDER_ICON_ID = "minecraft:structure_void";
	private static final String DEATHS_FOLDER_ICON_ID_LEGACY = "wwaypoints:deaths_folder";

	public static boolean isSystemDeathsFolder(Waypoint waypoint) {
		return waypoint != null
			&& waypoint.getType() == Waypoint.Type.FOLDER
			&& (DEATHS_FOLDER_ICON_ID.equals(waypoint.getIconId()) || DEATHS_FOLDER_ICON_ID_LEGACY.equals(waypoint.getIconId()));
	}

	private static boolean syncDeathsFolderInManager(WaypointManager mgr, boolean enabled) {
		if (mgr == null) {
			return false;
		}

		java.util.ArrayList<Waypoint> deaths = new java.util.ArrayList<>();
		for (Waypoint wp : mgr.getInternal()) {
			if (wp == null || wp.getType() != Waypoint.Type.NORMAL) continue;
			if (isDeathWaypointLike(wp)) {
				deaths.add(wp);
			}
		}

		Waypoint deathsFolder = null;
		for (Waypoint wp : mgr.getWaypoints()) {
			if (isSystemDeathsFolder(wp)) {
				deathsFolder = wp;
				break;
			}
		}

		if (!enabled || deaths.isEmpty()) {
			if (deathsFolder == null) {
				return false;
			}
			mgr.removeWaypoint(deathsFolder);
			return true;
		}

		boolean changed = false;
		if (deathsFolder == null) {
			deathsFolder = mgr.createEmptyFolder(DEATHS_FOLDER_NAME, DEATH_WAYPOINT_COLOR);
			deathsFolder.setIconId(DEATHS_FOLDER_ICON_ID);
			changed = true;
		} else {
			if (!DEATHS_FOLDER_ICON_ID.equals(deathsFolder.getIconId())) {
				deathsFolder.setIconId(DEATHS_FOLDER_ICON_ID);
				changed = true;
			}
			if (!DEATHS_FOLDER_NAME.equals(deathsFolder.getName())) {
				deathsFolder.setName(DEATHS_FOLDER_NAME);
				changed = true;
			}
			if ((deathsFolder.getColor() & 0xFFFFFF) != (DEATH_WAYPOINT_COLOR & 0xFFFFFF)) {
				deathsFolder.setColor(DEATH_WAYPOINT_COLOR);
				changed = true;
			}
		}

		FolderData data = mgr.getFolderData(deathsFolder.getId());
		if (data != null) {
			for (String memberId : new java.util.ArrayList<>(data.getMemberIds())) {
				if (memberId == null) continue;
				Waypoint member = mgr.getById(memberId);
				if (member == null || member.getType() != Waypoint.Type.NORMAL || !isDeathWaypointLike(member)) {
					mgr.removeWaypointFromFolder(memberId);
					changed = true;
				}
			}
		}

		for (Waypoint wp : deaths) {
			if (wp == null) continue;
			if (!deathsFolder.getId().equals(mgr.getFolderIdForWaypoint(wp.getId()))) {
				mgr.addMemberToFolder(deathsFolder, wp);
				changed = true;
			}
		}

		return changed;
	}

	private static boolean lastPlayerDead;
	private static boolean lastDeathScreenOpen;
	private static BlockPos lastAlivePos;
	private static GlobalPos lastRecordedDeathLocation;
	private static boolean pendingDeathWaypoint;
	private static long pendingDeathAtMs;
	private static BlockPos pendingDeathFallbackPos;
	private static String pendingDeathFallbackDimensionId;
	private static boolean pendingDeathCreatedFromFallback;

	private record InteractionPos(BlockPos pos, boolean targeted) {}
	private record IntMatch(int value, int start, int end) {}
	private record ParsedCoords(int x, Integer y, int z, int start, int end) {}
	private record QuickCreateContainer(String folderId, String groupId) {}

	private static final boolean AUTO_PICK_INCLUDES_START = true;
	private static final long AUTO_PICK_UPDATE_WINDOW_MS = 250L;
	private static final int AUTO_PICK_COLOR_BROWN = 0x8B5A2B;
	private static final String AUTO_PICK_CIVID = "trapper_pickaxe";
	private static final String AUTO_PICK_NAME_PREFIX = "AutoPick x";
	private static final String AUTO_PICK_WAYPOINT_ICON_ID = WaypointIcons.AUTOPICK_ICON_ID;
	private static final String AUTO_PICK_WAYPOINT_ICON_ID_LEGACY = "minecraft:wooden_pickaxe";
	private static final int AUTO_PICK_BLOCKS_MIN = 1;
	private static final int AUTO_PICK_BLOCKS_MAX = 64;

	private static String lastAutoPickWaypointId;
	private static long lastAutoPickCreatedAtMs;
	private static final double AUTO_PICK_CLOSE_DIST_SQ = 1.5 * 1.5; // ~1.5 blocks
	private static final double AUTO_PICK_CLOSE_HYSTERESIS_DIST_SQ = (1.5 * 1.2) * (1.5 * 1.2);
	private static final int AUTO_PICK_CLOSE_CONFIRM_TICKS = 6;
	private static final long AUTO_PICK_CLOSE_FADE_MS = 220L;
	private static final java.util.HashMap<String, AutoPickArrivalState> AUTO_PICK_ARRIVAL_BY_ID = new java.util.HashMap<>();

	private static boolean quickWaypointDown;
	private static long quickWaypointPressedAtMs;
	private static boolean quickWaypointHeld;
	private static long quickWaypointHoverPosLong;
	private static boolean quickWaypointHoverValid;
	private static long quickWaypointLastPaintPosLong;
	private static boolean quickWaypointHasLastPaintPos;
	private static boolean quickWaypointPaintSubtractMode;
	private static boolean quickWaypointPaintSubtractSinglesOnly;
	private static String quickWaypointPaintClumpId;
	private static boolean quickWaypointPaintOwnClump;
	private static boolean quickWaypointPaintDirty;
	private static QuickCreateContainer quickWaypointPaintContainer;
	private static boolean quickWaypointPaintAllowClumpInteraction;
	private static boolean quickWaypointTapPerformed;
	private static long quickWaypointTapPosLong;
	private static QuickWaypointTapResult quickWaypointTapResult = QuickWaypointTapResult.NONE;
	private static final BlockPos.MutableBlockPos TMP_QUICK_POS = new BlockPos.MutableBlockPos();
	private static final BlockPos.MutableBlockPos TMP_QUICK_NEIGHBOR = new BlockPos.MutableBlockPos();
	private static final int[][] NEIGHBOR_OFFSETS_6 = new int[][] {
		{0, 0, -1},
		{0, 0, 1},
		{-1, 0, 0},
		{1, 0, 0},
		{0, -1, 0},
		{0, 1, 0}
	};

	private static void log(String location, String message, Object data) {
		// Dev log removed.
	}

	private static final float RANDOM_HUE_MIN_DELTA = 28.0f;
	private static final float RANDOM_HUE_MIN_DELTA_2 = 16.0f;
	private static final float RANDOM_HUE_JITTER = 8.0f;

	private static final float RANDOM_GREY_V_MIN = 0.15f;
	private static final float RANDOM_GREY_V_MAX = 0.80f;
	private static final float RANDOM_GREY_MIN_V_DELTA = 0.12f;
	private static final float RANDOM_GREY_JITTER = 0.04f;
	private static final float RANDOM_CLUMP_V_MIN_CLUMPS_ONLY = 0.55f;
	private static final float RANDOM_CLUMP_V_MAX_CLUMPS_ONLY = 0.92f;

	private static float lastHue = Float.NaN;
	private static float lastHue2 = Float.NaN;
	private static float lastGreyV = Float.NaN;

	public static int pickNewWaypointColor(Waypoint.Type type) {
		WwConfig cfg = getConfig();
		WwConfig.RandomColorsMode mode = cfg != null && cfg.randomColorsMode != null ? cfg.randomColorsMode : WwConfig.RandomColorsMode.ON;
		boolean isClump = type == Waypoint.Type.CLUMP;
		if (mode == WwConfig.RandomColorsMode.OFF) {
			if (!isClump) {
				return userDefaultSingleColor(cfg);
			}
			return pickOffModeClumpGrey();
		}
		if (mode == WwConfig.RandomColorsMode.CLUMPS_ONLY && !isClump) {
			return userDefaultSingleColor(cfg);
		}
		if (mode == WwConfig.RandomColorsMode.CLUMPS_ONLY && isClump) {
			return pickClumpsOnlyClumpColor();
		}
		return pickOnModeColor(isClump);
	}

	private static int userDefaultSingleColor(WwConfig cfg) {
		if (cfg == null) {
			return DEFAULT_NORMAL_COLOR;
		}
		int rgb = cfg.labelStylistPreviewColorRgb;
		return rgb >= 0 ? (rgb & 0xFFFFFF) : DEFAULT_NORMAL_COLOR;
	}

	private static int pickOffModeClumpGrey() {
		float v = pickGreyVUnbiased();
		return net.minecraft.util.Mth.hsvToRgb(0.0f, 0.0f, v) & 0xFFFFFF;
	}

	private static float pickGreyVUnbiased() {
		float candidate = randomBetween(RANDOM_GREY_V_MIN, RANDOM_GREY_V_MAX);
		if (!Float.isNaN(lastGreyV) && Math.abs(candidate - lastGreyV) < RANDOM_GREY_MIN_V_DELTA) {
			float dir = RANDOM_COLOR_RNG.nextBoolean() ? 1.0f : -1.0f;
			candidate = lastGreyV + dir * RANDOM_GREY_MIN_V_DELTA + randomBetween(-RANDOM_GREY_JITTER, RANDOM_GREY_JITTER);
			candidate = net.minecraft.util.Mth.clamp(candidate, RANDOM_GREY_V_MIN, RANDOM_GREY_V_MAX);
			if (Math.abs(candidate - lastGreyV) < RANDOM_GREY_MIN_V_DELTA) {
				candidate = net.minecraft.util.Mth.clamp(lastGreyV - dir * RANDOM_GREY_MIN_V_DELTA, RANDOM_GREY_V_MIN, RANDOM_GREY_V_MAX);
			}
		}
		lastGreyV = candidate;
		return candidate;
	}

	private static int pickOnModeColor(boolean clump) {
		float hue = pickHueUnbiased();
		float saturation = clump ? randomBetween(0.80f, 1.00f) : randomBetween(0.45f, 0.65f);
		float value = clump ? randomBetween(0.80f, 0.95f) : randomBetween(0.90f, 1.00f);
		return net.minecraft.util.Mth.hsvToRgb(hue / 360.0f, saturation, value) & 0xFFFFFF;
	}

	private static int pickClumpsOnlyClumpColor() {
		float hue = pickHueUnbiased();
		float saturation = randomBetween(0.80f, 1.00f);
		// Extend the existing clump range downward so CLUMPS_ONLY can produce some darker colors without going near-black.
		float value = randomBetween(RANDOM_CLUMP_V_MIN_CLUMPS_ONLY, RANDOM_CLUMP_V_MAX_CLUMPS_ONLY);
		return net.minecraft.util.Mth.hsvToRgb(hue / 360.0f, saturation, value) & 0xFFFFFF;
	}

	private static float pickHueUnbiased() {
		float candidate = RANDOM_COLOR_RNG.nextFloat() * 360.0f;
		if (!Float.isNaN(lastHue)) {
			float d = angularDistanceDeg(candidate, lastHue);
			if (d < RANDOM_HUE_MIN_DELTA) {
				float dir = RANDOM_COLOR_RNG.nextBoolean() ? 1.0f : -1.0f;
				candidate = normalizeHueDeg(lastHue + dir * RANDOM_HUE_MIN_DELTA + randomBetween(-RANDOM_HUE_JITTER, RANDOM_HUE_JITTER));
			}
			if (!Float.isNaN(lastHue2)) {
				float d2 = angularDistanceDeg(candidate, lastHue2);
				if (d2 < RANDOM_HUE_MIN_DELTA_2) {
					float dir2 = RANDOM_COLOR_RNG.nextBoolean() ? 1.0f : -1.0f;
					candidate = normalizeHueDeg(candidate + dir2 * (RANDOM_HUE_MIN_DELTA_2 - d2) + randomBetween(-RANDOM_HUE_JITTER, RANDOM_HUE_JITTER));
				}
			}
			if (angularDistanceDeg(candidate, lastHue) < RANDOM_HUE_MIN_DELTA) {
				float dir = RANDOM_COLOR_RNG.nextBoolean() ? 1.0f : -1.0f;
				candidate = normalizeHueDeg(lastHue + dir * RANDOM_HUE_MIN_DELTA + randomBetween(-RANDOM_HUE_JITTER, RANDOM_HUE_JITTER));
			}
		}
		lastHue2 = lastHue;
		lastHue = candidate;
		return candidate;
	}

	private static float angularDistanceDeg(float a, float b) {
		float delta = Math.abs(a - b);
		return Math.min(delta, 360.0f - delta);
	}

	private static float normalizeHueDeg(float hue) {
		hue = hue % 360.0f;
		if (hue < 0.0f) {
			hue += 360.0f;
		}
		return hue;
	}

	private static float randomBetween(float min, float max) {
		if (max <= min) {
			return min;
		}
		return min + RANDOM_COLOR_RNG.nextFloat() * (max - min);
	}

	private static void tickToggleSneakKeybindOverrides(Minecraft client) {
		WwConfig cfg = getConfig();
		boolean enabled = cfg != null && cfg.toggleSneakImprovements && cfg.sneakKeybindOverrides;

		boolean physicalSneakDown = isPhysicalSneakKeyDown(client);
		if (client != null && client.screen != null) {
			toggleSneakCancelArmed = false;
			toggleSneakNormalKeyWasDown = physicalSneakDown;
			return;
		}
		if (!enabled || !toggleSneakEnabled) {
			toggleSneakCancelArmed = false;
			toggleSneakNormalKeyWasDown = physicalSneakDown;
			return;
		}

		if (!toggleSneakNormalKeyWasDown && physicalSneakDown) {
			toggleSneakCancelArmed = true;
		}
		if (toggleSneakNormalKeyWasDown && !physicalSneakDown && toggleSneakCancelArmed) {
			toggleSneakEnabled = false;
			toggleSneakCancelArmed = false;
			if (client != null && client.options != null && client.options.keyShift != null) {
				client.options.keyShift.setDown(false);
			}
		}
		toggleSneakNormalKeyWasDown = physicalSneakDown;
	}

	private static boolean isPhysicalSneakKeyDown(Minecraft client) {
		if (client == null || client.options == null || client.options.keyShift == null) {
			return false;
		}
		if (client.getWindow() == null) {
			return false;
		}
		try {
			InputConstants.Key key = getCurrentKeyForKeyMapping(client.options.keyShift);
			if (key == null) {
				return false;
			}
			if (key.getType() == InputConstants.Type.MOUSE) {
				int button = key.getValue();
				return button >= 0 && GLFW.glfwGetMouseButton(client.getWindow().handle(), button) == GLFW.GLFW_PRESS;
			}
			if (key.getType() == InputConstants.Type.SCANCODE) {
				return false;
			}
			int code = key.getValue();
			if (code <= 0) {
				return false;
			}
			return InputConstants.isKeyDown(client.getWindow(), code);
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static InputConstants.Key getCurrentKeyForKeyMapping(KeyMapping mapping) {
		if (mapping == null) {
			return null;
		}
		try {
			java.lang.reflect.Field f = KeyMapping.class.getDeclaredField("key");
			f.setAccessible(true);
			Object v = f.get(mapping);
			if (v instanceof InputConstants.Key k) {
				return k;
			}
		} catch (Throwable ignored) {
		}
		try {
			return mapping.getDefaultKey();
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static boolean isVisuallyCrawling(Player player) {
		if (player == null) {
			return false;
		}
		try {
			return player.getPose() == Pose.SWIMMING && player.onGround() && !player.isInWater();
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static void renderToggleSneakIndicator(GuiGraphics guiGraphics) {
		if (guiGraphics == null || !toggleSneakEnabled) {
			return;
		}
		WwConfig cfg = getConfig();
		if (cfg == null || !cfg.toggleSneakImprovements || !cfg.crawlToggleSneakIndicator) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.font == null) {
			return;
		}
		if (!isVisuallyCrawling(mc.player)) {
			return;
		}
		int w = mc.getWindow().getGuiScaledWidth();
		int h = mc.getWindow().getGuiScaledHeight();
		Component text = Component.literal("Toggle Sneak Enabled").withStyle(ChatFormatting.GRAY);
		int x = (w - mc.font.width(text)) / 2;
		int y = h - 59;
		guiGraphics.drawString(mc.font, text, x, y, 0xFF9A9A9A, false);
	}

	private static void displayClientMessage(Minecraft mc, Component message, boolean actionBar) {
		if (mc == null || message == null) {
			return;
		}
		if (mc.getChatListener() != null) {
			if (actionBar) {
				mc.getChatListener().handleOverlay(message);
			} else {
				mc.getChatListener().handleSystemMessage(message, false);
			}
			return;
		}
		if (mc.player != null) {
			mc.player.sendSystemMessage(message);
		}
	}

	public static KeyMapping getCreateWaypointKey() {
		return createWaypointKey;
	}

	public static KeyMapping getOpenWaypointMenuKey() {
		return openWaypointMenuKey;
	}

	public static KeyMapping getOpenWaypointSettingsKey() {
		return openWaypointSettingsKey;
	}

	public static KeyMapping getToggleSneakKey() {
		return toggleSneakKey;
	}

	public static boolean isToggleSneakEnabled() {
		return toggleSneakEnabled;
	}

	public static boolean areToggleSneakImprovementsEnabled() {
		WwConfig cfg = getConfig();
		return cfg != null && cfg.toggleSneakImprovements;
	}

	private static final ThreadLocal<Integer> TOGGLE_SNEAK_INTERACTION_SUPPRESS_DEPTH = ThreadLocal.withInitial(() -> 0);

	public static boolean isToggleSneakInteractionSuppressed() {
		Integer depth = TOGGLE_SNEAK_INTERACTION_SUPPRESS_DEPTH.get();
		return depth != null && depth > 0;
	}

	public static void pushToggleSneakInteractionSuppression() {
		int depth = TOGGLE_SNEAK_INTERACTION_SUPPRESS_DEPTH.get();
		TOGGLE_SNEAK_INTERACTION_SUPPRESS_DEPTH.set(depth + 1);
	}

	public static void popToggleSneakInteractionSuppression() {
		int depth = TOGGLE_SNEAK_INTERACTION_SUPPRESS_DEPTH.get();
		if (depth <= 1) {
			TOGGLE_SNEAK_INTERACTION_SUPPRESS_DEPTH.set(0);
			return;
		}
		TOGGLE_SNEAK_INTERACTION_SUPPRESS_DEPTH.set(depth - 1);
	}

	public static KeyMapping getHideWaypointsKey() {
		return hideWaypointsKey;
	}

	public static KeyMapping getClearUnlockedKey() {
		return clearUnlockedKey;
	}

	public static KeyMapping getSignGuiPopupToggleKey() {
		return signGuiPopupToggleKey;
	}

	public static Component getKeybindDisplayLabel(KeyMapping mapping) {
		if (mapping == null) {
			return Component.literal("Unbound");
		}
		String saved = null;
		try {
			saved = mapping.saveString();
		} catch (Throwable ignored) {
		}
		boolean savedUnknown = saved == null
			|| saved.isBlank()
			|| "key.keyboard.unknown".equalsIgnoreCase(saved)
			|| "key.mouse.unknown".equalsIgnoreCase(saved);
		InputConstants.Key key = getCurrentKeyForKeyMapping(mapping);
		try {
			Component label = mapping.getTranslatedKeyMessage();
			String text = label != null ? label.getString().trim() : "";
			if (!savedUnknown && !text.isBlank() && !"None".equalsIgnoreCase(text) && !"Unbound".equalsIgnoreCase(text) && !"Unknown".equalsIgnoreCase(text)) {
				return label;
			}
		} catch (Throwable ignored) {
		}
		if (key == null || isUnknownKey(key)) {
			if (!savedUnknown) {
				String prettySaved = prettySavedKeyName(saved);
				if (prettySaved != null && !prettySaved.isBlank()) {
					return Component.literal(prettySaved);
				}
			}
			return Component.literal("Unbound");
		}
		try {
			Component label = key.getDisplayName();
			if (label != null && !label.getString().isBlank() && !"None".equalsIgnoreCase(label.getString().trim()) && !"Unbound".equalsIgnoreCase(label.getString().trim())) {
				return label;
			}
		} catch (Throwable ignored) {
		}
		String pretty = prettyInputKeyName(key);
		if (pretty != null && !pretty.isBlank()) {
			return Component.literal(pretty);
		}
		String prettySaved = prettySavedKeyName(saved);
		if (prettySaved != null && !prettySaved.isBlank()) {
			return Component.literal(prettySaved);
		}
		return Component.literal("Unbound");
	}

	public static InputConstants.Key resolveInputKey(net.minecraft.client.input.KeyEvent event) {
		if (event == null) {
			return null;
		}
		int keyCode = event.key();
		int scanCode = extractKeyEventScanCode(event);
		try {
			InputConstants.Key resolved = InputConstants.getKey(event);
			if (resolved != null && !isUnknownKey(resolved)) {
				return resolved;
			}
		} catch (Throwable ignored) {
		}
		if (keyCode != GLFW.GLFW_KEY_UNKNOWN) {
			return InputConstants.Type.KEYSYM.getOrCreate(keyCode);
		}
		if (scanCode >= 0) {
			try {
				return InputConstants.Type.SCANCODE.getOrCreate(scanCode);
			} catch (Throwable ignored) {
			}
		}
		return null;
	}

	public static void rebindKeyMapping(KeyMapping mapping, InputConstants.Key key) {
		if (mapping == null) {
			return;
		}
		InputConstants.Key next = key != null ? key : unknownInputKey();
		try {
			Minecraft mc = Minecraft.getInstance();
			mapping.setKey(next);
			KeyMapping.resetMapping();
			if (mc != null && mc.options != null) {
				mc.options.save();
			}
		} catch (Throwable ignored) {
		}
	}

	private static boolean isUnknownKey(InputConstants.Key key) {
		if (key == null) {
			return true;
		}
		return key.getType() == InputConstants.Type.KEYSYM && key.getValue() == GLFW.GLFW_KEY_UNKNOWN;
	}

	private static String prettyInputKeyName(InputConstants.Key key) {
		if (key == null) {
			return null;
		}
		String raw;
		try {
			raw = key.getName();
		} catch (Throwable ignored) {
			return null;
		}
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String name = raw.trim();
		if (name.startsWith("key.keyboard.")) {
			name = name.substring("key.keyboard.".length());
		} else if (name.startsWith("key.mouse.")) {
			name = "mouse." + name.substring("key.mouse.".length());
		}
		name = name.replace('_', ' ').replace('.', ' ').trim();
		if (name.isBlank()) {
			return null;
		}
		String[] parts = name.split("\\s+");
		StringBuilder sb = new StringBuilder(name.length() + 4);
		for (int i = 0; i < parts.length; i++) {
			String part = parts[i];
			if (part.isEmpty()) {
				continue;
			}
			if (sb.length() > 0) {
				sb.append(' ');
			}
			if (part.length() == 1) {
				sb.append(part.toUpperCase(java.util.Locale.ROOT));
				continue;
			}
			if ("kp".equals(part) || "keypad".equals(part)) {
				sb.append("Numpad");
				continue;
			}
			if (part.length() >= 2 && part.length() <= 3 && (part.charAt(0) == 'f' || part.charAt(0) == 'F') && Character.isDigit(part.charAt(1))) {
				sb.append(part.toUpperCase(java.util.Locale.ROOT));
				continue;
			}
			sb.append(Character.toUpperCase(part.charAt(0)));
			if (part.length() > 1) {
				sb.append(part.substring(1));
			}
		}
		return sb.toString();
	}

	private static String prettySavedKeyName(String raw) {
		if (raw == null || raw.isBlank() || "key.keyboard.unknown".equalsIgnoreCase(raw) || "key.mouse.unknown".equalsIgnoreCase(raw)) {
			return null;
		}
		return prettyInputKeyName(InputConstants.getKey(raw));
	}

	private static InputConstants.Key unknownInputKey() {
		return InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_UNKNOWN);
	}

	private static int extractKeyEventScanCode(net.minecraft.client.input.KeyEvent event) {
		if (event == null) {
			return -1;
		}
		for (String methodName : new String[] { "scanCode", "scancode", "scan_code" }) {
			try {
				java.lang.reflect.Method method = event.getClass().getMethod(methodName);
				Object result = method.invoke(event);
				if (result instanceof Number number) {
					return number.intValue();
				}
			} catch (Throwable ignored) {
			}
		}
		for (String fieldName : new String[] { "scanCode", "scancode", "scan_code" }) {
			try {
				java.lang.reflect.Field field = event.getClass().getDeclaredField(fieldName);
				field.setAccessible(true);
				Object result = field.get(event);
				if (result instanceof Number number) {
					return number.intValue();
				}
			} catch (Throwable ignored) {
			}
		}
		try {
			if (event.getClass().isRecord()) {
				for (java.lang.reflect.RecordComponent component : event.getClass().getRecordComponents()) {
					if (component == null) {
						continue;
					}
					String name = component.getName();
					if (!"scanCode".equalsIgnoreCase(name) && !"scancode".equalsIgnoreCase(name) && !"scan_code".equalsIgnoreCase(name)) {
						continue;
					}
					java.lang.reflect.Method accessor = component.getAccessor();
					if (accessor == null) {
						continue;
					}
					Object result = accessor.invoke(event);
					if (result instanceof Number number) {
						return number.intValue();
					}
				}
			}
		} catch (Throwable ignored) {
		}
		return -1;
	}

	public static PartyLinkSync getPartyLinkSync() {
		return partyLinkSync;
	}

	public static boolean isPartyLinkEnabled() {
		return partyLinkSync.isSessionActive();
	}

	public static boolean isPartyLinkFolder(Waypoint waypoint) {
		return partyLinkSync.isPartyLinkFolder(waypoint);
	}

	public static boolean isPartyLinkManagedWaypoint(Waypoint waypoint) {
		return partyLinkSync.isPartyLinkManaged(waypoint);
	}

	public static boolean isInPartyLinkFolder(Waypoint waypoint) {
		if (waypoint == null) {
			return false;
		}
		String folderId = waypointManager.getFolderIdForWaypoint(waypoint.getId());
		if (folderId == null) {
			return false;
		}
		Waypoint folder = waypointManager.getById(folderId);
		return partyLinkSync.isPartyLinkFolder(folder);
	}

	public static void requestPartyLinkClearFromUi() {
		partyLinkSync.requestClearFromUi(Minecraft.getInstance());
	}

	private static volatile boolean waypointsHidden;

	public static boolean areWaypointsHidden() {
		return waypointsHidden;
	}

	public static void applyConfig(WwConfig cfg) {
		if (cfg == null) {
			return;
		}
		config = cfg;
		saveConfig();
	}

	@Override
	public void onInitializeClient() {
		log("wWaypointsClient.onInitializeClient", "Client initialization started", null);

		if (config == null) {
			config = WwConfigStorage.load();
		}
		WaypointTemplates.load();

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			var addRoot = ClientCommands.literal(CHAT_ADD_COMMAND);

			addRoot = addRoot.then(ClientCommands.literal("autopick")
				.executes(ctx -> {
					Minecraft mc = Minecraft.getInstance();
					if (mc.level == null || mc.player == null) {
						return 0;
					}
					BlockPos pos = mc.player.blockPosition();
					if (waypointManager.isOccupied(pos)) {
						displayClientMessage(mc, Component.literal("wWaypoints: Block is already occupied by a waypoint."), true);
						return 0;
					}
					Waypoint created = waypointManager.createWaypoint(pos, "AutoPick Test", AUTO_PICK_COLOR_BROWN, autoPickIconId(), false, Waypoint.Type.NORMAL);
					created.setAutoPickWaypoint(true);
					applyHopliteAppearance(created, getConfig().hopliteAutoPickAppearance);
					created.setDeleteOnArrivalOverride(false);
					saveWaypoints();
					displayClientMessage(mc, Component.literal("wWaypoints: Created AutoPick test waypoint."), true);
					return 1;
				})
			);

			addRoot = addRoot.then(ClientCommands.argument("x", IntegerArgumentType.integer())
				.then(ClientCommands.argument("z", IntegerArgumentType.integer())
					.executes(ctx -> {
						int x = IntegerArgumentType.getInteger(ctx, "x");
						int z = IntegerArgumentType.getInteger(ctx, "z");
						Minecraft mc = Minecraft.getInstance();
						if (mc.level == null || mc.player == null) {
							return 0;
						}
						openWaypointMenuCreateFromChatCoords(x, null, z, true);
						return 1;
					})
				)
				.then(ClientCommands.argument("y", IntegerArgumentType.integer())
					.then(ClientCommands.argument("z", IntegerArgumentType.integer())
						.executes(ctx -> {
							int x = IntegerArgumentType.getInteger(ctx, "x");
							int y = IntegerArgumentType.getInteger(ctx, "y");
							int z = IntegerArgumentType.getInteger(ctx, "z");
							openWaypointMenuCreateFromChatCoords(x, y, z, false);
							return 1;
						})
					)
				)
			);

			var addNode = dispatcher.register(addRoot);
			// Common typo alias (so "/add_add ..." still works).
			dispatcher.register(ClientCommands.literal("add_add").redirect(addNode));

			dispatcher.register(ClientCommands.literal("coords")
				.executes(ctx -> {
					Minecraft mc = Minecraft.getInstance();
					if (mc.level == null || mc.player == null) {
						return 0;
					}
					BlockPos pos = mc.player.blockPosition();
					mc.player.connection.sendChat(pos.getX() + " " + pos.getY() + " " + pos.getZ());
					return 1;
				})
				.then(ClientCommands.argument("player", StringArgumentType.word())
					.suggests((ctx, builder) -> {
						Minecraft mc = Minecraft.getInstance();
						if (mc != null && mc.getConnection() != null) {
							java.util.ArrayList<String> names = new java.util.ArrayList<>();
							for (var info : mc.getConnection().getOnlinePlayers()) {
								if (info == null || info.getProfile() == null) continue;
								String name = info.getProfile().name();
								if (name != null && !name.isBlank()) {
									names.add(name);
								}
							}
							names.sort(String.CASE_INSENSITIVE_ORDER);
							return SharedSuggestionProvider.suggest(names, builder);
						}
						return builder.buildFuture();
					})
					.executes(ctx -> {
						Minecraft mc = Minecraft.getInstance();
						if (mc.level == null || mc.player == null) {
							return 0;
						}
						String player = StringArgumentType.getString(ctx, "player");
						BlockPos pos = mc.player.blockPosition();
						mc.player.connection.sendCommand("msg " + player + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
						return 1;
					})
					.then(ClientCommands.argument("rest", StringArgumentType.greedyString())
						.executes(ctx -> {
							sendChat(Component.literal("Usage: /coords or /coords <player>"));
							return 0;
						})
					)
				)
			);

			dispatcher.register(ClientCommands.literal("wparty")
				.then(ClientCommands.literal("start")
					.executes(ctx -> {
						partyLinkSync.startSession(Minecraft.getInstance());
						return 1;
					}))
				.then(ClientCommands.literal("invite")
					.executes(ctx -> {
						partyLinkSync.inviteParty(Minecraft.getInstance());
						return 1;
					}))
				.then(ClientCommands.literal("stop")
					.executes(ctx -> {
						partyLinkSync.stopSession(Minecraft.getInstance());
						return 1;
					}))
			);

			dispatcher.register(ClientCommands.literal("partylink")
				.then(ClientCommands.literal("start")
					.executes(ctx -> {
						partyLinkSync.startSession(Minecraft.getInstance());
						return 1;
					}))
				.then(ClientCommands.literal("invite")
					.executes(ctx -> {
						partyLinkSync.inviteParty(Minecraft.getInstance());
						return 1;
					}))
				.then(ClientCommands.literal("stop")
					.executes(ctx -> {
						partyLinkSync.stopSession(Minecraft.getInstance());
						return 1;
					}))
			);
		});

		WaypointWorldRenderer.register(waypointManager, () -> config);
		// Render after entities so we are still inside vanilla's main BufferSource lifetime (text/icon layers flush correctly).
		LevelRenderEvents.AFTER_TRANSLUCENT_FEATURES.register(WaypointWorldRenderer::renderAfterEntities);
		// Labels render in screen-space HUD overlay (not world geometry).
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("wwaypoints", "waypoint_overlay"),
			(extractor, tickDelta) -> WaypointOverlayLabelRenderer.render(new GuiGraphics(extractor), tickDelta, waypointManager, getConfig()));
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("wwaypoints", "toggle_sneak_indicator"),
			(extractor, tickDelta) -> renderToggleSneakIndicator(new GuiGraphics(extractor)));

		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			try {
				handleAutoPickUse(player, hitResult);
			} catch (Throwable ignored) {
			}
			return net.minecraft.world.InteractionResult.PASS;
		});

		// Register keybinds
		createWaypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.wwaypoints.create_waypoint",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_N,
			KEY_CATEGORY
		));
		openWaypointMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.wwaypoints.open_menu",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_M,
			KEY_CATEGORY
		));
		openWaypointSettingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.wwaypoints.open_settings",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_K,
			KEY_CATEGORY
		));
		int sneakOrder = resolveVanillaSneakOrder();
		toggleSneakKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.wwaypoints.toggle_sneak",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_UNKNOWN,
			KEY_CATEGORY_EXTRAS,
			sneakOrder
		));

		hideWaypointsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.wwaypoints.hide_waypoints",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_UNKNOWN,
			KEY_CATEGORY
		));

		clearUnlockedKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.wwaypoints.clear_unlocked",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_MINUS,
			KEY_CATEGORY
		));
		signGuiPopupToggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.wwaypoints.sign_gui_popup_toggle",
			InputConstants.Type.KEYSYM,
			GLFW.GLFW_KEY_UNKNOWN,
			KEY_CATEGORY_EXTRAS
		));

		// Handle keybind presses
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			String dimNow = resolveDimensionId(client);
			if (dimNow != null && !dimNow.equals(currentDimensionId)) {
				currentDimensionId = dimNow;
				if (!menuDimensionOverrideActive) {
					switchActiveDimension(currentDimensionId);
				}
			}
			if (menuDimensionOverrideActive && client != null && client.screen == null) {
				clearWaypointMenuDimensionOverride(client);
			}

			tickAutoSupplyDrops(client);
			tickDeathWaypoints(client);
			tickAutoPickWaypoints(client);
			maybeCreateDeathWaypointOnDeath(client);

			// Handle create waypoint keybind (debounced + hold modes)
			if (createWaypointKey.isDown()) {
				// Drain key-repeat clicks so they can't queue up and spam-toggle on release.
				while (createWaypointKey.consumeClick()) {
				}
				if (!quickWaypointDown) {
					quickWaypointPressedAtMs = System.currentTimeMillis();
					quickWaypointDown = true;
					quickWaypointHeld = false;
					quickWaypointHoverValid = false;
					quickWaypointHasLastPaintPos = false;
					quickWaypointPaintSubtractMode = false;
					quickWaypointPaintSubtractSinglesOnly = false;
					quickWaypointPaintClumpId = null;
					quickWaypointPaintOwnClump = false;
					quickWaypointPaintDirty = false;
					quickWaypointTapPerformed = false;
					quickWaypointTapPosLong = 0L;
					quickWaypointTapResult = QuickWaypointTapResult.NONE;
					tickQuickWaypointHover(client);
					if (quickWaypointHoverValid) {
						BlockPos hoverPos = blockPosFromLong(quickWaypointHoverPosLong);
						Waypoint clumpAt = hoverPos != null ? waypointManager.getClumpAt(hoverPos) : null;
						if (clumpAt != null
							&& clumpAt.getType() == Waypoint.Type.CLUMP
							&& !clumpAt.isLocked()
							&& waypointManager.isClumpOpen(clumpAt.getId())) {
							// Holding on an open clump should immediately enter subtract paint mode (no tap-toggle).
							quickWaypointTapPerformed = true;
							quickWaypointTapPosLong = quickWaypointHoverPosLong;
							quickWaypointTapResult = QuickWaypointTapResult.NONE;
							enterQuickWaypointPaintMode(client, false, false);
						} else {
							quickWaypointTapResult = safeHandleQuickWaypointTap(client, hoverPos);
							quickWaypointTapPerformed = true;
							quickWaypointTapPosLong = quickWaypointHoverPosLong;
						}
					}
				} else {
					tickQuickWaypointHover(client);
					if (!quickWaypointTapPerformed && quickWaypointHoverValid) {
						quickWaypointTapResult = safeHandleQuickWaypointTap(client, blockPosFromLong(quickWaypointHoverPosLong));
						quickWaypointTapPerformed = true;
						quickWaypointTapPosLong = quickWaypointHoverPosLong;
					}

					if (!quickWaypointHeld) {
						// If the user moves their standing/targeted block while holding, assume they want to paint immediately.
						if (quickWaypointTapPerformed && quickWaypointHoverValid && quickWaypointHoverPosLong != quickWaypointTapPosLong) {
							boolean forceAdd = quickWaypointTapResult == QuickWaypointTapResult.CREATED_NORMAL
								|| quickWaypointTapResult == QuickWaypointTapResult.RESTORED_NORMAL
								|| quickWaypointTapResult == QuickWaypointTapResult.ADDED_TO_CLUMP
								|| quickWaypointTapResult == QuickWaypointTapResult.MOVED_INTO_CLUMP;
							enterQuickWaypointPaintMode(client, forceAdd, true);
						}
					} else {
						try {
							tickQuickWaypointPaintSession(client);
						} catch (Throwable t) {
							LOGGER.error("Quick waypoint paint tick failed", t);
							resetQuickWaypointHoldState();
						}
					}
				}
			} else if (quickWaypointDown) {
				tickQuickWaypointHover(client);
				if (!quickWaypointHeld) {
					// If we never got a valid hover while the key was down, fall back to the old behavior on release.
					if (!quickWaypointTapPerformed && quickWaypointHoverValid) {
						safeHandleQuickWaypointTap(client, blockPosFromLong(quickWaypointHoverPosLong));
					}
				} else {
					safeFinishQuickWaypointHoldSession(client);
				}
				resetQuickWaypointHoldState();
			}
			
			// Handle open menu keybind
			while (openWaypointMenuKey.consumeClick()) {
				if (client.player == null || client.level == null) {
					displayClientMessage(client, Component.literal("wWaypoints: Join a world first."), false);
					continue;
				}
				try {
					// Only treat "menu dimension override" as active when the user explicitly selects a dimension in the UI.
					// Opening the menu normally should not put us into override mode.
					menuDimensionOverrideActive = false;
					currentDimensionId = resolveDimensionId(client);
					switchActiveDimension(currentDimensionId);
					try {
						waypointManager.applyWaypointMenuSortNow(client.player != null ? client.player.blockPosition() : null);
					} catch (Throwable ignored) {
					}
					InteractionPos interaction = resolveInteractionPos(client);
					BlockPos pos = interaction.pos();
					Waypoint target = pos != null ? waypointManager.getWaypointAt(pos) : null;

					WaypointListScreen screen;
					if (target != null) {
						screen = new WaypointListScreen(target.getId());
					} else if (interaction.targeted() && pos != null) {
						screen = new WaypointListScreen(null, pos);
					} else {
						screen = new WaypointListScreen(null);
					}
					client.setScreen(screen);
				} catch (Exception e) {
					LOGGER.error("Exception opening screen", e);
				}
			}

			while (openWaypointSettingsKey.consumeClick()) {
				if (client.player == null || client.level == null) {
					displayClientMessage(client, Component.literal("wWaypoints: Join a world first."), false);
					continue;
				}
				try {
					Screen parent = client.screen;
					client.setScreen(new com.wwaypoints.client.screen.WwSettingsScreen(parent));
				} catch (Exception e) {
					LOGGER.error("Exception opening settings screen", e);
				}
			}

			while (toggleSneakKey.consumeClick()) {
				boolean next = !toggleSneakEnabled;
				// Clear the normal Sneak key state so it can't fight our toggle.
				if (next && client.options != null && client.options.keyShift != null) {
					client.options.keyShift.setDown(false);
				}
				toggleSneakEnabled = next;
			}
			tickToggleSneakKeybindOverrides(client);

			while (hideWaypointsKey.consumeClick()) {
				waypointsHidden = !waypointsHidden;
				if (client.gui != null) {
					int threshold = Math.max(0, getConfig().hideWaypointsDistanceThreshold);
					Component msg = waypointsHidden
						? (threshold <= 0
							? Component.literal("Hiding all waypoints")
							: Component.literal("Hiding waypoints " + threshold + "+ blocks away"))
						: Component.literal("Showing waypoints");
					Component styled = msg.copy().withStyle(ChatFormatting.GRAY).withStyle(ChatFormatting.ITALIC);
					// Single-line "subtitle-style" feedback (actionbar), no title/subtitle overlay.
					if (client.player != null) {
						displayClientMessage(client, styled, true);
					} else {
						client.gui.setOverlayMessage(styled, false);
					}
				}
			}

			while (signGuiPopupToggleKey.consumeClick()) {
				WwConfig cfg = getConfig();
				if (cfg == null) {
					continue;
				}
				cfg.signGuiPopup = !cfg.signGuiPopup;
				saveConfig();
				if (client.gui != null) {
					Component msg = Component.literal("Sign GUI Popup: " + (cfg.signGuiPopup ? "ON" : "OFF"));
					Component styled = msg.copy().withStyle(ChatFormatting.GRAY).withStyle(ChatFormatting.ITALIC);
					if (client.player != null) {
						displayClientMessage(client, styled, true);
					} else {
						client.gui.setOverlayMessage(styled, false);
					}
				}
			}

			// Handle clear unlocked keybind
			while (clearUnlockedKey.consumeClick()) {
				if (client.player == null || client.level == null) {
					displayClientMessage(client, Component.literal("wWaypoints: Join a world first."), false);
					continue;
				}

				Screen prev = client.screen;
				boolean partyLinkEnabled = partyLinkSync.isSessionActive();
				Component title = partyLinkEnabled
					? Component.literal("Clear Party Link waypoints?")
					: Component.literal("Clear unlocked waypoints?");
				Component desc = partyLinkEnabled
					? Component.literal("Clears Party Link waypoints for all linked members.")
					: Component.literal("This cannot be undone.");
				client.setScreen(new ConfirmScreen(confirmed -> {
					Minecraft mc = Minecraft.getInstance();
					if (confirmed) {
						if (partyLinkEnabled) {
							partyLinkSync.requestClearFromUiConfirmed(mc);
						} else {
							int before = waypointManager.getWaypoints().size();
							waypointManager.clearUnlocked();
							saveWaypoints();
							displayClientMessage(mc, Component.literal("wWaypoints: Cleared unlocked waypoints."), false);
						}
					}
					mc.setScreen(prev);
				}, title, desc));
			}

			partyLinkSync.tick(client);
			autoSavePartyLinkDebugLogs(client);
		});

		// Chat integration: clickable "X Y Z" creates waypoint locally via intercepted command
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
			partyLinkSync.onOutgoingUserChatMessage(message);
			return true;
		});

		ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
			String raw = command != null ? command.trim() : "";
			if (raw.startsWith("/")) {
				raw = raw.substring(1);
			}
			partyLinkSync.onOutgoingUserChatMessage(raw);
			String lowered = raw.toLowerCase(java.util.Locale.ROOT);
			if ("wparty start".equals(lowered)) {
				partyLinkSync.startSession(Minecraft.getInstance());
				return false;
			}
			if ("partylink start".equals(lowered)) {
				partyLinkSync.startSession(Minecraft.getInstance());
				return false;
			}
			if ("wparty invite".equals(lowered)) {
				partyLinkSync.inviteParty(Minecraft.getInstance());
				return false;
			}
			if ("partylink invite".equals(lowered)) {
				partyLinkSync.inviteParty(Minecraft.getInstance());
				return false;
			}
			if ("wparty stop".equals(lowered)) {
				partyLinkSync.stopSession(Minecraft.getInstance());
				return false;
			}
			if ("partylink stop".equals(lowered)) {
				partyLinkSync.stopSession(Minecraft.getInstance());
				return false;
			}
			if (!raw.startsWith(CHAT_ADD_COMMAND)) {
				return true;
			}
			String args = raw.substring(CHAT_ADD_COMMAND.length()).trim();
			ParsedCoords coords = findCoordsInText(args);
			if (coords == null) {
				// Not a coordinate payload (e.g. subcommands like "/wwp_add autopick").
				// Allow normal command processing (including client commands).
				return true;
			}
			openWaypointMenuCreateFromChatCoords(coords.x, coords.y, coords.z, coords.y == null);
			return false;
		});

		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signedMessage, sender, params, timestamp) -> handleIncomingMessage(message, false));
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> handleIncomingMessage(message, overlay));

		// Load/save per world
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			// Party Link is client-session scoped. Preserve its folder + members across reconnects even when the first
			// joined dimension is not Overworld (Hoplite lobby/custom dimensions), otherwise manual Sync responders
			// can incorrectly believe "Party Link is empty" and wipe peers.
			com.wwaypoints.client.PartyLinkSync.PartyLinkDimensionOverlay partyOverlay = null;
			try {
				if (partyLinkSync != null && partyLinkSync.isSessionActive()) {
					partyOverlay = partyLinkSync.captureOverlayForDimensionSwap(waypointManager);
				}
			} catch (Throwable t) {
			}

			String resolvedWorldId = resolveWorldId(client);
			String legacyWorldId = resolveLegacyWorldId(client);
			currentWorldId = resolvedWorldId;
			currentDimensionId = resolveDimensionId(client);
			activeDimensionId = currentDimensionId;
			menuDimensionOverrideActive = false;
			partyLinkSync.onWorldJoin(client);
			clearQuickWaypointSessionCache();
			lastPlayerDead = false;
			lastDeathScreenOpen = false;
			lastAlivePos = null;
			lastRecordedDeathLocation = null;
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = false;

			WaypointStorage.DimensionKey dimKey = WaypointStorage.DimensionKey.fromId(currentDimensionId);

			if (resolvedWorldId != null && !resolvedWorldId.isBlank()) {
				// Migrate from legacy singleplayer id (display-name-based) to the new id (save-folder-based).
				if (legacyWorldId != null && !legacyWorldId.isBlank() && !legacyWorldId.equals(resolvedWorldId)) {
					boolean hasNewAny = WaypointStorage.hasAnyData(resolvedWorldId);
					boolean hasLegacyAny = WaypointStorage.hasAnyData(legacyWorldId);
					if (!hasNewAny && hasLegacyAny) {
						WaypointStorage.migrateWorldIdIfNeeded(legacyWorldId, resolvedWorldId);
					}
				}

				// Migration safety net: a buggy id resolver may have produced a constant "sp_." id. If it exists and
				// the new id is empty, copy it once so users don't lose data (even if it was mixed).
				if (client != null && client.getCurrentServer() == null && client.getSingleplayerServer() != null) {
					String dotId = "sp_.";
					if (!dotId.equals(resolvedWorldId) && !WaypointStorage.hasAnyData(resolvedWorldId) && WaypointStorage.hasAnyData(dotId)) {
						WaypointStorage.migrateWorldIdIfNeeded(dotId, resolvedWorldId);
					}
				}
			}

			WaypointStorage.LoadResult loaded = WaypointStorage.load(currentWorldId, dimKey);
			if (legacyWorldId != null && !legacyWorldId.isBlank() && !legacyWorldId.equals(currentWorldId)) {
				// If the new id has no data but the legacy id does, load legacy once and persist under the new id.
				boolean hasNew = WaypointStorage.hasData(currentWorldId, dimKey);
				boolean hasLegacy = WaypointStorage.hasData(legacyWorldId, dimKey);
				if (!hasNew && hasLegacy) {
					loaded = WaypointStorage.load(legacyWorldId, dimKey);
				}
			}
			applyFoldedStateFromLoad(currentWorldId, currentDimensionId, loaded);
			java.util.List<com.wwaypoints.client.Waypoint> mergedWaypoints = new java.util.ArrayList<>(loaded.waypoints());
			java.util.Map<String, com.wwaypoints.client.TrapData> mergedTraps = new java.util.HashMap<>(loaded.trapsById());
			java.util.Map<String, com.wwaypoints.client.ClumpData> mergedClumps = new java.util.HashMap<>(loaded.clumpsById());
			java.util.Map<String, com.wwaypoints.client.GroupData> mergedGroups = new java.util.HashMap<>(loaded.groupsById());
			java.util.Map<String, com.wwaypoints.client.FolderData> mergedFolders = new java.util.HashMap<>(loaded.foldersById());
			try {
				if (partyLinkSync != null) {
					partyLinkSync.mergeOverlayIntoLoadedForDimensionSwap(partyOverlay, mergedWaypoints, mergedTraps, mergedClumps, mergedGroups, mergedFolders);
				}
			} catch (Throwable t) {
			}
			waypointManager.replaceAll(mergedWaypoints, mergedTraps, mergedClumps, mergedGroups, mergedFolders);
			sanitizeWaypointMenuNavigationForCurrentContext();
			migrateLegacyRenderThroughWallsDefaults();
			sanitizeLoadedWaypoints();
			WwConfig cfg = getConfig();
			syncDeathsFolderInManager(waypointManager, cfg != null && cfg.deathWaypoints);
			partyLinkSync.onWaypointsLoadedAfterJoin(client);
			// Persist any on-load cleanup (e.g., removing legacy trap entries).
			saveWaypoints();
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			saveWaypoints();
			partyLinkSync.onWorldDisconnect();
			clearQuickWaypointSessionCache();
			lastPlayerDead = false;
			lastDeathScreenOpen = false;
			lastAlivePos = null;
			lastRecordedDeathLocation = null;
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = false;
		});

	}

	private static void tickAutoSupplyDrops(Minecraft client) {
		if (client == null || client.player == null) {
			return;
		}
		WwConfig cfg = getConfig();
		if (cfg == null || !cfg.hopliteEnabled || !cfg.hopliteAutoSupplyDropWaypoints) {
			return;
		}
		if (waypointManager.getInternal().isEmpty()) {
			return;
		}
		boolean changed = false;
		double px = client.player.getX();
		double pz = client.player.getZ();
		List<Waypoint> internal = waypointManager.getInternal();
		for (int i = internal.size() - 1; i >= 0; i--) {
			Waypoint wp = internal.get(i);
			if (wp == null || !wp.isAutoSupplyDrop() || wp.getType() != Waypoint.Type.NORMAL) {
				continue;
			}
			if (wp.hasDeleteOnArrivalOverride()) {
				if (!wp.isDeleteOnArrival()) {
					continue;
				}
			} else if (!hopliteSupplyDropDeleteOnArrivalDefault()) {
				continue;
			}
			double wx = wp.getX() + 0.5;
			double wz = wp.getZ() + 0.5;
			double dx = wx - px;
			double dz = wz - pz;
			double distSq = dx * dx + dz * dz;
			double end = resolveDeleteOnArrivalFadeEndBlocks(wp, cfg);
			double endSq = end * end;
			if (distSq <= endSq) {
				waypointManager.removeWaypoint(wp);
				changed = true;
			}
		}
		if (changed) {
			saveWaypoints();
		}
	}

	private static void sanitizeLoadedWaypoints() {
		WwConfig cfg = getConfig();
		if (cfg == null) {
			return;
		}
		boolean changed = false;
		for (Waypoint wp : waypointManager.getInternal()) {
			if (wp == null) continue;
			if (wp.getDisplayMode() == Waypoint.DisplayMode.HIDDEN) {
				wp.setDisplayMode(Waypoint.DisplayMode.LABEL_ONLY);
				wp.setHidden(true);
				changed = true;
			}
		}
		if (changed) {
			saveWaypoints();
		}
	}

	private static void tickDeathWaypoints(Minecraft client) {
		if (client == null || client.player == null) {
			return;
		}
		WwConfig cfg = getConfig();
		if (cfg == null || !cfg.deathWaypoints) {
			return;
		}
		if (waypointManager.getInternal().isEmpty()) {
			return;
		}
		boolean changed = false;
		changed |= trimDeathWaypointsToLimit(waypointManager, deathWaypointLimit(cfg));
		double px = client.player.getX();
		double py = client.player.getY();
		double pz = client.player.getZ();
		List<Waypoint> internal = waypointManager.getInternal();
		for (int i = internal.size() - 1; i >= 0; i--) {
			Waypoint wp = internal.get(i);
			if (wp == null || wp.getType() != Waypoint.Type.NORMAL || !isDeathWaypointLike(wp)) {
				continue;
			}
			boolean deleteOnArrival = wp.hasDeleteOnArrivalOverride() ? wp.isDeleteOnArrival() : deathWaypointDeleteOnArrivalDefault();
			if (!deleteOnArrival) {
				continue;
			}
			double wx = wp.getX() + 0.5;
			double wy = wp.getY() + 0.5;
			double wz = wp.getZ() + 0.5;
			double dx = wx - px;
			double dy = wy - py;
			double dz = wz - pz;
			double distSq = dx * dx + dy * dy + dz * dz;
			double end = resolveDeleteOnArrivalFadeEndBlocks(wp, cfg);
			double endSq = end * end;
			if (distSq <= endSq) {
				waypointManager.removeWaypoint(wp);
				changed = true;
			}
		}
		changed |= syncDeathsFolderInManager(waypointManager, true);
		if (changed) {
			saveWaypoints();
		}
	}

	private static boolean isDeathWaypointLike(Waypoint wp) {
		if (wp == null || wp.getType() != Waypoint.Type.NORMAL) {
			return false;
		}
		if (wp.isDeathWaypoint()) {
			return true;
		}
		String n = wp.getName();
		return LATEST_DEATH_WAYPOINT_NAME.equals(n) || OLD_DEATH_WAYPOINT_NAME.equals(n);
	}

	public static void enforceDeathWaypointLimitNow() {
		WwConfig cfg = getConfig();
		if (cfg == null) {
			return;
		}
		if (currentWorldId == null) {
			return;
		}
		if (waypointManager.getInternal().isEmpty()) {
			return;
		}
		boolean changed = trimDeathWaypointsToLimit(waypointManager, deathWaypointLimit(cfg));
		changed |= syncDeathsFolderInManager(waypointManager, cfg.deathWaypoints);
		if (changed) {
			saveWaypoints();
		}
	}

	private static int deathWaypointLimit(WwConfig cfg) {
		int v = cfg != null ? cfg.deathWaypointLimit : 8;
		if (v <= 0) return 8;
		return Math.max(1, Math.min(32, v));
	}

	private static boolean trimDeathWaypointsToLimit(WaypointManager mgr, int limit) {
		if (mgr == null) {
			return false;
		}
		List<Waypoint> internal = mgr.getInternal();
		if (internal == null || internal.isEmpty()) {
			return false;
		}
		int capped = Math.max(1, Math.min(32, limit));

		java.util.ArrayList<Waypoint> deaths = new java.util.ArrayList<>();
		for (Waypoint wp : internal) {
			if (wp == null || wp.getType() != Waypoint.Type.NORMAL) continue;
			boolean isDeath = wp.isDeathWaypoint();
			if (!isDeath) {
				String n = wp.getName();
				isDeath = LATEST_DEATH_WAYPOINT_NAME.equals(n) || OLD_DEATH_WAYPOINT_NAME.equals(n);
			}
			if (isDeath) {
				deaths.add(wp);
			}
		}
		if (deaths.size() <= capped) {
			return false;
		}

		Waypoint latest = null;
		for (int i = deaths.size() - 1; i >= 0; i--) {
			Waypoint wp = deaths.get(i);
			if (wp != null && LATEST_DEATH_WAYPOINT_NAME.equals(wp.getName())) {
				latest = wp;
				break;
			}
		}
		if (latest == null) {
			latest = deaths.get(deaths.size() - 1);
		}

		java.util.LinkedHashSet<String> keepIds = new java.util.LinkedHashSet<>();
		if (latest != null) {
			keepIds.add(latest.getId());
		}
		for (int i = deaths.size() - 1; i >= 0 && keepIds.size() < capped; i--) {
			Waypoint wp = deaths.get(i);
			if (wp == null) continue;
			keepIds.add(wp.getId());
		}

		boolean changed = false;
		for (Waypoint wp : deaths) {
			if (wp == null) continue;
			if (keepIds.contains(wp.getId())) continue;
			mgr.removeWaypoint(wp);
			changed = true;
		}
		return changed;
	}

	private static double resolveDeleteOnArrivalFadeEndBlocks(Waypoint wp, WwConfig cfg) {
		if (wp == null) {
			return 0.0;
		}
		if (wp.hasLabelFadeRangeOverride()) {
			float v = wp.getLabelFadeEndBlocksOverride();
			return Double.isFinite(v) ? Math.max(0.0, v) : 0.0;
		}
		if (wp.isAutoSupplyDrop()) {
			WwConfig.HopliteAppearance a = cfg != null ? cfg.hopliteSupplyDropAppearance : null;
			Float v = a != null ? a.labelFadeEndBlocks : null;
			return v != null && Float.isFinite(v) ? Math.max(0.0, v) : WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_END_BLOCKS;
		}
		if (isDeathWaypointLike(wp)) {
			WwConfig.HopliteAppearance a = cfg != null ? cfg.deathWaypointAppearance : null;
			Float v = a != null ? a.labelFadeEndBlocks : null;
			return v != null && Float.isFinite(v) ? Math.max(0.0, v) : WaypointFadeDefaults.DEATH_LABEL_FADE_END_BLOCKS;
		}
		if (isAutoPickWaypoint(wp)) {
			WwConfig.HopliteAppearance a = cfg != null ? cfg.hopliteAutoPickAppearance : null;
			Float v = a != null ? a.labelFadeEndBlocks : null;
			return v != null && Float.isFinite(v) ? Math.max(0.0, v) : WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_END_BLOCKS;
		}
		return 0.0;
	}

	public static void syncDeathWaypointsHiddenStateAfterToggle(boolean enabled) {
		WwConfig cfg = getConfig();
		if (cfg == null || currentWorldId == null || currentWorldId.isBlank()) {
			return;
		}
		if (cfg.deathWaypointsAutoHiddenIds == null) {
			cfg.deathWaypointsAutoHiddenIds = new java.util.ArrayList<>();
		}

		WaypointStorage.DimensionKey activeKey = WaypointStorage.DimensionKey.fromId(activeDimensionId);
		java.util.LinkedHashSet<String> autoHidden = new java.util.LinkedHashSet<>(cfg.deathWaypointsAutoHiddenIds);
		boolean cfgChanged = false;

		boolean activeChanged = updateDeathWaypointVisibilityInManager(waypointManager, enabled, autoHidden);
		activeChanged |= syncDeathsFolderInManager(waypointManager, enabled);
		if (activeChanged) {
			saveWaypoints();
		}

		for (WaypointStorage.DimensionKey key : WaypointStorage.DimensionKey.values()) {
			if (key == null || key == activeKey) {
				continue;
			}
			if (!WaypointStorage.hasData(currentWorldId, key)) {
				continue;
			}
			WaypointStorage.LoadResult loaded = WaypointStorage.load(currentWorldId, key);
			WaypointManager mgr = new WaypointManager();
			mgr.replaceAll(loaded.waypoints(), loaded.trapsById(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
			boolean changed = updateDeathWaypointVisibilityInManager(mgr, enabled, autoHidden);
			changed |= syncDeathsFolderInManager(mgr, enabled);
			if (!changed) {
				continue;
			}
			WaypointStorage.save(
				currentWorldId,
				key,
				mgr.getInternal(),
				mgr.getTrapsByIdInternal(),
				mgr.getClumpsByIdInternal(),
				mgr.getGroupsByIdInternal(),
				mgr.getFoldersByIdInternal(),
				loaded.foldedGroupIds(),
				loaded.foldedFolderIds(),
				loaded.waypointMenuNavStack()
			);
		}

		if (!cfg.deathWaypointsAutoHiddenIds.equals(new java.util.ArrayList<>(autoHidden))) {
			cfg.deathWaypointsAutoHiddenIds.clear();
			cfg.deathWaypointsAutoHiddenIds.addAll(autoHidden);
			cfgChanged = true;
		}
		if (cfgChanged) {
			saveConfig();
		}
	}

	private static boolean updateDeathWaypointVisibilityInManager(WaypointManager mgr, boolean enabled, java.util.LinkedHashSet<String> autoHiddenIds) {
		if (mgr == null) {
			return false;
		}
		List<Waypoint> internal = mgr.getInternal();
		if (internal == null || internal.isEmpty()) {
			return false;
		}
		boolean changed = false;
		for (Waypoint wp : internal) {
			if (wp == null || wp.getType() != Waypoint.Type.NORMAL) {
				continue;
			}
			boolean isDeath = wp.isDeathWaypoint();
			if (!isDeath) {
				String name = wp.getName();
				isDeath = LATEST_DEATH_WAYPOINT_NAME.equals(name) || OLD_DEATH_WAYPOINT_NAME.equals(name);
			}
			if (!isDeath) {
				continue;
			}

			String id = wp.getId();
			if (!enabled) {
				if (wp.getDisplayMode() == Waypoint.DisplayMode.HIDDEN) {
					wp.setDisplayMode(Waypoint.DisplayMode.LABEL_ONLY);
					changed = true;
				}
				if (!wp.isHidden()) {
					wp.setHidden(true);
					changed = true;
					if (id != null && !id.isBlank()) {
						autoHiddenIds.add(id);
					}
				}
				continue;
			}

			if (id == null || id.isBlank()) {
				continue;
			}
			if (!autoHiddenIds.contains(id)) {
				continue;
			}
			// Only unhide waypoints we auto-hid (do not override user-hidden waypoints).
			if (wp.isHidden()) {
				wp.setHidden(false);
				changed = true;
			}
			if (wp.getDisplayMode() == Waypoint.DisplayMode.HIDDEN) {
				wp.setDisplayMode(Waypoint.DisplayMode.LABEL_ONLY);
				changed = true;
			}
			autoHiddenIds.remove(id);
		}
		return changed;
	}

	private static void tickAutoPickWaypoints(Minecraft client) {
		if (client == null || client.player == null || client.level == null) {
			AUTO_PICK_ARRIVAL_BY_ID.clear();
			return;
		}
		WwConfig cfg = getConfig();
		if (cfg == null || !cfg.hopliteEnabled || !cfg.hopliteAutoPickCreatesWaypoint) {
			AUTO_PICK_ARRIVAL_BY_ID.clear();
			return;
		}
		List<Waypoint> internal = waypointManager.getInternal();
		if (internal.isEmpty()) {
			AUTO_PICK_ARRIVAL_BY_ID.clear();
			return;
		}

		long gameTick = client.level.getGameTime();
		long nowMs = System.currentTimeMillis();
		double px = client.player.getX();
		double py = client.player.getY();
		double pz = client.player.getZ();

		boolean changed = false;
		for (int i = internal.size() - 1; i >= 0; i--) {
			Waypoint wp = internal.get(i);
			if (!isAutoPickWaypoint(wp)) {
				continue;
			}
			String id = wp.getId();
			boolean deleteOnArrival = wp.hasDeleteOnArrivalOverride() ? wp.isDeleteOnArrival() : hopliteAutoPickDeleteOnArrivalDefault();
			if (!deleteOnArrival) {
				AUTO_PICK_ARRIVAL_BY_ID.remove(id);
				continue;
			}
			AutoPickArrivalState state = AUTO_PICK_ARRIVAL_BY_ID.get(id);
			if (state == null) {
				state = new AutoPickArrivalState();
				AUTO_PICK_ARRIVAL_BY_ID.put(id, state);
			}
			state.lastSeenGameTick = gameTick;

			double wx = wp.getX() + 0.5;
			double wy = wp.getY() + 0.5;
			double wz = wp.getZ() + 0.5;
			double dx = wx - px;
			double dy = wy - py;
			double dz = wz - pz;
			double distSq = dx * dx + dy * dy + dz * dz;

			double closeDist = resolveDeleteOnArrivalFadeEndBlocks(wp, cfg);
			double closeDistSq = closeDist * closeDist;
			double hystDistSq = (closeDist * 1.2) * (closeDist * 1.2);

			if (distSq <= closeDistSq) {
				if (state.insideTicks == 0) {
					state.fadeStartAtMs = nowMs;
				}
				if (state.insideTicks < AUTO_PICK_CLOSE_CONFIRM_TICKS + 8) {
					state.insideTicks++;
				}
				if (state.insideTicks >= AUTO_PICK_CLOSE_CONFIRM_TICKS) {
					waypointManager.removeWaypoint(wp);
					AUTO_PICK_ARRIVAL_BY_ID.remove(id);
					changed = true;
				}
				continue;
			}

			if (distSq <= hystDistSq && state.insideTicks > 0) {
				state.insideTicks = Math.max(0, state.insideTicks - 1);
				if (state.insideTicks == 0) {
					state.fadeStartAtMs = 0L;
				}
				continue;
			}

			state.insideTicks = 0;
			state.fadeStartAtMs = 0L;
		}

		for (java.util.Iterator<java.util.Map.Entry<String, AutoPickArrivalState>> it = AUTO_PICK_ARRIVAL_BY_ID.entrySet().iterator(); it.hasNext(); ) {
			java.util.Map.Entry<String, AutoPickArrivalState> e = it.next();
			AutoPickArrivalState st = e.getValue();
			if (st == null || st.lastSeenGameTick != gameTick) {
				it.remove();
			}
		}

		if (changed) {
			saveWaypoints();
		}
	}

	private static void maybeCreateDeathWaypointOnDeath(Minecraft client) {
		if (client == null || client.level == null) {
			lastPlayerDead = false;
			lastDeathScreenOpen = false;
			lastAlivePos = null;
			lastRecordedDeathLocation = null;
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = false;
			return;
		}
		WwConfig cfg = getConfig();
		boolean enabled = cfg != null && cfg.deathWaypoints;

		boolean deadNow = false;
		net.minecraft.client.player.LocalPlayer player = client.player;
		if (player == null) {
			lastPlayerDead = false;
			lastDeathScreenOpen = false;
			lastAlivePos = null;
			lastRecordedDeathLocation = null;
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = false;
			return;
		}
		try {
			deadNow = player.getHealth() <= 0.0f || player.isDeadOrDying() || !player.isAlive();
		} catch (Throwable t) {
			deadNow = false;
		}

		GlobalPos deathLoc = null;
		try {
			Optional<GlobalPos> opt = (Optional<GlobalPos>) (Object) player.getLastDeathLocation();
			if (opt != null && opt.isPresent()) {
				deathLoc = opt.get();
			}
		} catch (Throwable ignored) {
		}

		if (!deadNow) {
			lastAlivePos = player.blockPosition();
		}

		boolean deathScreenNow = client.screen instanceof net.minecraft.client.gui.screens.DeathScreen;
		boolean deathEvent = (enabled && !lastPlayerDead && deadNow) || (enabled && !lastDeathScreenOpen && deathScreenNow);
		long nowMs = System.currentTimeMillis();

		// On join/rejoin, Minecraft can still have a last-death location from a previous session.
		// Don't auto-recreate a death waypoint just because it exists; only create on an actual death event.
		if (enabled && deathLoc != null && lastRecordedDeathLocation == null && !deadNow && !deathScreenNow && !lastPlayerDead && !lastDeathScreenOpen) {
			lastRecordedDeathLocation = deathLoc;
		}

		if (!enabled) {
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = false;
		}

		if (enabled && deathEvent) {
			// Defer creation until the death location updates (it can lag by a few ticks and still point at the previous death).
			pendingDeathWaypoint = true;
			pendingDeathAtMs = nowMs;
			pendingDeathFallbackPos = lastAlivePos != null ? lastAlivePos : player.blockPosition();
			pendingDeathFallbackDimensionId = resolveDimensionId(client);
			pendingDeathCreatedFromFallback = false;
		}

		boolean deathLocChanged = enabled && deathLoc != null && !deathLoc.equals(lastRecordedDeathLocation);
		if (enabled && pendingDeathCreatedFromFallback && deathLocChanged) {
			// If the true death location arrives after we created a fallback waypoint, move the latest death waypoint
			// instead of creating a second one (which would resurrect previously deleted deaths as "Old Death").
			lastRecordedDeathLocation = deathLoc;
			pendingDeathCreatedFromFallback = false;
			moveLatestDeathWaypointTo(deathLoc);
		} else if (deathLocChanged && (deadNow || deathScreenNow || pendingDeathWaypoint)) {
			lastRecordedDeathLocation = deathLoc;
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = false;
			createDeathWaypointAt(deathLoc.pos(), deathLoc.dimension().identifier().toString());
		} else if (enabled && pendingDeathWaypoint && nowMs - pendingDeathAtMs >= 1500L) {
			// Timeout fallback: create at last known alive position if the game never updates lastDeathLocation promptly.
			BlockPos pos = pendingDeathFallbackPos != null ? pendingDeathFallbackPos : player.blockPosition();
			String dim = pendingDeathFallbackDimensionId != null ? pendingDeathFallbackDimensionId : resolveDimensionId(client);
			pendingDeathWaypoint = false;
			pendingDeathAtMs = 0L;
			pendingDeathFallbackPos = null;
			pendingDeathFallbackDimensionId = null;
			pendingDeathCreatedFromFallback = true;
			createDeathWaypointAt(pos, dim);
		}

		lastPlayerDead = deadNow;
		lastDeathScreenOpen = deathScreenNow;
	}

	private static void moveLatestDeathWaypointTo(GlobalPos deathLoc) {
		if (deathLoc == null || deathLoc.pos() == null || currentWorldId == null) {
			return;
		}
		String dimId = canonicalizeDimensionId(deathLoc.dimension().identifier().toString());
		WaypointStorage.DimensionKey key = WaypointStorage.DimensionKey.fromId(dimId);
		BlockPos targetPos = deathLoc.pos();

		if (dimId != null && dimId.equals(activeDimensionId)) {
			Waypoint latest = null;
			for (Waypoint wp : waypointManager.getInternal()) {
				if (wp == null || wp.getType() != Waypoint.Type.NORMAL) continue;
				if (!isDeathWaypointLike(wp)) continue;
				if (!LATEST_DEATH_WAYPOINT_NAME.equals(wp.getName())) continue;
				latest = wp;
				break;
			}
			if (latest == null) {
				return;
			}
			if (!targetPos.equals(latest.getPosition()) && waypointManager.isOccupied(targetPos)) {
				return;
			}
			latest.setPosition(targetPos);
			applyDeathWaypointStyle(latest, LATEST_DEATH_WAYPOINT_NAME);
			syncDeathsFolderInManager(waypointManager, true);
			saveWaypoints();
			return;
		}

		WaypointStorage.LoadResult loaded = WaypointStorage.load(currentWorldId, key);
		WaypointManager mgr = new WaypointManager();
		mgr.replaceAll(loaded.waypoints(), loaded.trapsById(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		Waypoint latest = null;
		for (Waypoint wp : mgr.getInternal()) {
			if (wp == null || wp.getType() != Waypoint.Type.NORMAL) continue;
			if (!isDeathWaypointLike(wp)) continue;
			if (!LATEST_DEATH_WAYPOINT_NAME.equals(wp.getName())) continue;
			latest = wp;
			break;
		}
		if (latest == null) {
			return;
		}
		if (!targetPos.equals(latest.getPosition()) && mgr.isOccupied(targetPos)) {
			return;
		}
		latest.setPosition(targetPos);
		applyDeathWaypointStyle(latest, LATEST_DEATH_WAYPOINT_NAME);
		syncDeathsFolderInManager(mgr, true);
		WaypointStorage.save(
			currentWorldId,
			key,
			mgr.getInternal(),
			mgr.getTrapsByIdInternal(),
			mgr.getClumpsByIdInternal(),
			mgr.getGroupsByIdInternal(),
			mgr.getFoldersByIdInternal(),
			loaded.foldedGroupIds(),
			loaded.foldedFolderIds(),
			loaded.waypointMenuNavStack()
		);
	}

	private static void createDeathWaypointAt(BlockPos pos, String dimensionIdRaw) {
		if (pos == null || currentWorldId == null) {
			return;
		}
		String dimId = dimensionIdRaw != null ? canonicalizeDimensionId(dimensionIdRaw) : activeDimensionId;
		WaypointStorage.DimensionKey key = WaypointStorage.DimensionKey.fromId(dimId);

		if (dimId != null && dimId.equals(activeDimensionId)) {
			Waypoint target = null;
			Waypoint existing = waypointManager.getWaypointAt(pos);
			if (existing == null) {
				if (waypointManager.isOccupied(pos)) {
					return;
				}
				target = waypointManager.createWaypoint(pos, LATEST_DEATH_WAYPOINT_NAME, DEATH_WAYPOINT_COLOR, DEFAULT_ICON_ID, false, Waypoint.Type.NORMAL);
			} else if (existing.getType() == Waypoint.Type.NORMAL && isDeathWaypointLike(existing)) {
				target = existing;
			} else {
				return;
			}

			renameDeathWaypointsToOld(waypointManager);
			applyDeathWaypointStyle(target, LATEST_DEATH_WAYPOINT_NAME);
			trimDeathWaypointsToLimit(waypointManager, deathWaypointLimit(getConfig()));
			syncDeathsFolderInManager(waypointManager, true);
			saveWaypoints();
			return;
		}

		// Non-active dimension: load/modify/save in-place.
		WaypointStorage.LoadResult loaded = WaypointStorage.load(currentWorldId, key);
		WaypointManager mgr = new WaypointManager();
		mgr.replaceAll(loaded.waypoints(), loaded.trapsById(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		Waypoint target = null;
		Waypoint existing = mgr.getWaypointAt(pos);
		if (existing == null) {
			if (mgr.isOccupied(pos)) {
				return;
			}
			target = mgr.createWaypoint(pos, LATEST_DEATH_WAYPOINT_NAME, DEATH_WAYPOINT_COLOR, DEFAULT_ICON_ID, false, Waypoint.Type.NORMAL);
		} else if (existing.getType() == Waypoint.Type.NORMAL && isDeathWaypointLike(existing)) {
			target = existing;
		} else {
			return;
		}

		renameDeathWaypointsToOld(mgr);
		applyDeathWaypointStyle(target, LATEST_DEATH_WAYPOINT_NAME);
		trimDeathWaypointsToLimit(mgr, deathWaypointLimit(getConfig()));
		syncDeathsFolderInManager(mgr, true);
		WaypointStorage.save(
			currentWorldId,
			key,
			mgr.getInternal(),
			mgr.getTrapsByIdInternal(),
			mgr.getClumpsByIdInternal(),
			mgr.getGroupsByIdInternal(),
			mgr.getFoldersByIdInternal(),
			loaded.foldedGroupIds(),
			loaded.foldedFolderIds(),
			loaded.waypointMenuNavStack()
		);
	}

	private static boolean renameDeathWaypointsToOld(WaypointManager mgr) {
		if (mgr == null) {
			return false;
		}
		List<Waypoint> internal = mgr.getInternal();
		if (internal == null || internal.isEmpty()) {
			return false;
		}
		boolean changed = false;
		for (Waypoint wp : internal) {
			if (wp == null || wp.getType() != Waypoint.Type.NORMAL || !isDeathWaypointLike(wp)) {
				continue;
			}
			if (!wp.isDeathWaypoint()) {
				wp.setDeathWaypoint(true);
				changed = true;
			}
			if (!OLD_DEATH_WAYPOINT_NAME.equals(wp.getName())) {
				wp.setName(OLD_DEATH_WAYPOINT_NAME);
				changed = true;
			}
		}
		return changed;
	}

	private static void applyDeathWaypointStyle(Waypoint waypoint, String name) {
		if (waypoint == null) return;
		if (name != null) {
			waypoint.setName(name);
		}
		waypoint.setDeathWaypoint(true);
		waypoint.setDeleteOnArrivalOverride(deathWaypointDeleteOnArrivalDefault());

		WwConfig cfg = getConfig();
		WwConfig.HopliteAppearance a = cfg != null ? cfg.deathWaypointAppearance : WwConfig.defaultDeathWaypointAppearance();
		applyHopliteAppearance(waypoint, a);

		// Keep death waypoints label-only by design (styling is label-focused).
		waypoint.setDisplayMode(Waypoint.DisplayMode.LABEL_ONLY);
		waypoint.setRenderThroughWallsOverride(Boolean.FALSE);
		waypoint.setFillOpacityPercentOverride(0);
		waypoint.setOutlineOpacityPercentOverride(0);
	}

	private static boolean deathWaypointDeleteOnArrivalDefault() {
		WwConfig cfg = getConfig();
		return cfg == null || cfg.deathWaypointDeleteOnArrivalDefault == null || cfg.deathWaypointDeleteOnArrivalDefault;
	}

	private static boolean hopliteSupplyDropDeleteOnArrivalDefault() {
		WwConfig cfg = getConfig();
		return cfg == null || cfg.hopliteSupplyDropDeleteOnArrivalDefault == null || cfg.hopliteSupplyDropDeleteOnArrivalDefault;
	}

	private static boolean hopliteAutoPickDeleteOnArrivalDefault() {
		WwConfig cfg = getConfig();
		return cfg == null || cfg.hopliteAutoPickDeleteOnArrivalDefault == null || cfg.hopliteAutoPickDeleteOnArrivalDefault;
	}

	private static String resolveWorldId(Minecraft client) {
		if (client == null) {
			return "default";
		}
		if (client.getCurrentServer() != null) {
			String addr = client.getCurrentServer().ip;
			return addr.replaceAll("[^a-zA-Z0-9_.-]", "_");
		}
		if (client.getSingleplayerServer() != null) {
			String folder = resolveSingleplayerSaveFolderName(client);
			if (folder != null && !folder.isBlank()) {
				return ("sp_" + folder).replaceAll("[^a-zA-Z0-9_.-]", "_");
			}
			// Fallback: legacy behavior (display name).
			try {
				if (client.getSingleplayerServer().getWorldData() != null) {
					return ("sp_" + client.getSingleplayerServer().getWorldData().getLevelName()).replaceAll("[^a-zA-Z0-9_.-]", "_");
				}
			} catch (Exception ignored) {
			}
		}
		return "local";
	}

	private static String resolveLegacyWorldId(Minecraft client) {
		if (client == null) {
			return "default";
		}
		if (client.getCurrentServer() != null) {
			String addr = client.getCurrentServer().ip;
			return addr.replaceAll("[^a-zA-Z0-9_.-]", "_");
		}
		try {
			if (client.getSingleplayerServer() != null && client.getSingleplayerServer().getWorldData() != null) {
				return ("sp_" + client.getSingleplayerServer().getWorldData().getLevelName()).replaceAll("[^a-zA-Z0-9_.-]", "_");
			}
		} catch (Exception ignored) {
		}
		return "local";
	}

	private static String resolveSingleplayerSaveFolderName(Minecraft client) {
		if (client == null || client.getSingleplayerServer() == null) {
			return null;
		}
		try {
			Path root = client.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
			if (root == null) {
				return null;
			}
			// LevelResource.ROOT can resolve to "<worldDir>/." so normalize before taking file name.
			Path normalized = root.toAbsolutePath().normalize();
			Path folder = normalized.getFileName();
			if (folder == null || folder.toString().isBlank() || ".".equals(folder.toString())) {
				Path parent = normalized.getParent();
				folder = parent != null ? parent.getFileName() : null;
			}
			return folder != null ? folder.toString() : null;
		} catch (Throwable ignored) {
			return null;
		}
	}

	public static void saveWaypoints() {
		if (currentWorldId == null) {
			return;
		}
		sanitizeWaypointMenuNavigationForCurrentContext();
		WaypointStorage.DimensionKey dim = WaypointStorage.DimensionKey.fromId(activeDimensionId);

		// Party Link scope is effectively global for the session. If we persist it into Nether/End files,
		// stopping Party Link in Overworld would still leave it behind in those dimension files and it would
		// reappear when switching dimensions. So: never write Party Link folder contents into non-Overworld saves.
		if (dim != WaypointStorage.DimensionKey.OVERWORLD && partyLinkSync != null) {
			try {
				PartyLinkSync.PartyLinkDimensionOverlay overlay = partyLinkSync.captureOverlayForDimensionSwap(waypointManager);
				java.util.Set<String> removeIds = new java.util.HashSet<>();
				if (overlay != null) {
					for (com.wwaypoints.client.Waypoint wp : overlay.waypoints) {
						if (wp != null && wp.getId() != null) {
							removeIds.add(wp.getId());
						}
					}
					removeIds.addAll(overlay.trapsById.keySet());
					removeIds.addAll(overlay.clumpsById.keySet());
					removeIds.addAll(overlay.groupsById.keySet());
					removeIds.addAll(overlay.foldersById.keySet());
				}
				if (!removeIds.isEmpty()) {
					java.util.List<com.wwaypoints.client.Waypoint> filteredWaypoints = new java.util.ArrayList<>();
					for (com.wwaypoints.client.Waypoint wp : waypointManager.getInternal()) {
						if (wp == null || wp.getId() == null || !removeIds.contains(wp.getId())) {
							filteredWaypoints.add(wp);
						}
					}
					java.util.Map<String, com.wwaypoints.client.TrapData> filteredTraps = new java.util.HashMap<>(waypointManager.getTrapsByIdInternal());
					java.util.Map<String, com.wwaypoints.client.ClumpData> filteredClumps = new java.util.HashMap<>(waypointManager.getClumpsByIdInternal());
					java.util.Map<String, com.wwaypoints.client.GroupData> filteredGroups = new java.util.HashMap<>(waypointManager.getGroupsByIdInternal());
					java.util.Map<String, com.wwaypoints.client.FolderData> filteredFolders = new java.util.HashMap<>(waypointManager.getFoldersByIdInternal());
					filteredTraps.entrySet().removeIf(e -> e != null && removeIds.contains(e.getKey()));
					filteredClumps.entrySet().removeIf(e -> e != null && removeIds.contains(e.getKey()));
					filteredGroups.entrySet().removeIf(e -> e != null && removeIds.contains(e.getKey()));
					filteredFolders.entrySet().removeIf(e -> e != null && removeIds.contains(e.getKey()));

					WaypointStorage.save(
						currentWorldId,
						dim,
						filteredWaypoints,
						filteredTraps,
						filteredClumps,
						filteredGroups,
						filteredFolders,
						getFoldedGroupIdsForCurrentContext(),
						getFoldedFolderIdsForCurrentContext(),
						getWaypointMenuNavigationForCurrentContext().stack()
					);
					return;
				}
			} catch (Throwable t) {
			}
		}

		WaypointStorage.save(
			currentWorldId,
			dim,
			waypointManager.getInternal(),
			waypointManager.getTrapsByIdInternal(),
			waypointManager.getClumpsByIdInternal(),
			waypointManager.getGroupsByIdInternal(),
			waypointManager.getFoldersByIdInternal(),
			getFoldedGroupIdsForCurrentContext(),
			getFoldedFolderIdsForCurrentContext(),
			getWaypointMenuNavigationForCurrentContext().stack()
		);
	}

	/**
	 * Reloads the currently active dimension's waypoints from disk into the live manager.
	 * Intended for client-thread use after background IO (e.g., imports).
	 */
	public static void reloadActiveDimensionWaypoints() {
		if (currentWorldId == null) {
			return;
		}
		WaypointStorage.LoadResult loaded = WaypointStorage.load(currentWorldId, WaypointStorage.DimensionKey.fromId(activeDimensionId));
		applyFoldedStateFromLoad(currentWorldId, activeDimensionId, loaded);
		waypointManager.replaceAll(loaded.waypoints(), loaded.trapsById(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		sanitizeWaypointMenuNavigationForCurrentContext();
		WwConfig cfg = getConfig();
		if (syncDeathsFolderInManager(waypointManager, cfg != null && cfg.deathWaypoints)) {
			saveWaypoints();
		}
	}

	public static void toast(String message) {
		if (message == null || message.isBlank()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return;
		}
		Component styled = Component.literal(message).withStyle(ChatFormatting.GRAY).withStyle(ChatFormatting.ITALIC);
		if (mc.gui != null) {
			mc.gui.setOverlayMessage(styled, false);
			if (mc.gui.getChat() != null) {
				displayClientMessage(mc, Component.literal("wWaypoints: ").append(styled), false);
			}
		}
		if (mc.player != null) {
			// Also show in actionbar for in-world usage.
			displayClientMessage(mc, styled, true);
		}
	}

	public static String createTemplateFromGroup(Waypoint group) {
		return createTemplateFromGroup(group, null);
	}

	public static String createTemplateFromGroup(Waypoint group, String desiredNameRaw) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || group == null || group.getType() != Waypoint.Type.GROUP) {
			return null;
		}
		GroupData data = waypointManager.getGroupData(group.getId());
		if (data == null || data.size() <= 0) {
			return null;
		}

		BlockPos anchorPos = standingWaypointPos(mc.player);
		WaypointTemplates.Facing facing = WaypointTemplates.Facing.fromPlayer(mc);

		WaypointTemplates.Template t = new WaypointTemplates.Template();
		String desired = desiredNameRaw != null ? desiredNameRaw.trim() : "";
		if (!desired.isEmpty()) {
			t.name = desired;
		} else {
			String baseName = group.getName() != null ? group.getName().trim() : "";
			baseName = stripTrailingCountSuffix(baseName);
			t.name = baseName.isEmpty() ? "Group" : baseName;
		}

		WaypointTemplates.Anchor anchor = new WaypointTemplates.Anchor();
		anchor.x = anchorPos.getX();
		anchor.y = anchorPos.getY();
		anchor.z = anchorPos.getZ();
		anchor.facing = facing;
		t.anchor = anchor;

		WaypointTemplates.Group g = new WaypointTemplates.Group();
		g.colorRgb = group.getColor() & 0xFFFFFF;
		g.hueDeg = group.getHueDeg();
		g.saturation = group.getSaturation();
		g.value = group.getValue();
		g.iconId = group.getIconId();
		g.collapsedIconId = group.getIconId();
		g.collapsed = true;
		g.displayMode = group.getDisplayMode();
		g.labelType = group.getLabelType();
		g.iconLabelMode = group.getIconLabelMode();
		g.locked = group.isLocked();
		if (group.hasRenderThroughWallsOverride()) g.renderThroughWallsOverride = group.getRenderThroughWallsOverride();
		if (group.hasOutlineOpacityPercentOverride()) g.outlineOpacityPercentOverride = group.getOutlineOpacityPercentOverride();
		if (group.hasFillOpacityPercentOverride()) g.fillOpacityPercentOverride = group.getFillOpacityPercentOverride();
		if (group.hasOutlineThicknessOverride()) g.outlineThicknessOverride = group.getOutlineThicknessOverride();
		if (group.hasIconScaleOverride()) g.iconScaleOverride = group.getIconScaleOverride();
		if (group.hasShowDistanceOverride()) g.showDistanceOverride = group.getShowDistanceOverride();
		t.group = g;

		List<WaypointTemplates.Member> members = new ArrayList<>();
		for (String memberId : data.getMemberIds()) {
			Waypoint wp = waypointManager.getById(memberId);
			if (wp == null || wp.getType() == Waypoint.Type.GROUP) {
				continue;
			}
			BlockPos p = wp.getPosition();
			WaypointTemplates.Member m = new WaypointTemplates.Member();
			m.dx = p.getX() - anchorPos.getX();
			m.dy = p.getY() - anchorPos.getY();
			m.dz = p.getZ() - anchorPos.getZ();
			m.type = wp.getType();
			m.name = wp.getName();
			m.colorRgb = wp.getColor() & 0xFFFFFF;
			m.hueDeg = wp.getHueDeg();
			m.saturation = wp.getSaturation();
			m.value = wp.getValue();
			m.iconId = wp.getIconId();
			m.displayMode = wp.getDisplayMode();
			m.labelType = wp.getLabelType();
			m.iconLabelMode = wp.getIconLabelMode();
			m.locked = wp.isLocked();
			if (wp.hasRenderThroughWallsOverride()) m.renderThroughWallsOverride = wp.getRenderThroughWallsOverride();
			if (wp.hasOutlineOpacityPercentOverride()) m.outlineOpacityPercentOverride = wp.getOutlineOpacityPercentOverride();
			if (wp.hasFillOpacityPercentOverride()) m.fillOpacityPercentOverride = wp.getFillOpacityPercentOverride();
			if (wp.hasOutlineThicknessOverride()) m.outlineThicknessOverride = wp.getOutlineThicknessOverride();
			if (wp.hasIconScaleOverride()) m.iconScaleOverride = wp.getIconScaleOverride();
			if (wp.hasShowDistanceOverride()) m.showDistanceOverride = wp.getShowDistanceOverride();

			if (wp.getType() == Waypoint.Type.CLUMP) {
				ClumpData cd = waypointManager.getClumpData(wp.getId());
				if (cd != null) {
					m.clumpOpen = cd.isOpen();
					m.clumpMembers = new ArrayList<>();
					for (ClumpData.Member cm : cd.getMembersByPos().values()) {
						if (cm == null || cm.pos() == null) continue;
						WaypointTemplates.ClumpMember ctm = new WaypointTemplates.ClumpMember();
						ctm.dx = cm.pos().getX() - anchorPos.getX();
						ctm.dy = cm.pos().getY() - anchorPos.getY();
						ctm.dz = cm.pos().getZ() - anchorPos.getZ();
						ctm.name = cm.name();
						ctm.colorRgb = cm.color() & 0xFFFFFF;
						ctm.iconId = cm.iconId();
						m.clumpMembers.add(ctm);
					}
				}
			}
			members.add(m);
		}
		t.members = members;
		if (t.members.isEmpty()) {
			return null;
		}

		String finalName = WaypointTemplates.addTemplate(t);
		return finalName;
	}

	public static boolean applyTemplate(WaypointTemplates.Template template) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || template == null || template.anchor == null || template.group == null || template.members == null) {
			return false;
		}

		BlockPos applyAnchorPos = standingWaypointPos(mc.player);
		WaypointTemplates.Facing applyFacing = WaypointTemplates.Facing.fromPlayer(mc);
		int turns = WaypointTemplates.rotationDeltaQuarterTurns(template.anchor.facing, applyFacing);

		// Strict apply: if anything would overlap an existing waypoint/clump member, abort entirely.
		if (hasTemplatePlacementCollision(template, applyAnchorPos, turns)) {
			return false;
		}

		String groupName = WaypointTemplates.uniqueGroupNameForApply(waypointManager, template.name);
		WaypointTemplates.Group tg = template.group;
		boolean applyAsFolder = tg != null && !tg.collapsed;
		Waypoint container = applyAsFolder
			? waypointManager.createEmptyFolder(groupName, tg.colorRgb)
			: waypointManager.createEmptyGroup(groupName, applyAnchorPos, tg.colorRgb);
		container.setColorHsv(tg.hueDeg, tg.saturation, tg.value);
		container.setLocked(tg.locked);
		Waypoint.DisplayMode groupDisplayMode = tg.displayMode != null
			? tg.displayMode
			: ((tg.labelType != null && tg.labelType == Waypoint.LabelType.NONE) ? Waypoint.DisplayMode.BLOCK_ONLY : Waypoint.DisplayMode.BOTH);
		container.setDisplayMode(groupDisplayMode);
		Waypoint.LabelType groupLabelType = tg.labelType != null ? tg.labelType : Waypoint.LabelType.INITIAL;
		if (groupLabelType == Waypoint.LabelType.ICON && tg.iconLabelMode == Waypoint.IconLabelMode.FIRST_LETTER) {
			groupLabelType = Waypoint.LabelType.INITIAL;
		}
		if (container.getDisplayMode().includesLabel() && groupLabelType == Waypoint.LabelType.NONE) {
			groupLabelType = Waypoint.LabelType.INITIAL;
		}
		container.setLabelType(groupLabelType);
		container.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
		String groupIcon = (tg.iconId != null && !tg.iconId.isBlank()) ? tg.iconId : DEFAULT_ICON_ID;
		if (groupIcon != null && !groupIcon.isBlank()) {
			container.setIconId(groupIcon);
		}
		if (tg.renderThroughWallsOverride != null) container.setRenderThroughWallsOverride(tg.renderThroughWallsOverride);
		if (tg.outlineOpacityPercentOverride != null) container.setOutlineOpacityPercentOverride(tg.outlineOpacityPercentOverride);
		if (tg.fillOpacityPercentOverride != null) container.setFillOpacityPercentOverride(tg.fillOpacityPercentOverride);
		if (tg.outlineThicknessOverride != null) container.setOutlineThicknessOverride(tg.outlineThicknessOverride);
		if (tg.iconScaleOverride != null) container.setIconScaleOverride(tg.iconScaleOverride);
		if (tg.showDistanceOverride != null) container.setShowDistanceOverride(tg.showDistanceOverride);

		for (WaypointTemplates.Member m : template.members) {
			if (m == null) continue;
			BlockPos off = new BlockPos(m.dx, m.dy, m.dz);
			BlockPos rotated = WaypointTemplates.rotateOffset(off, turns);
			BlockPos pos = applyAnchorPos.offset(rotated.getX(), rotated.getY(), rotated.getZ());

			Waypoint.Type type = m.type != null ? m.type : Waypoint.Type.NORMAL;
			if (type == Waypoint.Type.GROUP) {
				type = Waypoint.Type.NORMAL;
			}

			if (type == Waypoint.Type.CLUMP) {
				Waypoint wp = waypointManager.createWaypoint(pos, m.name != null ? m.name : "", m.colorRgb, m.iconId, m.locked, Waypoint.Type.CLUMP);
				wp.setColorHsv(m.hueDeg, m.saturation, m.value);
				Waypoint.DisplayMode displayMode = m.displayMode != null
					? m.displayMode
					: ((m.labelType != null && m.labelType == Waypoint.LabelType.NONE) ? Waypoint.DisplayMode.BLOCK_ONLY : Waypoint.DisplayMode.BOTH);
				wp.setDisplayMode(displayMode);
				Waypoint.LabelType lt = m.labelType != null ? m.labelType : Waypoint.LabelType.INITIAL;
				if (lt == Waypoint.LabelType.ICON && m.iconLabelMode == Waypoint.IconLabelMode.FIRST_LETTER) {
					lt = Waypoint.LabelType.INITIAL;
				}
				if (wp.getDisplayMode().includesLabel() && lt == Waypoint.LabelType.NONE) {
					lt = Waypoint.LabelType.INITIAL;
				}
				wp.setLabelType(lt);
				wp.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
				if (m.outlineOpacityPercentOverride != null) wp.setOutlineOpacityPercentOverride(m.outlineOpacityPercentOverride);
				if (m.fillOpacityPercentOverride != null) wp.setFillOpacityPercentOverride(m.fillOpacityPercentOverride);
				if (m.outlineThicknessOverride != null) wp.setOutlineThicknessOverride(m.outlineThicknessOverride);
				if (m.iconScaleOverride != null) wp.setIconScaleOverride(m.iconScaleOverride);
				if (m.showDistanceOverride != null) wp.setShowDistanceOverride(m.showDistanceOverride);
				if (m.renderThroughWallsOverride != null) wp.setRenderThroughWallsOverride(m.renderThroughWallsOverride);

				ClumpData cd = waypointManager.getClumpData(wp.getId());
				if (cd != null) {
					cd.setOpen(m.clumpOpen == null ? true : Boolean.TRUE.equals(m.clumpOpen));
					cd.clear();
					// Apply all saved clump member blocks (relative to the template anchor).
					java.util.ArrayList<ClumpData.Member> membersToAdd = new java.util.ArrayList<>();
					boolean hasRoot = false;
					if (m.clumpMembers != null) {
						for (WaypointTemplates.ClumpMember cm : m.clumpMembers) {
							if (cm == null) continue;
							BlockPos cmOff = new BlockPos(cm.dx, cm.dy, cm.dz);
							BlockPos cmRot = WaypointTemplates.rotateOffset(cmOff, turns);
							BlockPos cmPos = applyAnchorPos.offset(cmRot.getX(), cmRot.getY(), cmRot.getZ());
							if (pos.equals(cmPos)) {
								hasRoot = true;
							}
							membersToAdd.add(new ClumpData.Member(
								cmPos,
								cm.name != null ? cm.name : "",
								cm.colorRgb,
								(cm.iconId != null && !cm.iconId.isBlank()) ? cm.iconId : DEFAULT_ICON_ID
							));
						}
					}
					if (!hasRoot) {
						membersToAdd.add(new ClumpData.Member(pos, "", m.colorRgb, (m.iconId != null && !m.iconId.isBlank()) ? m.iconId : DEFAULT_ICON_ID));
					}
					for (ClumpData.Member cm : membersToAdd) {
						cd.putMember(cm);
					}
				}

				if (applyAsFolder) {
					waypointManager.addMemberToFolder(container, wp);
				} else {
					waypointManager.addMemberToGroup(container, wp);
				}
				continue;
			}

			Waypoint wp = waypointManager.createWaypoint(pos, m.name != null ? m.name : "", m.colorRgb, m.iconId, m.locked, type);
			wp.setColorHsv(m.hueDeg, m.saturation, m.value);
			Waypoint.DisplayMode displayMode = m.displayMode != null
				? m.displayMode
				: ((m.labelType != null && m.labelType == Waypoint.LabelType.NONE) ? Waypoint.DisplayMode.BLOCK_ONLY : Waypoint.DisplayMode.BOTH);
			wp.setDisplayMode(displayMode);
			Waypoint.LabelType lt = m.labelType != null ? m.labelType : Waypoint.LabelType.INITIAL;
			if (lt == Waypoint.LabelType.ICON && m.iconLabelMode == Waypoint.IconLabelMode.FIRST_LETTER) {
				lt = Waypoint.LabelType.INITIAL;
			}
			if (wp.getDisplayMode().includesLabel() && lt == Waypoint.LabelType.NONE) {
				lt = Waypoint.LabelType.INITIAL;
			}
			wp.setLabelType(lt);
			wp.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
			if (m.outlineOpacityPercentOverride != null) wp.setOutlineOpacityPercentOverride(m.outlineOpacityPercentOverride);
			if (m.fillOpacityPercentOverride != null) wp.setFillOpacityPercentOverride(m.fillOpacityPercentOverride);
			if (m.outlineThicknessOverride != null) wp.setOutlineThicknessOverride(m.outlineThicknessOverride);
			if (m.iconScaleOverride != null) wp.setIconScaleOverride(m.iconScaleOverride);
			if (m.showDistanceOverride != null) wp.setShowDistanceOverride(m.showDistanceOverride);
			if (m.renderThroughWallsOverride != null) wp.setRenderThroughWallsOverride(m.renderThroughWallsOverride);

			if (applyAsFolder) {
				waypointManager.addMemberToFolder(container, wp);
			} else {
				waypointManager.addMemberToGroup(container, wp);
			}
		}

		saveWaypoints();
		return true;
	}

	private static boolean hasTemplatePlacementCollision(WaypointTemplates.Template template, BlockPos applyAnchorPos, int turns) {
		if (template == null || applyAnchorPos == null || template.members == null) {
			return true;
		}
		java.util.HashSet<BlockPos> plannedBlocks = new java.util.HashSet<>();

		for (WaypointTemplates.Member m : template.members) {
			if (m == null) continue;
			BlockPos off = new BlockPos(m.dx, m.dy, m.dz);
			BlockPos rotated = WaypointTemplates.rotateOffset(off, turns);
			BlockPos pos = applyAnchorPos.offset(rotated.getX(), rotated.getY(), rotated.getZ());

			Waypoint.Type type = m.type != null ? m.type : Waypoint.Type.NORMAL;
			if (type == Waypoint.Type.GROUP) type = Waypoint.Type.NORMAL;

			if (type != Waypoint.Type.CLUMP) {
				if (!plannedBlocks.add(pos) || waypointManager.isOccupied(pos)) {
					return true;
				}
				continue;
			}

			// Clumps occupy all of their member blocks (including the root block). The CLUMP waypoint's own position
			// may match a member, so we only track collisions per occupied block.
			java.util.ArrayList<BlockPos> memberBlocks = new java.util.ArrayList<>();
			boolean hasRoot = false;
			if (m.clumpMembers != null) {
				for (WaypointTemplates.ClumpMember cm : m.clumpMembers) {
					if (cm == null) continue;
					BlockPos cmOff = new BlockPos(cm.dx, cm.dy, cm.dz);
					BlockPos cmRot = WaypointTemplates.rotateOffset(cmOff, turns);
					BlockPos cmPos = applyAnchorPos.offset(cmRot.getX(), cmRot.getY(), cmRot.getZ());
					memberBlocks.add(cmPos);
					if (pos.equals(cmPos)) {
						hasRoot = true;
					}
				}
			}
			if (!hasRoot) {
				memberBlocks.add(pos);
			}

			for (BlockPos block : memberBlocks) {
				if (!plannedBlocks.add(block) || waypointManager.isOccupied(block)) {
					return true;
				}
			}
		}
		return false;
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

	public static String getCurrentDimensionId() {
		return currentDimensionId;
	}

	public static String getCurrentWorldId() {
		return currentWorldId;
	}

	public static String getActiveDimensionId() {
		return activeDimensionId;
	}

	private static String foldedContextKey(String worldId, String dimensionId) {
		String wid = (worldId == null || worldId.isBlank()) ? "unknown" : worldId;
		String dim = (dimensionId == null || dimensionId.isBlank()) ? "minecraft:overworld" : canonicalizeDimensionId(dimensionId);
		return wid + "|" + dim;
	}

	private static String foldedContextKeyForCurrent() {
		return foldedContextKey(currentWorldId, activeDimensionId);
	}

	public static java.util.Set<String> getFoldedGroupIdsForCurrentContext() {
		return FOLDED_GROUP_IDS_BY_CONTEXT.getOrDefault(foldedContextKeyForCurrent(), java.util.Collections.emptySet());
	}

	public static java.util.Set<String> getFoldedFolderIdsForCurrentContext() {
		return FOLDED_FOLDER_IDS_BY_CONTEXT.getOrDefault(foldedContextKeyForCurrent(), java.util.Collections.emptySet());
	}

	public static com.wwaypoints.client.WaypointMenuNavigation.State getWaypointMenuNavigationForCurrentContext() {
		String key = foldedContextKeyForCurrent();
		return WAYPOINT_MENU_NAV_BY_CONTEXT.computeIfAbsent(key, k -> new com.wwaypoints.client.WaypointMenuNavigation.State());
	}

	public static boolean isWaypointMenuItemFocusActive() {
		return getWaypointMenuNavigationForCurrentContext().activeType() == com.wwaypoints.client.WaypointMenuNavigation.ScopeType.ITEM;
	}

	public static void setWaypointMenuNavigationForCurrentContext(List<com.wwaypoints.client.WaypointMenuNavigation.Entry> stack) {
		String key = foldedContextKeyForCurrent();
		com.wwaypoints.client.WaypointMenuNavigation.State state = WAYPOINT_MENU_NAV_BY_CONTEXT.computeIfAbsent(key, k -> new com.wwaypoints.client.WaypointMenuNavigation.State());
		state.setStack(stack);
	}

	public static boolean allowsWaypointInWaypointMenuNavigationScope(String waypointId) {
		if (waypointId == null) {
			return false;
		}
		com.wwaypoints.client.WaypointMenuNavigation.State state = WAYPOINT_MENU_NAV_BY_CONTEXT.get(foldedContextKeyForCurrent());
		if (state == null || state.stack().isEmpty()) {
			return true;
		}
		return state.allowsWaypoint(waypointManager, waypointId);
	}

	private static void sanitizeWaypointMenuNavigationForCurrentContext() {
		String key = foldedContextKeyForCurrent();
		com.wwaypoints.client.WaypointMenuNavigation.State state = WAYPOINT_MENU_NAV_BY_CONTEXT.get(key);
		if (state == null) {
			return;
		}
		boolean changed = state.sanitize(waypointManager);
		// IMPORTANT: Keep an (empty) state object in the map even at root.
		// The UI caches a State reference; removing it causes the UI to mutate a detached State,
		// and later saves will persist a *new* empty State (leading to "every other time" resets).
		if (changed) {
			WAYPOINT_MENU_NAV_BY_CONTEXT.put(key, state);
		}
	}

	public static void setFoldedGroupIdsForCurrentContext(java.util.Set<String> foldedIds) {
		String key = foldedContextKeyForCurrent();
		if (foldedIds == null || foldedIds.isEmpty()) {
			FOLDED_GROUP_IDS_BY_CONTEXT.remove(key);
			return;
		}
		FOLDED_GROUP_IDS_BY_CONTEXT.put(key, new java.util.HashSet<>(foldedIds));
	}

	public static void setFoldedFolderIdsForCurrentContext(java.util.Set<String> foldedIds) {
		String key = foldedContextKeyForCurrent();
		if (foldedIds == null || foldedIds.isEmpty()) {
			FOLDED_FOLDER_IDS_BY_CONTEXT.remove(key);
			return;
		}
		FOLDED_FOLDER_IDS_BY_CONTEXT.put(key, new java.util.HashSet<>(foldedIds));
	}

	public static void setWaypointMenuDimensionOverride(String dimensionId) {
		String canonical = canonicalizeDimensionId(dimensionId);
		menuDimensionOverrideActive = true;
		switchActiveDimension(canonical);
	}

	/**
	 * Called by the waypoint menu UI when closing, so we can deterministically clear the
	 * menu-dimension override without relying on a later tick observing {@code screen == null}.
	 */
	public static void onWaypointMenuClosed(Minecraft client) {
		if (!menuDimensionOverrideActive) {
			return;
		}
		menuDimensionOverrideActive = false;
		currentDimensionId = resolveDimensionId(client);
		switchActiveDimension(currentDimensionId);
	}

	public static WwConfig getConfig() {
		if (config == null) {
			config = WwConfigStorage.load();
		}
		return config;
	}

	public static void saveConfig() {
		if (config == null) {
			return;
		}
		WwConfigStorage.save(config);
	}

	public static void resetConfigToDefaults() {
		config = WwConfigStorage.createDefaultConfig();
		resetModKeyMappingsToDefaults();
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && !config.partyLinkEnabled) {
			partyLinkSync.stopSession(mc);
		}
		syncDeathWaypointsHiddenStateAfterToggle(config.deathWaypoints);
		com.wwaypoints.render.WaypointOverlayLabelRenderer.clearSpriteCache();
		saveConfig();
	}

	private static void resetModKeyMappingsToDefaults() {
		Minecraft mc = Minecraft.getInstance();
		for (KeyMapping mapping : new KeyMapping[] {
			createWaypointKey,
			openWaypointMenuKey,
			openWaypointSettingsKey,
			toggleSneakKey,
			hideWaypointsKey,
			clearUnlockedKey,
			signGuiPopupToggleKey
		}) {
			if (mapping == null) {
				continue;
			}
			try {
				mapping.setKey(mapping.getDefaultKey());
			} catch (Throwable ignored) {
			}
		}
		try {
			KeyMapping.resetMapping();
		} catch (Throwable ignored) {
		}
		try {
			if (mc != null && mc.options != null) {
				mc.options.save();
			}
		} catch (Throwable ignored) {
		}
	}

	/**
	 * Returns the "standing" block position for placing a waypoint at the player's feet.
	 *
	 * Half-block rule: if the player's feet are halfway (or more) into the current block column,
	 * use that block instead of the block below. This fixes slabs/paths/soul-sand/etc placing one block too low,
	 * while leaving thin blocks like carpet/snow unaffected.
	 */
	public static BlockPos standingWaypointPos(Player player) {
		if (player == null) {
			return BlockPos.ZERO;
		}
		// Only apply the rule when we're actually standing; for air/swim/fall keep the legacy "below" behavior.
		if (!player.onGround()) {
			return player.blockPosition().below();
		}
		double y = player.getY();
		if (!Double.isFinite(y)) {
			return player.blockPosition().below();
		}
		int yFloor = Mth.floor(y);
		double frac = y - (double) yFloor;
		int placeY = frac >= 0.5 ? yFloor : (yFloor - 1);
		return new BlockPos(Mth.floor(player.getX()), placeY, Mth.floor(player.getZ()));
	}

	private static InteractionPos resolveInteractionPos(Minecraft client) {
		if (client == null || client.player == null) {
			return new InteractionPos(null, false);
		}

		boolean useTarget = client.player.isShiftKeyDown();
		if (useTarget) {
			HitResult hit = client.hitResult;
			if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
				BlockPos target = ((BlockHitResult) hit).getBlockPos();
				BlockPos resolved = resolveQuickWaypointTargetPos(client, target);
				if (resolved != null) {
					return new InteractionPos(resolved, true);
				}
			}
		}

		return new InteractionPos(standingWaypointPos(client.player), false);
	}

	private static String iconIdForWorldBlock(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (pos == null || mc == null || mc.level == null) {
			return DEFAULT_ICON_ID;
		}
		net.minecraft.world.level.block.state.BlockState state = mc.level.getBlockState(pos);
		var fluid = state.getFluidState();
		if (fluid != null && !fluid.isEmpty()) {
			if (fluid.is(Fluids.WATER) || fluid.is(Fluids.FLOWING_WATER)) {
				var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.WATER_BUCKET);
				return id != null ? id.toString() : "minecraft:water_bucket";
			}
			if (fluid.is(Fluids.LAVA) || fluid.is(Fluids.FLOWING_LAVA)) {
				var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.LAVA_BUCKET);
				return id != null ? id.toString() : "minecraft:lava_bucket";
			}
		}
		net.minecraft.world.item.Item item = state.getBlock().asItem();
		if (item == null || item == net.minecraft.world.item.Items.AIR) {
			return WaypointIcons.fallbackIconId();
		}
		var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
		return id != null ? id.toString() : DEFAULT_ICON_ID;
	}

	private static void applyDefaultsToNewWaypoint(BlockPos pos, Waypoint waypoint) {
		if (waypoint == null) {
			return;
		}
		WwConfig cfg = getConfig();
		WwConfig.TypeDefaults defaults = null;
		if (cfg != null) {
			if (waypoint.getType() == Waypoint.Type.CLUMP) defaults = cfg.clumpDefaults;
			else if (waypoint.getType() == Waypoint.Type.GROUP) defaults = cfg.groupDefaults;
			else defaults = cfg.singleWaypointDefaults;
		}
		if (defaults == null) {
			defaults = new WwConfig.TypeDefaults();
		}

		Waypoint.DisplayMode dm = defaults.displayMode != null ? defaults.displayMode : Waypoint.DisplayMode.BOTH;
		waypoint.setDisplayMode(dm);

		boolean useLabelStylistDefaults = cfg != null && defaults != null && !defaults.overrideLabelStylist;
		Waypoint.LabelType stylistLt = (cfg != null && cfg.defaultLabelType != null && cfg.defaultLabelType != Waypoint.LabelType.NONE)
			? cfg.defaultLabelType
			: Waypoint.LabelType.INITIAL;

		Waypoint.LabelType lt = useLabelStylistDefaults
			? stylistLt
			: ((defaults.labelType != null && defaults.labelType != Waypoint.LabelType.NONE) ? defaults.labelType : Waypoint.LabelType.INITIAL);
		if (dm.includesLabel()) {
			waypoint.setLabelType(lt);
		} else {
			waypoint.setLabelType(lt);
		}

		String name = waypoint.getName();
		if (name == null || name.isBlank()) {
			String def = cfg != null ? cfg.labelTextDefaultName : "";
			if (def != null && !def.isBlank()) {
				waypoint.setName(def);
			}
		}

		if (useLabelStylistDefaults) {
			waypoint.clearShowDistanceOverride();
		} else {
			waypoint.setShowDistanceOverride(defaults.showDistance);
		}
		waypoint.setRenderThroughWallsOverride(defaults.blockThroughWalls);
		if (defaults.outlineOpacityPercent >= 0) waypoint.setOutlineOpacityPercentOverride(defaults.outlineOpacityPercent);
		if (defaults.fillOpacityPercent >= 0) waypoint.setFillOpacityPercentOverride(defaults.fillOpacityPercent);
		if (defaults.outlineThickness != null && Float.isFinite(defaults.outlineThickness)) {
			waypoint.setOutlineThicknessOverride(defaults.outlineThickness);
		}
		if (useLabelStylistDefaults) {
			waypoint.clearIconScaleOverride();
		} else if (defaults.iconScale != null && Float.isFinite(defaults.iconScale)) {
			waypoint.setIconScaleOverride(defaults.iconScale);
		} else {
			waypoint.clearIconScaleOverride();
		}

		if (waypoint.getType() != Waypoint.Type.GROUP) {
			if (defaults.overrideLabelStylist
				&& defaults.labelFadeStartBlocks != null
				&& defaults.labelFadeEndBlocks != null
				&& Float.isFinite(defaults.labelFadeStartBlocks)
				&& Float.isFinite(defaults.labelFadeEndBlocks)) {
				float start = Math.max(0.0f, defaults.labelFadeStartBlocks);
				float end = Math.max(0.0f, defaults.labelFadeEndBlocks);
				if (start < end) {
					float tmp = start;
					start = end;
					end = tmp;
				}
				waypoint.setLabelFadeRangeOverride(start, end);
			} else {
				waypoint.clearLabelFadeRangeOverride();
			}
		}

		WwConfig.DefaultColorRule rule = defaults.colorRule != null ? defaults.colorRule : WwConfig.DefaultColorRule.RANDOM;
		if (rule == WwConfig.DefaultColorRule.FIXED) {
			waypoint.setColor(defaults.fixedColorRgb);
		} else if (rule == WwConfig.DefaultColorRule.RANDOM) {
			waypoint.setColor(pickNewWaypointColor(waypoint.getType()));
		}

		if (waypoint.getType() == Waypoint.Type.CLUMP && cfg != null) {
			waypointManager.setClumpOpen(waypoint.getId(), cfg.clumpEditDefault);
		}

		if (waypoint.getLabelType() == Waypoint.LabelType.ICON) {
			Waypoint.IconLabelMode mode = cfg != null && cfg.defaultIconLabelMode != null ? cfg.defaultIconLabelMode : Waypoint.IconLabelMode.BLOCK;
			waypoint.setIconLabelMode(mode);
		}
		if (pos != null) {
			waypoint.setIconId(iconIdForWorldBlock(pos));
		}
	}

	private static int resolveVanillaSneakOrder() {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc == null || mc.options == null || mc.options.keyShift == null) {
				return 0;
			}
			java.lang.reflect.Field f = KeyMapping.class.getDeclaredField("order");
			f.setAccessible(true);
			return f.getInt(mc.options.keyShift);
		} catch (Throwable t) {
			return 0;
		}
	}

	private static String canonicalizeDimensionId(String raw) {
		if (raw == null || raw.isBlank()) {
			return "minecraft:overworld";
		}
		String id = raw.trim().toLowerCase(java.util.Locale.ROOT);
		if ("minecraft:the_nether".equals(id) || "minecraft:nether".equals(id) || "minecraft:game_nether".equals(id) || id.endsWith(":game_nether")) {
			return "minecraft:the_nether";
		}
		if ("minecraft:the_end".equals(id) || "minecraft:end".equals(id) || "minecraft:game_end".equals(id) || id.endsWith(":game_end")) {
			return "minecraft:the_end";
		}
		if ("minecraft:overworld".equals(id) || "minecraft:game_world".equals(id) || id.endsWith(":game_world")) {
			return "minecraft:overworld";
		}
		return "minecraft:overworld";
	}

	private static String resolveDimensionId(Minecraft client) {
		if (client == null || client.level == null || client.level.dimension() == null) {
			return "minecraft:overworld";
		}
		try {
			String id = client.level.dimension().identifier().toString();
			return canonicalizeDimensionId(id);
		} catch (Throwable t) {
			return "minecraft:overworld";
		}
	}

	private static void applyFoldedStateFromLoad(String worldId, String dimensionId, WaypointStorage.LoadResult loaded) {
		String key = foldedContextKey(worldId, dimensionId);
		java.util.Set<String> groups = loaded != null && loaded.foldedGroupIds() != null ? new java.util.HashSet<>(loaded.foldedGroupIds()) : java.util.Collections.emptySet();
		java.util.Set<String> folders = loaded != null && loaded.foldedFolderIds() != null ? new java.util.HashSet<>(loaded.foldedFolderIds()) : java.util.Collections.emptySet();
		List<com.wwaypoints.client.WaypointMenuNavigation.Entry> navStack = loaded != null && loaded.waypointMenuNavStack() != null ? new java.util.ArrayList<>(loaded.waypointMenuNavStack()) : java.util.Collections.emptyList();

		if (groups.isEmpty()) {
			FOLDED_GROUP_IDS_BY_CONTEXT.remove(key);
		} else {
			FOLDED_GROUP_IDS_BY_CONTEXT.put(key, groups);
		}
		if (folders.isEmpty()) {
			FOLDED_FOLDER_IDS_BY_CONTEXT.remove(key);
		} else {
			FOLDED_FOLDER_IDS_BY_CONTEXT.put(key, folders);
		}
		com.wwaypoints.client.WaypointMenuNavigation.State nav = new com.wwaypoints.client.WaypointMenuNavigation.State();
		nav.setStack(navStack);
		// Keep a State object even when stack is empty (root), to avoid UI cache desync.
		WAYPOINT_MENU_NAV_BY_CONTEXT.put(key, nav);
	}

	private static void switchActiveDimension(String newDimensionId) {
		if (currentWorldId == null) {
			return;
		}
		String canonical = canonicalizeDimensionId(newDimensionId);
		if (canonical.equals(activeDimensionId) && waypointManager.getWaypoints() != null) {
			return;
		}

		// Persist the current active dimension before swapping.
		saveWaypoints();

		// Party Link is session-scoped and must survive Hoplite lobby/dimension swaps. Capture the Party Link folder
		// state from the outgoing dimension and overlay it into the incoming dimension load so we never "drop to empty"
		// and broadcast mass deletes/clears to peers.
		PartyLinkSync.PartyLinkDimensionOverlay partyOverlay = null;
		try {
			if (partyLinkSync != null && partyLinkSync.isSessionActive()) {
				partyOverlay = partyLinkSync.captureOverlayForDimensionSwap(waypointManager);
			}
		} catch (Throwable t) {
		}

		WaypointStorage.LoadResult loaded = WaypointStorage.load(currentWorldId, WaypointStorage.DimensionKey.fromId(canonical));
		// Update activeDimensionId before any "current context" operations (folded state, navigation sanitization).
		// Otherwise, we'll accidentally sanitize the wrong context against the newly loaded manager.
		activeDimensionId = canonical;
		applyFoldedStateFromLoad(currentWorldId, canonical, loaded);
		java.util.List<com.wwaypoints.client.Waypoint> mergedWaypoints = new java.util.ArrayList<>(loaded.waypoints());
		java.util.Map<String, com.wwaypoints.client.TrapData> mergedTraps = new java.util.HashMap<>(loaded.trapsById());
		java.util.Map<String, com.wwaypoints.client.ClumpData> mergedClumps = new java.util.HashMap<>(loaded.clumpsById());
		java.util.Map<String, com.wwaypoints.client.GroupData> mergedGroups = new java.util.HashMap<>(loaded.groupsById());
		java.util.Map<String, com.wwaypoints.client.FolderData> mergedFolders = new java.util.HashMap<>(loaded.foldersById());
		try {
			if (partyLinkSync != null) {
				partyLinkSync.mergeOverlayIntoLoadedForDimensionSwap(partyOverlay, mergedWaypoints, mergedTraps, mergedClumps, mergedGroups, mergedFolders);
			}
		} catch (Throwable t) {
		}
		waypointManager.replaceAll(mergedWaypoints, mergedTraps, mergedClumps, mergedGroups, mergedFolders);
		sanitizeWaypointMenuNavigationForCurrentContext();
		if (migrateLegacyRenderThroughWallsDefaults()) {
			saveWaypoints();
		}
	}

	private static boolean migrateLegacyRenderThroughWallsDefaults() {
		WwConfig cfg = getConfig();
		boolean global = cfg != null && cfg.renderThroughWalls;
		boolean changed = false;
		List<Waypoint> waypoints = waypointManager.getInternal();
		for (Waypoint wp : waypoints) {
			if (wp == null) {
				continue;
			}
			if (wp.getType() != Waypoint.Type.NORMAL && wp.getType() != Waypoint.Type.CLUMP && wp.getType() != Waypoint.Type.GROUP) {
				continue;
			}
			if (!wp.hasRenderThroughWallsOverride()) {
				wp.setRenderThroughWallsOverride(global);
				changed = true;
			}
		}
		return changed;
	}

	private static void clearWaypointMenuDimensionOverride(Minecraft client) {
		if (!menuDimensionOverrideActive) {
			return;
		}
		menuDimensionOverrideActive = false;
		currentDimensionId = resolveDimensionId(client);
		switchActiveDimension(currentDimensionId);
	}

	private static void clearQuickWaypointSessionCache() {
		QUICK_WAYPOINT_SESSION_CACHE.clear();
	}

	private static QuickWaypointKey quickWaypointKey(Minecraft client, BlockPos pos) {
		if (client == null || client.level == null || pos == null) {
			return null;
		}
		String dim = client.level.dimension() != null ? client.level.dimension().toString() : "unknown";
		return new QuickWaypointKey(dim, pos.asLong());
	}

	private static void cacheQuickWaypointForSession(QuickWaypointKey key, Waypoint waypoint) {
		if (key == null || waypoint == null || waypoint.getType() != Waypoint.Type.NORMAL) {
			return;
		}
		String groupId = waypointManager.getGroupIdForWaypoint(waypoint.getId());
		QUICK_WAYPOINT_SESSION_CACHE.put(key, QuickWaypointSnapshot.from(waypoint, groupId));
	}

	private static void restoreQuickWaypointFromSession(BlockPos pos, QuickWaypointSnapshot cached) {
		if (pos == null || cached == null) {
			return;
		}
		Waypoint created = waypointManager.createWaypoint(pos, cached.name, cached.rgb, cached.iconId, cached.locked, Waypoint.Type.NORMAL);
		created.setColorHsv(cached.hueDeg, cached.saturation, cached.value);
		created.setLabelType(cached.labelType);
		created.setIconLabelMode(cached.iconLabelMode);
		if (cached.outlineOpacityPercentOverride >= 0) {
			created.setOutlineOpacityPercentOverride(cached.outlineOpacityPercentOverride);
		}
		if (cached.fillOpacityPercentOverride >= 0) {
			created.setFillOpacityPercentOverride(cached.fillOpacityPercentOverride);
		}
		if (!Float.isNaN(cached.outlineThicknessOverride)) {
			created.setOutlineThicknessOverride(cached.outlineThicknessOverride);
		}
		if (!Float.isNaN(cached.iconScaleOverride)) {
			created.setIconScaleOverride(cached.iconScaleOverride);
		}
		if (cached.showDistanceOverride != null) {
			created.setShowDistanceOverride(cached.showDistanceOverride);
		}
		if (cached.groupId != null) {
			Waypoint group = waypointManager.getById(cached.groupId);
			if (group != null && group.getType() == Waypoint.Type.GROUP) {
				waypointManager.addMemberToGroup(group, created);
			}
		}
	}

	private record QuickWaypointKey(String dimensionId, long posLong) {}

	private record QuickWaypointSnapshot(
		String name,
		int rgb,
		float hueDeg,
		float saturation,
		float value,
		String iconId,
		Waypoint.LabelType labelType,
		Waypoint.IconLabelMode iconLabelMode,
		boolean locked,
		int outlineOpacityPercentOverride,
		int fillOpacityPercentOverride,
		float outlineThicknessOverride,
		float iconScaleOverride,
		Boolean showDistanceOverride,
		String groupId
	) {
		private static QuickWaypointSnapshot from(Waypoint waypoint, String groupId) {
			return new QuickWaypointSnapshot(
				waypoint.getName() != null ? waypoint.getName() : "",
				waypoint.getColor(),
				waypoint.getHueDeg(),
				waypoint.getSaturation(),
				waypoint.getValue(),
				waypoint.getIconId() != null ? waypoint.getIconId() : DEFAULT_ICON_ID,
				waypoint.getLabelType(),
				waypoint.getIconLabelMode(),
				waypoint.isLocked(),
				waypoint.hasOutlineOpacityPercentOverride() ? waypoint.getOutlineOpacityPercentOverride() : -1,
				waypoint.hasFillOpacityPercentOverride() ? waypoint.getFillOpacityPercentOverride() : -1,
				waypoint.hasOutlineThicknessOverride() ? waypoint.getOutlineThicknessOverride() : Float.NaN,
				waypoint.hasIconScaleOverride() ? waypoint.getIconScaleOverride() : Float.NaN,
				waypoint.getShowDistanceOverride(),
				groupId
			);
		}
	}

	private static boolean handleIncomingMessage(Component message, boolean overlayMessage) {
		if (message == null) {
			return true;
		}
		// Game-overlay/actionbar messages are local HUD text (including Party Link progress).
		// Never feed them into transport parsing or chat suppression.
		if (overlayMessage) {
			return true;
		}
		partyLinkSync.onIncomingChat(message);
		WwConfig cfg = getConfig();
		String suppressionReason = partyLinkSync.classifyPayloadChatLine(message);
		boolean alwaysSuppress = "transport".equalsIgnoreCase(suppressionReason);
		boolean hidePayload = alwaysSuppress
			|| (!suppressionReason.isBlank()
				&& (cfg == null || !cfg.partyLinkEnabled || cfg.partyLinkHidePayloads));
		if (hidePayload) {
			partyLinkSync.logSuppressedChatLine(message.getString(), suppressionReason);
			return false;
		}
		if ((cfg == null || cfg.partyLinkHidePayloads) && !suppressionReason.isBlank()) {
			partyLinkSync.logLeakedPartyChatLine(message.getString());
		}
		String plain = message.getString().trim();
		ParsedCoords coords = findCoordsInText(plain);
		boolean autoSupply = cfg != null && cfg.hopliteEnabled && cfg.hopliteAutoSupplyDropWaypoints;
		if (autoSupply && !plain.isBlank() && plain.toLowerCase(java.util.Locale.ROOT).contains("supply drop")) {
			if (coords != null) {
				maybeCreateHopliteSupplyDrop(coords.x, coords.z);
			}
		}
		return true;
	}

	public static Component withClickableCoords(Component message) {
		if (message == null) {
			return null;
		}
		String plain = message.getString();
		ParsedCoords coords = findCoordsInText(plain);
		if (coords == null) {
			return message;
		}

		String cmd = coords.y != null
			? ("/" + CHAT_ADD_COMMAND + " " + coords.x + " " + coords.y + " " + coords.z)
			: ("/" + CHAT_ADD_COMMAND + " " + coords.x + " " + coords.z);
		ClickEvent click = new ClickEvent.RunCommand(cmd);
		HoverEvent hover = new HoverEvent.ShowText(Component.literal("Click to create a waypoint (opens menu)"));

		int start = Math.max(0, Math.min(coords.start, plain.length()));
		int end = Math.max(start, Math.min(coords.end, plain.length()));
		if (start == end) {
			return message;
		}
		return applyEventsToPlainRange(message, start, end, click, hover);
	}

	private record StyledRun(String text, Style style) {}

	private static Component applyEventsToPlainRange(Component message, int start, int end, ClickEvent click, HoverEvent hover) {
		if (message == null) {
			return null;
		}
		if (start >= end) {
			return message;
		}

		List<StyledRun> runs = new ArrayList<>();
		message.visit((style, text) -> {
			if (text != null && !text.isEmpty()) {
				runs.add(new StyledRun(text, style));
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);

		int cursor = 0;
		MutableComponent out = Component.empty();
		for (StyledRun run : runs) {
			String t = run.text;
			int runStart = cursor;
			int runEnd = cursor + t.length();

			if (runEnd <= start || runStart >= end) {
				out.append(Component.literal(t).withStyle(run.style));
				cursor = runEnd;
				continue;
			}

			int localStart = Math.max(0, start - runStart);
			int localEnd = Math.min(t.length(), end - runStart);

			if (localStart > 0) {
				out.append(Component.literal(t.substring(0, localStart)).withStyle(run.style));
			}

			Style midStyle = run.style;
			if (midStyle.getClickEvent() == null) {
				midStyle = midStyle.withClickEvent(click);
			}
			if (midStyle.getHoverEvent() == null) {
				midStyle = midStyle.withHoverEvent(hover);
			}
			out.append(Component.literal(t.substring(localStart, localEnd)).withStyle(midStyle));

			if (localEnd < t.length()) {
				out.append(Component.literal(t.substring(localEnd)).withStyle(run.style));
			}

			cursor = runEnd;
		}
		return out;
	}

	private static ParsedCoords findCoordsInText(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}

		String text = raw.trim();
		text = text.replaceAll("\u00a7.", "");

		Matcher xyzOnly = XYZ_ONLY.matcher(text);
		if (xyzOnly.matches()) {
			Integer xVal = parseIntInRangeOrNull(xyzOnly.group(1));
			Integer yVal = parseIntInRangeOrNull(xyzOnly.group(2));
			Integer zVal = parseIntInRangeOrNull(xyzOnly.group(3));
			if (xVal == null || yVal == null || zVal == null) {
				return null;
			}
			return new ParsedCoords(
				xVal,
				yVal,
				zVal,
				0,
				text.length()
			);
		}

		IntMatch x = findFirstIntMatch(text, LABEL_X);
		IntMatch y = findFirstIntMatch(text, LABEL_Y);
		IntMatch z = findFirstIntMatch(text, LABEL_Z);
		if (x != null && z != null) {
			int start = Math.min(x.start, z.start);
			int end = Math.max(x.end, z.end);
			Integer yVal = null;
			if (y != null) {
				start = Math.min(start, y.start);
				end = Math.max(end, y.end);
				yVal = y.value;
			}
			return new ParsedCoords(x.value, yVal, z.value, start, end);
		}

		// Fallback: find the first "10 20 30" triple even inside a longer message (e.g. "<player> 10 20 30").
		Matcher triple = TRIPLE_INT.matcher(text);
		if (triple.find()) {
			Integer xVal = parseIntInRangeOrNull(triple.group(1));
			Integer yVal = parseIntInRangeOrNull(triple.group(2));
			Integer zVal = parseIntInRangeOrNull(triple.group(3));
			if (xVal == null || yVal == null || zVal == null) {
				return null;
			}
			return new ParsedCoords(
				xVal,
				yVal,
				zVal,
				triple.start(),
				triple.end()
			);
		}

		Matcher dbl = DOUBLE_INT.matcher(text);
		if (dbl.find()) {
			Integer xVal = parseIntInRangeOrNull(dbl.group(1));
			Integer zVal = parseIntInRangeOrNull(dbl.group(2));
			if (xVal == null || zVal == null) {
				return null;
			}
			return new ParsedCoords(
				xVal,
				null,
				zVal,
				dbl.start(),
				dbl.end()
			);
		}
		return null;
	}

	private static Integer findFirstInt(String text, Pattern pattern) {
		Matcher m = pattern.matcher(text);
		if (!m.find()) {
			return null;
		}
		try {
			return Integer.parseInt(m.group(1));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static Integer parseIntInRangeOrNull(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			long v = Long.parseLong(raw.trim());
			if (v < Integer.MIN_VALUE || v > Integer.MAX_VALUE) {
				return null;
			}
			return (int) v;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static IntMatch findFirstIntMatch(String text, Pattern pattern) {
		Matcher m = pattern.matcher(text);
		if (!m.find()) {
			return null;
		}
		try {
			return new IntMatch(Integer.parseInt(m.group(1)), m.start(), m.end());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static void openWaypointMenuCreateFromChatCoords(int x, Integer y, int z, boolean yAsHint) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return;
		}
		mc.execute(() -> {
			Minecraft mc2 = Minecraft.getInstance();
			if (mc2 == null) {
				return;
			}
			CreatePreset preset = new CreatePreset("Chat waypoint", x, y, z, yAsHint);
			mc2.setScreen(new WaypointListScreen(null, null, preset));
		});
	}

	private static BlockPos parseCoordinates(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String text = raw.trim();
		text = text.replaceAll("\u00a7.", "");

		Matcher xyzOnly = XYZ_ONLY.matcher(text);
		if (xyzOnly.matches()) {
			Integer xVal = parseIntInRangeOrNull(xyzOnly.group(1));
			Integer yVal = parseIntInRangeOrNull(xyzOnly.group(2));
			Integer zVal = parseIntInRangeOrNull(xyzOnly.group(3));
			if (xVal == null || yVal == null || zVal == null) {
				return null;
			}
			return new BlockPos(
				xVal,
				yVal,
				zVal
			);
		}

		Integer x = findFirstInt(text, LABEL_X);
		Integer y = findFirstInt(text, LABEL_Y);
		Integer z = findFirstInt(text, LABEL_Z);
		if (x != null && z != null) {
			if (y == null) {
				Minecraft mc = Minecraft.getInstance();
				if (mc != null && mc.player != null) {
					y = mc.player.blockPosition().getY();
				} else {
					y = 64;
				}
			}
			return new BlockPos(x, y, z);
		}

		Matcher triple = TRIPLE_INT.matcher(text);
		if (triple.find()) {
			Integer xVal = parseIntInRangeOrNull(triple.group(1));
			Integer yVal = parseIntInRangeOrNull(triple.group(2));
			Integer zVal = parseIntInRangeOrNull(triple.group(3));
			if (xVal == null || yVal == null || zVal == null) {
				return null;
			}
			return new BlockPos(
				xVal,
				yVal,
				zVal
			);
		}

		Matcher dbl = DOUBLE_INT.matcher(text);
		if (dbl.find()) {
			Integer xx = parseIntInRangeOrNull(dbl.group(1));
			Integer zz = parseIntInRangeOrNull(dbl.group(2));
			if (xx == null || zz == null) {
				return null;
			}
			Minecraft mc = Minecraft.getInstance();
			int yy = (mc != null && mc.player != null) ? mc.player.blockPosition().getY() : 64;
			return new BlockPos(xx, yy, zz);
		}

		return null;
	}

	private static void maybeCreateHopliteSupplyDrop(int x, int z) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null) {
			return;
		}
		WwConfig cfg = getConfig();
		if (cfg == null || !cfg.hopliteEnabled || !cfg.hopliteAutoSupplyDropWaypoints) {
			return;
		}
		BlockPos pos = new BlockPos(x, HOPLITE_SUPPLY_DROP_Y, z);
		if (waypointManager.isOccupied(pos)) {
			return;
		}
		Waypoint created = waypointManager.createWaypoint(pos, "Supply Drop", HOPLITE_SUPPLY_COLOR, DEFAULT_ICON_ID, false, Waypoint.Type.NORMAL);
		created.setAutoSupplyDrop(true);
		created.setDeleteOnArrivalOverride(hopliteSupplyDropDeleteOnArrivalDefault());
		applyHopliteAppearance(created, cfg.hopliteSupplyDropAppearance);
		saveWaypoints();

		if (mc.player != null) {
			try {
				var refOpt = BuiltInRegistries.SOUND_EVENT.get(Identifier.fromNamespaceAndPath("minecraft", "block.note_block.pling"));
				if (refOpt != null && refOpt.isPresent()) {
					SoundEvent snd = refOpt.get().value();
					if (snd != null) mc.player.playSound(snd, 0.9f, 1.3f);
				}
			} catch (Throwable ignored) {
			}
		}
	}

	private static void handleAutoPickUse(net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult providedHit) {
		if (player == null) {
			return;
		}
		WwConfig cfg = getConfig();
		if (cfg == null || !cfg.hopliteEnabled || !cfg.hopliteAutoPickCreatesWaypoint) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null) {
			return;
		}

		ItemStack stack = findAutoPickStack(player);
		if (stack == null || stack.isEmpty()) {
			return;
		}

		net.minecraft.world.phys.HitResult hr = mc.hitResult;
		net.minecraft.world.phys.BlockHitResult hit = (hr instanceof net.minecraft.world.phys.BlockHitResult bhr) ? bhr : providedHit;
		if (hit == null || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
			return;
		}

		int blocks = readAutoPickBlocks(stack);
		if (blocks <= 0) {
			return;
		}
		BlockPos start = hit.getBlockPos();
		// BlockHitResult#getDirection is the clicked face; Auto Pick mines INTO the block (opposite direction).
		net.minecraft.core.Direction side = hit.getDirection().getOpposite();
		int dist = AUTO_PICK_INCLUDES_START ? Math.max(0, blocks - 1) : blocks;
		BlockPos end = start.relative(side, dist);

		String name = AUTO_PICK_NAME_PREFIX + blocks;
		String iconId = autoPickIconId();

		long now = System.currentTimeMillis();
		String updateId = (now - lastAutoPickCreatedAtMs) <= AUTO_PICK_UPDATE_WINDOW_MS ? lastAutoPickWaypointId : null;
		Waypoint existing = updateId != null ? waypointManager.getById(updateId) : null;
		if (existing != null && existing.getType() == Waypoint.Type.NORMAL) {
			if (waypointManager.hasNormalAt(end, existing.getId())) {
				return;
			}
			existing.setPosition(end);
			existing.setName(name);
			existing.setAutoPickWaypoint(true);
			if (!existing.hasDeleteOnArrivalOverride()) {
				existing.setDeleteOnArrivalOverride(hopliteAutoPickDeleteOnArrivalDefault());
			}
			applyHopliteAppearance(existing, getConfig().hopliteAutoPickAppearance);
			saveWaypoints();
			lastAutoPickCreatedAtMs = now;
			return;
		}

		if (waypointManager.isOccupied(end)) {
			return;
		}
		Waypoint created = waypointManager.createWaypoint(end, name, AUTO_PICK_COLOR_BROWN, iconId, false, Waypoint.Type.NORMAL);
		created.setAutoPickWaypoint(true);
		created.setDeleteOnArrivalOverride(hopliteAutoPickDeleteOnArrivalDefault());
		applyHopliteAppearance(created, getConfig().hopliteAutoPickAppearance);
		saveWaypoints();
		lastAutoPickWaypointId = created.getId();
		lastAutoPickCreatedAtMs = now;
	}

	private static void applyHopliteAppearance(Waypoint waypoint, WwConfig.HopliteAppearance appearance) {
		if (waypoint == null) {
			return;
		}
		WwConfig.HopliteAppearance a = appearance != null ? appearance : new WwConfig.HopliteAppearance();

		Waypoint.DisplayMode dm = a.displayMode != null ? a.displayMode : Waypoint.DisplayMode.BOTH;
		if (waypoint.isAutoSupplyDrop()) {
			dm = Waypoint.DisplayMode.LABEL_ONLY;
		}
		waypoint.setDisplayMode(dm);

		Waypoint.LabelType lt = (a.labelType != null && a.labelType != Waypoint.LabelType.NONE) ? a.labelType : Waypoint.LabelType.INITIAL;
		if (dm.includesLabel()) {
			waypoint.setLabelType(lt);
			waypoint.setShowDistanceOverride(a.showDistance);
		} else {
			waypoint.setLabelType(lt);
		}

		if (a.iconId != null && !a.iconId.isBlank()) {
			waypoint.setIconId(a.iconId);
		}
		if (waypoint.getLabelType() == Waypoint.LabelType.ICON) {
			waypoint.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
		}

		WwConfig.DefaultColorRule rule = a.colorRule != null ? a.colorRule : WwConfig.DefaultColorRule.FIXED;
		switch (rule) {
			case FIXED -> waypoint.setColor(a.fixedColorRgb);
			case RANDOM -> waypoint.setColor(pickNewWaypointColor(waypoint.getType()));
			case INHERIT -> waypoint.setColor(a.fixedColorRgb);
		}

		waypoint.setRenderThroughWallsOverride(a.blockThroughWalls);
		if (a.outlineOpacityPercent >= 0) waypoint.setOutlineOpacityPercentOverride(a.outlineOpacityPercent); else waypoint.clearOutlineOpacityPercentOverride();
		if (a.fillOpacityPercent >= 0) waypoint.setFillOpacityPercentOverride(a.fillOpacityPercent); else waypoint.clearFillOpacityPercentOverride();
		if (a.outlineThickness != null && Float.isFinite(a.outlineThickness)) {
			waypoint.setOutlineThicknessOverride(a.outlineThickness);
		} else {
			waypoint.clearOutlineThicknessOverride();
		}
		if (a.iconScale != null && Float.isFinite(a.iconScale)) {
			waypoint.setIconScaleOverride(a.iconScale);
		} else {
			waypoint.clearIconScaleOverride();
		}
	}

	public static boolean isAutoPickWaypoint(Waypoint waypoint) {
		if (waypoint == null || waypoint.getType() != Waypoint.Type.NORMAL) {
			return false;
		}
		if (waypoint.isAutoPickWaypoint()) {
			return true;
		}
		String name = waypoint.getName();
		if (name == null || !name.startsWith(AUTO_PICK_NAME_PREFIX)) {
			return false;
		}
		if ((waypoint.getColor() & 0xFFFFFF) != AUTO_PICK_COLOR_BROWN) {
			return false;
		}
		String iconId = waypoint.getIconId();
		return iconId != null && (iconId.equals(AUTO_PICK_WAYPOINT_ICON_ID) || iconId.equals(AUTO_PICK_WAYPOINT_ICON_ID_LEGACY));
	}

	public static float autoPickArrivalAlphaMul(Waypoint waypoint) {
		if (!isAutoPickWaypoint(waypoint)) {
			return 1.0f;
		}
		AutoPickArrivalState st = AUTO_PICK_ARRIVAL_BY_ID.get(waypoint.getId());
		if (st == null || st.fadeStartAtMs <= 0L) {
			return 1.0f;
		}
		long elapsedMs = System.currentTimeMillis() - st.fadeStartAtMs;
		if (elapsedMs <= 0L) {
			return 1.0f;
		}
		float t = 1.0f - (elapsedMs / (float) Math.max(1L, AUTO_PICK_CLOSE_FADE_MS));
		return Mth.clamp(t, 0.0f, 1.0f);
	}

	private static final class AutoPickArrivalState {
		int insideTicks;
		long fadeStartAtMs;
		long lastSeenGameTick;
	}

	private static void resetQuickWaypointHoldState() {
		quickWaypointDown = false;
		quickWaypointPressedAtMs = 0L;
		quickWaypointHeld = false;
		quickWaypointHoverPosLong = 0L;
		quickWaypointHoverValid = false;
		quickWaypointLastPaintPosLong = 0L;
		quickWaypointHasLastPaintPos = false;
		quickWaypointPaintSubtractMode = false;
		quickWaypointPaintSubtractSinglesOnly = false;
		quickWaypointPaintClumpId = null;
		quickWaypointPaintOwnClump = false;
		quickWaypointPaintDirty = false;
		quickWaypointTapPerformed = false;
		quickWaypointTapPosLong = 0L;
		quickWaypointTapResult = QuickWaypointTapResult.NONE;
	}

	private static BlockPos blockPosFromLong(long packed) {
		return new BlockPos(BlockPos.getX(packed), BlockPos.getY(packed), BlockPos.getZ(packed));
	}

	private static Waypoint getSingleAdjacentOpenClumpFast(BlockPos.MutableBlockPos pos) {
		if (pos == null) {
			return null;
		}
		String foundId = null;
		Waypoint found = null;

		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();

		for (int[] o : NEIGHBOR_OFFSETS_6) {
			TMP_QUICK_NEIGHBOR.set(x + o[0], y + o[1], z + o[2]);
			Waypoint w = waypointManager.getWaypointAt(TMP_QUICK_NEIGHBOR);
			if (w == null || w.getType() != Waypoint.Type.CLUMP) {
				continue;
			}
			if (!waypointManager.isClumpOpen(w.getId())) {
				continue;
			}
			if (foundId == null) {
				foundId = w.getId();
				found = w;
			} else if (!foundId.equals(w.getId())) {
				return null;
			}
		}
		return found;
	}

	private static void tickQuickWaypointHover(Minecraft client) {
		boolean requireTargetWhenSneaking = quickWaypointHeld;
		long packed = resolveQuickWaypointHoverPosLong(client, requireTargetWhenSneaking);
		if (packed == Long.MIN_VALUE) {
			quickWaypointHoverValid = false;
			return;
		}
		quickWaypointHoverPosLong = packed;
		quickWaypointHoverValid = true;
	}

	private static long resolveQuickWaypointHoverPosLong(Minecraft client) {
		return resolveQuickWaypointHoverPosLong(client, false);
	}

	private static long resolveQuickWaypointHoverPosLong(Minecraft client, boolean requireTargetWhenSneaking) {
		if (client == null || client.player == null || client.level == null) {
			return Long.MIN_VALUE;
		}

		boolean sneaking = client.player.isShiftKeyDown();
		boolean tryTarget = sneaking;
		if (tryTarget) {
			HitResult hit = client.hitResult;
			if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
				BlockPos target = ((BlockHitResult) hit).getBlockPos();
				BlockPos resolved = resolveQuickWaypointTargetPos(client, target);
				if (resolved != null) {
					return resolved.asLong();
				}
			}
			if (requireTargetWhenSneaking) {
				return Long.MIN_VALUE;
			}
		}

		BlockPos pos = standingWaypointPos(client.player);
		return pos.asLong();
	}

	private static BlockPos resolveQuickWaypointTargetPos(Minecraft client, BlockPos targetedPos) {
		if (client == null || client.level == null || targetedPos == null) {
			return null;
		}
		if (!areFoliageTargetsIgnored()) {
			return targetedPos;
		}
		if (!isFoliageBlock(client.level, targetedPos)) {
			return targetedPos;
		}

		BlockHitResult reclip = raycastBlockCollider(client);
		if (reclip == null || reclip.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		BlockPos pos = reclip.getBlockPos();
		if (pos == null) {
			return null;
		}
		if (isFoliageBlock(client.level, pos)) {
			return null;
		}
		return pos;
	}

	private static boolean areFoliageTargetsIgnored() {
		WwConfig cfg = getConfig();
		return cfg == null || cfg.targetIgnoresFoliage == null || cfg.targetIgnoresFoliage;
	}

	private static boolean isFoliageBlock(Level level, BlockPos pos) {
		if (level == null || pos == null) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		if (state == null || state.isAir()) {
			return false;
		}
		if (state.getFluidState() != null && !state.getFluidState().isEmpty()) {
			return false;
		}
		if (state.is(BlockTags.FLOWERS) || state.is(BlockTags.SMALL_FLOWERS)) {
			return true;
		}
		if (state.getBlock() instanceof BushBlock) {
			return true;
		}
		if (!state.canBeReplaced()) {
			return false;
		}
		return state.getCollisionShape(level, pos).isEmpty();
	}

	private static BlockHitResult raycastBlockCollider(Minecraft client) {
		if (client == null || client.player == null || client.level == null) {
			return null;
		}
		double reach = client.player.blockInteractionRange();
		Vec3 from = client.player.getEyePosition(1.0f);
		Vec3 dir = client.player.getViewVector(1.0f);
		Vec3 to = from.add(dir.x * reach, dir.y * reach, dir.z * reach);
		ClipContext ctx = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player);
		return client.level.clip(ctx);
	}

	private enum QuickWaypointTapResult {
		NONE,
		CREATED_NORMAL,
		REMOVED_NORMAL,
		RESTORED_NORMAL,
		ADDED_TO_CLUMP,
		MOVED_INTO_CLUMP,
		REMOVED_FROM_CLUMP,
		LOCKED
	}

	private static QuickWaypointTapResult handleQuickWaypointTap(Minecraft client, BlockPos pos) {
		if (client == null || client.player == null || client.level == null) {
			if (client != null && client.gui != null && client.gui.getChat() != null) {
				displayClientMessage(client, Component.literal("wWaypoints: Join a world first."), false);
			}
			return QuickWaypointTapResult.NONE;
		}
		if (pos == null) {
			return QuickWaypointTapResult.NONE;
		}

		com.wwaypoints.client.WaypointMenuNavigation.State nav = WAYPOINT_MENU_NAV_BY_CONTEXT.get(foldedContextKeyForCurrent());
		QuickCreateContainer container = resolveQuickCreateContainer(nav);
		boolean allowClumpInteraction = nav == null || nav.stack().isEmpty() || nav.activeType() != com.wwaypoints.client.WaypointMenuNavigation.ScopeType.ITEM;

		QuickWaypointKey quickKey = quickWaypointKey(client, pos);
		Waypoint existing = waypointManager.getWaypointAt(pos);
		if (existing != null) {
			if (!allowsWaypointInWaypointMenuNavigationScope(existing.getId())) {
				return QuickWaypointTapResult.NONE;
			}
			if (existing.isLocked()) {
				if (client.gui != null && client.gui.getChat() != null) {
					displayClientMessage(client, Component.literal("wWaypoints: Waypoint is locked."), false);
				}
				return QuickWaypointTapResult.LOCKED;
			}
			if (existing.getType() == Waypoint.Type.CLUMP) {
				if (waypointManager.isClumpOpen(existing.getId())) {
					ClumpData.Member removed = waypointManager.removeMemberFromClump(existing.getId(), pos);
					if (removed != null) {
						ClumpData data = waypointManager.getClumpData(existing.getId());
						if (data == null || data.size() == 0) {
							waypointManager.removeWaypoint(existing);
						}
						saveWaypoints();
						return QuickWaypointTapResult.REMOVED_FROM_CLUMP;
					}
				}
				return QuickWaypointTapResult.NONE;
			}
			if (existing.getType() == Waypoint.Type.NORMAL) {
				Waypoint openClump = waypointManager.getSingleAdjacentOpenClump(pos);
				if (openClump != null && (!allowClumpInteraction || !allowsWaypointInWaypointMenuNavigationScope(openClump.getId()))) {
					openClump = null;
				}
				if (openClump != null && !openClump.isLocked()) {
					String name = existing.getName() != null ? existing.getName() : "";
					waypointManager.removeWaypoint(existing);
					waypointManager.addMemberToClump(openClump, pos, name);
					saveWaypoints();
					return QuickWaypointTapResult.MOVED_INTO_CLUMP;
				}
				if (quickKey != null) {
					QUICK_WAYPOINT_SESSION_CACHE.remove(quickKey);
				}
				waypointManager.removeWaypoint(existing);
				saveWaypoints();
				return QuickWaypointTapResult.REMOVED_NORMAL;
			}
			return QuickWaypointTapResult.NONE;
		}

		Waypoint openClump = waypointManager.getSingleAdjacentOpenClump(pos);
		if (openClump != null && (!allowClumpInteraction || !allowsWaypointInWaypointMenuNavigationScope(openClump.getId()))) {
			openClump = null;
		}
		if (openClump != null) {
			if (openClump.isLocked()) {
				if (client.gui != null && client.gui.getChat() != null) {
					displayClientMessage(client, Component.literal("wWaypoints: Waypoint is locked."), false);
				}
				return QuickWaypointTapResult.LOCKED;
			}
			waypointManager.addMemberToClump(openClump, pos, "");
			saveWaypoints();
			return QuickWaypointTapResult.ADDED_TO_CLUMP;
		}

		if (quickKey != null) {
			QUICK_WAYPOINT_SESSION_CACHE.remove(quickKey);
		}

		Waypoint created = waypointManager.createWaypoint(pos, "", pickNewWaypointColor(Waypoint.Type.NORMAL), DEFAULT_ICON_ID, false, Waypoint.Type.NORMAL);
		applyDefaultsToNewWaypoint(pos, created);
		applyQuickCreateContainerToWaypoint(created, container);
		boolean exitedDeaths = resetWaypointMenuNavigationIfDeathsFolderActive(nav);
		boolean navChanged = navigateToContainerAfterQuickCreateIfNeeded(nav, container);
		saveWaypoints();
		if (exitedDeaths || navChanged) {
			notifyWaypointMenuNavigationChangedIfOpen();
		}
		return QuickWaypointTapResult.CREATED_NORMAL;
	}

	private static boolean resetWaypointMenuNavigationIfDeathsFolderActive(com.wwaypoints.client.WaypointMenuNavigation.State nav) {
		if (nav == null || nav.activeType() != com.wwaypoints.client.WaypointMenuNavigation.ScopeType.FOLDER) {
			return false;
		}
		String folderId = nav.activeId();
		if (folderId == null || folderId.isBlank()) {
			return false;
		}
		Waypoint folder = waypointManager.getById(folderId);
		if (!isSystemDeathsFolder(folder)) {
			return false;
		}
		nav.resetToRoot();
		return true;
	}

	private static boolean navigateToContainerAfterQuickCreateIfNeeded(com.wwaypoints.client.WaypointMenuNavigation.State nav, QuickCreateContainer container) {
		if (nav == null || nav.activeType() != com.wwaypoints.client.WaypointMenuNavigation.ScopeType.ITEM || container == null) {
			return false;
		}
		java.util.List<com.wwaypoints.client.WaypointMenuNavigation.Entry> before = new java.util.ArrayList<>(nav.stack());

		String groupId = container.groupId();
		if (groupId != null && !groupId.isBlank()) {
			nav.enterGroup(groupId, waypointManager);
		} else {
			String folderId = container.folderId();
			if (folderId != null && !folderId.isBlank()) {
				nav.enterFolder(folderId, waypointManager);
			} else if (nav.canGoBack()) {
				nav.goBack();
			} else {
				nav.resetToRoot();
			}
		}
		return !before.equals(nav.stack());
	}

	private static void notifyWaypointMenuNavigationChangedIfOpen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.screen instanceof com.wwaypoints.client.screen.WaypointListScreen s) {
			s.onExternalNavigationChanged();
		}
	}

	private static QuickCreateContainer resolveQuickCreateContainer(com.wwaypoints.client.WaypointMenuNavigation.State nav) {
		if (nav == null) {
			return new QuickCreateContainer(null, null);
		}
		java.util.List<com.wwaypoints.client.WaypointMenuNavigation.Entry> stack = nav.stack();
		if (stack.isEmpty()) {
			return new QuickCreateContainer(null, null);
		}

		int start = stack.size() - 1;
		com.wwaypoints.client.WaypointMenuNavigation.Entry last = stack.get(start);
		if (last != null && last.type() == com.wwaypoints.client.WaypointMenuNavigation.ScopeType.ITEM) {
			start--;
		}

		String folderCandidate = null;
		for (int i = start; i >= 0; i--) {
			com.wwaypoints.client.WaypointMenuNavigation.Entry e = stack.get(i);
			if (e == null || e.id() == null || e.id().isBlank() || e.type() == null) {
				continue;
			}
			if (e.type() == com.wwaypoints.client.WaypointMenuNavigation.ScopeType.GROUP) {
				Waypoint wp = waypointManager.getById(e.id());
				if (wp != null && wp.getType() == Waypoint.Type.GROUP) {
					return new QuickCreateContainer(null, e.id());
				}
			} else if (e.type() == com.wwaypoints.client.WaypointMenuNavigation.ScopeType.FOLDER) {
				Waypoint wp = waypointManager.getById(e.id());
				if (wp != null && wp.getType() == Waypoint.Type.FOLDER && !isSystemDeathsFolder(wp)) {
					folderCandidate = e.id();
					// Keep searching in case there is a deeper group entry.
				}
			}
		}

		return new QuickCreateContainer(folderCandidate, null);
	}

	private static void applyQuickCreateContainerToWaypoint(Waypoint created, QuickCreateContainer container) {
		if (created == null || container == null) {
			return;
		}
		String groupId = container.groupId();
		if (groupId != null && !groupId.isBlank()) {
			Waypoint group = waypointManager.getById(groupId);
			if (group != null && group.getType() == Waypoint.Type.GROUP) {
				waypointManager.addMemberToGroup(group, created);
				return;
			}
		}
		String folderId = container.folderId();
		if (folderId != null && !folderId.isBlank()) {
			Waypoint folder = waypointManager.getById(folderId);
			if (folder != null && folder.getType() == Waypoint.Type.FOLDER) {
				waypointManager.addMemberToFolder(folder, created);
			}
		}
	}

	private static void startQuickWaypointHoldSession(Minecraft client) {
		// Legacy entry point; current behavior uses enterQuickWaypointPaintMode.
		enterQuickWaypointPaintMode(client, false, false);
	}

	private static void finishQuickWaypointHoldSession(Minecraft client) {
		finishQuickWaypointPaintSession();
	}

	private static QuickWaypointTapResult safeHandleQuickWaypointTap(Minecraft client, BlockPos pos) {
		try {
			return handleQuickWaypointTap(client, pos);
		} catch (Throwable t) {
			LOGGER.error("Quick waypoint tap failed", t);
			if (client != null && client.gui != null && client.gui.getChat() != null) {
				displayClientMessage(client, Component.literal("wWaypoints: Quick create failed. Reopen the client and try again."), false);
			}
			return QuickWaypointTapResult.NONE;
		}
	}

	private static void safeFinishQuickWaypointHoldSession(Minecraft client) {
		try {
			finishQuickWaypointHoldSession(client);
		} catch (Throwable t) {
			LOGGER.error("Quick waypoint hold session finish failed", t);
		}
	}

	private static void enterQuickWaypointPaintMode(Minecraft client, boolean forceAddMode, boolean paintCurrentImmediately) {
		if (client == null || client.player == null || client.level == null) {
			return;
		}
		if (!quickWaypointHoverValid && !quickWaypointTapPerformed) {
			return;
		}

		long seedPosLong = quickWaypointTapPerformed ? quickWaypointTapPosLong : (quickWaypointHoverValid ? quickWaypointHoverPosLong : 0L);
		if (seedPosLong == 0L) {
			return;
		}
		long currentPosLong = quickWaypointHoverValid ? quickWaypointHoverPosLong : seedPosLong;

		quickWaypointHeld = true;
		startQuickWaypointPaintSessionAt(client, seedPosLong, forceAddMode);

		// Seed the paint session by ensuring the starting position is included.
		quickWaypointHasLastPaintPos = true;
		quickWaypointLastPaintPosLong = seedPosLong;
		paintAt(client, seedPosLong);

		if (paintCurrentImmediately && currentPosLong != seedPosLong) {
			quickWaypointLastPaintPosLong = currentPosLong;
			paintAt(client, currentPosLong);
		}
	}

	private static void tickQuickWaypointPaintSession(Minecraft client) {
		if (!quickWaypointHoverValid) {
			return;
		}
		long posLong = quickWaypointHoverPosLong;
		if (quickWaypointHasLastPaintPos && posLong == quickWaypointLastPaintPosLong) {
			return;
		}
		quickWaypointHasLastPaintPos = true;
		quickWaypointLastPaintPosLong = posLong;
		paintAt(client, posLong);
	}

	private static void startQuickWaypointPaintSessionAt(Minecraft client, long seedPosLong, boolean forceAddMode) {
		quickWaypointPaintSubtractMode = false;
		quickWaypointPaintSubtractSinglesOnly = false;
		quickWaypointPaintClumpId = null;
		quickWaypointPaintOwnClump = false;
		quickWaypointPaintDirty = false;
		com.wwaypoints.client.WaypointMenuNavigation.State nav = WAYPOINT_MENU_NAV_BY_CONTEXT.get(foldedContextKeyForCurrent());
		quickWaypointPaintContainer = resolveQuickCreateContainer(nav);
		quickWaypointPaintAllowClumpInteraction = nav == null || nav.stack().isEmpty() || nav.activeType() != com.wwaypoints.client.WaypointMenuNavigation.ScopeType.ITEM;

		if (client == null || client.player == null || client.level == null) {
			return;
		}
		if (seedPosLong == 0L) return;
		TMP_QUICK_POS.set(BlockPos.getX(seedPosLong), BlockPos.getY(seedPosLong), BlockPos.getZ(seedPosLong));
		if (forceAddMode) {
			return;
		}

		Waypoint clumpAt = waypointManager.getClumpAt(TMP_QUICK_POS);
		if (clumpAt != null && clumpAt.getType() == Waypoint.Type.CLUMP) {
			if (!allowsWaypointInWaypointMenuNavigationScope(clumpAt.getId())) {
				clumpAt = null;
			}
		}
		if (clumpAt != null && clumpAt.getType() == Waypoint.Type.CLUMP) {
			if (!clumpAt.isLocked() && waypointManager.isClumpOpen(clumpAt.getId())) {
				quickWaypointPaintSubtractMode = true;
				quickWaypointPaintClumpId = clumpAt.getId();
				return;
			}
		}

		Waypoint normalAt = waypointManager.getNormalAt(TMP_QUICK_POS);
		if (normalAt != null && normalAt.getType() == Waypoint.Type.NORMAL && !normalAt.isLocked()) {
			if (!allowsWaypointInWaypointMenuNavigationScope(normalAt.getId())) {
				return;
			}
			quickWaypointPaintSubtractMode = true;
			quickWaypointPaintSubtractSinglesOnly = true;
		}
	}

	private static void paintAt(Minecraft client, long posLong) {
		if (client == null || client.player == null || client.level == null) {
			return;
		}

		TMP_QUICK_POS.set(BlockPos.getX(posLong), BlockPos.getY(posLong), BlockPos.getZ(posLong));
		String seedNameForNewMember = "";

		if (quickWaypointPaintSubtractMode) {
			if (quickWaypointPaintSubtractSinglesOnly) {
				Waypoint normalAt = waypointManager.getNormalAt(TMP_QUICK_POS);
				if (normalAt == null || normalAt.isLocked()) {
					return;
				}
				if (!allowsWaypointInWaypointMenuNavigationScope(normalAt.getId())) {
					return;
				}
				waypointManager.removeWaypoint(normalAt);
				quickWaypointPaintDirty = true;
				return;
			}
			if (quickWaypointPaintClumpId == null) {
				return;
			}
			Waypoint clump = waypointManager.getById(quickWaypointPaintClumpId);
			ClumpData data = clump != null ? waypointManager.getClumpData(quickWaypointPaintClumpId) : null;
			if (clump == null || data == null || clump.getType() != Waypoint.Type.CLUMP) {
				return;
			}
			if (!waypointManager.isClumpOpen(quickWaypointPaintClumpId) || clump.isLocked()) {
				return;
			}
			if (!data.contains(TMP_QUICK_POS)) {
				return;
			}
			ClumpData.Member removed = waypointManager.removeMemberFromClump(quickWaypointPaintClumpId, TMP_QUICK_POS);
			if (removed != null) {
				quickWaypointPaintDirty = true;
				if (data.size() <= 0) {
					// If the clump is fully erased, remove it immediately so no "origin" block can re-render mid-hold.
					waypointManager.removeWaypoint(clump);
					quickWaypointPaintClumpId = null;
					quickWaypointPaintOwnClump = false;
				}
			}
			return;
		}

		if (quickWaypointPaintClumpId == null) {
			Waypoint adjacent = getSingleAdjacentOpenClumpFast(TMP_QUICK_POS);
			if (adjacent != null && (!quickWaypointPaintAllowClumpInteraction || !allowsWaypointInWaypointMenuNavigationScope(adjacent.getId()))) {
				adjacent = null;
			}
			if (adjacent != null && adjacent.getType() == Waypoint.Type.CLUMP && !adjacent.isLocked()) {
				quickWaypointPaintClumpId = adjacent.getId();
			} else {
				if (waypointManager.isOccupied(TMP_QUICK_POS)) {
					Waypoint normalAt = waypointManager.getNormalAt(TMP_QUICK_POS);
					if (normalAt == null || normalAt.isLocked()) {
						return;
					}
					if (!allowsWaypointInWaypointMenuNavigationScope(normalAt.getId())) {
						return;
					}
					seedNameForNewMember = normalAt.getName() != null ? normalAt.getName() : "";
					waypointManager.removeWaypoint(normalAt);
				}
				BlockPos stablePos = TMP_QUICK_POS.immutable();
				int clumpColor = pickNewWaypointColor(Waypoint.Type.CLUMP);
				Waypoint createdClump = waypointManager.createWaypoint(stablePos, "", clumpColor, DEFAULT_ICON_ID, false, Waypoint.Type.CLUMP);
				applyDefaultsToNewWaypoint(stablePos, createdClump);
				applyQuickCreateContainerToWaypoint(createdClump, quickWaypointPaintContainer);
				com.wwaypoints.client.WaypointMenuNavigation.State nav = WAYPOINT_MENU_NAV_BY_CONTEXT.get(foldedContextKeyForCurrent());
				boolean exitedDeaths = resetWaypointMenuNavigationIfDeathsFolderActive(nav);
				boolean navChanged = navigateToContainerAfterQuickCreateIfNeeded(nav, quickWaypointPaintContainer);
				if (exitedDeaths || navChanged) {
					notifyWaypointMenuNavigationChangedIfOpen();
				}
				quickWaypointPaintClumpId = createdClump.getId();
				quickWaypointPaintOwnClump = true;
				quickWaypointPaintDirty = true;
			}
		}

		Waypoint clump = waypointManager.getById(quickWaypointPaintClumpId);
		ClumpData data = clump != null ? waypointManager.getClumpData(quickWaypointPaintClumpId) : null;
		if (clump == null || data == null || clump.getType() != Waypoint.Type.CLUMP) {
			return;
		}
		if (!waypointManager.isClumpOpen(quickWaypointPaintClumpId) || clump.isLocked()) {
			return;
		}
		if (data.contains(TMP_QUICK_POS)) {
			return;
		}

		Waypoint existing = waypointManager.getWaypointAt(TMP_QUICK_POS);
		if (existing != null) {
			if (!allowsWaypointInWaypointMenuNavigationScope(existing.getId())) {
				return;
			}
			if (existing.getType() == Waypoint.Type.NORMAL) {
				if (existing.isLocked()) {
					return;
				}
				String name = existing.getName() != null ? existing.getName() : "";
				BlockPos stablePos = TMP_QUICK_POS.immutable();
				waypointManager.removeWaypoint(existing);
				if (waypointManager.addMemberToClump(clump, stablePos, name)) {
					quickWaypointPaintDirty = true;
				}
				return;
			}
			return;
		}
		if (waypointManager.addMemberToClump(clump, TMP_QUICK_POS.immutable(), seedNameForNewMember)) {
			quickWaypointPaintDirty = true;
		}
	}

	private static void finishQuickWaypointPaintSession() {
		if (quickWaypointPaintClumpId == null) {
			if (quickWaypointPaintDirty) {
				saveWaypoints();
			}
			return;
		}
		Waypoint clump = waypointManager.getById(quickWaypointPaintClumpId);
		ClumpData data = clump != null ? waypointManager.getClumpData(quickWaypointPaintClumpId) : null;
		if (clump == null || data == null || clump.getType() != Waypoint.Type.CLUMP) {
			if (quickWaypointPaintDirty) {
				saveWaypoints();
			}
			return;
		}
		if (data.size() <= 0) {
			waypointManager.removeWaypoint(clump);
			quickWaypointPaintDirty = true;
		} else if (quickWaypointPaintOwnClump) {
			WwConfig cfg = getConfig();
			boolean openDefault = cfg == null || cfg.clumpEditDefault;
			waypointManager.setClumpOpen(quickWaypointPaintClumpId, openDefault);
		}
		if (quickWaypointPaintDirty) {
			saveWaypoints();
		}
	}

	private static ItemStack findAutoPickStack(net.minecraft.world.entity.player.Player player) {
		if (player == null) return ItemStack.EMPTY;
		ItemStack main = player.getMainHandItem();
		if (isAutoPickStack(main)) {
			return main;
		}
		ItemStack off = player.getOffhandItem();
		if (isAutoPickStack(off)) {
			return off;
		}
		return ItemStack.EMPTY;
	}

	private static boolean isAutoPickStack(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		try {
			var cd = stack.getComponents().get(DataComponents.CUSTOM_DATA);
			if (cd == null || cd.isEmpty()) {
				return false;
			}
			CompoundTag tag = cd.copyTag();
			if (tag == null || tag.isEmpty()) {
				return false;
			}
			CompoundTag pbv = tag.getCompoundOrEmpty("PublicBukkitValues");
			if (pbv.isEmpty()) {
				return false;
			}
			String civid = pbv.getStringOr("hoplite:civid", "");
			return AUTO_PICK_CIVID.equals(civid);
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static int readAutoPickBlocks(ItemStack stack) {
		try {
			var cd = stack.getComponents().get(DataComponents.CUSTOM_DATA);
			if (cd == null || cd.isEmpty()) return 0;
			CompoundTag tag = cd.copyTag();
			if (tag == null || tag.isEmpty()) return 0;
			CompoundTag pbv = tag.getCompoundOrEmpty("PublicBukkitValues");
			if (pbv.isEmpty()) return 0;
			String key = "hoplite:trapper_pickaxe_blocks";
			int v = pbv.getIntOr(key, 0);
			if (v <= 0) {
				String s = pbv.getStringOr(key, "");
				v = s != null && !s.isBlank() ? Integer.parseInt(s.trim()) : 0;
			}
			if (v < AUTO_PICK_BLOCKS_MIN) v = AUTO_PICK_BLOCKS_MIN;
			if (v > AUTO_PICK_BLOCKS_MAX) v = AUTO_PICK_BLOCKS_MAX;
			return v;
		} catch (Throwable ignored) {
			return 0;
		}
	}

	private static String autoPickIconId() {
		return AUTO_PICK_WAYPOINT_ICON_ID;
	}

	private static void sendChat(Component message) {
		Minecraft mc = Minecraft.getInstance();
		displayClientMessage(mc, message, false);
	}

	private static void openPartyLinkEnablePrompt() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return;
		}
		Screen parent = mc.screen;
		mc.setScreen(new PartyLinkEnableConfirmScreen(parent, () -> {
			WwConfig cfg = getConfig();
			if (cfg != null && !cfg.partyLinkEnabled) {
				cfg.partyLinkEnabled = true;
				saveConfig();
			}
			partyLinkSync.startSession(Minecraft.getInstance());
		}));
	}

	private static void autoSavePartyLinkDebugLogs(Minecraft client) {
		if (client == null || client.player == null) {
			return;
		}
		WwConfig cfg = getConfig();
		if (cfg == null || !cfg.hopliteEnabled || !cfg.partyLinkEnabled) {
			return;
		}
		long now = System.currentTimeMillis();
		if (now - lastPartyLinkAutoLogAtMs < PARTY_LINK_AUTO_LOG_INTERVAL_MS) {
			return;
		}
		lastPartyLinkAutoLogAtMs = now;
		String playerTag = sanitizeDebugFilePart(client.player.getName().getString());
		StringBuilder merged = new StringBuilder(8192);
		merged.append("=== Runtime ===\n");
		merged.append(partyLinkSync.buildDebugReport1() != null ? partyLinkSync.buildDebugReport1() : "");
		merged.append("\n\n=== Snapshot ===\n");
		merged.append(partyLinkSync.buildDebugReport2() != null ? partyLinkSync.buildDebugReport2() : "");
		merged.append('\n');
		writePartyLinkDebugSnapshot(client, "party-link-" + playerTag + "-latest.log", merged.toString());
	}

	private static void writePartyLinkDebugSnapshot(Minecraft client, String fileName, String body) {
		if (fileName == null || fileName.isBlank()) {
			return;
		}
		try {
			Path gameDir = (client != null && client.gameDirectory != null)
				? client.gameDirectory.toPath()
				: Path.of(".");
			Path logDir = gameDir.resolve("wWaypoints").resolve("party-link");
			Files.createDirectories(logDir);
			Path out = logDir.resolve(fileName);
			Files.writeString(out, body != null ? body : "", StandardCharsets.UTF_8);
		} catch (Exception ignored) {
		}
	}

	private static String sanitizeDebugFilePart(String raw) {
		if (raw == null || raw.isBlank()) {
			return "client";
		}
		String cleaned = raw.replaceAll("[^A-Za-z0-9._-]", "_");
		return cleaned.isBlank() ? "client" : cleaned;
	}

	private static Component onOffLine(String label, boolean enabled) {
		return Component.literal(label + ": ")
			.append(Component.literal(enabled ? "ON" : "OFF").withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
	}

	// (intentionally no "contains letters" guard; we support triples inside messages like "<player> 10 20 30")
}

