package com.wwaypoints.legacy.dev;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.gen.WorldGeneratorType;

/**
 * Development only: with {@code -Dwwaypoints.devWorld=<name>}, the 1.8.9 dev client opens (or creates) that
 * singleplayer flat creative world as soon as the title screen shows, since 1.8.9 has no quick-play option. Without
 * the property this does nothing.
 */
public final class LegacyDevWorld {
	private static final String WORLD = System.getProperty("wwaypoints.devWorld");
	private static boolean started;

	private LegacyDevWorld() {
	}

	public static void tick() {
		if (WORLD == null || WORLD.isEmpty() || started) return;
		Minecraft minecraft = Minecraft.getInstance();
		if (!(minecraft.screen instanceof TitleScreen)) return;
		started = true;
		// -Dwwaypoints.devSeed sets a new world's seed (1 otherwise), so two dev worlds can differ
		long seed = Long.getLong("wwaypoints.devSeed", 1L);
		WorldSettings settings = new WorldSettings(seed, WorldSettings.GameMode.CREATIVE, false, false, WorldGeneratorType.FLAT);
		settings.enableCommands();
		minecraft.startGame(WORLD, WORLD, settings);
	}
}
