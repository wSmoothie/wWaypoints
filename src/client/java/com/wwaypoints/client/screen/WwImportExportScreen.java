package com.wwaypoints.client.screen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.client.WwPaths;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.EventQueue;
import java.awt.FileDialog;
import java.awt.Frame;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.List;

public final class WwImportExportScreen extends CompatScreen {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FORMAT_ID = "wwaypoints";
	private static final int FORMAT_VERSION = 1;
	private static volatile Path lastNativeDialogDir;

	private enum TargetMode {
		CURRENT_WORLD,
		ALL_WORLDS
	}

	private record ExportTarget(TargetMode mode, String label) {
		private boolean isAllWorlds() {
			return mode == TargetMode.ALL_WORLDS;
		}
	}

	private final Screen parent;
	private ExportTarget exportTarget = new ExportTarget(TargetMode.CURRENT_WORLD, "Current world/server");
	private List<ExportTarget> exportTargets = List.of();
	private String status;
	private long statusUntilMs;
	private float screenScale = 1.0f;

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private int statusTextY;

	public WwImportExportScreen(Screen parent) {
		super(Component.literal("wWaypoints Import/Export"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.clearWidgets();
		GlassyDropdown.closeAnyMenu();
		Minecraft mc = Minecraft.getInstance();
		screenScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		syncLastNativeDialogDirFromConfig();

		int pad = 14;
		int headerH = 20;
		int rowH = 20;
		int rowGap = 6;
		int sectionGap = 10;
		int colGap = 8;
		int statusH = 12;
		int outerMargin = 12;

		String currentLabel = currentWorldOrServerLabel(mc);
		if (currentLabel == null || currentLabel.isBlank()) {
			currentLabel = "Current world/server";
		}
		exportTargets = new ArrayList<>();
		exportTargets.add(new ExportTarget(TargetMode.CURRENT_WORLD, currentLabel));
		exportTargets.add(new ExportTarget(TargetMode.ALL_WORLDS, "All worlds/servers"));
		ExportTarget preferred = exportTargets.getFirst();
		for (ExportTarget t : exportTargets) {
			if (t != null && exportTarget != null && t.mode == exportTarget.mode) {
				preferred = t;
				break;
			}
		}
		exportTarget = preferred;

		int maxButtonLabelW = 0;
		maxButtonLabelW = Math.max(maxButtonLabelW, this.font.width("Export to clipboard"));
		maxButtonLabelW = Math.max(maxButtonLabelW, this.font.width("Export to file"));
		maxButtonLabelW = Math.max(maxButtonLabelW, this.font.width("Import clipboard"));
		maxButtonLabelW = Math.max(maxButtonLabelW, this.font.width("Import from file"));

		int minColW = Math.max(140, maxButtonLabelW + 24);
		int innerW = minColW * 2 + colGap;
		int maxInnerW = Math.max(240, this.width - outerMargin * 2 - pad * 2);
		innerW = Math.min(innerW, Math.min(maxInnerW, 560));
		int colW = Math.max(110, (innerW - colGap) / 2);
		innerW = colW * 2 + colGap;

		int computedPanelW = innerW + pad * 2;
		panelW = Math.min(this.width - outerMargin * 2, computedPanelW);
		int fullW = Math.max(0, panelW - pad * 2);
		colW = Math.max(110, (fullW - colGap) / 2);

		int innerH = rowH + sectionGap + rowH + rowGap + rowH + sectionGap + rowH + statusH;
		panelH = headerH + pad * 2 + innerH;
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int xInner = panelX + pad;
		int y = panelY + headerH + pad;

		GlassyDropdown<ExportTarget> world = new GlassyDropdown<>(xInner, y, fullW, rowH,
			exportTargets,
			exportTarget,
			t -> t != null ? t.label : "",
			t -> exportTarget = t != null ? t : exportTargets.getFirst()
		);
		addRenderableWidget(world);
		y += rowH + sectionGap;

		int colX0 = xInner;
		int colX1 = xInner + colW + colGap;

		GlassyButton copy = new GlassyButton(colX0, y, colW, rowH, Component.literal("Export to clipboard"), this::exportToClipboard);
		GlassyButton save = new GlassyButton(colX1, y, colW, rowH, Component.literal("Export to file"), this::exportToFile);
		addRenderableWidget(copy);
		addRenderableWidget(save);
		y += rowH + rowGap;

		GlassyButton importClipboard = new GlassyButton(colX0, y, colW, rowH, Component.literal("Import clipboard"), this::importFromClipboard);
		addRenderableWidget(importClipboard);

		GlassyButton importFile = new GlassyButton(colX1, y, colW, rowH, Component.literal("Import from file"), this::importFromFile);
		addRenderableWidget(importFile);
		y += rowH + sectionGap;

		GlassyButton done = new GlassyButton(xInner, y, fullW, rowH, Component.literal("Done"), this::closeScreen);
		addRenderableWidget(done);
		statusTextY = y + rowH + 6;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) {
			return false;
		}
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (GlassyDropdown.handleGlobalClick(scaled)) {
			return true;
		}
		return super.mouseClicked(scaled, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		double mx = mouseX / screenScale;
		double my = mouseY / screenScale;
		if (GlassyDropdown.handleGlobalScroll(mx, my, deltaY)) {
			return true;
		}
		return super.mouseScrolled(mx, my, deltaX, deltaY);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE && GlassyDropdown.isAnyMenuOpen()) {
			GlassyDropdown.closeAnyMenu();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		int mx = (int) Math.round(mouseX / screenScale);
		int my = (int) Math.round(mouseY / screenScale);
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);

		WwConfig cfg = wWaypointsClient.getConfig();
		int darkness = cfg != null ? Math.max(0, Math.min(100, cfg.menuBackgroundDarknessPercent)) : 60;
		int alpha = (int) Math.round((darkness / 100.0) * 255.0);
		guiGraphics.fill(0, 0, this.width, this.height, (alpha << 24));

		int x0 = panelW > 0 ? panelX : (this.width - 360) / 2;
		int y0 = panelH > 0 ? panelY : (this.height - 160) / 2;
		int w = panelW > 0 ? panelW : 360;
		int h = panelH > 0 ? panelH : 160;
		int headerH = 20;
		guiGraphics.fill(x0, y0, x0 + w, y0 + h, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(x0, y0, w, h, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(x0, y0, x0 + w, y0 + headerH, GlassyTheme.PANEL_HEADER_BG);
		guiGraphics.drawCenteredString(this.font, this.title, x0 + w / 2, y0 + 6, GlassyTheme.TEXT);

		super.render(guiGraphics, mx, my, partialTick);

		if (status != null && System.currentTimeMillis() < statusUntilMs) {
			int sy = statusTextY > 0 ? statusTextY : (y0 + h - 18);
			guiGraphics.drawCenteredString(this.font, Component.literal(status), x0 + w / 2, sy, GlassyTheme.TEXT_MUTED);
		}

		GlassyDropdown.renderGlobalMenu(guiGraphics, mx, my);
		guiGraphics.pose().popMatrix();
	}

	private void setStatus(String text) {
		status = text;
		statusUntilMs = System.currentTimeMillis() + 3500L;
	}

	private void closeScreen() {
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	private void syncLastNativeDialogDirFromConfig() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null || cfg.importExportLastFolder == null || cfg.importExportLastFolder.isBlank()) {
			return;
		}
		try {
			Path dir = Path.of(cfg.importExportLastFolder);
			lastNativeDialogDir = dir;
		} catch (Exception ignored) {
		}
	}

	private void persistLastNativeDialogDir(Path pickedFile) {
		if (pickedFile == null) {
			return;
		}
		Path dir = pickedFile.toAbsolutePath().getParent();
		if (dir == null) {
			return;
		}
		lastNativeDialogDir = dir;
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}
		cfg.importExportLastFolder = dir.toString();
		wWaypointsClient.saveConfig();
	}

	static String formatWaypointCount(int count) {
		int n = Math.max(0, count);
		return n + (n == 1 ? " waypoint" : " waypoints");
	}

	private void exportToClipboard() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		String json = buildExportJson(exportTarget);
		if (json == null) {
			setStatus("Export failed.");
			return;
		}
		try {
			mc.keyboardHandler.setClipboard(json);
			setStatus("Exported to clipboard.");
		} catch (Exception e) {
			setStatus("Clipboard export failed.");
		}
	}

	private void exportToFile() {
		String json = buildExportJson(exportTarget);
		if (json == null) {
			setStatus("Export failed.");
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		setStatus("Opening save dialog...");
		new Thread(() -> {
			Path chosen = openNativeFileDialog("Export wWaypoints", FileDialog.SAVE, defaultExportFileName(exportTarget));
			mc.execute(() -> {
				if (chosen == null) {
					setStatus("Save canceled.");
					return;
				}
				Path out = chosen;
				String name = out.getFileName() != null ? out.getFileName().toString() : "";
				if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".wwaypoint")) {
					out = out.resolveSibling(name + ".wwaypoint");
				}
				persistLastNativeDialogDir(out);
				try {
					Files.createDirectories(out.toAbsolutePath().getParent());
					Files.writeString(out, json);
					setStatus("Exported: " + out.getFileName());
				} catch (Exception e) {
					setStatus("File export failed.");
				}
			});
		}, "wwaypoints-export-dialog").start();
	}

	private void importFromClipboard() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		String text;
		try {
			text = mc.keyboardHandler.getClipboard();
		} catch (Exception e) {
			setStatus("Clipboard read failed.");
			return;
		}
		openImportFlow(text);
	}

	private void importFromFile() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		setStatus("Opening open dialog...");
		new Thread(() -> {
			Path chosen = openNativeFileDialog("Import wWaypoints", FileDialog.LOAD, null);
			mc.execute(() -> {
				if (chosen == null) {
					setStatus("Open canceled.");
					return;
				}
				try {
					persistLastNativeDialogDir(chosen);
					String json = Files.readString(chosen);
					openImportFlow(json);
				} catch (Exception e) {
					setStatus("Failed to read file.");
				}
			});
		}, "wwaypoints-import-dialog").start();
	}

	private static Path openNativeFileDialog(String title, int mode, String defaultFile) {
		FileDialogPick tiny = openTinyFileDialog(title, mode, defaultFile);
		if (tiny.isPicked()) return tiny.path();
		if (tiny.isCanceled()) return null;

		FileDialogPick awt = openAwtFileDialog(title, mode, defaultFile);
		if (awt.isPicked()) return awt.path();
		if (awt.isCanceled()) return null;

		return openSwingFileDialog(title, mode, defaultFile);
	}

	private enum FileDialogPickKind {
		PICKED,
		CANCELED,
		FAILED
	}

	private record FileDialogPick(FileDialogPickKind kind, Path path) {
		private static FileDialogPick picked(Path path) {
			return new FileDialogPick(FileDialogPickKind.PICKED, path);
		}

		private static FileDialogPick canceled() {
			return new FileDialogPick(FileDialogPickKind.CANCELED, null);
		}

		private static FileDialogPick failed() {
			return new FileDialogPick(FileDialogPickKind.FAILED, null);
		}

		private boolean isPicked() {
			return kind == FileDialogPickKind.PICKED && path != null;
		}

		private boolean isCanceled() {
			return kind == FileDialogPickKind.CANCELED;
		}
	}

	private static FileDialogPick openTinyFileDialog(String title, int mode, String defaultFile) {
		try {
			String initialDir = null;
			Path initial = lastNativeDialogDir;
			if (initial == null) {
				try {
					initial = WwPaths.baseDir();
				} catch (Exception ignored) {
				}
			}
			if (initial != null) {
				initialDir = initial.toAbsolutePath().toString();
			}

			String[] patterns = new String[] { "*.wwaypoint" };
			String filterDesc = "wWaypoints (*.wwaypoint)";
			String chosen;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filterPatterns = stack.mallocPointer(patterns.length);
				for (String p : patterns) {
					if (p == null || p.isBlank()) continue;
					filterPatterns.put(MemoryUtil.memAddress(stack.UTF8(p)));
				}
				filterPatterns.flip();

			if (mode == FileDialog.SAVE) {
				String suggested = defaultFile != null && !defaultFile.isBlank()
					? defaultFile
					: "export.wwaypoint";
				if (!suggested.toLowerCase(Locale.ROOT).endsWith(".wwaypoint")) {
					suggested = suggested + ".wwaypoint";
				}
				String defaultPath = initialDir != null ? Path.of(initialDir).resolve(suggested).toString() : suggested;
					chosen = TinyFileDialogs.tinyfd_saveFileDialog(title, defaultPath, filterPatterns, filterDesc);
			} else {
				String defaultPath = initialDir;
					chosen = TinyFileDialogs.tinyfd_openFileDialog(title, defaultPath, filterPatterns, filterDesc, false);
				}
			}
			if (chosen == null || chosen.isBlank()) return FileDialogPick.canceled();
			Path picked = Path.of(chosen);
			Path parent = picked.toAbsolutePath().getParent();
			if (parent != null) {
				lastNativeDialogDir = parent;
			}
			return FileDialogPick.picked(picked);
		} catch (Throwable ignored) {
			return FileDialogPick.failed();
		}
	}

	private static FileDialogPick openAwtFileDialog(String title, int mode, String defaultFile) {
		AtomicReference<Path> chosen = new AtomicReference<>(null);
		AtomicBoolean canceled = new AtomicBoolean(false);
		try {
			if (java.awt.GraphicsEnvironment.isHeadless()) {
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
					if (initialDir == null) {
						try {
							initialDir = WwPaths.baseDir();
						} catch (Exception ignored) {
						}
					}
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
						if (name == null) return false;
						String lower = name.toLowerCase(Locale.ROOT);
						return lower.endsWith(".wwaypoint");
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
		if (picked != null) return FileDialogPick.picked(picked);
		if (canceled.get()) return FileDialogPick.canceled();
		return FileDialogPick.failed();
	}

	private static Path openSwingFileDialog(String title, int mode, String defaultFile) {
		try {
			if (java.awt.GraphicsEnvironment.isHeadless()) {
				return null;
			}
			JFileChooser chooser = new JFileChooser();
			Path initialDir = lastNativeDialogDir;
			if (initialDir == null) {
				try {
					initialDir = WwPaths.baseDir();
				} catch (Exception ignored) {
				}
			}
			if (initialDir != null) {
				chooser.setCurrentDirectory(initialDir.toFile());
			}
			chooser.setDialogTitle(title);
			chooser.setFileFilter(new FileNameExtensionFilter("wWaypoints (*.wwaypoint)", "wwaypoint"));
			if (mode == FileDialog.SAVE && defaultFile != null && !defaultFile.isBlank()) {
				chooser.setSelectedFile(Path.of(defaultFile).toFile());
			}
			int result = mode == FileDialog.SAVE ? chooser.showSaveDialog(null) : chooser.showOpenDialog(null);
			if (result != JFileChooser.APPROVE_OPTION) {
				return null;
			}
			Path picked = chooser.getSelectedFile() != null ? chooser.getSelectedFile().toPath() : null;
			if (picked == null) {
				return null;
			}
			Path parent = picked.toAbsolutePath().getParent();
			if (parent != null) {
				lastNativeDialogDir = parent;
			}
			return picked;
		} catch (Throwable ignored) {
			return null;
		}
	}

	private void openImportFlow(String json) {
		if (this.minecraft == null) {
			return;
		}
		if (json == null || json.isBlank()) {
			setStatus("Nothing to import.");
			return;
		}

		JsonObject root = parseImportRoot(json);
		if (root == null) {
			setStatus("Import failed (bad file).");
			return;
		}
		List<JsonObject> worlds = listImportWorlds(root);
		if (worlds.isEmpty()) {
			setStatus("Import contains no worlds.");
			return;
		}

		if (worlds.size() > 1) {
			if (exportTarget == null || !exportTarget.isAllWorlds()) {
				setStatus("File has multiple worlds; select All worlds/servers to import.");
				return;
			}
			String msg = "This imports several worlds/servers. Continue?";
			this.minecraft.setScreen(new ImportConfirmScreen(this, msg, () -> {
				boolean ok = applyImportMultipleWorldsAsStored(root);
				setStatus(ok ? "Import complete." : "Import failed.");
				if (this.minecraft != null) {
					this.minecraft.setScreen(this);
				}
			}, () -> this.minecraft.setScreen(this)));
			return;
		}

		JsonObject world = worlds.getFirst();
		if (exportTarget != null && exportTarget.isAllWorlds()) {
			boolean ok = applyImportMultipleWorldsAsStored(root);
			setStatus(ok ? "Import complete." : "Import failed.");
			this.minecraft.setScreen(this);
			return;
		}

		String targetLabel = exportTarget != null && exportTarget.label != null && !exportTarget.label.isBlank()
			? exportTarget.label
			: "current world/server";
		this.minecraft.setScreen(new ImportChoiceScreen(this,
			"Would you like to add to " + targetLabel + " or override it?",
			"Add to " + targetLabel,
			"Override " + targetLabel,
			() -> onImportSingleWorldAdd(world),
			() -> onImportSingleWorldOverride(world),
			"Cancel",
			() -> this.minecraft.setScreen(this)
		));
	}

	private void onImportSingleWorldOverride(JsonObject world) {
		String currentWorldId = wWaypointsClient.getCurrentWorldId();
		if (currentWorldId == null || currentWorldId.isBlank()) {
			setStatus("Join a world first.");
			if (this.minecraft != null) {
				this.minecraft.setScreen(this);
			}
			return;
		}
		int imported = applyImportSingleWorldOverrideCurrent(world);
		setStatus(imported >= 0 ? ("Import complete (" + formatWaypointCount(imported) + ").") : "Import failed.");
		if (this.minecraft != null) {
			this.minecraft.setScreen(this);
		}
	}

	private void onImportSingleWorldAdd(JsonObject world) {
		String currentWorldId = wWaypointsClient.getCurrentWorldId();
		if (currentWorldId == null || currentWorldId.isBlank()) {
			setStatus("Join a world first.");
			if (this.minecraft != null) {
				this.minecraft.setScreen(this);
			}
			return;
		}
		String targetLabel = exportTarget != null && exportTarget.label != null && !exportTarget.label.isBlank()
			? exportTarget.label
			: "current world/server";

		JsonObject dims = world.has("dimensions") && world.get("dimensions").isJsonObject()
			? world.getAsJsonObject("dimensions")
			: new JsonObject();

		boolean hasOverlaps = hasAnyOverlapsWithCurrentWorld(dims, currentWorldId);
		if (!hasOverlaps) {
			int imported = applyImportSingleWorldAddToCurrent(world, MergeConflictPolicy.KEEP_CURRENT);
			setStatus(imported >= 0 ? ("Import complete (" + formatWaypointCount(imported) + ").") : "Import failed.");
			if (this.minecraft != null) {
				this.minecraft.setScreen(this);
			}
			return;
		}

		this.minecraft.setScreen(new ImportChoiceScreen(this,
			"Some waypoints will overlap in " + targetLabel + ". What would you like to do?",
			"Keep Existing",
			"Override Existing",
			() -> {
				int imported = applyImportSingleWorldAddToCurrent(world, MergeConflictPolicy.KEEP_CURRENT);
				setStatus(imported >= 0 ? ("Import complete (" + formatWaypointCount(imported) + ").") : "Import failed.");
				if (this.minecraft != null) {
					this.minecraft.setScreen(this);
				}
			},
			() -> {
				int imported = applyImportSingleWorldAddToCurrent(world, MergeConflictPolicy.OVERRIDE_CONFLICTS);
				setStatus(imported >= 0 ? ("Import complete (" + formatWaypointCount(imported) + ").") : "Import failed.");
				if (this.minecraft != null) {
					this.minecraft.setScreen(this);
				}
			},
			"Cancel",
			() -> {
				if (this.minecraft != null) {
					this.minecraft.setScreen(this);
				}
			}
		));
	}

	enum MergeConflictPolicy {
		KEEP_CURRENT,
		OVERRIDE_CONFLICTS
	}

	private static String defaultExportFileName(ExportTarget target) {
		Minecraft mc = Minecraft.getInstance();
		String location;
		if (target != null && target.isAllWorlds()) {
			location = "All worlds";
		} else {
			location = currentWorldOrServerName(mc);
		}
		if (location == null || location.isBlank()) {
			location = "wWaypoints";
		}

		String base = sanitizeFileBase(location);
		if (base.isBlank()) {
			base = "wWaypoints";
		}
		return base + ".wwaypoint";
	}

	static String currentWorldOrServerName(Minecraft mc) {
		String raw = null;
		try {
			if (mc != null && mc.getCurrentServer() != null) {
				raw = mc.getCurrentServer().name;
			} else if (mc != null && mc.getSingleplayerServer() != null && mc.getSingleplayerServer().getWorldData() != null) {
				raw = mc.getSingleplayerServer().getWorldData().getLevelName();
			}
		} catch (Exception ignored) {
		}
		if (raw == null || raw.isBlank()) {
			raw = "World";
		}
		return raw;
	}

	static String currentWorldOrServerLabel(Minecraft mc) {
		String name = currentWorldOrServerName(mc);
		if (name == null || name.isBlank()) {
			return "Current World (World)";
		}
		boolean isServer = false;
		try {
			isServer = mc != null && mc.getCurrentServer() != null;
		} catch (Exception ignored) {
		}
		String prefix = isServer ? "Current Server" : "Current World";
		return prefix + " (" + name + ")";
	}

	private static String sanitizeFileBase(String raw) {
		if (raw == null) {
			return "";
		}
		String safe = stripMinecraftFormatting(raw)
			.replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|]", "_")
			.replaceAll("\\s+", " ")
			.trim();
		while (safe.endsWith(" ") || safe.endsWith(".")) {
			safe = safe.substring(0, safe.length() - 1);
		}
		if (safe.length() > 120) {
			safe = safe.substring(0, 120).trim();
		}
		return safe;
	}

	private static String stripMinecraftFormatting(String raw) {
		if (raw == null || raw.isEmpty()) {
			return raw;
		}
		StringBuilder sb = new StringBuilder(raw.length());
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c == '\u00A7') {
				if (i + 1 < raw.length()) {
					i++;
				}
				continue;
			}
			sb.append(c);
		}
		return sb.toString();
	}

	static JsonObject parseImportRoot(String json) {
		JsonElement rootEl;
		try {
			rootEl = GSON.fromJson(json, JsonElement.class);
		} catch (Exception e) {
			return null;
		}
		if (rootEl == null || !rootEl.isJsonObject()) {
			return null;
		}
		JsonObject root = rootEl.getAsJsonObject();
		if (!root.has("format") || !FORMAT_ID.equalsIgnoreCase(root.get("format").getAsString())) {
			return null;
		}
		int ver = 1;
		if (root.has("formatVersion")) {
			try {
				ver = root.get("formatVersion").getAsInt();
			} catch (Exception e) {
				return null;
			}
		}
		if (ver < 1 || ver > FORMAT_VERSION) {
			return null;
		}
		if (!root.has("worlds") || !root.get("worlds").isJsonArray()) {
			return null;
		}
		return root;
	}

	static List<JsonObject> listImportWorlds(JsonObject root) {
		List<JsonObject> out = new ArrayList<>();
		if (root == null || !root.has("worlds") || !root.get("worlds").isJsonArray()) {
			return out;
		}
		JsonArray worlds = root.getAsJsonArray("worlds");
		for (JsonElement wEl : worlds) {
			if (!wEl.isJsonObject()) continue;
			JsonObject w = wEl.getAsJsonObject();
			if (!w.has("dimensions") || !w.get("dimensions").isJsonObject()) continue;
			out.add(w);
		}
		return out;
	}

	private static boolean applyImportMultipleWorldsAsStored(JsonObject root) {
		if (root == null || !root.has("worlds") || !root.get("worlds").isJsonArray()) {
			return false;
		}
		String currentWorldId = wWaypointsClient.getCurrentWorldId();
		boolean touchedCurrent = false;
		JsonArray worlds = root.getAsJsonArray("worlds");
		for (JsonElement wEl : worlds) {
			if (!wEl.isJsonObject()) continue;
			JsonObject w = wEl.getAsJsonObject();
			String worldId = w.has("worldId") ? w.get("worldId").getAsString() : null;
			if (worldId == null || worldId.isBlank()) continue;
			worldId = worldId.replaceAll("[^a-zA-Z0-9_.-]", "_");
			if (!w.has("dimensions") || !w.get("dimensions").isJsonObject()) continue;
			JsonObject dims = w.getAsJsonObject("dimensions");
			for (WaypointStorage.DimensionKey key : WaypointStorage.DimensionKey.values()) {
				if (!dims.has(key.id)) continue;
				JsonElement dimEl = dims.get(key.id);
				JsonObject normalized = normalizeDimensionJson(dimEl);
				Path path = WaypointStorage.getPath(worldId, key);
				try {
					Files.createDirectories(path.getParent());
					backupIfExists(path);
					Files.writeString(path, GSON.toJson(normalized));
				} catch (Exception ignored) {
				}
			}
			if (currentWorldId != null && currentWorldId.equals(worldId)) {
				touchedCurrent = true;
			}
		}
		if (touchedCurrent) {
			try {
				wWaypointsClient.reloadActiveDimensionWaypoints();
				wWaypointsClient.saveWaypoints();
			} catch (Exception ignored) {
			}
		}
		return true;
	}

	static int applyImportSingleWorldOverrideCurrent(JsonObject world) {
		String currentWorldId = wWaypointsClient.getCurrentWorldId();
		if (currentWorldId == null || currentWorldId.isBlank() || world == null) {
			return -1;
		}
		if (!world.has("dimensions") || !world.get("dimensions").isJsonObject()) {
			return -1;
		}
		JsonObject dims = world.getAsJsonObject("dimensions");
		int imported = 0;
		for (WaypointStorage.DimensionKey key : WaypointStorage.DimensionKey.values()) {
			if (!dims.has(key.id)) continue;
			JsonElement dimEl = dims.get(key.id);
			JsonObject normalized = normalizeDimensionJson(dimEl);
			if (normalized.has("waypoints") && normalized.get("waypoints").isJsonArray()) {
				imported += normalized.getAsJsonArray("waypoints").size();
			}
			Path path = WaypointStorage.getPath(currentWorldId, key);
			try {
				Files.createDirectories(path.getParent());
				backupIfExists(path);
				Files.writeString(path, GSON.toJson(normalized));
			} catch (Exception ignored) {
			}
		}
		try {
			wWaypointsClient.reloadActiveDimensionWaypoints();
			wWaypointsClient.saveWaypoints();
		} catch (Exception ignored) {
		}
		return imported;
	}

	static boolean hasAnyOverlapsWithCurrentWorld(JsonObject dims, String currentWorldId) {
		if (dims == null || currentWorldId == null || currentWorldId.isBlank()) {
			return false;
		}
		for (WaypointStorage.DimensionKey key : WaypointStorage.DimensionKey.values()) {
			if (!dims.has(key.id)) continue;
			JsonElement dimEl = dims.get(key.id);
			JsonObject imported = normalizeDimensionJson(dimEl);
			Set<Long> importedOcc = collectOccupiedPositions(imported);
			if (importedOcc.isEmpty()) {
				continue;
			}
			JsonObject existing = readExistingDimensionJson(currentWorldId, key);
			Set<Long> existingOcc = collectOccupiedPositions(existing);
			for (Long pos : importedOcc) {
				if (existingOcc.contains(pos)) {
					return true;
				}
			}
		}
		return false;
	}

	static int applyImportSingleWorldAddToCurrent(JsonObject world, MergeConflictPolicy policy) {
		String currentWorldId = wWaypointsClient.getCurrentWorldId();
		if (currentWorldId == null || currentWorldId.isBlank() || world == null) {
			return -1;
		}
		if (!world.has("dimensions") || !world.get("dimensions").isJsonObject()) {
			return -1;
		}
		JsonObject dims = world.getAsJsonObject("dimensions");
		int importedCount = 0;

		for (WaypointStorage.DimensionKey key : WaypointStorage.DimensionKey.values()) {
			if (!dims.has(key.id)) continue;
			JsonObject importedRoot = normalizeDimensionJson(dims.get(key.id));
			JsonObject existingRoot = readExistingDimensionJson(currentWorldId, key);

			JsonArray existingArr = existingRoot.has("waypoints") && existingRoot.get("waypoints").isJsonArray()
				? existingRoot.getAsJsonArray("waypoints") : new JsonArray();
			JsonArray importedArr = importedRoot.has("waypoints") && importedRoot.get("waypoints").isJsonArray()
				? importedRoot.getAsJsonArray("waypoints") : new JsonArray();

			Set<Long> existingOccupied = collectOccupiedPositions(existingRoot);
			Set<Long> conflictPositions = new HashSet<>();

			List<JsonObject> importedKept = new ArrayList<>();
			java.util.Map<String, String> idRemap = new java.util.HashMap<>();

			for (JsonElement el : importedArr) {
				if (!el.isJsonObject()) continue;
				JsonObject obj = el.getAsJsonObject();
				String type = obj.has("type") ? obj.get("type").getAsString() : "NORMAL";
				boolean isNormal = "NORMAL".equalsIgnoreCase(type) || type.isBlank();
				boolean isClump = "CLUMP".equalsIgnoreCase(type);
				boolean isGroup = "GROUP".equalsIgnoreCase(type);
				if (!isNormal && !isClump && !isGroup) {
					continue;
				}

				boolean conflicts = false;
				if (isNormal || isClump) {
					for (long pos : occupiedPositionsForWaypointObject(obj, isClump)) {
						if (existingOccupied.contains(pos)) {
							conflicts = true;
							conflictPositions.add(pos);
						}
					}
				}
				if (conflicts && policy == MergeConflictPolicy.KEEP_CURRENT) {
					continue;
				}

				String oldId = obj.has("id") ? obj.get("id").getAsString() : UUID.randomUUID().toString();
				String newId = UUID.randomUUID().toString();
				idRemap.put(oldId, newId);

				JsonObject copy = GSON.fromJson(GSON.toJsonTree(obj), JsonObject.class);
				copy.addProperty("id", newId);
				importedKept.add(copy);
			}

			if (policy == MergeConflictPolicy.OVERRIDE_CONFLICTS && !conflictPositions.isEmpty()) {
				JsonArray keptExisting = new JsonArray();
				for (JsonElement el : existingArr) {
					if (!el.isJsonObject()) continue;
					JsonObject obj = el.getAsJsonObject();
					String type = obj.has("type") ? obj.get("type").getAsString() : "NORMAL";
					boolean isNormal = "NORMAL".equalsIgnoreCase(type) || type.isBlank();
					boolean isClump = "CLUMP".equalsIgnoreCase(type);
					if (!isNormal && !isClump) {
						keptExisting.add(el);
						continue;
					}
					boolean remove = false;
					for (long pos : occupiedPositionsForWaypointObject(obj, isClump)) {
						if (conflictPositions.contains(pos)) {
							remove = true;
							break;
						}
					}
					if (!remove) {
						keptExisting.add(el);
					}
				}
				existingRoot.add("waypoints", keptExisting);
				existingArr = keptExisting;
			}

			// Update imported group member references after id remap and filtering.
			Set<String> importedNewIds = new HashSet<>(idRemap.values());
			for (JsonObject obj : importedKept) {
				String type = obj.has("type") ? obj.get("type").getAsString() : "NORMAL";
				if (!"GROUP".equalsIgnoreCase(type)) continue;
				if (!obj.has("groupMembers") || !obj.get("groupMembers").isJsonArray()) continue;
				JsonArray members = obj.getAsJsonArray("groupMembers");
				JsonArray outMembers = new JsonArray();
				for (JsonElement m : members) {
					if (!m.isJsonPrimitive()) continue;
					String old = m.getAsString();
					String mapped = idRemap.get(old);
					if (mapped != null && importedNewIds.contains(mapped)) {
						outMembers.add(mapped);
					}
				}
				obj.add("groupMembers", outMembers);
			}

			JsonArray merged = new JsonArray();
			for (JsonElement el : existingArr) {
				merged.add(el);
			}
			for (JsonObject obj : importedKept) {
				merged.add(obj);
			}
			existingRoot.add("waypoints", merged);
			importedCount += importedKept.size();

			cleanupGroupMembers(existingRoot);

			Path out = WaypointStorage.getPath(currentWorldId, key);
			try {
				Files.createDirectories(out.getParent());
				backupIfExists(out);
				Files.writeString(out, GSON.toJson(existingRoot));
			} catch (Exception ignored) {
			}
		}

		try {
			wWaypointsClient.reloadActiveDimensionWaypoints();
			wWaypointsClient.saveWaypoints();
		} catch (Exception ignored) {
		}

		return importedCount;
	}

	private static void cleanupGroupMembers(JsonObject dimensionRoot) {
		if (dimensionRoot == null || !dimensionRoot.has("waypoints") || !dimensionRoot.get("waypoints").isJsonArray()) {
			return;
		}
		JsonArray arr = dimensionRoot.getAsJsonArray("waypoints");
		Set<String> ids = new HashSet<>();
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject obj = el.getAsJsonObject();
			if (obj.has("id")) {
				ids.add(obj.get("id").getAsString());
			}
		}
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject obj = el.getAsJsonObject();
			String type = obj.has("type") ? obj.get("type").getAsString() : "NORMAL";
			if (!"GROUP".equalsIgnoreCase(type)) continue;
			if (!obj.has("groupMembers") || !obj.get("groupMembers").isJsonArray()) continue;
			JsonArray members = obj.getAsJsonArray("groupMembers");
			JsonArray out = new JsonArray();
			for (JsonElement m : members) {
				if (!m.isJsonPrimitive()) continue;
				String id = m.getAsString();
				if (ids.contains(id)) {
					out.add(id);
				}
			}
			obj.add("groupMembers", out);
		}
	}

	private static JsonObject readExistingDimensionJson(String worldId, WaypointStorage.DimensionKey dimension) {
		JsonObject empty = new JsonObject();
		empty.addProperty("version", 6);
		empty.add("waypoints", new JsonArray());

		if (worldId == null || worldId.isBlank()) {
			return empty;
		}

		Path path = WaypointStorage.getPath(worldId, dimension != null ? dimension : WaypointStorage.DimensionKey.OVERWORLD);
		Path legacyWorldDirPath = WwPaths.baseDir().resolve(worldId).resolve(dimension != null ? dimension.fileName : WaypointStorage.DimensionKey.OVERWORLD.fileName);
		Path legacyOverworldPath = WwPaths.baseDir().resolve(worldId + ".json");

		Path chosen = null;
		if (Files.exists(path)) {
			chosen = path;
		} else if (Files.exists(legacyWorldDirPath)) {
			chosen = legacyWorldDirPath;
		} else if ((dimension == null || dimension == WaypointStorage.DimensionKey.OVERWORLD) && Files.exists(legacyOverworldPath)) {
			chosen = legacyOverworldPath;
		}
		if (chosen == null) {
			return empty;
		}
		try {
			String raw = Files.readString(chosen);
			JsonElement el = GSON.fromJson(raw, JsonElement.class);
			return normalizeDimensionJson(el);
		} catch (Exception ignored) {
			return empty;
		}
	}

	private static void backupIfExists(Path path) {
		try {
			if (path != null && Files.exists(path)) {
				Path bak = path.resolveSibling(path.getFileName().toString() + ".bak");
				Files.copy(path, bak, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
			}
		} catch (Exception ignored) {
		}
	}

	private static JsonObject normalizeDimensionJson(JsonElement dimEl) {
		JsonObject out = new JsonObject();
		out.addProperty("version", 6);
		if (dimEl == null) {
			out.add("waypoints", new JsonArray());
			return out;
		}
		if (dimEl.isJsonArray()) {
			out.add("waypoints", dimEl.getAsJsonArray());
			return out;
		}
		if (!dimEl.isJsonObject()) {
			out.add("waypoints", new JsonArray());
			return out;
		}
		JsonObject obj = dimEl.getAsJsonObject();
		if (obj.has("waypoints") && obj.get("waypoints").isJsonArray()) {
			return obj;
		}
		out.add("waypoints", new JsonArray());
		return out;
	}

	private static Set<Long> collectOccupiedPositions(JsonObject dimensionRoot) {
		Set<Long> out = new HashSet<>();
		if (dimensionRoot == null) return out;
		if (!dimensionRoot.has("waypoints") || !dimensionRoot.get("waypoints").isJsonArray()) return out;
		JsonArray arr = dimensionRoot.getAsJsonArray("waypoints");
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject obj = el.getAsJsonObject();
			String type = obj.has("type") ? obj.get("type").getAsString() : "NORMAL";
			boolean isNormal = "NORMAL".equalsIgnoreCase(type) || type.isBlank();
			boolean isClump = "CLUMP".equalsIgnoreCase(type);
			if (!isNormal && !isClump) {
				continue;
			}
			for (long pos : occupiedPositionsForWaypointObject(obj, isClump)) {
				out.add(pos);
			}
		}
		return out;
	}

	private static Set<Long> occupiedPositionsForWaypointObject(JsonObject obj, boolean isClump) {
		Set<Long> out = new HashSet<>();
		if (obj == null) return out;
		int x = obj.has("x") ? obj.get("x").getAsInt() : 0;
		int y = obj.has("y") ? obj.get("y").getAsInt() : 0;
		int z = obj.has("z") ? obj.get("z").getAsInt() : 0;
		out.add(BlockPos.asLong(x, y, z));
		if (isClump && obj.has("members") && obj.get("members").isJsonArray()) {
			for (JsonElement mEl : obj.getAsJsonArray("members")) {
				if (!mEl.isJsonObject()) continue;
				JsonObject m = mEl.getAsJsonObject();
				int mx = m.has("x") ? m.get("x").getAsInt() : 0;
				int my = m.has("y") ? m.get("y").getAsInt() : 0;
				int mz = m.has("z") ? m.get("z").getAsInt() : 0;
				out.add(BlockPos.asLong(mx, my, mz));
			}
		}
		return out;
	}

	static final class ImportChoiceScreen extends CompatScreen {
		private final Screen parent;
		private final String message;
		private final String leftLabel;
		private final String rightLabel;
		private final String cancelLabel;
		private final Runnable onLeft;
		private final Runnable onRight;
		private final Runnable onCancel;
		private float screenScale = 1.0f;

		ImportChoiceScreen(Screen parent, String message, String leftLabel, String rightLabel, Runnable onLeft, Runnable onRight, String cancelLabel, Runnable onCancel) {
			super(Component.literal("wWaypoints"));
			this.parent = parent;
			this.message = message != null ? message : "";
			this.leftLabel = leftLabel != null ? leftLabel : "Left";
			this.rightLabel = rightLabel != null ? rightLabel : "Right";
			this.cancelLabel = cancelLabel != null ? cancelLabel : "Cancel";
			this.onLeft = onLeft;
			this.onRight = onRight;
			this.onCancel = onCancel;
		}

		@Override
		protected void init() {
			this.clearWidgets();
			Minecraft mc = Minecraft.getInstance();
			screenScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
			int actualW = mc.getWindow().getGuiScaledWidth();
			int actualH = mc.getWindow().getGuiScaledHeight();
			this.width = Math.max(1, Math.round(actualW / screenScale));
			this.height = Math.max(1, Math.round(actualH / screenScale));

			int panelW = Math.min(this.width - 24, 520);
			int pad = 14;
			int rowH = 20;
			int panelX = (this.width - panelW) / 2;
			int panelY = (this.height - 150) / 2;

			int y = panelY + 78;
			int colGap = 8;
			int colW = Math.max(80, (panelW - pad * 2 - colGap) / 2);
			int colX0 = panelX + pad;
			int colX1 = colX0 + colW + colGap;

			addRenderableWidget(new GlassyButton(colX0, y, colW, rowH, Component.literal(leftLabel), () -> {
				if (onLeft != null) onLeft.run();
			}, true));
			addRenderableWidget(new GlassyButton(colX1, y, colW, rowH, Component.literal(rightLabel), () -> {
				if (onRight != null) onRight.run();
			}, true));
			y += rowH + 10;
			addRenderableWidget(new GlassyButton(panelX + pad, y, panelW - pad * 2, rowH, Component.literal(cancelLabel), () -> {
				if (onCancel != null) onCancel.run();
				else if (mc != null) mc.setScreen(parent);
			}));
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null) {
				event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
			if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
				if (onCancel != null) {
					onCancel.run();
				} else if (this.minecraft != null) {
					this.minecraft.setScreen(parent);
				}
				return true;
			}
			return super.keyPressed(event);
		}

		@Override
		public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			int mx = (int) Math.round(mouseX / screenScale);
			int my = (int) Math.round(mouseY / screenScale);
			guiGraphics.pose().pushMatrix();
			guiGraphics.pose().scale(screenScale, screenScale);

			guiGraphics.fill(0, 0, this.width, this.height, 0xA0000000);
			int panelW = Math.min(this.width - 24, 520);
			int panelX = (this.width - panelW) / 2;
			int panelY = (this.height - 150) / 2;
			int x0 = panelX - 6;
			int x1 = panelX + panelW + 6;
			guiGraphics.fill(x0, panelY - 6, x1, panelY + 150, GlassyTheme.PANEL_BG);
			guiGraphics.renderOutline(x0, panelY - 6, x1 - x0, 156, GlassyTheme.PANEL_BORDER);
			guiGraphics.fill(x0, panelY - 6, x1, panelY + 18, GlassyTheme.PANEL_HEADER_BG);
			guiGraphics.drawCenteredString(this.font, Component.literal("Import"), this.width / 2, panelY - 2, GlassyTheme.TEXT);

			int textX = panelX + 14;
			int textY = panelY + 26;
			int textW = panelW - 28;
			List<net.minecraft.util.FormattedCharSequence> lines = this.font.split(Component.literal(message), textW);
			for (int i = 0; i < Math.min(lines.size(), 2); i++) {
				guiGraphics.drawString(this.font, lines.get(i), textX, textY + i * 12, GlassyTheme.TEXT_MUTED, false);
			}

			super.render(guiGraphics, mx, my, partialTick);
			guiGraphics.pose().popMatrix();
		}
	}

	static final class ImportConfirmScreen extends CompatScreen {
		private final Screen parent;
		private final String message;
		private final Runnable onConfirm;
		private final Runnable onCancel;
		private float screenScale = 1.0f;

		ImportConfirmScreen(Screen parent, String message, Runnable onConfirm, Runnable onCancel) {
			super(Component.literal("wWaypoints"));
			this.parent = parent;
			this.message = message != null ? message : "";
			this.onConfirm = onConfirm;
			this.onCancel = onCancel;
		}

		@Override
		protected void init() {
			this.clearWidgets();
			Minecraft mc = Minecraft.getInstance();
			screenScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
			int actualW = mc.getWindow().getGuiScaledWidth();
			int actualH = mc.getWindow().getGuiScaledHeight();
			this.width = Math.max(1, Math.round(actualW / screenScale));
			this.height = Math.max(1, Math.round(actualH / screenScale));

			int panelW = Math.min(this.width - 24, 520);
			int pad = 14;
			int rowH = 20;
			int panelX = (this.width - panelW) / 2;
			int panelY = (this.height - 140) / 2;

			int y = panelY + 86;
			int colGap = 8;
			int colW = Math.max(80, (panelW - pad * 2 - colGap) / 2);
			int colX0 = panelX + pad;
			int colX1 = colX0 + colW + colGap;

			addRenderableWidget(new GlassyButton(colX0, y, colW, rowH, Component.literal("Import"), () -> {
				if (onConfirm != null) onConfirm.run();
			}, true));
			addRenderableWidget(new GlassyButton(colX1, y, colW, rowH, Component.literal("Cancel"), () -> {
				if (onCancel != null) onCancel.run();
				else if (mc != null) mc.setScreen(parent);
			}));
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null) {
				event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
			if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
				if (onCancel != null) {
					onCancel.run();
				} else if (this.minecraft != null) {
					this.minecraft.setScreen(parent);
				}
				return true;
			}
			return super.keyPressed(event);
		}

		@Override
		public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			int mx = (int) Math.round(mouseX / screenScale);
			int my = (int) Math.round(mouseY / screenScale);
			guiGraphics.pose().pushMatrix();
			guiGraphics.pose().scale(screenScale, screenScale);

			guiGraphics.fill(0, 0, this.width, this.height, 0xA0000000);
			int panelW = Math.min(this.width - 24, 520);
			int panelX = (this.width - panelW) / 2;
			int panelY = (this.height - 140) / 2;
			int x0 = panelX - 6;
			int x1 = panelX + panelW + 6;
			guiGraphics.fill(x0, panelY - 6, x1, panelY + 140, GlassyTheme.PANEL_BG);
			guiGraphics.renderOutline(x0, panelY - 6, x1 - x0, 146, GlassyTheme.PANEL_BORDER);
			guiGraphics.fill(x0, panelY - 6, x1, panelY + 18, GlassyTheme.PANEL_HEADER_BG);
			guiGraphics.drawCenteredString(this.font, Component.literal("Import"), this.width / 2, panelY - 2, GlassyTheme.TEXT);

			int textX = panelX + 14;
			int textY = panelY + 26;
			int textW = panelW - 28;
			List<net.minecraft.util.FormattedCharSequence> lines = this.font.split(Component.literal(message), textW);
			for (int i = 0; i < Math.min(lines.size(), 2); i++) {
				guiGraphics.drawString(this.font, lines.get(i), textX, textY + i * 12, GlassyTheme.TEXT_MUTED, false);
			}

			super.render(guiGraphics, mx, my, partialTick);
			guiGraphics.pose().popMatrix();
		}
	}

	private static String buildExportJson(ExportTarget target) {
		try {
			JsonObject root = new JsonObject();
			root.addProperty("format", FORMAT_ID);
			root.addProperty("formatVersion", FORMAT_VERSION);
			root.addProperty("exportedAt", System.currentTimeMillis());
			root.addProperty("scope", target != null && target.isAllWorlds() ? TargetMode.ALL_WORLDS.name() : TargetMode.CURRENT_WORLD.name());

			JsonArray worlds = new JsonArray();
			if (target != null && target.isAllWorlds()) {
				Path dir = com.wwaypoints.client.WwPaths.worldsDir();
				if (Files.exists(dir)) {
					try (var stream = Files.list(dir)) {
						stream.filter(Files::isDirectory).forEach(worldDir -> {
							String worldId = worldDir.getFileName().toString();
							JsonObject w = exportWorld(worldId);
							if (w != null) {
								worlds.add(w);
							}
						});
					}
				}
			} else {
				String worldId = wWaypointsClient.getCurrentWorldId();
				if (worldId == null || worldId.isBlank()) {
					return null;
				}
				JsonObject w = exportWorld(worldId);
				if (w != null) {
					worlds.add(w);
				}
			}
			root.add("worlds", worlds);
			return GSON.toJson(root);
		} catch (Exception e) {
			return null;
		}
	}

	static JsonObject exportWorld(String worldId) {
		if (worldId == null || worldId.isBlank()) {
			return null;
		}
		JsonObject w = new JsonObject();
		w.addProperty("worldId", worldId);
		JsonObject dims = new JsonObject();
		for (WaypointStorage.DimensionKey key : WaypointStorage.DimensionKey.values()) {
			if (!WaypointStorage.hasData(worldId, key)) {
				continue;
			}
			JsonObject existing = readExistingDimensionJson(worldId, key);
			try {
				if (existing != null && existing.has("waypoints") && existing.get("waypoints").isJsonArray()) {
					if (existing.getAsJsonArray("waypoints").size() > 0) {
						dims.add(key.id, existing);
					}
				}
			} catch (Exception ignored) {
			}
		}
		w.add("dimensions", dims);
		return w;
	}
}
