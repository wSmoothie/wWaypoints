package com.wwaypoints.legacy.lwjgl.tinyfd;

import com.wwaypoints.legacy.lwjgl.PointerBuffer;

import java.awt.FileDialog;
import java.awt.Frame;
import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Stand-in for LWJGL 3's tiny file dialogs on 1.8.9, with the system file dialog through AWT. Like tinyfd it blocks
 * until the player chooses, and returns {@code null} on cancel.
 */
public final class TinyFileDialogs {
	private TinyFileDialogs() {
	}

	public static String tinyfd_openFileDialog(CharSequence title, CharSequence defaultPath, PointerBuffer patterns,
		CharSequence description, boolean multiple) {
		return show(FileDialog.LOAD, title, defaultPath, patterns);
	}

	public static String tinyfd_saveFileDialog(CharSequence title, CharSequence defaultPath, PointerBuffer patterns,
		CharSequence description) {
		return show(FileDialog.SAVE, title, defaultPath, patterns);
	}

	private static String show(int mode, CharSequence title, CharSequence defaultPath, PointerBuffer patterns) {
		Frame owner = new Frame();
		try {
			FileDialog dialog = new FileDialog(owner, title == null ? "" : title.toString(), mode);
			if (defaultPath != null && !defaultPath.toString().isEmpty()) {
				File path = new File(defaultPath.toString());
				if (path.isDirectory()) {
					dialog.setDirectory(path.getPath());
				} else {
					if (path.getParent() != null) dialog.setDirectory(path.getParent());
					dialog.setFile(path.getName());
				}
			}
			List<String> globs = patterns == null ? List.of() : patterns.strings();
			if (!globs.isEmpty()) {
				dialog.setFilenameFilter((dir, name) -> globs.stream().anyMatch(glob -> matches(glob, name)));
				if (mode == FileDialog.LOAD && dialog.getFile() == null) dialog.setFile(globs.get(0));
			}
			dialog.setVisible(true);
			if (dialog.getFile() == null) return null;
			return new File(dialog.getDirectory(), dialog.getFile()).getAbsolutePath();
		} finally {
			owner.dispose();
		}
	}

	private static boolean matches(String glob, String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		String pattern = glob.toLowerCase(Locale.ROOT);
		if (pattern.startsWith("*")) return lower.endsWith(pattern.substring(1));
		return lower.equals(pattern);
	}
}
