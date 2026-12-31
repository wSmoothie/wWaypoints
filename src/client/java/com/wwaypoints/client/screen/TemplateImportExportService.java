package com.wwaypoints.client.screen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ModConfig;
import com.wwaypoints.client.ModPaths;
import com.wwaypoints.client.WaypointTemplates;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

final class TemplateImportExportService {
	static final int LOAD = FileDialog.LOAD;
	static final int SAVE = FileDialog.SAVE;
	static final String EXTENSION = ".wtemplate";
	static final int TEMPLATE_EXPORT_FORMAT_VERSION = 1;
	private static final String FORMAT = "wwaypoints.template";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static volatile Path lastNativeDialogDir;

	private TemplateImportExportService() {
	}

	static String buildTemplateExportJson(WaypointTemplates.Template template) {
		WaypointTemplates.Template copy = copyTemplate(template);
		JsonObject root = new JsonObject();
		root.addProperty("format", FORMAT);
		root.addProperty("formatVersion", TEMPLATE_EXPORT_FORMAT_VERSION);
		root.addProperty("exportedAtMs", System.currentTimeMillis());
		root.addProperty("templateName", copy != null && copy.name != null ? copy.name : "Template");
		root.add("templateData", GSON.toJsonTree(copy));

		JsonObject metadata = new JsonObject();
		metadata.addProperty("app", "wWaypoints");
		metadata.addProperty("templateStorageFormatVersion", 1);
		root.add("metadata", metadata);
		return GSON.toJson(root);
	}

	static String importTemplateFile(Path path) throws Exception {
		if (path == null) {
			return null;
		}
		JsonObject root = GSON.fromJson(Files.readString(path), JsonObject.class);
		if (root == null || !FORMAT.equals(jsonString(root, "format", ""))) {
			return null;
		}
		int formatVersion = jsonInt(root, "formatVersion", 0);
		if (formatVersion < 1 || formatVersion > TEMPLATE_EXPORT_FORMAT_VERSION) {
			return null;
		}
		JsonObject data = jsonObject(root, "templateData");
		if (data == null) {
			return null;
		}
		WaypointTemplates.Template template = GSON.fromJson(data, WaypointTemplates.Template.class);
		if (!WaypointTemplates.normalizeLoadedTemplate(template)) {
			return null;
		}
		return WaypointTemplates.importTemplate(template);
	}

	static String defaultTemplateExportFileName(WaypointTemplates.Template template) {
		String base = template != null && template.name != null && !template.name.isBlank() ? template.name.trim() : "Template";
		base = base.replaceAll("[\\\\/:*?\"<>|]", "_").replaceAll("\\s+", " ").trim();
		if (base.isBlank()) {
			base = "Template";
		}
		return base + EXTENSION;
	}

	static FileDialogPick openTemplateFileDialog(String title, int mode, String defaultFile) {
		FileDialogPick tiny = openTinyTemplateFileDialog(title, mode, defaultFile);
		if (tiny.isPicked() || tiny.isCanceled()) return tiny;
		FileDialogPick awt = openAwtTemplateFileDialog(title, mode, defaultFile);
		return awt.isPicked() || awt.isCanceled() ? awt : openSwingTemplateFileDialog(title, mode, defaultFile);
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

	static void persistLastImportExportDir(Path pickedFile) {
		if (pickedFile == null) return;
		Path dir = pickedFile.toAbsolutePath().getParent();
		if (dir == null) return;
		lastNativeDialogDir = dir;
		ModConfig cfg = WaypointsClient.getConfig();
		if (cfg != null) {
			cfg.importExportLastFolder = dir.toString();
			WaypointsClient.saveConfig();
		}
	}

	static WaypointTemplates.Template copyTemplate(WaypointTemplates.Template template) {
		if (template == null) {
			return null;
		}
		WaypointTemplates.Template copy = GSON.fromJson(GSON.toJsonTree(template), WaypointTemplates.Template.class);
		WaypointTemplates.normalizeLoadedTemplate(copy);
		return copy;
	}

	private static JsonObject jsonObject(JsonObject object, String key) {
		if (object == null || key == null || !object.has(key)) return null;
		JsonElement element = object.get(key);
		return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
	}

	private static String jsonString(JsonObject object, String key, String fallback) {
		if (object == null || key == null || !object.has(key)) return fallback;
		JsonElement element = object.get(key);
		if (element == null || element.isJsonNull()) return fallback;
		try {
			return element.getAsString();
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static int jsonInt(JsonObject object, String key, int fallback) {
		if (object == null || key == null || !object.has(key)) return fallback;
		try {
			return object.get(key).getAsInt();
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static FileDialogPick openTinyTemplateFileDialog(String title, int mode, String defaultFile) {
		try {
			Path initial = lastNativeDialogDir;
			if (initial == null) {
				try {
					initial = ModPaths.baseDir();
				} catch (Exception ignored) {
				}
			}
			String initialDir = initial != null ? initial.toAbsolutePath().toString() : null;
			String[] patterns = new String[]{"*.wtemplate"};
			String filterDesc = "wWaypoints template (*.wtemplate)";
			String chosen;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filterPatterns = stack.mallocPointer(patterns.length);
				for (String pattern : patterns) {
					filterPatterns.put(MemoryUtil.memAddress(stack.UTF8(pattern)));
				}
				filterPatterns.flip();
				if (mode == FileDialog.LOAD) {
					chosen = NativeFileDialogCompat.open(title, initialDir, filterPatterns, filterDesc, false);
				} else {
					String suggested = defaultFile != null && !defaultFile.isBlank() ? defaultFile : "Template.wtemplate";
					if (!ExportFileUtil.hasExtension(suggested, EXTENSION)) {
						suggested += EXTENSION;
					}
					String defaultPath = initialDir != null ? Path.of(initialDir).resolve(suggested).toString() : suggested;
					chosen = NativeFileDialogCompat.save(title, defaultPath, filterPatterns, filterDesc);
				}
			}
			if (chosen == null || chosen.isBlank()) return FileDialogPick.canceled();
			Path picked = Path.of(chosen);
			Path parent = picked.toAbsolutePath().getParent();
			if (parent != null) lastNativeDialogDir = parent;
			return FileDialogPick.pickedFrom(picked, FileDialogPick.nativeAsks());
		} catch (Throwable ignored) {
			return FileDialogPick.failed();
		}
	}

	private static FileDialogPick openAwtTemplateFileDialog(String title, int mode, String defaultFile) {
		AtomicReference<Path> chosen = new AtomicReference<>(null);
		AtomicBoolean canceled = new AtomicBoolean(false);
		try {
			if (GraphicsEnvironment.isHeadless()) return FileDialogPick.failed();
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
					if (lastNativeDialogDir != null) {
						dialog.setDirectory(lastNativeDialogDir.toAbsolutePath().toString());
					}
					if (defaultFile != null && !defaultFile.isBlank()) {
						dialog.setFile(defaultFile);
					}
					dialog.setFilenameFilter((dir, name) -> mode == FileDialog.SAVE || ExportFileUtil.hasExtension(name, EXTENSION));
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
					if (parent != null) lastNativeDialogDir = parent;
				} finally {
					dialog.dispose();
					owner.dispose();
				}
			});
		} catch (Throwable ignored) {
			return FileDialogPick.failed();
		}
		Path picked = chosen.get();
		if (picked != null) return FileDialogPick.pickedFrom(picked, FileDialogPick.awtAsks(System.getProperty("os.name", "")));
		return canceled.get() ? FileDialogPick.canceled() : FileDialogPick.failed();
	}

	private static FileDialogPick openSwingTemplateFileDialog(String title, int mode, String defaultFile) {
		try {
			if (GraphicsEnvironment.isHeadless()) return FileDialogPick.canceled();
			SaveFileChooser chooser = new SaveFileChooser(EXTENSION);
			if (lastNativeDialogDir != null) {
				chooser.setCurrentDirectory(lastNativeDialogDir.toFile());
			}
			chooser.setDialogTitle(title);
			chooser.setFileFilter(new FileNameExtensionFilter("wWaypoints template (*.wtemplate)", "wtemplate"));
			if (mode == FileDialog.SAVE && defaultFile != null && !defaultFile.isBlank()) {
				chooser.setSelectedFile(Path.of(defaultFile).toFile());
			}
			int result = mode == FileDialog.SAVE ? chooser.showSaveDialog(null) : chooser.showOpenDialog(null);
			if (result != JFileChooser.APPROVE_OPTION || chooser.getSelectedFile() == null) return FileDialogPick.canceled();
			Path picked = chooser.getSelectedFile().toPath();
			Path parent = picked.toAbsolutePath().getParent();
			if (parent != null) lastNativeDialogDir = parent;
			return chooser.pick();
		} catch (Throwable ignored) {
			return FileDialogPick.canceled();
		}
	}
}
