//? if <1.21.4 {
/*package com.wwaypoints.client.compat;

import com.wwaypoints.client.screen.SettingsExtensions;
import java.security.CodeSource;
import net.minecraft.client.Minecraft;

// Minecraft's clip rectangles only follow the GUI pose from 1.21.4. Screens of wWaypoints and of mods that add a
// page to its settings are drawn as if they always did. Any other mod scales its own rectangles, so its menus must
// be left alone.
public final class PoseScissorScreens {
	private static Class<?> checked;
	private static boolean follows;

	private PoseScissorScreens() {
	}

	// Asked for every clip in a frame, so the answer is kept until another kind of screen opens.
	public static boolean active() {
		var screen = ClientScreenCompat.screen(Minecraft.getInstance());
		Class<?> type = screen == null ? null : screen.getClass();
		if (type != checked) {
			checked = type;
			follows = type != null && followsPose(type);
		}
		return follows;
	}

	static boolean followsPose(Class<?> screen) {
		if (screen.getName().startsWith("com.wwaypoints.")) return true;
		String source = source(screen);
		return source != null && SettingsExtensions.entries().stream()
			.anyMatch(entry -> source.equals(source(entry.builder().getClass())));
	}

	private static String source(Class<?> type) {
		CodeSource source = type.getProtectionDomain().getCodeSource();
		return source == null || source.getLocation() == null ? null : source.getLocation().toExternalForm();
	}
}
*///?}
