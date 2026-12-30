package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.gui.Font;
import com.wwaypoints.legacy.gui.screens.LegacyScreenHost;
import com.wwaypoints.legacy.gui.screens.Screen;
import com.wwaypoints.legacy.gui.screens.VanillaScreen;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;

import java.io.File;

/**
 * 1.8.9 stand-in for Mojang's {@code Minecraft}. The shared code reads fields like {@code player} and {@code screen}
 * directly, so {@link #sync()} refreshes them from the game at the start of every tick and frame (the 1.8.9 mixins
 * call it); between those points they don't change in the game either.
 */
public final class Minecraft {
	private static Minecraft instance;
	/** The server joined without a server list entry, which 1.8.9 itself doesn't keep. */
	private static ServerData directServer;

	private final net.minecraft.client.Minecraft minecraft;
	private final Window window;
	/** Filled in once 1.8.9 has created its font renderer (after mod initialisation). */
	public Font font;
	public final File gameDirectory;
	public GameRenderer gameRenderer;
	public final KeyboardHandler keyboardHandler = new KeyboardHandler();
	public final MouseHandler mouseHandler = new MouseHandler();
	public static final boolean ON_OSX = net.minecraft.client.Minecraft.IS_MAC;
	public com.wwaypoints.legacy.world.phys.HitResult hitResult;
	public Options options;
	public Gui gui;
	public LocalPlayer player;
	public ClientLevel level;
	public Screen screen;

	private Minecraft(net.minecraft.client.Minecraft minecraft) {
		this.minecraft = minecraft;
		this.window = new Window(minecraft);
		this.gameDirectory = minecraft.gameDir;
		sync();
	}

	/** The game's facade, or null before the game exists (as in unit tests), like Mojang's. */
	public static Minecraft getInstance() {
		Minecraft current = instance;
		if (current == null) {
			net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getInstance();
			if (game == null) return null;
			synchronized (Minecraft.class) {
				if (instance == null) instance = new Minecraft(game);
				current = instance;
			}
		}
		return current;
	}

	public net.minecraft.client.Minecraft unwrap() {
		return minecraft;
	}

	/** Copies the game's current player, world, screen and options into the public fields. */
	public void sync() {
		if (font == null && minecraft.textRenderer != null) font = new Font(minecraft.textRenderer);
		if (gameRenderer == null && minecraft.gameRenderer != null) gameRenderer = new GameRenderer(minecraft.gameRenderer);
		if (options == null || options.unwrap() != minecraft.options) options = minecraft.options == null ? null : new Options(minecraft.options);
		if (gui == null && minecraft.gui != null) gui = new Gui(minecraft.gui);
		if (minecraft.player == null) {
			player = null;
		} else if (player == null || player.unwrap() != minecraft.player) {
			player = new LocalPlayer(minecraft.player);
		}
		if (minecraft.world == null) {
			level = null;
		} else if (level == null || level.unwrap() != minecraft.world) {
			level = new ClientLevel(minecraft.world);
		}
		if (!(screen instanceof VanillaScreen shown) || shown.unwrap() != minecraft.screen) screen = VanillaScreen.of(minecraft.screen);
		hitResult = com.wwaypoints.legacy.world.phys.HitResult.of(minecraft.crosshairTarget);
	}

	/** Mojang's {@code MouseHandler}: capturing the mouse for the camera. */
	public final class MouseHandler {
		public void grabMouse() {
			minecraft.lockMouse();
		}

		public void releaseMouse() {
			minecraft.unlockMouse();
		}
	}

	public Window getWindow() {
		return window;
	}

	public void setScreen(Screen next) {
		if (next instanceof com.wwaypoints.legacy.gui.screens.VanillaScreen vanilla) {
			minecraft.openScreen(vanilla.unwrap());
		} else {
			minecraft.openScreen(next == null ? null : new LegacyScreenHost(next));
		}
		sync();
	}

	/** Read live, not from the last sync: packet handlers run between syncs and must see the connection they came on. */
	public ClientPacketListener getConnection() {
		LocalClientPlayerEntity live = minecraft.player;
		if (live == null) return null;
		LocalPlayer cached = player;
		return cached != null && cached.unwrap() == live ? cached.connection : new ClientPacketListener(live.networkHandler, live);
	}

	public User getUser() {
		return new User(minecraft.getSession());
	}

	/** Null in singleplayer, where 1.8.9 can still hold the entry of a server the player failed to join. */
	public ServerData getCurrentServer() {
		if (minecraft.isIntegratedServerRunning()) return null;
		if (directServer != null) return minecraft.world == null ? null : directServer;
		return ServerData.of(minecraft.getCurrentServerEntry());
	}

	/** Notes a connection made by address, as the {@code --server} launch option does; null for one from the server list. */
	public static void setDirectServer(ServerData server) {
		directServer = server;
	}

	public boolean hasSingleplayerServer() {
		return minecraft.isIntegratedServerRunning();
	}

	public boolean isSameThread() {
		return minecraft.isOnSameThread();
	}

	public void execute(Runnable task) {
		if (minecraft.isOnSameThread()) {
			task.run();
		} else {
			minecraft.executeTask(task);
		}
	}

	public void tell(Runnable task) {
		minecraft.executeTask(task);
	}

	/** Whether the game window has focus, like Mojang's; 1.8.9's {@code focused} instead means the mouse is captured in game, so it's false in every screen. */
	public boolean isWindowActive() {
		return org.lwjgl.opengl.Display.isActive();
	}

	private static final SoundManager SOUND_MANAGER = new SoundManager();

	public IntegratedServer getSingleplayerServer() {
		net.minecraft.server.integrated.IntegratedServer server = minecraft.getServer();
		return server == null ? null : new IntegratedServer(server);
	}

	public com.mojang.authlib.properties.PropertyMap getProfileProperties() {
		return minecraft.getProfileProperties();
	}

	public ResourceManager getResourceManager() {
		return new ResourceManager(minecraft.getResourceManager());
	}

	public SkinManager getSkinManager() {
		return new SkinManager(minecraft.getSkinManager());
	}

	public SoundManager getSoundManager() {
		return SOUND_MANAGER;
	}

	public com.wwaypoints.legacy.texture.TextureManager getTextureManager() {
		return new com.wwaypoints.legacy.texture.TextureManager(minecraft.getTextureManager());
	}
}
