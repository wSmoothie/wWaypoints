package com.wwaypoints.client.compat;

import net.minecraft.client.Minecraft;

/**
 * Marks wWaypoints windows, whose clip rectangles follow the GUI pose on every version. Minecraft only
 * does that from 1.21.4. On older versions other mods' menus scale their own rectangles, so the
 * scissor backport must leave them alone.
 */
public interface PoseScissorScreen {
	static boolean active() {
		return ClientScreenCompat.screen(Minecraft.getInstance()) instanceof PoseScissorScreen;
	}
}
