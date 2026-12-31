package com.wwaypoints.client.screen;

import com.wwaypoints.client.ModConfig;
import com.wwaypoints.client.ModPaths;
import com.wwaypoints.WaypointsClient;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import com.wwaypoints.client.compat.NativeFileDialogCompat;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.EventQueue;
import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

final class BackupFileDialog {
	private static volatile Path lastNativeDialogDir;

	private BackupFileDialog() {
	}

	static FileDialogPick openSettingsFileDialog(String title, int mode, String defaultFile) {
		FileDialogPick tiny = openTinySettingsFileDialog(title, mode, defaultFile);
		if (tiny.isPicked() || tiny.isCanceled()) {
			return tiny;
		}
		FileDialogPick awt = openAwtSettingsFileDialog(title, mode, defaultFile);
		return awt.isPicked() || awt.isCanceled() ? awt : openSwingSettingsFileDialog(title, mode, defaultFile);
	}

	static void syncLastNativeDialogDirFromConfig() {
		ModConfig cfg = WaypointsClient.getConfig();
		if (cfg != null && cfg.importExportLastFolder != null && !cfg.importExportLastFolder.isBlank()) {
			try {
				lastNativeDialogDir = Path.of(cfg.importExportLastFolder);
			} catch (Exception ignored) {
			}
		}
	}

	private static FileDialogPick openTinySettingsFileDialog(String title, int mode, String defaultFile) {
		try {
			String initialDir = null;
			Path initial = lastNativeDialogDir;
			if (initial == null) {
				try {
					initial = ModPaths.baseDir();
				} catch (Exception ignored) {
				}
			}
			if (initial != null) {
				initialDir = initial.toAbsolutePath().toString();
			}

			String[] patterns = new String[]{"*.zip"};
			String filterDesc = "wWaypoints backup (*.zip)";
			MemoryStack stack = MemoryStack.stackPush();
			String chosen;
			try {
				PointerBuffer filterPatterns = stack.mallocPointer(patterns.length);
				for (String p : patterns) {
					if (p != null && !p.isBlank()) {
						filterPatterns.put(MemoryUtil.memAddress(stack.UTF8(p)));
					}
				}
				filterPatterns.flip();
				if (mode == FileDialog.SAVE) {
					String suggested = defaultFile != null && !defaultFile.isBlank() ? defaultFile : "wwaypoints-backup.zip";
					if (!ExportFileUtil.hasExtension(suggested, ".zip")) {
						suggested = suggested + ".zip";
					}
					String defaultPath = initialDir != null ? Path.of(initialDir).resolve(suggested).toString() : suggested;
					chosen = NativeFileDialogCompat.save(title, defaultPath, filterPatterns, filterDesc);
				} else {
					chosen = NativeFileDialogCompat.open(title, initialDir, filterPatterns, filterDesc, false);
				}
			} catch (Throwable t) {
				if (stack != null) {
					try {
						stack.close();
					} catch (Throwable closeError) {
						t.addSuppressed(closeError);
					}
				}
				throw t;
			}
			if (stack != null) {
				stack.close();
			}

			if (chosen != null && !chosen.isBlank()) {
				Path picked = Path.of(chosen);
				Path parent = picked.toAbsolutePath().getParent();
				if (parent != null) {
					lastNativeDialogDir = parent;
				}
				return FileDialogPick.pickedFrom(picked, FileDialogPick.nativeAsks());
			}
			return FileDialogPick.canceled();
		} catch (Throwable ignored) {
			return FileDialogPick.failed();
		}
	}

	private static FileDialogPick openAwtSettingsFileDialog(String title, int mode, String defaultFile) {
		AtomicReference<Path> chosen = new AtomicReference<>(null);
		AtomicBoolean canceled = new AtomicBoolean(false);
		try {
			if (GraphicsEnvironment.isHeadless()) {
				return FileDialogPick.failed();
			}
			EventQueue.invokeAndWait(() -> {
				Frame owner = new Frame();
				owner.setUndecorated(true);
				owner.setAlwaysOnTop(true);
				try {
					owner.setVisible(true);
					owner.toFront();
					owner.requestFocus();
				} catch (Exception ignored) {
				}

				FileDialog dialog = new FileDialog(owner, title, mode);
				try {
					dialog.setAlwaysOnTop(true);
					dialog.setModal(true);
					Path initialDir = lastNativeDialogDir;
					if (initialDir != null) {
						dialog.setDirectory(initialDir.toAbsolutePath().toString());
					}
					if (defaultFile != null && !defaultFile.isBlank()) {
						dialog.setFile(defaultFile);
					}
					dialog.setFilenameFilter((dir, name) -> {
						if (mode == FileDialog.SAVE) {
							return true;
						}
						return ExportFileUtil.hasExtension(name, ".zip");
					});
					try {
						dialog.setLocationRelativeTo(owner);
					} catch (Exception ignored) {
					}
					dialog.setVisible(true);
					String file = dialog.getFile();
					String dir = dialog.getDirectory();
					if (file == null || dir == null) {
						canceled.set(true);
						return;
					}
					Path picked = Path.of(dir).resolve(file);
					chosen.set(picked);
					Path parent = picked.toAbsolutePath().getParent();
					if (parent != null) {
						lastNativeDialogDir = parent;
					}
				} finally {
					dialog.dispose();
					try {
						owner.dispose();
					} catch (Exception ignored) {
					}
				}
			});
		} catch (Throwable ignored) {
			return FileDialogPick.failed();
		}

		Path picked = chosen.get();
		if (picked != null) {
			return FileDialogPick.pickedFrom(picked, FileDialogPick.awtAsks(System.getProperty("os.name", "")));
		}
		return canceled.get() ? FileDialogPick.canceled() : FileDialogPick.failed();
	}

	private static FileDialogPick openSwingSettingsFileDialog(String title, int mode, String defaultFile) {
		try {
			if (GraphicsEnvironment.isHeadless()) {
				return FileDialogPick.canceled();
			}
			SaveFileChooser chooser = new SaveFileChooser(".zip");
			Path initialDir = lastNativeDialogDir;
			if (initialDir != null) {
				chooser.setCurrentDirectory(initialDir.toFile());
			}
			chooser.setDialogTitle(title);
			chooser.setFileFilter(new FileNameExtensionFilter("wWaypoints backup (*.zip)", "zip"));
			if (mode == FileDialog.SAVE && defaultFile != null && !defaultFile.isBlank()) {
				chooser.setSelectedFile(Path.of(defaultFile).toFile());
			}

			int result = mode == FileDialog.SAVE ? chooser.showSaveDialog(null) : chooser.showOpenDialog(null);
			if (result != JFileChooser.APPROVE_OPTION) {
				return FileDialogPick.canceled();
			}
			Path picked = chooser.getSelectedFile() != null ? chooser.getSelectedFile().toPath() : null;
			if (picked == null) {
				return FileDialogPick.canceled();
			}
			Path parent = picked.toAbsolutePath().getParent();
			if (parent != null) {
				lastNativeDialogDir = parent;
			}
			return chooser.pick();
		} catch (Throwable ignored) {
			return FileDialogPick.canceled();
		}
	}
}
