package com.wwaypoints.dev.parity;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ModConfig;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointManager;
import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.screen.CustomIconPickerScreen;
import com.wwaypoints.client.screen.HsvColorPickerScreen;
import com.wwaypoints.client.screen.IconPickerScreen;
import com.wwaypoints.client.screen.ImportFromWorldScreen;
import com.wwaypoints.client.screen.PresetLibraryScreen;
import com.wwaypoints.client.screen.SettingsScreen;
import com.wwaypoints.client.screen.SimpleNameInputScreen;
import com.wwaypoints.client.screen.StyledConfirmPopupScreen;
import com.wwaypoints.client.screen.TemplateCreateScreen;
import com.wwaypoints.client.screen.TemplateEditorScreen;
import com.wwaypoints.client.screen.WaypointListScreen;
import com.wwaypoints.importers.xaero.XaeroImportScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Function;

import static com.wwaypoints.dev.parity.ParityRunner.onClient;
import static com.wwaypoints.dev.parity.ParityRunner.waitTicks;
import static com.wwaypoints.dev.parity.ParityRunner.waitUntil;

/**
 * Opens every window and does the same things in every Minecraft version, writing what it saw to {@code steps.json}
 * and one picture per step. {@code tools/version-parity/compare.py} compares the results of two versions.
 */
final class ParityScript {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();
	private static final String SCREENS = "com.wwaypoints.client.screen.";
	private static final int GROUND = 200;

	private final Path out;
	private final JsonArray steps = new JsonArray();
	private final java.util.Set<String> names = new java.util.HashSet<>();

	ParityScript(Path out) {
		this.out = out;
	}

	void run() throws Exception {
		waitUntil("the title screen", 240, ParityGame::atTitle);
		waitTicks(40);
		System.out.println("[parity] first window: " + onClient(ParityGame::screen));
		onClient(() -> {
			ParityGame.setWindowSize(1280, 720);
			return null;
		});
		waitTicks(20);
		for (int attempt = 1; ; attempt++) {
			onClient(() -> {
				ParityGame.connect("127.0.0.1", Integer.getInteger("wwaypoints.parity.port", 25599));
				return null;
			});
			// A busy machine can take longer to let the first player in than the game waits.
			waitUntil("the world", 120, () -> ParityGame.inWorld() || ParityGame.disconnected());
			if (onClient(ParityGame::inWorld)) break;
			if (attempt == 5) throw new IllegalStateException("The server refused the player five times");
			waitTicks(100);
		}
		// The runner puts the player on a platform at this height, looking at empty sky.
		waitUntil("the platform", 90, () -> Math.abs(ParityGame.client().player.getY() - GROUND) < 0.01);
		waitTicks(80);
		onClient(() -> {
			ModConfig config = WaypointsClient.getConfig();
			config.uiAnimationMode = ModConfig.UiAnimationMode.NONE;
			WaypointsClient.saveConfig();
			return null;
		});
		inventory();
		seed();
		step("world", () -> null);
		settings();
		dialogs();
		list();
		blocks();
		scales();
		resized();
		// The last picture is still being written when its step ends.
		Thread.sleep(3000);
	}

	// ---- everything the mod offers, without opening a window ----

	private void inventory() throws Exception {
		JsonObject result = onClient(() -> {
			JsonObject all = new JsonObject();
			all.add("defaults", GSON.toJsonTree(new ModConfig()));
			JsonArray keys = new JsonArray();
			for (var mapping : WaypointsClient.getAllKeyMappings()) {
				JsonObject key = new JsonObject();
				key.addProperty("name", mapping.getName());
				key.addProperty("label", WaypointsClient.getKeybindDisplayLabel(mapping).getString());
				key.addProperty("default", mapping.getDefaultKey().getDisplayName().getString());
				keys.add(key);
			}
			all.add("keybinds", keys);
			CommandDispatcher<Object> dispatcher = new CommandDispatcher<>();
			WaypointsClient.registerNativeCommands(dispatcher);
			JsonArray commands = new JsonArray();
			collect(dispatcher.getRoot(), "", commands);
			all.add("commands", commands);
			JsonObject widths = new JsonObject();
			for (char character = ' '; character < 127; character++) widths.addProperty(String.valueOf(character), ParityGame.client().font.width(String.valueOf(character)));
			for (char symbol : "\u2190\u2192\u2026\u2013\u2014\u2022\u25B6\u2620\u2019\u201C\u201D\u00B7\u00D7\u00B0".toCharArray())
				widths.addProperty(String.valueOf(symbol), ParityGame.client().font.width(String.valueOf(symbol)));
			all.add("textWidths", widths);
			// Label icons size their letter by the part of it the font really fills
			JsonObject inks = new JsonObject();
			for (java.lang.reflect.Method method : Class.forName("com.wwaypoints.render.TextInkMetrics").getDeclaredMethods()) {
				if (!method.getName().equals("measureTextInkBounds")) continue;
				method.setAccessible(true);
				for (String letter : "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789agy".split("")) {
					Object ink = method.invoke(null, ParityGame.client().font, letter, false);
					inks.addProperty(letter, ParityReflect.read(ink, "left") + "," + ParityReflect.read(ink, "top") + "," + ParityReflect.read(ink, "right") + "," + ParityReflect.read(ink, "bottom"));
				}
			}
			all.add("letterInk", inks);
			JsonObject names = new JsonObject();
			for (String key : ("a m 1 0 minus equal comma period slash semicolon apostrophe left.bracket right.bracket backslash grave.accent space tab "
				+ "enter escape backspace delete insert home end page.up page.down up down left right caps.lock num.lock scroll.lock print.screen pause "
				+ "f1 f12 left.shift right.shift left.control right.control left.alt right.alt left.win keypad.1 keypad.add keypad.enter keypad.decimal").split(" "))
				names.addProperty(key, com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard." + key).getDisplayName().getString());
			for (String button : List.of("left", "right", "middle", "4", "5"))
				names.addProperty("mouse." + button, com.mojang.blaze3d.platform.InputConstants.getKey("key.mouse." + button).getDisplayName().getString());
			all.add("keyNames", names);
			return all;
		});
		Files.writeString(out.resolve("inventory.json"), GSON.toJson(result));
	}

	private static void collect(CommandNode<?> node, String path, JsonArray commands) {
		for (CommandNode<?> child : node.getChildren()) {
			String next = path + "/" + child.getUsageText();
			commands.add(next);
			collect(child, next, commands);
		}
	}

	// ---- the same waypoints everywhere ----

	private void seed() throws Exception {
		onClient(() -> {
			WaypointManager manager = WaypointsClient.waypointManager;
			waypoint("parity-home", 4, 0, -12, "Home", 0xE53935, "minecraft:red_bed", Waypoint.Type.NORMAL);
			waypoint("parity-mine", -6, 1, -14, "Iron Mine", 0x43A047, "minecraft:iron_ingot", Waypoint.Type.NORMAL);
			waypoint("parity-farm", 0, 3, -16, "Wheat Farm", 0xFDD835, "minecraft:wheat", Waypoint.Type.NORMAL);
			waypoint("parity-locked", 9, 0, -15, "Locked Portal", 0x8E24AA, "minecraft:obsidian", Waypoint.Type.NORMAL).setLocked(true);
			Waypoint first = waypoint("parity-clump-a", -3, 0, -10, "Tower", 0x1E88E5, "minecraft:stone", Waypoint.Type.NORMAL);
			Waypoint second = waypoint("parity-clump-b", -3, 1, -10, "Tower", 0x1E88E5, "minecraft:stone", Waypoint.Type.NORMAL);
			manager.connectWaypoints(first, second);
			Waypoint inFolder = waypoint("parity-shop", 12, 0, -20, "Shop", 0xFB8C00, "minecraft:emerald", Waypoint.Type.NORMAL);
			manager.addMemberToFolder(manager.createEmptyFolder("Town", 0x00ACC1), inFolder);
			Waypoint grouped = waypoint("parity-group-a", -12, 0, -20, "North Gate", 0xD81B60, "minecraft:oak_door", Waypoint.Type.NORMAL);
			manager.createGroup("Gates", new ArrayList<>(List.of(grouped)));
			WaypointsClient.saveWaypoints();
			return null;
		});
		waitTicks(20);
	}

	/** Puts every waypoint back after a step that deleted or changed some. */
	private void seedAgain() throws Exception {
		onClient(() -> {
			WaypointsClient.waypointManager.clearAll();
			WaypointsClient.getWaypointMenuNavigationForCurrentContext().resetToRoot();
			return null;
		});
		seed();
	}

	private static Waypoint waypoint(String id, int x, int y, int z, String name, int color, String icon, Waypoint.Type type) {
		return WaypointsClient.waypointManager.createWaypointWithId(id, new BlockPos(x, GROUND + y, z), name, color, icon, false, type);
	}

	// ---- windows ----

	private void settings() throws Exception {
		Class<?> pages = Class.forName(SCREENS + "SettingsScreen$Page");
		for (Object page : pages.getEnumConstants()) {
			String name = page.toString();
			int tabs = name.equals("IMPORT") || name.equals("TEMPLATES") ? 2 : 1;
			for (int tab = 0; tab < tabs; tab++) {
				int subTab = tab;
				step("settings-" + name.toLowerCase(java.util.Locale.ROOT) + (tab > 0 ? "-" + tab : ""), () -> {
					SettingsScreen screen = new SettingsScreen(null, false);
					ParityReflect.write(screen, "page", page);
					ParityReflect.write(screen, "lastPage", page);
					ParityReflect.write(screen, "importSubTab", subTab);
					ParityGame.client().setScreen(screen);
					return null;
				});
				for (int part = 1; part <= 2; part++) {
					step("settings-" + name.toLowerCase(java.util.Locale.ROOT) + (tab > 0 ? "-" + tab : "") + "-scrolled-" + part, () -> {
						Screen screen = ParityGame.content(ParityGame.screen());
						scroll(screen, screen.width * 0.6, screen.height * 0.6, -6);
						return null;
					});
				}
			}
		}
		step("settings-search", () -> {
			ParityGame.client().setScreen(new SettingsScreen(null, false));
			return null;
		});
		type("settings-search-label", "label");
		step("settings-search-small-drag", () -> {
			EditBox box = box("label");
			if (box == null) return "no text field";
			double x = box.getX() + 40, y = box.getY() + box.getHeight() / 2.0;
			ParityGame.press(x, y);
			ParityGame.dragTo(x + 1, y);
			ParityGame.release(x + 1, y);
			return "selected=" + box.getHighlighted();
		});
		window("label-stylist", parent -> SettingsScreen.labelPresetStylist(null, com.wwaypoints.client.label.preset.LabelPresetStore.defaultPresetId()));
		window("waypoint-label-stylist", parent -> SettingsScreen.waypointLabelStylist(null, byId("parity-home"), () -> { }));
	}

	private void dialogs() throws Exception {
		popup("icon-picker", parent -> new IconPickerScreen(parent, id -> { }, false, null));
		type("icon-picker-search", "stone");
		popup("custom-icon-picker", parent -> new CustomIconPickerScreen(parent, id -> { }, null));
		popup("color-picker", parent -> new HsvColorPickerScreen(parent, Component.literal("Color"), 0x43A047, color -> { }));
		popup("import-from-world", parent -> new ImportFromWorldScreen(parent));
		popup("manage-saves", parent -> ImportFromWorldScreen.manageSaves(parent));
		popup("xaero-import", parent -> new XaeroImportScreen(parent));
		popup("template-editor", parent -> new TemplateEditorScreen(parent));
		popup("template-create", parent -> new TemplateCreateScreen(parent, "My Template", name -> { }));
		popup("preset-library", parent -> new PresetLibraryScreen(parent));
		popup("name-input", parent -> new SimpleNameInputScreen(parent, "Folder name", "Town", name -> { }));
		popup("confirm", parent -> new StyledConfirmPopupScreen(parent, Component.literal("Delete Home?"),
			Component.literal("This can't be undone."), accepted -> { }));
		popup("share-waypoint", parent -> (Screen) ParityReflect.create(SCREENS + "WaypointShareScreen", parent, byId("parity-home")));
		popup("party", parent -> (Screen) ParityReflect.create(SCREENS + "PartySyncScreen", parent, null));
		popup("cloud-folders", parent -> (Screen) ParityReflect.create(SCREENS + "CloudFoldersScreen", parent));
		popup("receive-policy", parent -> (Screen) ParityReflect.create(SCREENS + "SharingReceivePolicyScreen", parent));
		popup("send-preset", parent -> (Screen) ParityReflect.create(SCREENS + "PresetSendScreen", parent,
			com.wwaypoints.client.label.preset.LabelPresetStore.defaultPreset()));
		popup("preset-block-properties", parent -> (Screen) ParityReflect.create(SCREENS + "PresetBlockPropertiesScreen", parent,
			com.wwaypoints.client.label.preset.LabelPresetStore.defaultPresetId()));
	}

	// ---- using the waypoint list ----

	private void list() throws Exception {
		openList("list");
		row("list-select", "parity-home", 0, false);
		row("list-right-click", "parity-home", 1, false);
		key("list-menu-closed", GLFW.GLFW_KEY_ESCAPE);
		openList("list-reopened");
		row("list-open-details", "parity-mine", 0, true);
		editName("list-rename", "Iron Mine", "Gold Mine");
		openList("list-after-rename");
		row("list-select-farm", "parity-farm", 0, false);
		key("list-delete", GLFW.GLFW_KEY_DELETE);
		openList("list-after-delete");
		history("list-undo", "undo");
		history("list-redo", "redo");
		row("list-select-locked", "parity-locked", 0, false);
		key("list-delete-locked", GLFW.GLFW_KEY_DELETE);
		openList("list-folder");
		folder("list-folder-opened", "Town");
		openList("list-search-ready");
		type("list-search", "gate");
		contextMenu("parity-home");
		contextMenu("parity-shop");
		seedAgain();
		openList(null);
		drag("list-drag-into-folder", "parity-home", "Town");
		openList("list-after-drag");
		history("list-undo-drag", "undo");
		seedAgain();
		openList("list-click-buttons");
		for (String button : buttons()) {
			openList(null);
			click("list-button-" + slug(button), button);
		}
		seedAgain();
		openList(null);
		row(null, "parity-home", 0, true);
		for (String button : buttons()) {
			seedAgain();
			openList(null);
			row(null, "parity-home", 0, true);
			click("details-button-" + slug(button), button);
		}
	}

	/** Runs every right-click action on a waypoint, each from the same starting point. */
	private void contextMenu(String waypointId) throws Exception {
		List<String> labels = new ArrayList<>();
		for (int i = 0; i == 0 || i < labels.size(); i++) {
			int index = i;
			seedAgain();
			openList(null);
			if (waypointId.equals("parity-shop")) folder(null, "Town");
			row(null, waypointId, 1, false);
			if (i == 0) labels.addAll(onClient(() -> contextLabels()));
			if (labels.isEmpty()) {
				step("context-" + waypointId, () -> "no menu");
				return;
			}
			step("context-" + waypointId + "-" + slug(labels.get(i)), () -> {
				List<String> now = contextLabels();
				Object action = ((List<?>) ParityReflect.read(ParityGame.content(ParityGame.screen()), "contextMenuActions")).get(index);
				((Runnable) ParityReflect.read(action, "action")).run();
				return String.join(", ", now);
			});
		}
	}

	private static List<String> contextLabels() {
		List<String> labels = new ArrayList<>();
		if (ParityReflect.read(ParityGame.content(ParityGame.screen()), "contextMenuActions") instanceof List<?> actions) {
			for (Object action : actions) labels.add(String.valueOf(ParityReflect.read(action, "label")));
		}
		return labels;
	}

	private void history(String name, String direction) throws Exception {
		step(name, () -> {
			Screen screen = ParityGame.content(ParityGame.screen());
			if (!(screen instanceof WaypointListScreen)) return "list not open";
			ParityReflect.call(screen, direction);
			return null;
		});
	}

	/** Holds the left button on a waypoint and lets go over a folder. */
	private void drag(String name, String waypointId, String folderName) throws Exception {
		Function<Object, Boolean> from = row -> ParityReflect.read(row, "waypoint") instanceof Waypoint waypoint && waypointId.equals(waypoint.getId());
		Function<Object, Boolean> to = row -> Boolean.TRUE.equals(ParityReflect.read(row, "folderHeader"))
			&& ParityReflect.read(row, "waypoint") instanceof Waypoint waypoint && folderName.equals(waypoint.getName());
		double[][] points = onClient(() -> new double[][] {rowPoint(from), rowPoint(to)});
		if (points[0] == null || points[1] == null) {
			step(name, () -> "rows not found");
			return;
		}
		onClient(() -> ParityGame.press(points[0][0], points[0][1]));
		for (int i = 1; i <= 8; i++) {
			double part = i / 8.0;
			onClient(() -> ParityGame.dragTo(points[0][0] + (points[1][0] - points[0][0]) * part, points[0][1] + (points[1][1] + 4 - points[0][1]) * part));
			waitTicks(2);
		}
		step(name + "-held", () -> null);
		step(name, () -> "handled=" + ParityGame.release(points[1][0], points[1][1] + 4));
	}

	private static String slug(String label) {
		return label.replace("+", "plus").replace("\u2190", "back").toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
	}

	/** Marks real blocks, whose shape is saved, then looks at them with the HUD hidden and behind an open menu. */
	private void blocks() throws Exception {
		int[][] places = {{-3, -3}, {-2, -3}, {-1, -3}, {1, -3}, {3, -3}, {-3, 3}, {-1, 3}, {1, 3}};
		seedAgain();
		step("blocks", () -> {
			ParityGame.client().setScreen(null);
			StringBuilder shapes = new StringBuilder();
			for (int[] place : places) {
				BlockPos pos = new BlockPos(place[0], GROUND, place[1]);
				var state = ParityGame.client().level.getBlockState(pos);
				Waypoint waypoint = waypoint("parity-block-" + place[0] + "-" + place[1], place[0], 0, place[1], "Block", 0xE53935, "minecraft:stone", Waypoint.Type.NORMAL);
				var bounds = state.getShape(ParityGame.client().level, pos).bounds();
				shapes.append(place[0]).append(',').append(place[1]).append('=').append(bounds.minX).append(' ').append(bounds.minY).append(' ').append(bounds.minZ)
					.append(' ').append(bounds.maxX).append(' ').append(bounds.maxY).append(' ').append(bounds.maxZ)
					.append(waypoint.getBlockModelShape() == null ? " none; " : "; ");
			}
			return shapes.toString();
		});
		step("hidden-hud", () -> {
			ParityGame.hideHud(true);
			return null;
		});
		onClient(() -> {
			ParityGame.hideHud(false);
			return null;
		});
		seedAgain();
		onClient(() -> {
			for (Waypoint waypoint : WaypointsClient.waypointManager.getInternal()) {
				waypoint.clearSourcePresetId();
				waypoint.clearLabelComposition();
				waypoint.clearLabelGlobals();
				waypoint.setLabelType(Waypoint.LabelType.ICON);
				waypoint.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
				waypoint.setIconId("minecraft:stone");
			}
			return null;
		});
		openList("list-block-icons");
		row("list-block-icons-menu", "parity-home", 1, false);
	}

	/** Every clickable label in the open window, in order. */
	private static List<String> buttons() throws Exception {
		return onClient(() -> {
			List<String> labels = new ArrayList<>();
			for (GuiEventListener child : ParityGame.content(ParityGame.screen()).children()) {
				if (child instanceof AbstractWidget widget && !(child instanceof EditBox) && widget.active
					&& com.wwaypoints.client.compat.WidgetVisibility.get(widget)) {
					String label = widget.getMessage().getString();
					if (!label.isBlank() && !labels.contains(label)) labels.add(label);
				}
			}
			return labels;
		});
	}

	private void scales() throws Exception {
		seedAgain();
		for (int scale : new int[] {1, 3, 4}) {
			onClient(() -> {
				ParityGame.client().setScreen(null);
				ParityGame.setGuiScale(scale);
				return null;
			});
			openList("scale-" + scale + "-list");
			row("scale-" + scale + "-details", "parity-home", 0, true);
			window("scale-" + scale + "-settings", parent -> new SettingsScreen(null, false));
			popup("scale-" + scale + "-icon-picker", parent -> new IconPickerScreen(parent, id -> { }, false, null));
			window("scale-" + scale + "-label-stylist", parent -> SettingsScreen.labelPresetStylist(null,
				com.wwaypoints.client.label.preset.LabelPresetStore.defaultPresetId()));
		}
	}

	/** Last, because some desktops don't give a window its old size back. */
	private void resized() throws Exception {
		onClient(() -> {
			ParityGame.setGuiScale(2);
			return null;
		});
		popup("resized-popup", parent -> new SimpleNameInputScreen(parent, "Folder name", "Town", name -> { }));
		step("resized-popup-smaller", () -> {
			ParityGame.setWindowSize(1000, 600);
			return null;
		});
	}

	// ---- building blocks ----

	private interface Opener {
		Screen open(Screen parent) throws Exception;
	}

	private void window(String name, Opener opener) throws Exception {
		step(name, () -> {
			ParityGame.client().setScreen(null);
			ParityGame.client().setScreen(opener.open(null));
			return null;
		});
	}

	/** Opens a window over Settings, the way the mod's own buttons do. */
	private void popup(String name, Opener opener) throws Exception {
		step(name, () -> {
			SettingsScreen parent = new SettingsScreen(null, false);
			ParityGame.client().setScreen(parent);
			com.wwaypoints.client.screen.ScreenPopupHost.open(parent, opener.open(parent));
			return null;
		});
	}

	private void openList(String name) throws Exception {
		step(name, () -> {
			ParityGame.client().setScreen(null);
			WaypointsClient.getWaypointMenuNavigationForCurrentContext().resetToRoot();
			ParityGame.client().setScreen(new WaypointListScreen());
			return null;
		});
	}

	private void row(String name, String waypointId, int button, boolean doubleClick) throws Exception {
		rowMatching(name, row -> ParityReflect.read(row, "waypoint") instanceof Waypoint waypoint
			&& waypointId.equals(waypoint.getId()), button, doubleClick);
	}

	private void folder(String name, String folderName) throws Exception {
		rowMatching(name, row -> Boolean.TRUE.equals(ParityReflect.read(row, "folderHeader"))
			&& ParityReflect.read(row, "waypoint") instanceof Waypoint waypoint && folderName.equals(waypoint.getName()), 0, true);
	}

	private void rowMatching(String name, Function<Object, Boolean> matches, int button, boolean doubleClick) throws Exception {
		step(name, () -> {
			double[] point = rowPoint(matches);
			if (point == null) return "row not found";
			boolean handled = ParityGame.click(point[0], point[1], button, false);
			if (doubleClick) {
				point = rowPoint(matches);
				if (point != null) handled &= ParityGame.click(point[0], point[1], button, true);
			}
			return "handled=" + handled;
		});
	}

	private static double[] rowPoint(Function<Object, Boolean> matches) throws Exception {
		Screen screen = ParityGame.content(ParityGame.screen());
		if (!(screen instanceof WaypointListScreen)) return null;
		int left = (Integer) ParityReflect.read(screen, "listLeft"), width = (Integer) ParityReflect.read(screen, "listWidth");
		int top = (Integer) ParityReflect.read(screen, "listTop"), height = (Integer) ParityReflect.read(screen, "listHeight");
		for (double y = top + 0.5; y < top + height; y++) {
			Object hit = ParityReflect.call(screen, "entryAt", left + width * 0.5, y);
			if (hit != null && matches.apply(hit)) return new double[] {left + width * 0.5, y + 3};
		}
		return null;
	}

	private void click(String name, String label) throws Exception {
		step(name, () -> {
			AbstractWidget widget = ParityGame.widget(label);
			if (widget == null) return "no button " + label;
			return "handled=" + ParityGame.click(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0, 0, false);
		});
	}

	private void key(String name, int key) throws Exception {
		step(name, () -> "handled=" + ParityGame.key(key));
	}

	private static EditBox box(String value) {
		for (GuiEventListener child : ParityGame.content(ParityGame.screen()).children()) {
			if (child instanceof EditBox box && com.wwaypoints.client.compat.WidgetVisibility.get(box)
				&& (value == null || value.equals(box.getValue()))) return box;
		}
		return null;
	}

	/** Clicks the first text field and types into it. */
	private void type(String name, String text) throws Exception {
		step(name, () -> {
			EditBox box = box(null);
			if (box == null) return "no text field";
			ParityGame.click(box.getX() + box.getWidth() / 2.0, box.getY() + box.getHeight() / 2.0, 0, false);
			return typed(text);
		});
	}

	private void editName(String name, String from, String to) throws Exception {
		step(name, () -> {
			EditBox box = box(from);
			if (box == null) return "no field with " + from;
			ParityGame.click(box.getX() + box.getWidth() - 4.0, box.getY() + box.getHeight() / 2.0, 0, false);
			for (int i = 0; i < from.length(); i++) ParityGame.key(GLFW.GLFW_KEY_BACKSPACE);
			return typed(to);
		});
	}

	private static String typed(String text) throws Exception {
		boolean handled = true;
		for (char character : text.toCharArray()) handled &= ParityGame.type(character);
		return "handled=" + handled;
	}

	private static void scroll(Screen screen, double x, double y, double amount) throws Exception {
		double scale = ParityGame.scale(screen);
		try {
			ParityReflect.call(ParityGame.screen(), "mouseScrolled", x * scale, y * scale, 0.0, amount);
		} catch (NoSuchMethodException older) {
			ParityReflect.call(ParityGame.screen(), "mouseScrolled", x * scale, y * scale, amount);
		}
	}

	private static Waypoint byId(String id) {
		return WaypointsClient.waypointManager.getById(id);
	}

	/** Does one thing, waits for it to settle, then records the window, the saved waypoints and a picture. */
	private void step(String name, Callable<Object> action) throws Exception {
		JsonObject step = new JsonObject();
		step.addProperty("name", name);
		if (name != null && !names.add(name)) throw new IllegalStateException("Two steps are called " + name);
		try {
			Object result = onClient(action);
			if (result != null) step.addProperty("result", result.toString());
		} catch (Exception failure) {
			Throwable cause = failure;
			while (cause.getCause() != null) cause = cause.getCause();
			step.addProperty("error", cause.toString());
			StackTraceElement[] trace = cause.getStackTrace();
			if (trace.length > 0) step.addProperty("at", trace[0].toString());
		}
		waitTicks(name == null ? 4 : 12);
		if (name == null) return;
		step.add("screen", onClient(() -> ParityGame.describe(ParityGame.screen())));
		step.add("saved", saved());
		String picture = String.format(java.util.Locale.ROOT, "%03d-%s.png", steps.size(), name);
		step.addProperty("picture", picture);
		onClient(() -> {
			ParityGame.screenshot(out, picture);
			return null;
		});
		steps.add(step);
		Files.writeString(out.resolve("steps.json"), GSON.toJson(steps));
		Path file = out.resolve("screenshots").resolve(picture);
		for (int i = 0; i < 100 && !Files.exists(file); i++) Thread.sleep(20);
	}

	private static com.google.gson.JsonElement saved() throws Exception {
		Path file = onClient(() -> {
			WaypointsClient.saveWaypoints();
			return WaypointStorage.getPathForDimensionId(WaypointsClient.getCurrentWorldId(), WaypointsClient.getActiveDimensionId());
		});
		waitTicks(4);
		return Files.exists(file) ? JsonParser.parseString(Files.readString(file)) : null;
	}
}
