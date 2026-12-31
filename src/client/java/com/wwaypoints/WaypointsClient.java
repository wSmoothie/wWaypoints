package com.wwaypoints;

import com.wwaypoints.client.BlockModelHighlightGeometry;
import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.screen.WaypointListScreen;
import com.wwaypoints.client.screen.WaypointUndoHistoryStore;
import com.wwaypoints.client.screen.WaypointCreatePreset;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.sharing.WaypointSharingService;
import com.wwaypoints.client.sharing.PartySyncService;
import com.wwaypoints.client.TransientWaypointFilter;
import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.ModConfig;
import com.wwaypoints.client.ConfigStorage;
import com.wwaypoints.client.ModPaths;
import com.wwaypoints.client.ClientCommandRegistrar;
import com.wwaypoints.client.WaypointTemplates;
import com.wwaypoints.client.WaylandCursorRecoveryService;
import com.wwaypoints.client.WorldContextResolver;
import com.wwaypoints.client.RealmConnectionContext;
import com.wwaypoints.client.KeyInputService;
import com.wwaypoints.client.ToggleSneakService;
import com.wwaypoints.client.ChatWaypointIntegration;
import com.wwaypoints.client.WaypointTemplateService;
import com.wwaypoints.client.SystemFolderService;
import com.wwaypoints.client.WaypointColorService;
import com.wwaypoints.client.WaypointMenuContextService;
import com.wwaypoints.client.WaypointCreationService;
import com.wwaypoints.client.WaypointRenderProjectionService;
import com.wwaypoints.client.WorldBlockIconService;
import com.wwaypoints.client.WaypointTargetingService;
import com.wwaypoints.client.PresetQuickWaypointService;
import com.wwaypoints.client.WaypointKeybindHandler;
import com.wwaypoints.client.DeathWaypointService;
import com.wwaypoints.client.DeathWaypointRuntime;
import com.wwaypoints.client.HopliteWaypointRuntime;
import com.wwaypoints.client.KeybindModifierGuard;
import com.wwaypoints.client.ModKeybindings;
import com.wwaypoints.client.ServerTransferService;
import com.wwaypoints.client.StartupStateService;
import com.wwaypoints.client.ServerFeaturePolicy;
import com.wwaypoints.client.ServerWaypointRuntime;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import com.wwaypoints.client.util.ClientDimensionUtils;
import com.wwaypoints.client.util.KeyMappingUtils;
import com.wwaypoints.client.label.preset.LabelPresetStore;
//? if fabric
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import com.mojang.blaze3d.platform.InputConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.List;
import java.util.Set;

public class WaypointsClient
	//? if fabric
	implements ClientModInitializer
{
	private static final Logger LOGGER = LoggerFactory.getLogger("wWaypoints");

	public static void renderToggleSneakIndicator(net.minecraft.client.gui.GuiGraphics graphics) {
		ToggleSneakService.renderIndicator(graphics, getConfig());
	}

	private static final String DEFAULT_ICON_ID = "minecraft:grass_block";
	private static String currentWorldId = "default";
	private static boolean inWorld;
	private static String currentDimensionId = "minecraft:overworld";
	private static String activeDimensionId = "minecraft:overworld";
	private static volatile long waypointSaveSequence;
	private static boolean menuDimensionOverrideActive;
	private static ModConfig config;
	private static final ModKeybindings keybindings = new ModKeybindings();
	public static final WaypointManager waypointManager = new WaypointManager();
	private static final WaypointManager POLICY_HIDDEN_MANAGER = new WaypointManager();
	private static final WaypointKeybindHandler keybindHandler = new WaypointKeybindHandler(new WaypointKeybindHandler.Context() {
		@Override public ModKeybindings keybindings() { return keybindings; }
		@Override public ModConfig config() { return getConfig(); }
		@Override public WaypointManager waypointManager() { return waypointManager; }
		@Override public com.wwaypoints.client.WaypointMenuNavigation.State navigation() { return getWaypointMenuNavigationForCurrentContext(); }
		@Override public void saveConfig() { WaypointsClient.saveConfig(); }
		@Override public void saveWaypoints() { WaypointsClient.saveWaypoints(); }
		@Override public void notifyNavigationChanged() { notifyWaypointMenuNavigationChangedIfOpen(); }
		@Override public Logger logger() { return LOGGER; }
	});
	private static final PresetQuickWaypointService presetQuickWaypointService = new PresetQuickWaypointService(new PresetQuickWaypointService.Context() {
		@Override public WaypointManager waypointManager() { return waypointManager; }
		@Override public ModConfig config() { return getConfig(); }
		@Override public ModKeybindings keybindings() { return keybindings; }
		@Override public String foldedContextKey() { return foldedContextKeyForCurrent(); }
		@Override public String defaultIconId() { return DEFAULT_ICON_ID; }
		@Override public boolean allowsWaypoint(String waypointId) { return allowsWaypointInWaypointMenuNavigationScope(waypointId); }
		@Override public int fallbackColor(Waypoint.Type type) { return pickNewWaypointColor(type); }
		@Override public void saveWaypoints() { saveGameplayWaypoints(); }
		@Override public void notifyNavigationChanged() { notifyWaypointMenuNavigationChangedIfOpen(); }
		@Override public Logger logger() { return LOGGER; }
	});
	private static final WaypointRenderProjectionService renderProjectionService = new WaypointRenderProjectionService();
	private static final ServerTransferService serverTransferService = new ServerTransferService();
	private static final DeathWaypointRuntime deathWaypointRuntime = new DeathWaypointRuntime(new DeathWaypointRuntime.Context() {
		@Override public WaypointManager activeManager() { return waypointManager; }
		@Override public ModConfig config() { return getConfig(); }
		@Override public String currentWorldId() { return currentWorldId; }
		@Override public String activeDimensionId() { return activeDimensionId; }
		@Override public String resolveDimensionId(Minecraft client) { return WaypointsClient.resolveDimensionId(client); }
		@Override public String canonicalizeDimensionId(String raw) { return WaypointsClient.canonicalizeDimensionId(raw); }
		@Override public boolean syncDeathsFolder(WaypointManager manager, boolean enabled) { return syncDeathsFolderInManager(manager, enabled); }
		@Override public void saveWaypoints() { saveGameplayWaypoints(); }
		@Override public void saveConfig() { WaypointsClient.saveConfig(); }
	});
	private static final HopliteWaypointRuntime hopliteWaypointRuntime = new HopliteWaypointRuntime(new HopliteWaypointRuntime.Context() {
		@Override public WaypointManager waypointManager() { return waypointManager; }
		@Override public ModConfig config() { return getConfig(); }
		@Override public String currentWorldId() { return currentWorldId; }
		@Override public String defaultIconId() { return DEFAULT_ICON_ID; }
		@Override public boolean isDeathWaypoint(Waypoint waypoint) { return isDeathWaypointLike(waypoint); }
		@Override public void saveWaypoints() { saveGameplayWaypoints(); }
	});

	public static boolean isSystemDeathsFolder(Waypoint waypoint) {
		return SystemFolderService.isDeathsFolder(waypoint);
	}

	private static boolean syncDeathsFolderInManager(WaypointManager mgr, boolean enabled) {
		return SystemFolderService.syncDeathsFolder(mgr, enabled, WaypointsClient::isDeathWaypointLike);
	}

	private static void log(String location, String message, Object data) {
		// Dev log removed.
	}

	public static void scheduleWaylandCursorRegrab(Minecraft client) {
		WaylandCursorRecoveryService.schedule(client);
	}

	public static int pickNewWaypointColor(Waypoint.Type type) {
		return WaypointColorService.pickNewWaypointColor(getConfig(), type);
	}

	public static KeyMapping getPresetCreateWaypointKey(String presetId) {
		return keybindings.presetCreateKey(presetId);
	}

	// PolyPlus 2.6.2 links directly to this method and expects a Collection return type.
	public static java.util.Collection<java.util.Map.Entry<String, KeyMapping>> getPresetCreateWaypointKeys() {
		return keybindings.presetCreateKeys();
	}

	public static java.util.Collection<KeyMapping> getAllKeyMappings() { return keybindings.allMappings(); }

	public static void syncPresetCreateKeybindings() {
		keybindings.syncPresetCreateKeybindings();
	}

	public static KeyMapping getOpenWaypointMenuKey() {
		return keybindings.openWaypointMenu();
	}

	public static KeyMapping getOpenWaypointSettingsKey() {
		return keybindings.openWaypointSettings();
	}

	public static KeyMapping getToggleSneakKey() {
		return keybindings.toggleSneak();
	}

	public static boolean isToggleSneakEnabled() {
		return ToggleSneakService.isEnabled();
	}

	public static boolean isAllowedByServer() {
		return ServerFeaturePolicy.allowsMod();
	}

	public static void addServerPolicyListener(Runnable listener) {
		ServerFeaturePolicy.addListener(listener);
	}

	public static void acceptServerPolicy(WaypointsPolicyPayload payload) {
		if (ServerFeaturePolicy.apply(payload)) com.wwaypoints.client.ServerPolicyEnforcement.apply(Minecraft.getInstance());
	}

	public static boolean shouldToggleSneakStaySneakedInContainers() {
		return ToggleSneakService.staySneakedInContainersEnabled(getConfig());
	}

	public static boolean areBetterSneakInteractionsEnabled() {
		return ToggleSneakService.betterInteractionsEnabled(getConfig());
	}

	public static boolean isToggleSneakInteractionSuppressed() {
		return ToggleSneakService.interactionSuppressed();
	}

	public static boolean isToggleSneakVanillaSneakInteractionOverrideActive() {
		return ToggleSneakService.vanillaSneakInteractionOverrideActive(Minecraft.getInstance(), getConfig());
	}

	public static void pushToggleSneakInteractionSuppression() {
		ToggleSneakService.pushInteractionSuppression();
	}

	public static void popToggleSneakInteractionSuppression() {
		ToggleSneakService.popInteractionSuppression();
	}

	public static KeyMapping getHideWaypointsKey() {
		return keybindings.hideWaypoints();
	}

	public static KeyMapping getClearUnlockedKey() {
		return keybindings.clearUnlocked();
	}

	public static KeyMapping getSignGuiPopupToggleKey() {
		return keybindings.signGuiPopupToggle();
	}

	public static Component getKeybindDisplayLabel(KeyMapping mapping) {
		return KeyInputService.displayLabel(mapping);
	}

	public static InputConstants.Key resolveInputKey(net.minecraft.client.input.KeyEvent event) {
		return KeyInputService.resolve(event);
	}

	public static void rebindKeyMapping(KeyMapping mapping, InputConstants.Key key) {
		KeyInputService.rebind(mapping, key, keybindings.presetConflictMappings(mapping));
	}

	public static int currentHideWaypointThreshold() {
		return keybindHandler.currentHideThreshold();
	}

	public static void applyConfig(ModConfig cfg) {
		if (cfg == null) {
			return;
		}
		config = com.wwaypoints.client.ExtraFeatures.prepareReplacement(config, cfg, keybindings.toggleSneak());
		com.wwaypoints.client.NotificationPreferences.bind(config);
		keybindHandler.resetHideCycle();
		saveConfig();
	}

	private static boolean initialized;

	public static synchronized void initClient() {
		if (initialized) return;
		initialized = true;
		new WaypointsClient().initializeClient();
	}

	//? if fabric
	@Override
	public void onInitializeClient() {
		initClient();
		//? if fabric
		com.wwaypoints.fabric.WaypointsFabricClientEvents.register();
	}

	private void initializeClient() {
		log("WaypointsClient.onInitializeClient", "Client initialization started", null);

		loadStartupState();
		registerClientCommandManager();
		com.wwaypoints.render.WaypointRenderCallbacks.register(waypointManager, () -> config);
		registerKeybinds();
		registerChatHandlers();
	}

	private static void loadStartupState() {
		config = StartupStateService.load(config);
		com.wwaypoints.client.NotificationPreferences.bind(config);
	}

	private static void registerClientCommandManager() {
		ClientCommandRegistrar.register(WaypointsClient::openWaypointMenuCreateFromChatCoords, hopliteWaypointRuntime::createAutoPickTestWaypoint);
	}

	public static void registerNativeCommands(com.mojang.brigadier.CommandDispatcher<?> dispatcher) { ClientCommandRegistrar.registerCommands(dispatcher, WaypointsClient::openWaypointMenuCreateFromChatCoords, hopliteWaypointRuntime::createAutoPickTestWaypoint); }

	private static void registerKeybinds() {
		keybindings.register(KeyMappingUtils.vanillaSneakOrder());
	}

	public static void tickClient(Minecraft client) {
		com.wwaypoints.render.WaypointOverlayLabelRenderer.onClientTick(client.level);
		com.wwaypoints.client.screen.OneConfigSettingsEntry.tick();
		if (com.wwaypoints.client.BackupKeybindings.needsRestore())
			com.wwaypoints.client.BackupKeybindings.restorePending(client, keybindings.allMappings());
		com.wwaypoints.client.ExtraFeatures.tick(client, config, keybindings.toggleSneak(), keybindings.signGuiPopupToggle());
		// Runs before the policy gate: most of the warmup happens on the title screen, where no
		// server has had the chance to send a policy yet.
		com.wwaypoints.client.GuiWarmup.tick(client);
		// Runs before the policy gate: optional-mod render compatibility is independent of whether
		// the server permits waypoint features.
		com.wwaypoints.client.compat.GnetumCompat.tick();
		// Runs before the server policy gate: an operator message is about the
		// player's account and their copy of the mod, not about whatever server
		// they happen to be connected to, and it is only ever shown in the menu.
		com.wwaypoints.client.screen.ClientMessagePrompt.tick(client);
		ServerWaypointRuntime.get().observeConnection();
		if (!ServerFeaturePolicy.allowsMod()) {
			com.wwaypoints.client.ServerPolicyEnforcement.apply(client);
			if (ServerFeaturePolicy.serverAllowsMod()) {
				// Settings stay reachable, so their imports still need the current world and dimension.
				tickWorldContext(client);
				tickServerTransferDetection(client);
			}
			keybindHandler.tickBlockedByServer(client);
			return;
		}
		com.wwaypoints.client.diagnostics.HopliteCapture.tick(client);
		com.wwaypoints.client.hoplite.HoplitePartyIntegration.tick(client);
		WaylandCursorRecoveryService.tick(client);
		tickWorldContext(client);
		tickServerTransferDetection(client);
		com.wwaypoints.client.LanWorldSession.tick(client);
		WaypointSharingService.get().tick(client);
		if (ServerFeaturePolicy.allowsMod()) hopliteWaypointRuntime.tickSupplyDrops(client);
		ServerWaypointRuntime.get().tick(client, waypointManager, menuDimensionOverrideActive);
		tickDeathWaypoints(client);
		if (ServerFeaturePolicy.allowsMod()) hopliteWaypointRuntime.tickAutoPick(client);
		maybeCreateDeathWaypointOnDeath(client);
		handlePresetCreateWaypointKeys(client);
		handleOpenWaypointMenuKey(client);
		keybindHandler.tick(client);
	}

	private static void handlePresetCreateWaypointKeys(Minecraft client) {
		presetQuickWaypointService.tick(client);
	}

	private static void tickWorldContext(Minecraft client) {
		// Leaving already saved the last dimension. Switching here would save it again without its world.
		if (client == null || client.level == null) return;
		String dimNow = resolveDimensionId(client);
		if (dimNow != null && !dimNow.equals(currentDimensionId)) {
			BlockModelHighlightGeometry.releaseWorldShapes();
			clearProjectedRenderWaypoints();
			currentDimensionId = dimNow;
			if (!menuDimensionOverrideActive) {
				switchActiveDimension(currentDimensionId);
			}
		}
		if (menuDimensionOverrideActive && client != null && com.wwaypoints.client.compat.ClientScreenCompat.screen(client) == null) {
			clearWaypointMenuDimensionOverride(client);
		}
		if (!menuDimensionOverrideActive && refreshRememberedDefaultBlockIcons()) {
			saveWaypoints();
		}
	}

	private static void handleOpenWaypointMenuKey(Minecraft client) {
		while (KeybindModifierGuard.consumeClick(keybindings.openWaypointMenu())) {
			if (com.wwaypoints.client.ServerPolicyFeedback.rejectIfDisabled(client)) continue;
			if (client.player == null || client.level == null) {
				showJoinWorldFirst(client);
				continue;
			}
			try {
				openWaypointMenuFromKeybind(client);
			} catch (Exception e) {
				LOGGER.error("Exception opening screen", e);
			}
		}
	}

	private static void openWaypointMenuFromKeybind(Minecraft client) {
		// Only treat "menu dimension override" as active when the user explicitly selects a dimension in the UI.
		// Opening the menu normally should not put us into override mode.
		currentDimensionId = resolveDimensionId(client);
		if (projectedRenderWaypointsValidForCurrentWorld()) {
			menuDimensionOverrideActive = true;
			switchActiveDimension(renderProjectionService.sourceDimensionId());
		} else {
			clearProjectedRenderWaypoints();
			menuDimensionOverrideActive = false;
			switchActiveDimension(currentDimensionId);
		}
		try {
			waypointManager.applyWaypointMenuSortNow(client.player != null ? client.player.blockPosition() : null);
		} catch (Throwable ignored) {
		}
		WaypointTargetingService.InteractionPosition interaction = resolveInteractionPos(client);
		BlockPos pos = interaction.pos();
		Waypoint target = pos != null ? waypointManager.getWaypointAt(pos) : null;

		if ((target != null || !interaction.targeted() || pos == null)
			&& com.wwaypoints.client.screen.OneConfigSettingsEntry.openNativeWaypoints(target != null ? target.getId() : null)) return;
		WaypointListScreen screen;
		if (target != null) {
			screen = new WaypointListScreen(target.getId());
		} else if (interaction.targeted() && pos != null) {
			screen = new WaypointListScreen(null, pos);
		} else {
			screen = new WaypointListScreen(null);
		}
		client.setScreen(screen);
	}

	private static void showJoinWorldFirst(Minecraft client) {
		if (client.gui != null && client.gui.getChat() != null) {
			com.wwaypoints.client.compat.ClientMessageCompat.chat(client, Component.literal("wWaypoints: Join a world first."));
		}
	}

	private static void registerChatHandlers() {
		ChatWaypointIntegration.register(WaypointsClient::getConfig, WaypointsClient::openWaypointMenuCreateFromChatCoords, hopliteWaypointRuntime::maybeCreateSupplyDrop);
	}

	public static void stopClient() {
		if (WaypointStorage.getActiveLocation() != null) {
			saveWaypoints();
		}
		WaypointStorage.finishPendingSaves();
	}

	public static void handleWorldJoin(Minecraft client) {
		WaypointStorage.finishPendingSaves();
		ServerWaypointRuntime.get().onJoin(); ServerFeaturePolicy.onJoin();
		com.wwaypoints.client.LanWorldSession.begin(client);
		String resolvedWorldId = WorldContextResolver.worldId(client);
		serverTransferService.onWorldJoin(client);
		currentWorldId = resolvedWorldId;
		inWorld = true;
		currentDimensionId = resolveDimensionId(client);
		activeDimensionId = currentDimensionId;
		WaypointStorage.setActiveLocation(WorldContextResolver.joinWorldLocation(client, resolvedWorldId));
		LabelPresetStore.ensureLoaded();
		menuDimensionOverrideActive = false;
		clearProjectedRenderWaypoints();
		resetWorldState();

		WaypointStorage.LoadResult loaded = WaypointStorage.loadByDimensionId(currentWorldId, currentDimensionId);
		applyFoldedStateFromLoad(currentWorldId, currentDimensionId, loaded);
		waypointManager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		sanitizeWaypointMenuNavigationForCurrentContext();
		migrateLegacyRenderThroughWallsDefaults();
		ModConfig cfg = getConfig();
		boolean folderChanged = syncDeathsFolderInManager(waypointManager, cfg != null && cfg.deathWaypoints);
		folderChanged |= syncHopliteFolderInManager(waypointManager, true);
		if (folderChanged) {
			saveWaypoints();
		}
		// Persist any on-load cleanup (e.g., removing legacy trap entries).
		saveWaypoints();
		WaypointSharingService.get().onWorldJoin(client);
	}

	public static void handleWorldDisconnect() {
		handleWorldDisconnect(true);
	}

	/** {@code leavingServer} false reloads this world's waypoints without leaving, so what the server sent stays. */
	public static void handleWorldDisconnect(boolean leavingServer) {
		// Forge and NeoForge also report a disconnect before the first join, when there is nothing to save yet.
		if (inWorld) saveWaypoints();
		inWorld = false;
		WaypointStorage.finishPendingSaves();
		Object departing = leavingServer ? ServerWaypointRuntime.get().onDisconnect(waypointManager) : null;
		WaypointSharingService.get().onWorldDisconnect();
		serverTransferService.onWorldDisconnect();
		resetWorldState();
		clearProjectedRenderWaypoints();
		WaypointStorage.clearActiveLocation();
		RealmConnectionContext.clear();
		com.wwaypoints.client.LanWorldSession.clear();
		if (leavingServer) ServerFeaturePolicy.onDisconnect(departing); else ServerFeaturePolicy.onWorldReload();
	}

	private static void resetWorldState() {
		deathWaypointRuntime.reset();
		KeybindModifierGuard.reset();
		BlockModelHighlightGeometry.releaseWorldShapes();
	}

	private static void tickDeathWaypoints(Minecraft client) {
		deathWaypointRuntime.tickCleanup(client);
	}

	private static boolean isDeathWaypointLike(Waypoint wp) {
		return DeathWaypointService.isDeathWaypointLike(wp);
	}

	public static void enforceDeathWaypointLimitNow() {
		deathWaypointRuntime.enforceLimitNow();
	}

	public static void syncDeathWaypointsHiddenStateAfterToggle(boolean enabled) {
		deathWaypointRuntime.syncHiddenStateAfterToggle(enabled);
	}

	private static void maybeCreateDeathWaypointOnDeath(Minecraft client) {
		if (ServerFeaturePolicy.allowsMod()) {
			deathWaypointRuntime.maybeCreateOnDeath(client);
		}
	}

	public static boolean isSystemHopliteFolder(Waypoint waypoint) {
		return SystemFolderService.isHopliteFolder(waypoint);
	}

	private static boolean syncHopliteFolderInManager(WaypointManager mgr, boolean enabled) {
		return hopliteWaypointRuntime.syncFolder(mgr, enabled);
	}

	private static void tickServerTransferDetection(Minecraft client) {
		String transferWorldId = serverTransferService.detectTransferredWorldId(client, currentWorldId);
		if (transferWorldId == null || transferWorldId.isBlank() || transferWorldId.equals(currentWorldId)) {
			return;
		}
		switchServerBackendWorld(client, transferWorldId);
	}

	private static void switchServerBackendWorld(Minecraft client, String nextWorldId) {
		if (client == null || nextWorldId == null || nextWorldId.isBlank()) {
			return;
		}
		PartySyncService.get().beginDimensionChange();
		saveWaypoints();
		WaypointStorage.finishPendingSaves();
		// A server transfer can reuse the same client level for a different save.
		BlockModelHighlightGeometry.releaseWorldShapes();
		currentWorldId = nextWorldId;
		currentDimensionId = resolveDimensionId(client);
		activeDimensionId = currentDimensionId;
		menuDimensionOverrideActive = false;
		clearProjectedRenderWaypoints();
		WaypointStorage.setActiveLocation(new WaypointStorage.WorldLocation(ModPaths.WorldKind.SERVER, ModPaths.sanitizeForFilename(nextWorldId)));

		WaypointStorage.LoadResult loaded = WaypointStorage.loadByDimensionId(currentWorldId, currentDimensionId);
		applyFoldedStateFromLoad(currentWorldId, currentDimensionId, loaded);
		waypointManager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		PartySyncService.get().finishDimensionChange();
		sanitizeWaypointMenuNavigationForCurrentContext();
		boolean resolvedPendingBlockIcons = resolvePendingBlockIconImports();
		ModConfig cfg = getConfig();
		boolean syncedSystemFolders = syncDeathsFolderInManager(waypointManager, cfg != null && cfg.deathWaypoints);
		syncedSystemFolders |= syncHopliteFolderInManager(waypointManager, true);
		if (resolvedPendingBlockIcons || syncedSystemFolders) {
			saveWaypoints();
		}
		toast("wWaypoints: Detected server transfer; switched waypoint set.");
		LOGGER.info("Detected server transfer; switched waypoint world id to {}", currentWorldId);
	}

	/** Client-thread snapshots queued for the active manager, independent of disk completion. */
	public static long waypointSaveSequence() {
		return waypointSaveSequence;
	}

	// These writes come from gameplay, outside the menu's undo/redo transaction.
	private static void saveGameplayWaypoints() {
		WaypointUndoHistoryStore.invalidateDimension(getActiveDimensionId());
		saveWaypoints();
	}

	public static void saveWaypoints() {
		if (currentWorldId == null) {
			return;
		}
		sanitizeWaypointMenuNavigationForCurrentContext();
		String dimId = canonicalizeDimensionId(activeDimensionId);
		Set<String> transientIds = ServerWaypointRuntime.withTransientIds(PartySyncService.get().transientWaypointIds(), waypointManager);
		TransientWaypointFilter.Snapshot persistent = TransientWaypointFilter.filter(
			waypointManager.getInternal(),
			waypointManager.getClumpsByIdInternal(),
			waypointManager.getGroupsByIdInternal(),
			waypointManager.getFoldersByIdInternal(),
			transientIds
		);

		WaypointStorage.saveByDimensionIdAsync(
			currentWorldId,
			dimId,
			persistent.waypoints(),
			persistent.clumps(),
			persistent.groups(),
			persistent.folders(),
			getFoldedGroupIdsForCurrentContext().stream().filter(id -> !transientIds.contains(id) && !ServerWaypointRuntime.isServerId(id)).collect(java.util.stream.Collectors.toSet()),
			getFoldedFolderIdsForCurrentContext().stream().filter(id -> !transientIds.contains(id) && !ServerWaypointRuntime.isServerId(id)).collect(java.util.stream.Collectors.toSet()),
			getWaypointMenuNavigationForCurrentContext().stack().stream().filter(entry -> !transientIds.contains(entry.id()) && !ServerWaypointRuntime.isServerId(entry.id())).toList(),
			WaypointSharingService.get()::onLocalWaypointsSaved
		);
		waypointSaveSequence++;
	}

	/**
	 * Reloads the currently active dimension's waypoints from disk into the live manager.
	 * Intended for client-thread use after background IO (e.g., imports).
	 */
	public static void reloadBackupState() {
		config = com.wwaypoints.client.LiveBackupRestore.reloadStores();
		com.wwaypoints.client.NotificationPreferences.bind(config);
		keybindHandler.resetHideCycle();
		com.wwaypoints.client.LiveBackupRestore.reloadNativeState(keybindings);
		resetWorldState();
		if (Minecraft.getInstance().level != null) {
			com.wwaypoints.client.LanWorldSession.begin(Minecraft.getInstance());
			currentWorldId = WorldContextResolver.worldId(Minecraft.getInstance());
			WaypointStorage.setActiveLocation(WorldContextResolver.worldLocation(Minecraft.getInstance(), currentWorldId));
			reloadActiveDimensionWaypoints();
			WaypointSharingService.get().onWorldJoin(Minecraft.getInstance());
		}
	}

	public static void reloadActiveDimensionWaypoints() {
		if (currentWorldId == null) {
			return;
		}
		PartySyncService.get().beginDimensionChange();
		WaypointStorage.flushPendingSaves();
		WaypointStorage.LoadResult loaded = WaypointStorage.loadByDimensionId(currentWorldId, activeDimensionId);
		applyFoldedStateFromLoad(currentWorldId, activeDimensionId, loaded);
		waypointManager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		PartySyncService.get().finishDimensionChange();
		sanitizeWaypointMenuNavigationForCurrentContext();
		boolean resolvedPendingBlockIcons = resolvePendingBlockIconImports();
		ModConfig cfg = getConfig();
		boolean syncedSystemFolders = syncDeathsFolderInManager(waypointManager, cfg != null && cfg.deathWaypoints);
		syncedSystemFolders |= syncHopliteFolderInManager(waypointManager, true);
		if (resolvedPendingBlockIcons || syncedSystemFolders) {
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
				com.wwaypoints.client.compat.ClientMessageCompat.chat(mc, Component.literal("wWaypoints: ").append(styled));
			}
		}
		if (mc.player != null) {
			// Also show in actionbar for in-world usage.
			com.wwaypoints.client.compat.ClientMessageCompat.overlay(mc, styled);
		}
	}

	public static String createTemplateFromGroup(Waypoint group, String desiredNameRaw) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.player == null) {
			return null;
		}
		return new WaypointTemplateService(waypointManager, DEFAULT_ICON_ID).capture(
			group,
			desiredNameRaw,
			standingWaypointPos(client.player),
			WaypointTemplates.Facing.fromPlayer(client)
		);
	}

	public static boolean applyTemplate(WaypointTemplates.Template template) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.player == null) {
			return false;
		}
		boolean applied = new WaypointTemplateService(waypointManager, DEFAULT_ICON_ID).apply(
			template,
			standingWaypointPos(client.player),
			WaypointTemplates.Facing.fromPlayer(client)
		);
		if (applied) {
			saveGameplayWaypoints();
		}
		return applied;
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

	public static WaypointManager getRenderWaypointManager() {
		if (!ServerFeaturePolicy.allowsMod()) return POLICY_HIDDEN_MANAGER;
		return renderProjectionService.renderManager(waypointManager, currentWorldId, currentDimensionId, WaypointsClient::canonicalizeDimensionId);
	}

	private static boolean projectedRenderWaypointsValidForCurrentWorld() {
		return renderProjectionService.valid(currentWorldId, currentDimensionId, WaypointsClient::canonicalizeDimensionId);
	}

	public static void clearProjectedRenderWaypoints() {
		renderProjectionService.clear();
	}

	private static WaypointManager createProjectedRenderWaypoints(String sourceDimensionId, String targetDimensionId) {
		return renderProjectionService.create(waypointManager, sourceDimensionId, targetDimensionId, WaypointsClient::canonicalizeDimensionId);
	}

	private static void activateProjectedRenderWaypoints(String sourceDimensionId, String targetDimensionId, WaypointManager projected) {
		renderProjectionService.activate(currentWorldId, sourceDimensionId, targetDimensionId, projected, WaypointsClient::canonicalizeDimensionId);
	}

	private static String foldedContextKeyForRendering() {
		return renderProjectionService.foldedContextKeyForRendering(
			currentWorldId,
			currentDimensionId,
			WaypointsClient::canonicalizeDimensionId,
			WaypointsClient::foldedContextKey,
			foldedContextKeyForCurrent()
		);
	}

	public static com.wwaypoints.client.WaypointMenuNavigation.State getRenderWaypointMenuNavigation() {
		return WaypointMenuContextService.navigation(foldedContextKeyForRendering());
	}

	public static boolean isRenderWaypointMenuItemFocusActive() {
		return WaypointMenuContextService.itemFocusActive(foldedContextKeyForRendering());
	}

	public static boolean allowsWaypointInRenderNavigationScope(WaypointManager manager, String waypointId) {
		WaypointManager renderManager = manager != null ? manager : getRenderWaypointManager();
		return WaypointMenuContextService.allowsWaypoint(foldedContextKeyForRendering(), renderManager, waypointId);
	}

	public static java.util.List<String> getKnownDimensionIds() {
		java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
		ids.add("minecraft:overworld");
		ids.add("minecraft:the_nether");
		ids.add("minecraft:the_end");
		if (currentDimensionId != null && !currentDimensionId.isBlank()) {
			ids.add(canonicalizeDimensionId(currentDimensionId));
		}
		if (activeDimensionId != null && !activeDimensionId.isBlank()) {
			ids.add(canonicalizeDimensionId(activeDimensionId));
		}
		ids.addAll(WaypointStorage.listDimensionIdsForActiveLocation());
		return new java.util.ArrayList<>(ids);
	}

	private static String foldedContextKey(String worldId, String dimensionId) {
		return WaypointMenuContextService.contextKey(worldId, dimensionId, WaypointsClient::canonicalizeDimensionId);
	}

	private static String foldedContextKeyForCurrent() {
		return foldedContextKey(currentWorldId, activeDimensionId);
	}

	public static java.util.Set<String> getFoldedGroupIdsForCurrentContext() {
		return WaypointMenuContextService.foldedGroupIds(foldedContextKeyForCurrent());
	}

	public static java.util.Set<String> getFoldedFolderIdsForCurrentContext() {
		return WaypointMenuContextService.foldedFolderIds(foldedContextKeyForCurrent());
	}

	public static com.wwaypoints.client.WaypointMenuNavigation.State getWaypointMenuNavigationForCurrentContext() {
		return WaypointMenuContextService.navigation(foldedContextKeyForCurrent());
	}

	public static boolean allowsWaypointInWaypointMenuNavigationScope(String waypointId) {
		return WaypointMenuContextService.allowsWaypoint(foldedContextKeyForCurrent(), waypointManager, waypointId);
	}

	private static void sanitizeWaypointMenuNavigationForCurrentContext() {
		WaypointMenuContextService.sanitizeNavigation(foldedContextKeyForCurrent(), waypointManager);
	}

	public static void setFoldedGroupIdsForCurrentContext(java.util.Set<String> foldedIds) {
		WaypointMenuContextService.setFoldedGroupIds(foldedContextKeyForCurrent(), foldedIds);
	}

	public static void setFoldedFolderIdsForCurrentContext(java.util.Set<String> foldedIds) {
		WaypointMenuContextService.setFoldedFolderIds(foldedContextKeyForCurrent(), foldedIds);
	}

	public static void setWaypointMenuDimensionOverride(String dimensionId) {
		String canonical = canonicalizeDimensionId(dimensionId);
		clearProjectedRenderWaypoints();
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
		String viewedDimensionId = canonicalizeDimensionId(activeDimensionId);
		String actualDimensionId = canonicalizeDimensionId(resolveDimensionId(client));
		WaypointManager projected = createProjectedRenderWaypoints(viewedDimensionId, actualDimensionId);
		menuDimensionOverrideActive = false;
		currentDimensionId = actualDimensionId;
		switchActiveDimension(currentDimensionId);
		activateProjectedRenderWaypoints(viewedDimensionId, actualDimensionId, projected);
	}

	public static ModConfig getConfig() {
		if (config == null) {
			config = ConfigStorage.load();
			com.wwaypoints.client.NotificationPreferences.bind(config);
		}
		return config;
	}

	public static void saveConfig() {
		if (config == null) {
			return;
		}
		ConfigStorage.save(config);
	}

	/** Returns false when the defaults apply now but could not be saved. */
	public static boolean resetConfigToDefaults() {
		config = com.wwaypoints.client.ExtraFeatures.prepareReplacement(config, ConfigStorage.createDefaultConfig(), keybindings.toggleSneak());
		com.wwaypoints.client.NotificationPreferences.bind(config);
		keybindHandler.resetHideCycle();
		resetModKeyMappingsToDefaults();
		syncDeathWaypointsHiddenStateAfterToggle(config.deathWaypoints);
		com.wwaypoints.render.WaypointOverlayLabelRenderer.clearSpriteCache();
		return ConfigStorage.trySave(config);
	}

	private static void resetModKeyMappingsToDefaults() {
		keybindings.resetToDefaults();
	}

	/**
	 * Returns the "standing" block position for placing a waypoint at the player's feet.
	 *
	 * Half-block rule: if the player's feet are halfway (or more) into the current block column,
	 * use that block instead of the block below. This fixes slabs/paths/soul-sand/etc placing one block too low,
	 * while leaving thin blocks like carpet/snow unaffected.
	 */
	public static BlockPos standingWaypointPos(Player player) {
		return WaypointTargetingService.standingWaypointPos(player);
	}

	private static WaypointTargetingService.InteractionPosition resolveInteractionPos(Minecraft client) {
		return WaypointTargetingService.resolveInteractionPos(client);
	}

	private static String iconIdForWorldBlock(BlockPos pos) {
		return WorldBlockIconService.iconIdForWorldBlock(pos);
	}

	public static void initializeNewWaypoint(BlockPos pos, Waypoint waypoint) {
		WaypointCreationService.initializeNewWaypoint(
			pos,
			waypoint,
			waypointManager,
			WaypointsClient::iconIdForWorldBlock
		);
	}

	private static String canonicalizeDimensionId(String raw) {
		return ClientDimensionUtils.canonicalize(raw);
	}

	private static String resolveDimensionId(Minecraft client) {
		return ClientDimensionUtils.resolve(client);
	}

	private static void applyFoldedStateFromLoad(String worldId, String dimensionId, WaypointStorage.LoadResult loaded) {
		WaypointMenuContextService.applyFoldedState(foldedContextKey(worldId, dimensionId), loaded);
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
		PartySyncService.get().beginDimensionChange();
		saveWaypoints();
		WaypointStorage.flushPendingSaves();

		WaypointStorage.LoadResult loaded = WaypointStorage.loadByDimensionId(currentWorldId, canonical);
		// Update activeDimensionId before any "current context" operations (folded state, navigation sanitization).
		// Otherwise, we'll accidentally sanitize the wrong context against the newly loaded manager.
		activeDimensionId = canonical;
		applyFoldedStateFromLoad(currentWorldId, canonical, loaded);
		waypointManager.replaceAll(loaded.waypoints(), loaded.clumpsById(), loaded.groupsById(), loaded.foldersById());
		PartySyncService.get().finishDimensionChange();
		sanitizeWaypointMenuNavigationForCurrentContext();
		boolean resolvedPendingBlockIcons = resolvePendingBlockIconImports();
		if (resolvedPendingBlockIcons || migrateLegacyRenderThroughWallsDefaults()) {
			saveWaypoints();
		}
	}

	private static boolean resolvePendingBlockIconImports() {
		return WorldBlockIconService.resolvePendingBlockIconImports(waypointManager, activeDimensionId);
	}

	private static boolean refreshRememberedDefaultBlockIcons() {
		return WorldBlockIconService.refreshRememberedDefaultBlockIcons(waypointManager, getConfig());
	}

	private static boolean migrateLegacyRenderThroughWallsDefaults() {
		ModConfig cfg = getConfig();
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
		String viewedDimensionId = canonicalizeDimensionId(activeDimensionId);
		String actualDimensionId = canonicalizeDimensionId(resolveDimensionId(client));
		WaypointManager projected = createProjectedRenderWaypoints(viewedDimensionId, actualDimensionId);
		menuDimensionOverrideActive = false;
		currentDimensionId = actualDimensionId;
		switchActiveDimension(currentDimensionId);
		activateProjectedRenderWaypoints(viewedDimensionId, actualDimensionId, projected);
	}

	public static Component withClickableCoords(Component message) {
		if (!ServerFeaturePolicy.allowsMod()) return message;
		return ChatWaypointIntegration.withClickableCoords(message);
	}

	private static void openWaypointMenuCreateFromChatCoords(int x, Integer y, int z, boolean yAsHint) {
		if (com.wwaypoints.client.ServerPolicyFeedback.rejectIfDisabled(Minecraft.getInstance())) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return;
		}
		mc.execute(() -> {
			Minecraft mc2 = Minecraft.getInstance();
			if (mc2 == null) {
				return;
			}
			WaypointCreatePreset preset = new WaypointCreatePreset("Chat waypoint", x, y, z, yAsHint);
			mc2.setScreen(new WaypointListScreen(null, null, preset));
		});
	}

	public static void handleAutoPickUse(net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult providedHit) {
		if (ServerFeaturePolicy.allowsMod()) {
			hopliteWaypointRuntime.handleAutoPickUse(player, providedHit);
		}
	}

	public static boolean isAutoPickWaypoint(Waypoint waypoint) {
		return ServerFeaturePolicy.allowsMod()
			&& hopliteWaypointRuntime.isAutoPickWaypoint(waypoint);
	}

	public static float autoPickArrivalAlphaMul(Waypoint waypoint) {
		return hopliteWaypointRuntime.autoPickArrivalAlphaMultiplier(waypoint);
	}

	private static void notifyWaypointMenuNavigationChangedIfOpen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && com.wwaypoints.client.compat.ClientScreenCompat.screen(mc) instanceof com.wwaypoints.client.screen.WaypointListScreen s) {
			s.onExternalNavigationChanged();
		}
	}

	// (intentionally no "contains letters" guard; we support triples inside messages like "<player> 10 20 30")
}

