package com.wwaypoints.legacy.gui.screens;

import com.wwaypoints.legacy.network.chat.Component;

/**
 * One of 1.8.9's own screens, as the shared code sees it through {@code Minecraft.screen}: the class follows the
 * screen's kind (death, title, container, ...) so {@code instanceof} checks work. It is never drawn by wWaypoints.
 */
public class VanillaScreen extends Screen {
	private final net.minecraft.client.gui.screen.Screen screen;

	protected VanillaScreen(net.minecraft.client.gui.screen.Screen screen) {
		super(Component.empty());
		this.screen = screen;
	}

	public net.minecraft.client.gui.screen.Screen unwrap() {
		return screen;
	}

	/** The wrapper for a 1.8.9 screen, or {@code null} for none. */
	public static Screen of(net.minecraft.client.gui.screen.Screen screen) {
		if (screen == null) return null;
		if (screen instanceof LegacyScreenHost host) return host.screen();
		if (screen instanceof net.minecraft.client.gui.screen.game.DeathScreen) return new DeathScreen(screen);
		if (screen instanceof net.minecraft.client.gui.screen.menu.TitleScreen) return new TitleScreen(screen);
		if (screen instanceof net.minecraft.client.gui.screen.menu.multiplayer.MultiplayerScreen) {
			return new com.wwaypoints.legacy.gui.screens.multiplayer.JoinMultiplayerScreen(screen);
		}
		if (screen instanceof net.minecraft.client.gui.screen.menu.world.SelectWorldScreen) {
			return new com.wwaypoints.legacy.gui.screens.worldselection.SelectWorldScreen(screen);
		}
		if (screen instanceof net.minecraft.client.gui.screen.game.inventory.InventoryMenuScreen menu) {
			return new com.wwaypoints.legacy.gui.screens.inventory.AbstractContainerScreen<>(menu);
		}
		return new VanillaScreen(screen);
	}

	@Override
	public boolean isPauseScreen() {
		return screen.shouldPauseGame();
	}
}
