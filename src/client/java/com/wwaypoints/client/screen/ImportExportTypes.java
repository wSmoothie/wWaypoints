package com.wwaypoints.client.screen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

enum FileDialogPickKind {
	PICKED,
	CANCELED,
	FAILED
}

/** {@code replaceConfirmed} is true only when the dialog asked about replacing exactly {@code path}. */
record FileDialogPick(FileDialogPickKind kind, Path path, boolean replaceConfirmed) {
	static FileDialogPick picked(Path path, boolean replaceConfirmed) {
		return new FileDialogPick(FileDialogPickKind.PICKED, path, replaceConfirmed);
	}

	/** A dialog that asks before replacing has only done so when the file is already there. */
	static FileDialogPick pickedFrom(Path path, boolean dialogAsks) {
		return picked(path, dialogAsks && Files.exists(path));
	}

	/** Windows and macOS ask before replacing. The Linux dialog depends on the toolkit and may not. */
	static boolean awtAsks(String osName) {
		String os = osName.toLowerCase(Locale.ROOT);
		return os.startsWith("windows") || os.startsWith("mac");
	}

	/** The system's own dialog always asks; 1.8.9 has only Java's. */
	static boolean nativeAsks() {
		//? if ornithe {
		/*return awtAsks(System.getProperty("os.name", ""));
		*///?} else
		return true;
	}

	static FileDialogPick canceled() {
		return new FileDialogPick(FileDialogPickKind.CANCELED, null, false);
	}

	static FileDialogPick failed() {
		return new FileDialogPick(FileDialogPickKind.FAILED, null, false);
	}

	boolean isPicked() {
		return kind == FileDialogPickKind.PICKED && path != null;
	}

	boolean isCanceled() {
		return kind == FileDialogPickKind.CANCELED;
	}
}

enum MergeConflictPolicy {
	KEEP_CURRENT,
	OVERRIDE_CONFLICTS
}
