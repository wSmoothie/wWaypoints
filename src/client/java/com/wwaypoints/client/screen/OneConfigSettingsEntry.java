package com.wwaypoints.client.screen;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.WaypointsMod;
import com.wwaypoints.client.NotificationPreferences;
import com.wwaypoints.client.ServerFeaturePolicy;
import com.wwaypoints.client.compat.ClientScreenCompat;
import com.wwaypoints.client.compat.LoaderPlatform;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Optional Fabric method entrypoint and bridge to the native OneConfig settings card. */
public final class OneConfigSettingsEntry {
	private static final String ID = "wwaypoints";
	private static final String CONFIG = "org.polyfrost.oneconfig.api.config.v1.";
	private static final String UI = "org.polyfrost.oneconfig.api.ui.v1.";
	private static Method open;
	private static Object route;
	private static Method isEnabled;
	private static final String NATIVE_PAGES = "com.wwaypoints.client.screen.OneClientPages";
	private static Method nativeOpen;
	private static Method nativeOpenWaypoint;
	private static volatile boolean enabled = true;

	private OneConfigSettingsEntry() {}

	// Fabric adapts the Object parameter to ConfigEntrypoint.Context for this method reference.
	public static void register(Object context) throws ReflectiveOperationException {
		Class<?> contextApi = Class.forName(CONFIG + "ConfigEntrypoint$Context");
		contextApi.getMethod("originalScreen", Runnable.class).invoke(context,
			(Runnable) () -> openWaypoints(parent -> new SettingsScreen(parent, false)));

		TreeBuilder tree = new TreeBuilder();
		List<String[]> nativeLayout = registerNativePages();
		if (nativeLayout != null) {
			// Native tabs: each marker row is drawn by the wWaypoints Compose content.
			for (String[] content : nativeLayout) tree.addNativeContent(content[0], content[1], content[2], content[3]);
		} else {
			addLegacyRows(tree);
		}
		tree.register();
		registerOneClientRoute();
		registerToggle();
	}

	private static void addLegacyRows(TreeBuilder tree) throws ReflectiveOperationException {
		tree.addPreferenceSwitches();
		for (SettingsSidebarEntry page : SettingsNavigationModel.sidebarEntries()) {
			if (page.extension != null) {
				addExtension(tree, page.extension);
			} else {
				String title = SettingsNavigationModel.sidebarLabelFor(page.page);
				tree.addPage(page.page.name().toLowerCase(Locale.ROOT), title, page.group, () ->
					openWaypoints(parent -> {
						SettingsScreen settings = new SettingsScreen(parent, false);
						settings.page = page.page;
						return settings;
					}));
			}
		}
	}

	/** Registers the Compose content drawn inside wWaypoints' OneClient mod page. */
	@SuppressWarnings("unchecked")
	private static List<String[]> registerNativePages() {
		try {
			Class<?> pages = Class.forName(NATIVE_PAGES);
			pages.getMethod("register").invoke(null);
			List<String[]> layout = (List<String[]>) pages.getMethod("layout").invoke(null);
			nativeOpen = pages.getMethod("open", String.class);
			nativeOpenWaypoint = pages.getMethod("openWaypoint", String.class);
			return layout;
		} catch (ReflectiveOperationException | LinkageError e) {
			WaypointsMod.LOGGER.warn("Could not register the wWaypoints OneClient pages", e);
			return null;
		}
	}

	/** Whether this build and OneConfig version have the windows that Match OneClient switches to. */
	static boolean canMatchOneClient() {
		return nativeOpen != null;
	}

	/** Native pages replace wWaypoints' own windows while the theme follows OneClient. */
	static boolean nativeUi() {
		return canMatchOneClient() && WaypointsClient.getConfig().matchOneClientTheme;
	}

	public static boolean openNativeWaypoints(String selectedId) {
		if (!nativeUi()) return false;
		return invokeNative(nativeOpenWaypoint, selectedId);
	}

	public static boolean openNativeSettings(SettingsScreen.Page page) {
		return nativeUi() && openNativePage(page);
	}

	private static boolean openNativePage(SettingsScreen.Page page) {
		if (nativeOpen == null) return false;
		String id = switch (page != null ? page : SettingsScreen.Page.GENERAL) {
			case NOTIFICATIONS -> "wwaypoints:notifications";
			case KEYBINDS -> "wwaypoints:keybinds";
			case SHARING -> "wwaypoints:sharing";
			case WAYPOINTS_LABEL_STYLIST -> "wwaypoints:presets";
			case TEMPLATES -> "wwaypoints:templates";
			case HOPLITE -> "wwaypoints:hoplite";
			case IMPORT -> "wwaypoints:data";
			default -> "wwaypoints:general";
		};
		return invokeNative(nativeOpen, id);
	}

	private static boolean invokeNative(Method method, String argument) {
		try {
			method.invoke(null, argument);
			return true;
		} catch (ReflectiveOperationException | LinkageError e) {
			WaypointsMod.LOGGER.warn("Could not open the wWaypoints OneClient page", e);
			return false;
		}
	}

	private static void addExtension(TreeBuilder tree, SettingsExtensions.Entry entry) throws ReflectiveOperationException {
		tree.addPage(entry.id().toString(), entry.label(), entry.group(),
			() -> openWaypoints(parent -> SettingsExtensions.createScreen(parent, entry.id(), false)));
	}

	private static void registerOneClientRoute() {
		if (!LoaderPlatform.isModLoaded("polyplus") && !LoaderPlatform.isModLoaded("oneclient")) return;
		try {
			Class<?> pages = Class.forName(UI + "page.OneConfigPages");
			Object target = pages.getMethod("modConfig", String.class).invoke(null, ID);
			Class<?> destination = Class.forName(UI + "page.OneConfigDestination");
			Class<?> config = Class.forName(UI + "page.OneConfigDestination$ModConfig");
			route = config.getConstructor(target.getClass()).newInstance(target);
			open = Class.forName(UI + "OneConfigUI").getMethod("open", destination);
		} catch (ReflectiveOperationException | LinkageError e) {
			WaypointsMod.LOGGER.warn("Could not register the OneClient settings shortcut", e);
		}
	}

	public static boolean canOpenOneClient() {
		return open != null;
	}

	static void openOneClient() {
		if (open == null) return;
		try {
			open.invoke(null, route);
		} catch (ReflectiveOperationException | LinkageError e) {
			WaypointsMod.LOGGER.warn("Could not open wWaypoints in OneClient", e);
		}
	}

	private static void registerToggle() {
		try {
			Class<?> toggles = Class.forName(UI + "ModToggles");
			toggles.getMethod("manage", String[].class).invoke(null, (Object) new String[] { ID });
			isEnabled = toggles.getMethod("isEnabled", String.class);
		} catch (ReflectiveOperationException | LinkageError e) {
			WaypointsMod.LOGGER.warn("Could not register the OneConfig mod toggle", e);
		}
	}

	public static boolean enabled() {
		return enabled;
	}

	public static void tick() {
		if (isEnabled == null) return;
		try {
			enabled = (boolean) isEnabled.invoke(null, ID);
		} catch (ReflectiveOperationException | LinkageError e) {
			isEnabled = null;
			enabled = true;
			WaypointsMod.LOGGER.warn("Could not read the OneConfig mod toggle", e);
		}
	}

	static void setFollowOneClient(boolean follow) {
		WaypointsClient.getConfig().matchOneClientTheme = follow;
		WaypointsClient.saveConfig();
	}

	private static void openWaypoints(java.util.function.Function<Screen, Screen> factory) {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			if (ServerFeaturePolicy.serverAllowsMod()) {
				client.setScreen(factory.apply(ClientScreenCompat.screen(client)));
			}
		});
	}

	private static final class TreeBuilder {
		private final Class<?> treeType = Class.forName(CONFIG + "Tree");
		private final Class<?> properties = Class.forName(CONFIG + "Properties");
		private final Class<?> node = Class.forName(CONFIG + "Node");
		private final Method metadata = node.getMethod("addMetadata", String.class, Object.class);
		private final Method put = treeType.getMethod("put", node);
		private final Object tree = treeType.getMethod("tree", String.class).invoke(null, ID);

		TreeBuilder() throws ReflectiveOperationException {
			node.getMethod("setTitle", Object.class).invoke(tree, "wWaypoints");
			metadata.invoke(tree, "ui_only", true);
			metadata.invoke(tree, "no_cache", true);
		}

		void register() throws ReflectiveOperationException {
			Class<?> configManager = Class.forName(CONFIG + "ConfigManager");
			Object active = configManager.getMethod("active").invoke(null);
			configManager.getMethod("register", treeType).invoke(active, tree);
		}

		void addPreferenceSwitches() throws ReflectiveOperationException {
			addSwitch("ignoreFov", "Zoom With FOV", "Let zoom mods zoom into waypoint labels.",
				"General", () -> WaypointsClient.getConfig().ignoreFov, SettingsGeneralChanges::zoomWithFov, SettingsDefaults.CONFIG.ignoreFov);
			addSwitch("deathWaypoints", "Death waypoints", "Create a temporary waypoint at your death location.",
				"General", () -> WaypointsClient.getConfig().deathWaypoints, SettingsGeneralChanges::deathWaypoints, SettingsDefaults.CONFIG.deathWaypoints);
			addSwitch("useBlockModel", "Use Block Model", "Fit block highlights to the block model.",
				"General", () -> WaypointsClient.getConfig().useBlockModel, SettingsGeneralChanges::useBlockModel, SettingsDefaults.CONFIG.useBlockModel);
			for (NotificationPreferences.Category category : NotificationPreferences.Category.values()) {
				addSwitch("notifications_" + category.name().toLowerCase(Locale.ROOT), category.label(), category.description(),
					"Notifications", () -> NotificationPreferences.current().enabled(category), enabled -> {
						NotificationPreferences.current().setEnabled(category, enabled);
						WaypointsClient.saveConfig();
					}, true);
			}
		}

		private void addSwitch(String id, String title, String description, String section,
							   Supplier<Boolean> get, Consumer<Boolean> set, boolean defaultValue) throws ReflectiveOperationException {
			Consumer<Boolean> clientSetter = value -> {
				Minecraft client = Minecraft.getInstance();
				Runnable update = () -> {
					if (value != null && ServerFeaturePolicy.allowsMod()) set.accept(value);
				};
				if (client.isSameThread()) update.run();
				else client.execute(update);
			};
			Object property = properties.getMethod("functional", Supplier.class, Consumer.class, String.class,
				Object.class, Object.class, Class.class).invoke(null, get, clientSetter, id, title, description, boolean.class);
			add(property, "Preferences", section, "Switch");
			metadata.invoke(property, "default", defaultValue);
		}

		void addNativeContent(String key, String marker, String tab, String section) throws ReflectiveOperationException {
			String title = section.isEmpty() ? tab : section;
			Object property = properties.getMethod("dummy", String.class, String.class, String.class).invoke(null, key, title, null);
			metadata.invoke(property, "wwaypoints_content", marker);
			add(property, tab, section, "Button");
		}

				void addPage(String id, String title, String group, Runnable opener) throws ReflectiveOperationException {
			Object property = properties.getMethod("dummy", String.class, String.class, String.class)
				.invoke(null, id, title, "Open the " + title + " page in wWaypoints.");
			metadata.invoke(property, "text", "Open");
			metadata.invoke(property, "runnable", opener);
			add(property, group, "Pages", "Button");
		}

		private void add(Object property, String group, String section, String visualizer) throws ReflectiveOperationException {
			metadata.invoke(property, "visualizer", Class.forName(CONFIG + "Visualizer$" + visualizer + "Visualizer"));
			metadata.invoke(property, "category", group);
			metadata.invoke(property, "subcategory", section);
			put.invoke(tree, property);
		}
	}
}
