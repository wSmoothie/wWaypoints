package com.wwaypoints.dev.parity;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.wwaypoints.client.compat.ClientScreenCompat;
import com.wwaypoints.client.compat.InputCompat;
import com.wwaypoints.client.compat.WidgetVisibility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.function.Consumer;

/** The few things every Minecraft version does differently: connecting, screenshots and reading the open screen. */
final class ParityGame {
	private ParityGame() {
	}

	static Minecraft client() {
		return Minecraft.getInstance();
	}

	static Screen screen() {
		return ClientScreenCompat.screen(client());
	}

	static boolean atTitle() {
		//? if ornithe {
		/*return client().unwrap().screen instanceof net.minecraft.client.gui.screen.menu.TitleScreen;
		*///?} else {
		// A notice may cover the title screen, so any open window will do once the loading screen is gone.
		if (screen() == null || screen().width <= 0) return false;
		try {
			return ParityReflect.call(client(), "getOverlay") == null;
		} catch (Exception moved) {
			return screen() instanceof net.minecraft.client.gui.screens.TitleScreen;
		}
		//?}
	}

	static boolean disconnected() {
		//? if ornithe {
		/*return client().unwrap().screen instanceof net.minecraft.client.gui.screen.menu.multiplayer.DisconnectedScreen;
		*///?} else
		return screen() instanceof net.minecraft.client.gui.screens.DisconnectedScreen;
	}

	static boolean inWorld() {
		return client().level != null && client().player != null;
	}

	static void connect(String host, int port) throws Exception {
		//? if ornithe {
		/*var game = client().unwrap();
		// 1.8.9's Linux network library can't read packets on a current Java
		game.options.useNativeTransport = false;
		game.openScreen(new net.minecraft.client.gui.screen.menu.multiplayer.ConnectScreen(
			new net.minecraft.client.gui.screen.menu.TitleScreen(), game, host, port));
		*///?} else {
		String address = host + ":" + port;
		try {
			// A development Forge client refuses to run on a vanilla server until its server settings have defaults.
			Class<?> tracker = Class.forName("net.minecraftforge.fml.config.ConfigTracker");
			Object owner;
			try {
				owner = tracker.getField("INSTANCE").get(null);
			} catch (NoSuchFieldException allStatic) {
				owner = tracker;
			}
			ParityReflect.call(owner, "loadDefaultServerConfigs");
		} catch (ClassNotFoundException | NoSuchMethodException notForge) {
			// Other loaders have nothing to load.
		}
		Class<?> serverData = Class.forName("net.minecraft.client.multiplayer.ServerData");
		Object data = null;
		for (var constructor : serverData.getDeclaredConstructors()) {
			Class<?>[] types = constructor.getParameterTypes();
			if (types.length != 3) continue;
			Object kind = types[2] == boolean.class ? Boolean.FALSE : enumConstant(types[2], "OTHER");
			data = constructor.newInstance("parity", address, kind);
		}
		Object target = Class.forName("net.minecraft.client.multiplayer.resolver.ServerAddress")
			.getMethod("parseString", String.class).invoke(null, address);
		for (Method method : Class.forName("net.minecraft.client.gui.screens.ConnectScreen").getMethods()) {
			if (!method.getName().equals("startConnecting")) continue;
			Class<?>[] types = method.getParameterTypes();
			Object[] arguments = new Object[types.length];
			for (int i = 0; i < types.length; i++) {
				if (types[i] == boolean.class) arguments[i] = false;
				else if (types[i].isInstance(client())) arguments[i] = client();
				else if (types[i].isInstance(target)) arguments[i] = target;
				else if (types[i].isInstance(data)) arguments[i] = data;
				else if (types[i].isInstance(screen())) arguments[i] = screen();
			}
			method.invoke(null, arguments);
			return;
		}
		throw new NoSuchMethodException("ConnectScreen.startConnecting");
		//?}
	}

	private static Object enumConstant(Class<?> type, String name) {
		for (Object constant : type.getEnumConstants()) {
			if (((Enum<?>) constant).name().equals(name)) return constant;
		}
		throw new IllegalStateException(type + " has no " + name);
	}

	/** Asks for a screenshot; the file appears a moment later. */
	static void screenshot(Path directory, String name) throws Exception {
		//? if ornithe {
		/*var game = client().unwrap();
		net.minecraft.client.Screenshot.take(directory.toFile(), name, game.width, game.height, game.getRenderTarget());
		*///?} else {
		Object target;
		try {
			target = ParityReflect.call(client(), "getMainRenderTarget");
		} catch (NoSuchMethodException moved) {
			target = ParityReflect.call(client().gameRenderer, "mainRenderTarget");
		}
		Consumer<Object> ignored = message -> { };
		for (Method method : net.minecraft.client.Screenshot.class.getMethods()) {
			if (!method.getName().equals("grab")) continue;
			Class<?>[] types = method.getParameterTypes();
			if (types.length < 4 || types[0] != File.class || types[1] != String.class) continue;
			if (types.length == 4) method.invoke(null, directory.toFile(), name, target, ignored);
			else method.invoke(null, directory.toFile(), name, target, 1, ignored);
			return;
		}
		throw new NoSuchMethodException("Screenshot.grab");
		//?}
	}

	/** Window managers and small screens may shrink the window, and every layout depends on its size. */
	static void setWindowSize(int width, int height) throws Exception {
		//? if ornithe {
		/*if (client().unwrap().width == width && client().unwrap().height == height) return;
		org.lwjgl.opengl.Display.setDisplayMode(new org.lwjgl.opengl.DisplayMode(width, height));
		// Without a window manager the window itself may keep its size, so the game is told directly
		ParityReflect.call(client().unwrap(), "resize", width, height);
		*///?} else {
		if (client().getWindow().getWidth() == width && client().getWindow().getHeight() == height) return;
		ParityReflect.call(client().getWindow(), "setWindowed", width, height);
		//?}
	}

	static void hideHud(boolean hidden) {
		//? if ornithe {
		/*client().unwrap().options.hideGui = hidden;
		*///?} else {
		Object hud = ParityReflect.read(ParityReflect.read(client(), "gui"), "hud");
		if (hud != null && ParityReflect.read(hud, "isHidden") != null) ParityReflect.write(hud, "isHidden", hidden);
		else ParityReflect.write(ParityReflect.read(client(), "options"), "hideGui", hidden);
		//?}
	}

	static void setGuiScale(int scale) throws Exception {
		//? if ornithe {
		/*var game = client().unwrap();
		game.options.guiScale = scale;
		var window = new net.minecraft.client.render.Window(game);
		if (game.screen != null) game.screen.init(game, window.getWidth(), window.getHeight());
		*///?} else {
		Object option = ParityReflect.call(client().options, "guiScale");
		ParityReflect.call(option, "set", (Object) scale);
		for (Method method : Minecraft.class.getDeclaredMethods()) {
			if (method.getParameterCount() == 0 && (method.getName().equals("resizeDisplay") || method.getName().equals("resizeGui"))) {
				method.setAccessible(true);
				method.invoke(client());
				return;
			}
		}
		throw new NoSuchMethodException("Minecraft.resizeDisplay");
		//?}
	}

	/** The popup inside a hosting screen, or the screen itself. */
	static Screen content(Screen screen) {
		if (screen == null || !screen.getClass().getSimpleName().equals("ScreenPopupHost")) return screen;
		return ParityReflect.read(screen, "popup") instanceof Screen popup ? popup : screen;
	}

	static JsonObject describe(Screen screen) {
		JsonObject result = new JsonObject();
		if (screen == null) {
			result.addProperty("class", "none");
			return result;
		}
		Screen content = content(screen);
		result.addProperty("class", content.getClass().getSimpleName());
		result.addProperty("hosted", content != screen);
		result.addProperty("title", content.getTitle().getString());
		result.addProperty("width", content.width);
		result.addProperty("height", content.height);
		result.addProperty("scale", scale(content));
		JsonArray widgets = new JsonArray();
		for (GuiEventListener child : content.children()) widgets.add(describe(child));
		result.add("widgets", widgets);
		return result;
	}

	private static JsonObject describe(GuiEventListener child) {
		JsonObject result = new JsonObject();
		String type = child.getClass().getSimpleName();
		result.addProperty("type", type.isEmpty() ? child.getClass().getSuperclass().getSimpleName() : type);
		if (child instanceof AbstractWidget widget) {
			result.addProperty("text", widget.getMessage().getString());
			result.addProperty("x", widget.getX());
			result.addProperty("y", widget.getY());
			result.addProperty("w", widget.getWidth());
			result.addProperty("h", widget.getHeight());
			result.addProperty("active", widget.active);
			result.addProperty("visible", WidgetVisibility.get(widget));
			result.addProperty("focused", widget.isFocused());
		}
		if (child instanceof EditBox box) {
			result.addProperty("value", box.getValue());
			result.addProperty("centered", Boolean.TRUE.equals(ParityReflect.read(box, "centered")));
		}
		return result;
	}

	static double scale(Screen screen) {
		return ParityReflect.read(screen, "screenScale") instanceof Number number ? number.doubleValue() : 1.0;
	}

	static AbstractWidget widget(String text) {
		Screen content = content(screen());
		if (content == null) return null;
		for (GuiEventListener child : content.children()) {
			if (child instanceof AbstractWidget widget && WidgetVisibility.get(widget) && widget.active
				&& widget.getMessage().getString().equals(text)) return widget;
		}
		return null;
	}

	/** Clicks at the content's own coordinates through the open screen, as the mouse would. */
	static boolean click(double x, double y, int button, boolean doubleClick) {
		Screen screen = screen();
		double scale = scale(content(screen));
		MouseButtonEvent event = InputCompat.mouseEvent(x * scale, y * scale, button, 0);
		boolean handled = InputCompat.mouseClicked(screen, event, doubleClick);
		InputCompat.mouseReleased(screen, event);
		return handled;
	}

	static boolean press(double x, double y) {
		double scale = scale(content(screen()));
		return InputCompat.mouseClicked(screen(), InputCompat.mouseEvent(x * scale, y * scale, 0, 0), false);
	}

	static boolean dragTo(double x, double y) {
		double scale = scale(content(screen()));
		return InputCompat.mouseDragged(screen(), InputCompat.mouseEvent(x * scale, y * scale, 0, 0), 1, 1);
	}

	static boolean release(double x, double y) {
		double scale = scale(content(screen()));
		return InputCompat.mouseReleased(screen(), InputCompat.mouseEvent(x * scale, y * scale, 0, 0));
	}

	static boolean key(int key) {
		//? if >=26.3 {
		/*// The game's own text box reads the second number, which a real press fills in from the keyboard layout
		int typed = key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE ? 8 : key == org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE ? 127 : 0;
		//? if >=26.4
		//return InputCompat.keyPressed(screen(), new net.minecraft.client.input.KeyEvent(key, typed, 0, false));
		//? if <26.4
		return InputCompat.keyPressed(screen(), new net.minecraft.client.input.KeyEvent(key, typed, 0));
		*///?} else
		return InputCompat.keyPressed(screen(), InputCompat.keyEvent(key, 0));
	}

	static boolean type(char character) throws Exception {
		//? if ornithe {
		/*return screen().charTyped(character, 0);
		*///?} else {
		try {
			return (Boolean) ParityReflect.call(screen(), "charTyped", character, 0);
		} catch (NoSuchMethodException newer) {
			Class<?> eventType = net.minecraft.client.input.CharacterEvent.class;
			Object event = eventType.getConstructors()[0].getParameterCount() == 2
				? ParityReflect.create(eventType.getName(), (int) character, 0)
				: ParityReflect.create(eventType.getName(), (int) character);
			return (Boolean) ParityReflect.call(screen(), "charTyped", event);
		}
		//?}
	}
}
