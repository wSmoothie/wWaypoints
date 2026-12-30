package com.wwaypoints.legacy.dev;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/**
 * Development only, with {@code -Dwwaypoints.devWorld}: lets a test script drive the 1.8.9 dev client. Each line of
 * {@code rig189/cmd.txt} in the game folder ({@code <id> <command> [argument]}) runs once and is answered in
 * {@code rig189/ack.txt}. Commands: {@code shot <name>}, {@code menu}, {@code close}, {@code chat <text>},
 * {@code look <yaw> <pitch>}, {@code tp <x> <y> <z>}, {@code click <x> <y>} (GUI coordinates), {@code type <text>},
 * {@code key <glfw key>}, {@code wps} (lists this world's waypoints), {@code connect <host:port>},
 * {@code serverwp <key> <name>}.
 */
public final class LegacyDevProbe {
	private static final boolean ENABLED = System.getProperty("wwaypoints.devWorld") != null;
	private static int handled;

	private LegacyDevProbe() {
	}

	public static void tick() {
		if (!ENABLED) return;
		Minecraft minecraft = Minecraft.getInstance();
		Path dir = minecraft.gameDir.toPath().resolve("rig189");
		Path commands = dir.resolve("cmd.txt");
		if (!Files.exists(commands)) return;
		List<String> lines;
		try {
			lines = Files.readAllLines(commands, StandardCharsets.UTF_8);
		} catch (IOException e) {
			return;
		}
		while (handled < lines.size()) {
			String line = lines.get(handled++).trim();
			if (line.isEmpty()) continue;
			String[] parts = line.split(" ", 3);
			String result;
			try {
				result = run(minecraft, parts.length > 1 ? parts[1] : "", parts.length > 2 ? parts[2] : "");
			} catch (Throwable e) {
				result = "error " + e;
			}
			try {
				Files.writeString(dir.resolve("ack.txt"), parts[0] + " " + result.replace('\n', ' ') + "\n", StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			} catch (IOException ignored) {
			}
		}
	}

	private static final java.util.Set<String> reportedLeaks = new java.util.HashSet<>();

	/** Dev only: the fixed-function GL state a render hook must leave as it found it (null when not in dev). */
	private static volatile String lastPickedIcon;

	public static String glState() {
		if (!ENABLED) return null;
		StringBuilder out = new StringBuilder();
		int active = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE);
		out.append("active=").append(active - org.lwjgl.opengl.GL13.GL_TEXTURE0);
		for (int unit = 0; unit < 2; unit++) {
			org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0 + unit);
			out.append(" tex").append(unit).append('=').append(org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_TEXTURE_2D))
				.append('/').append(org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D));
		}
		org.lwjgl.opengl.GL13.glActiveTexture(active);
		int[] caps = {org.lwjgl.opengl.GL11.GL_BLEND, org.lwjgl.opengl.GL11.GL_DEPTH_TEST, org.lwjgl.opengl.GL11.GL_CULL_FACE,
			org.lwjgl.opengl.GL11.GL_ALPHA_TEST, org.lwjgl.opengl.GL11.GL_LIGHTING, org.lwjgl.opengl.GL11.GL_FOG,
			org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_FILL, org.lwjgl.opengl.GL11.GL_SCISSOR_TEST, org.lwjgl.opengl.GL11.GL_COLOR_MATERIAL};
		for (int cap : caps) out.append(' ').append(cap).append('=').append(org.lwjgl.opengl.GL11.glIsEnabled(cap));
		out.append(" depthMask=").append(org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK));
		out.append(" mv=").append(org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_MODELVIEW_STACK_DEPTH));
		out.append(" proj=").append(org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_PROJECTION_STACK_DEPTH));
		out.append(" mode=").append(org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_MATRIX_MODE));
		java.nio.FloatBuffer color = org.lwjgl.BufferUtils.createFloatBuffer(16);
		org.lwjgl.opengl.GL11.glGetFloat(org.lwjgl.opengl.GL11.GL_CURRENT_COLOR, color);
		out.append(" color=").append(color.get(0)).append(',').append(color.get(1)).append(',').append(color.get(2)).append(',').append(color.get(3));
		out.append(" arrays=").append(org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_VERTEX_ARRAY)).append('/')
			.append(org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_COLOR_ARRAY)).append('/')
			.append(org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_TEXTURE_COORD_ARRAY));
		return out.toString();
	}

	/** Dev only: logs, once per hook and difference, GL state a render hook changed and didn't restore. */
	public static void glCompare(String hook, String before) {
		if (before == null) return;
		String after = glState();
		if (!before.equals(after) && reportedLeaks.add(hook + after)) {
			System.out.println("[wwaypoints-dev] GL state leak in " + hook + " | before: " + before + " | after: " + after);
		}
	}

	private static com.wwaypoints.legacy.gui.screens.Screen hosted(Minecraft minecraft) {
		if (minecraft.screen instanceof com.wwaypoints.legacy.gui.screens.LegacyScreenHost host) return host.screen();
		throw new IllegalStateException("no wWaypoints screen open: " + minecraft.screen);
	}

	private static String run(Minecraft minecraft, String command, String argument) throws Exception {
		switch (command) {
			case "shot" -> {
				return "ok " + Screenshot.take(minecraft.gameDir, "rig_" + argument + ".png", minecraft.width, minecraft.height,
					minecraft.getRenderTarget()).getString();
			}
			case "menu" -> {
				com.wwaypoints.legacy.client.Minecraft.getInstance()
					.setScreen(new com.wwaypoints.client.screen.WaypointListScreen((String) null));
				return "ok " + minecraft.screen;
			}
			case "close" -> {
				minecraft.openScreen(null);
				return "ok";
			}
			case "chat" -> {
				minecraft.player.sendChat(argument);
				return "ok";
			}
			case "look" -> {
				String[] angles = argument.split(" ");
				minecraft.player.yaw = Float.parseFloat(angles[0]);
				minecraft.player.pitch = Float.parseFloat(angles[1]);
				return "ok";
			}
			case "tp" -> {
				String[] xyz = argument.split(" ");
				minecraft.player.setPosition(Double.parseDouble(xyz[0]), Double.parseDouble(xyz[1]), Double.parseDouble(xyz[2]));
				return "ok";
			}
			case "click" -> {
				String[] xy = argument.split(" ");
				var screen = hosted(minecraft);
				double x = Double.parseDouble(xy[0]), y = Double.parseDouble(xy[1]);
				boolean clicked = screen.mouseClicked(x, y, 0);
				screen.mouseReleased(x, y, 0);
				return "ok " + clicked;
			}
			case "type" -> {
				var screen = hosted(minecraft);
				for (char c : argument.toCharArray()) screen.charTyped(c, 0);
				return "ok";
			}
			case "key" -> {
				return "ok " + hosted(minecraft).keyPressed(Integer.parseInt(argument), 0, 0);
			}
			case "wps" -> {
				var manager = com.wwaypoints.WaypointsClient.waypointManager;
				if (manager == null) return "ok none";
				StringBuilder out = new StringBuilder("ok ").append(manager.getWaypoints().size());
				for (var waypoint : manager.getWaypoints()) out.append(" | ").append(waypoint.getName()).append("@").append(waypoint.getX()).append(",")
					.append(waypoint.getY()).append(",").append(waypoint.getZ());
				return out.toString();
			}
			case "respawn" -> {
				minecraft.player.respawn();
				minecraft.openScreen(null);
				return "ok";
			}
			case "config" -> {
				String[] kv = argument.split(" ", 2);
				var config = com.wwaypoints.WaypointsClient.getConfig();
				var field = config.getClass().getField(kv[0]);
				Object value = field.getType() == boolean.class || field.getType() == Boolean.class ? Boolean.parseBoolean(kv[1])
					: field.getType() == int.class ? Integer.parseInt(kv[1]) : kv[1];
				field.set(config, value);
				return "ok " + kv[0] + "=" + field.get(config);
			}
			case "lastchat" -> {
				var messagesField = net.minecraft.client.gui.chat.ChatGui.class.getDeclaredField("messages");
				messagesField.setAccessible(true);
				var messages = (List<?>) messagesField.get(minecraft.gui.getChat());
				if (messages.isEmpty()) return "ok none";
				net.minecraft.text.Text text = ((net.minecraft.client.gui.ChatMessage) messages.get(0)).getText();
				StringBuilder out = new StringBuilder("ok ").append(text.getString());
				for (net.minecraft.text.Text part : text) {
					var click = part.getStyle().getClickEvent();
					if (click != null) out.append(" | click[").append(part.getContent()).append("]=").append(click.getAction()).append(' ').append(click.getValue());
				}
				return out.toString();
			}
			case "death" -> {
				var shared = com.wwaypoints.legacy.client.Minecraft.getInstance();
				var screen = com.wwaypoints.client.compat.ClientScreenCompat.screen(shared);
				return "ok health=" + shared.player.getHealth() + " alive=" + shared.player.isAlive() + " screen=" + screen
					+ " deathScreen=" + (screen instanceof com.wwaypoints.legacy.gui.screens.DeathScreen) + " allows="
					+ com.wwaypoints.client.ServerFeaturePolicy.allowsMod() + " world=" + com.wwaypoints.WaypointsClient.getCurrentWorldId()
					+ " dim=" + com.wwaypoints.WaypointsClient.getActiveDimensionId()
					+ " cfg=" + com.wwaypoints.WaypointsClient.getConfig().deathWaypoints;
			}
			case "press" -> {
				net.minecraft.client.options.KeyBinding.click(org.lwjgl.input.Keyboard.getKeyIndex(argument.toUpperCase(java.util.Locale.ROOT)));
				return "ok";
			}
			case "trace" -> {
				if (!argument.isEmpty()) com.wwaypoints.legacy.gui.GuiGraphics.traceMinArea = Integer.parseInt(argument.trim());
				com.wwaypoints.legacy.gui.GuiGraphics.trace = true;
				return "ok";
			}
			case "controls" -> {
				minecraft.openScreen(new net.minecraft.client.gui.screen.menu.options.ControlsOptionsScreen(null, minecraft.options));
				return "ok";
			}
			case "scroll" -> {
				var screen = minecraft.screen;
				if (screen instanceof com.wwaypoints.legacy.gui.screens.LegacyScreenHost host) {
					String[] parts = argument.split(" ");
					host.screen().mouseScrolled(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
					return "ok";
				}
				return "error not a wWaypoints screen";
			}
			case "keys" -> {
				StringBuilder out = new StringBuilder("ok");
				for (var binding : minecraft.options.keyBindings) {
					if (!binding.getCategory().contains("wwaypoints") && !binding.getName().contains("wwaypoints")) continue;
					out.append(" | ").append(net.minecraft.client.resource.language.I18n.translate(binding.getCategory())).append(": ")
						.append(net.minecraft.client.resource.language.I18n.translate(binding.getName())).append(" = ")
						.append(org.lwjgl.input.Keyboard.getKeyName(Math.max(0, binding.getKeyCode())));
				}
				return out.toString();
			}
			case "signtest" -> {
				var sign = new net.minecraft.block.entity.SignBlockEntity();
				sign.lines[0] = new net.minecraft.text.TranslatableText("key.wwaypoints.open_menu");
				sign.lines[1] = new net.minecraft.text.TranslatableText("key.jump");
				sign.lines[2] = new net.minecraft.text.LiteralText("a ").append(new net.minecraft.text.TranslatableText("wwaypoints.setting.zoom_with_fov"));
				String before = sign.lines[0].getString() + " / " + sign.lines[1].getString() + " / " + sign.lines[2].getString();
				new net.minecraft.client.gui.screen.game.SignEditScreen(sign);
				return "ok before=" + before + " after=" + sign.lines[0].getString() + " / " + sign.lines[1].getString() + " / " + sign.lines[2].getString();
			}
			case "keyorder" -> {
				var sorted = minecraft.options.keyBindings.clone();
				java.util.Arrays.sort(sorted);
				StringBuilder out = new StringBuilder("ok");
				String last = null;
				for (var binding : sorted) {
					String category = net.minecraft.client.resource.language.I18n.translate(binding.getCategory());
					if (!category.equals(last)) out.append(" | ").append(category).append(':');
					last = category;
					if (binding.getCategory().contains("wwaypoints")) out.append(' ').append(net.minecraft.client.resource.language.I18n.translate(binding.getName()));
				}
				return out.toString();
			}
			case "listbottom" -> {
				var field = net.minecraft.client.gui.screen.menu.options.ControlsOptionsScreen.class.getDeclaredField("controlsList");
				field.setAccessible(true);
				var list = (net.minecraft.client.gui.widget.ListWidget) field.get(minecraft.screen);
				list.scroll(100000);
				return "ok " + list.getScrollAmount();
			}
			case "sneaking" -> {
				return "ok " + minecraft.player.isSneaking() + " input=" + minecraft.player.input.sneaking;
			}
			case "use" -> {
				var method = net.minecraft.client.Minecraft.class.getDeclaredMethod("doUse");
				method.setAccessible(true);
				method.invoke(minecraft);
				return "ok screen=" + minecraft.screen;
			}
			case "slot" -> {
				minecraft.player.inventory.selectedSlot = Integer.parseInt(argument);
				return "ok " + minecraft.player.inventory.getSelectedItem();
			}
			case "toast" -> {
				com.wwaypoints.client.screen.UiToast.post(argument, com.wwaypoints.client.screen.UiToast.Level.GOOD, System.currentTimeMillis());
				return "ok";
			}
			case "screen" -> {
				return "ok " + minecraft.screen;
			}
			case "resize" -> {
				String[] size = argument.split(" ");
				org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(Integer.parseInt(size[0]), Integer.parseInt(size[1])));
				return "ok";
			}
			case "dim" -> {
				// 1.8.9 has no command for this; the integrated server moves the player like a portal would
				int dimension = Integer.parseInt(argument.trim());
				String name = minecraft.player.getName();
				net.minecraft.server.MinecraftServer server = minecraft.getServer();
				server.executeTask(() -> server.getPlayerManager().get(name).changeDimension(dimension));
				return "ok";
			}
			case "settings" -> {
				com.wwaypoints.legacy.client.Minecraft.getInstance()
					.setScreen(new com.wwaypoints.client.screen.SettingsScreen(null));
				return "ok " + minecraft.screen;
			}
			case "icons" -> {
				com.wwaypoints.legacy.client.Minecraft.getInstance().setScreen(new com.wwaypoints.client.screen.IconPickerScreen(
					null, id -> lastPickedIcon = id, false, null));
				return "ok " + minecraft.screen;
			}
			case "picked" -> {
				return "ok " + lastPickedIcon;
			}
			case "xaero" -> {
				com.wwaypoints.legacy.client.Minecraft.getInstance()
					.setScreen(new com.wwaypoints.importers.xaero.XaeroImportScreen(null));
				return "ok " + minecraft.screen;
			}
			case "hold" -> {
				// Moves the real cursor there (hover follows it) and presses; "release x y" lets go
				String[] xy = argument.split(" ");
				double x = Double.parseDouble(xy[0]), y = Double.parseDouble(xy[1]);
				int scale = new net.minecraft.client.render.Window(minecraft).getScale();
				org.lwjgl.input.Mouse.setCursorPosition((int) (x * scale), minecraft.height - (int) (y * scale) - 1);
				return "ok " + hosted(minecraft).mouseClicked(x, y, 0);
			}
			case "move" -> {
				// Drags the held button to x y (after "hold"), moving the real cursor with it
				String[] xy = argument.split(" ");
				double x = Double.parseDouble(xy[0]), y = Double.parseDouble(xy[1]);
				int scale = new net.minecraft.client.render.Window(minecraft).getScale();
				org.lwjgl.input.Mouse.setCursorPosition((int) (x * scale), minecraft.height - (int) (y * scale) - 1);
				var screen = hosted(minecraft);
				screen.mouseMoved(x, y);
				return "ok " + screen.mouseDragged(x, y, 0, 0, 4);
			}
			case "rclick" -> {
				String[] xy = argument.split(" ");
				var screen = hosted(minecraft);
				double x = Double.parseDouble(xy[0]), y = Double.parseDouble(xy[1]);
				boolean clicked = screen.mouseClicked(x, y, 1);
				screen.mouseReleased(x, y, 1);
				return "ok " + clicked;
			}
			case "release" -> {
				String[] xy = argument.split(" ");
				return "ok " + hosted(minecraft).mouseReleased(Double.parseDouble(xy[0]), Double.parseDouble(xy[1]), 0);
			}
			case "view" -> {
				// 0 first person, 1 third person behind, 2 third person in front
				minecraft.options.perspective = Integer.parseInt(argument.trim());
				return "ok";
			}
			case "chunk" -> {
				String[] xz = argument.split(" ");
				var level = com.wwaypoints.legacy.client.Minecraft.getInstance().level;
				return "ok " + level.hasChunkAt(new com.wwaypoints.legacy.core.BlockPos(Integer.parseInt(xz[0]), 64, Integer.parseInt(xz[1])));
			}
			case "blockitem" -> {
				// the item a block's waypoint icon uses: "blockitem x y z"
				String[] xyz = argument.split(" ");
				var level = com.wwaypoints.legacy.client.Minecraft.getInstance().level;
				var state = level.getBlockState(new com.wwaypoints.legacy.core.BlockPos(
					Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2])));
				var item = com.wwaypoints.client.compat.BlockItemCompat.item(state);
				return "ok " + com.wwaypoints.legacy.world.item.BuiltInRegistries.ITEM.getKey(item);
			}
			case "itemid" -> {
				// a flattened id through 1.8.9's registry and back: "itemid minecraft:snow"
				var registry = com.wwaypoints.legacy.world.item.BuiltInRegistries.ITEM;
				var item = registry.get(com.wwaypoints.legacy.resources.ResourceLocation.parse(argument));
				return "ok " + registry.getKey(item) + " (" + (item.unwrap() == null ? "air" : item.unwrap().getTranslationKey(
					new net.minecraft.item.ItemStack(item.unwrap(), 1, item.legacyMeta()))) + ")";
			}
			case "itemkeys" -> {
				// every item's id as icons save it, one per line, to rig189/itemkeys.txt
				StringBuilder keys = new StringBuilder();
				for (var item : com.wwaypoints.legacy.world.item.BuiltInRegistries.ITEM) {
					keys.append(com.wwaypoints.legacy.world.item.BuiltInRegistries.ITEM.getKey(item)).append('\n');
				}
				java.nio.file.Files.writeString(minecraft.gameDir.toPath().resolve("rig189/itemkeys.txt"), keys.toString());
				return "ok";
			}
			case "resolve" -> {
				// each id in rig189/<argument> (one per line) through the registry and back, to rig189/<argument>.out
				var registry = com.wwaypoints.legacy.world.item.BuiltInRegistries.ITEM;
				Path in = minecraft.gameDir.toPath().resolve("rig189").resolve(argument);
				StringBuilder out = new StringBuilder();
				for (String line : java.nio.file.Files.readAllLines(in)) {
					if (line.isBlank()) continue;
					var item = registry.get(com.wwaypoints.legacy.resources.ResourceLocation.parse(line.trim()));
					out.append(line.trim()).append(' ').append(registry.getKey(item)).append('\n');
				}
				java.nio.file.Files.writeString(in.resolveSibling(argument + ".out"), out.toString());
				return "ok";
			}
			case "lan" -> {
				// opens the singleplayer world to LAN (creative, cheats on) and answers with the port
				// dev accounts have no session to verify, so a second dev client can only join an offline-mode host
				minecraft.getServer().setOnlineMode(false);
				return "ok " + minecraft.getServer().publish(net.minecraft.world.WorldSettings.GameMode.CREATIVE, true);
			}
			case "world" -> {
				return "ok " + com.wwaypoints.WaypointsClient.getCurrentWorldId() + " spawn=" + minecraft.world.getSpawnPoint()
					+ " seed=" + minecraft.world.getSeed();
			}
			case "connect" -> {
				// joins host:port straight from the current world or server, as a server switch does
				String[] address = argument.split(":");
				minecraft.openScreen(new net.minecraft.client.gui.screen.menu.multiplayer.ConnectScreen(
					new net.minecraft.client.gui.screen.menu.TitleScreen(), minecraft, address[0], Integer.parseInt(address[1])));
				return "ok";
			}
			case "serverwp" -> {
				// shows a server waypoint the way PolyPlus does: serverwp <key> <name...>
				String[] keyName = argument.split(" ", 2);
				return "ok " + com.wwaypoints.api.ServerWaypoints.display(
					com.wwaypoints.api.ServerWaypoint.of(keyName[0], keyName[1], 0, 4, 0, 0xFF0000));
			}
			case "fps" -> {
				return "ok " + Minecraft.getCurrentFps();
			}
			default -> {
				return "error unknown command " + command;
			}
		}
	}
}
