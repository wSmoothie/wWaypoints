package com.wwaypoints.client.screen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.wwaypoints.client.WaypointStorage;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class WwImportFromWorldScreen extends CompatScreen {
	private enum SourceKind { SINGLEPLAYER, MULTIPLAYER }

	private record WorldEntry(SourceKind kind, String worldId, String title, String subtitle, int waypointCount) {}

	private record Row(boolean header, String headerText, WorldEntry entry) {}

	private final Screen parent;
	private float screenScale = 1.0f;

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private int listX;
	private int listY;
	private int listW;
	private int listH;

	private int scrollPx;
	private int maxScrollPx;
	private List<Row> rows = List.of();
	private WorldEntry selected;

	private String status;
	private long statusUntilMs;

	public WwImportFromWorldScreen(Screen parent) {
		super(Component.literal("Import From Another World"));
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

		int outerMargin = 12;
		panelW = Math.min(this.width - outerMargin * 2, 660);
		panelH = Math.min(this.height - outerMargin * 2, 440);
		panelW = Math.max(320, panelW);
		panelH = Math.max(240, panelH);
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int pad = 14;
		int headerH = 24;
		int rowH = 20;
		int btnW = 110;
		int btnGap = 8;

		int innerX = panelX + pad;
		int innerW = panelW - pad * 2;
		int bottomY = panelY + panelH - pad - rowH;

		listX = innerX;
		listY = panelY + headerH + pad;
		listW = innerW;
		listH = Math.max(1, bottomY - btnGap - listY);

		GlassyButton back = new GlassyButton(innerX, bottomY, btnW, rowH, Component.literal("Back"), this::closeToParent);
		addRenderableWidget(back);

		GlassyButton refresh = new GlassyButton(innerX + btnW + btnGap, bottomY, btnW, rowH, Component.literal("Refresh"), () -> {
			scrollPx = 0;
			rebuildRows();
		});
		addRenderableWidget(refresh);

		int importW = Math.max(140, innerW - (btnW * 2 + btnGap * 2));
		int importX = panelX + panelW - pad - importW;
		GlassyButton importBtn = new GlassyButton(importX, bottomY, importW, rowH, Component.literal("Import"), this::openImportChoice, true, GlassyButton.Style.PRIMARY);
		addRenderableWidget(importBtn);

		rebuildRows();
	}

	private void rebuildRows() {
		List<WorldEntry> single = loadSingleplayerWorlds();
		List<WorldEntry> multi = loadMultiplayerWorlds();

		ArrayList<Row> r = new ArrayList<>();
		if (!single.isEmpty()) {
			r.add(new Row(true, "Singleplayer", null));
			for (WorldEntry e : single) r.add(new Row(false, null, e));
		}
		if (!multi.isEmpty()) {
			r.add(new Row(true, "Multiplayer", null));
			for (WorldEntry e : multi) r.add(new Row(false, null, e));
		}
		this.rows = r;

		if (selected != null) {
			boolean still = false;
			for (Row row : rows) {
				if (row != null && !row.header && row.entry != null && row.entry.worldId.equals(selected.worldId)) {
					still = true;
					break;
				}
			}
			if (!still) {
				selected = null;
			}
		}

		recomputeScrollBounds();
	}

	private void recomputeScrollBounds() {
		int contentH = rowsHeight();
		maxScrollPx = Math.max(0, contentH - listH);
		scrollPx = Math.max(0, Math.min(maxScrollPx, scrollPx));
	}

	private int rowsHeight() {
		int h = 0;
		for (Row row : rows) {
			if (row == null) continue;
			h += row.header ? 16 : 30;
		}
		if (h > 0) h += 6;
		return h;
	}

	private List<WorldEntry> loadSingleplayerWorlds() {
		ArrayList<WorldEntry> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return out;

		try {
			LevelStorageSource source = mc.getLevelSource();
			LevelStorageSource.LevelCandidates candidates = source.findLevelCandidates();
			Object summariesRaw = source.loadLevelSummaries(candidates);
			List<LevelSummary> summaries;
			if (summariesRaw instanceof java.util.concurrent.CompletableFuture<?> f) {
				@SuppressWarnings("unchecked")
				List<LevelSummary> joined = (List<LevelSummary>) f.join();
				summaries = joined;
			} else {
				@SuppressWarnings("unchecked")
				List<LevelSummary> direct = (List<LevelSummary>) summariesRaw;
				summaries = direct;
			}

			for (LevelSummary s : summaries) {
				if (s == null) continue;
				String folder;
				String name;
				try {
					folder = s.getLevelId();
				} catch (Throwable t) {
					folder = null;
				}
				try {
					name = s.getLevelName();
				} catch (Throwable t) {
					name = null;
				}
				if (folder == null || folder.isBlank()) continue;
				String worldId = ("sp_" + folder.trim()).replaceAll("[^a-zA-Z0-9_.-]", "_");
				int count = countWaypoints(worldId);
				if (count <= 0) continue;
				String title = (name != null && !name.isBlank()) ? name : folder.trim();
				out.add(new WorldEntry(SourceKind.SINGLEPLAYER, worldId, title, folder.trim(), count));
			}
		} catch (Throwable ignored) {
		}

		out.sort(Comparator.comparing((WorldEntry e) -> e.title != null ? e.title.toLowerCase(Locale.ROOT) : "")
			.thenComparing(e -> e.subtitle != null ? e.subtitle.toLowerCase(Locale.ROOT) : ""));
		return out;
	}

	private List<WorldEntry> loadMultiplayerWorlds() {
		ArrayList<WorldEntry> out = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return out;
		try {
			ServerList list = new ServerList(mc);
			list.load();
			for (int i = 0; i < list.size(); i++) {
				ServerData s = list.get(i);
				if (s == null) continue;
				String ip = s.ip;
				if (ip == null || ip.isBlank()) continue;
				String worldId = ip.replaceAll("[^a-zA-Z0-9_.-]", "_");
				int count = countWaypoints(worldId);
				if (count <= 0) continue;
				String title = s.name != null && !s.name.isBlank() ? s.name : ip;
				out.add(new WorldEntry(SourceKind.MULTIPLAYER, worldId, title, ip, count));
			}
		} catch (Throwable ignored) {
		}
		out.sort(Comparator.comparing((WorldEntry e) -> e.title != null ? e.title.toLowerCase(Locale.ROOT) : "")
			.thenComparing(e -> e.subtitle != null ? e.subtitle.toLowerCase(Locale.ROOT) : ""));
		return out;
	}

	private static int countWaypoints(String worldId) {
		if (worldId == null || worldId.isBlank()) {
			return 0;
		}
		JsonObject w = WwImportExportScreen.exportWorld(worldId);
		if (w == null || !w.has("dimensions") || !w.get("dimensions").isJsonObject()) {
			return 0;
		}
		JsonObject dims = w.getAsJsonObject("dimensions");
		int count = 0;
		for (WaypointStorage.DimensionKey key : WaypointStorage.DimensionKey.values()) {
			if (!dims.has(key.id)) continue;
			JsonElement el = dims.get(key.id);
			if (!el.isJsonObject()) continue;
			JsonObject dim = el.getAsJsonObject();
			if (dim.has("waypoints") && dim.get("waypoints").isJsonArray()) {
				count += dim.getAsJsonArray("waypoints").size();
			}
		}
		return count;
	}

	private void openImportChoice() {
		if (this.minecraft == null) {
			return;
		}
		if (selected == null) {
			setStatus("Select a world/server first.");
			return;
		}
		String currentWorldId = wWaypointsClient.getCurrentWorldId();
		if (currentWorldId == null || currentWorldId.isBlank()) {
			setStatus("Join a world/server first.");
			return;
		}
		JsonObject world = WwImportExportScreen.exportWorld(selected.worldId);
		if (world == null || !world.has("dimensions") || !world.get("dimensions").isJsonObject()) {
			setStatus("No waypoint data found.");
			return;
		}
		JsonObject dims = world.getAsJsonObject("dimensions");
		if (dims.size() <= 0) {
			setStatus("No waypoint data found.");
			return;
		}

		String targetLabel = WwImportExportScreen.currentWorldOrServerLabel(this.minecraft);
		this.minecraft.setScreen(new WwImportExportScreen.ImportChoiceScreen(
			this,
			"Would you like to add to " + targetLabel + " or override it?",
			"Add to " + targetLabel,
			"Override " + targetLabel,
			() -> onImportAdd(world),
			() -> onImportOverride(world),
			"Cancel",
			() -> this.minecraft.setScreen(this)
		));
	}

	private void onImportOverride(JsonObject world) {
		int imported = WwImportExportScreen.applyImportSingleWorldOverrideCurrent(world);
		if (imported < 0) {
			setStatus("Import failed.");
		} else {
			setStatus("Import complete (" + WwImportExportScreen.formatWaypointCount(imported) + ").");
		}
		if (this.minecraft != null) {
			this.minecraft.setScreen(this);
		}
	}

	private void onImportAdd(JsonObject world) {
		if (this.minecraft == null) {
			return;
		}
		String currentWorldId = wWaypointsClient.getCurrentWorldId();
		if (currentWorldId == null || currentWorldId.isBlank()) {
			setStatus("Join a world/server first.");
			this.minecraft.setScreen(this);
			return;
		}
		JsonObject dims = world.has("dimensions") && world.get("dimensions").isJsonObject()
			? world.getAsJsonObject("dimensions")
			: new JsonObject();
		boolean hasOverlaps = WwImportExportScreen.hasAnyOverlapsWithCurrentWorld(dims, currentWorldId);
		if (!hasOverlaps) {
			int imported = WwImportExportScreen.applyImportSingleWorldAddToCurrent(world, WwImportExportScreen.MergeConflictPolicy.KEEP_CURRENT);
			setStatus(imported >= 0 ? ("Import complete (" + WwImportExportScreen.formatWaypointCount(imported) + ").") : "Import failed.");
			this.minecraft.setScreen(this);
			return;
		}

		String targetLabel = WwImportExportScreen.currentWorldOrServerLabel(this.minecraft);
		this.minecraft.setScreen(new WwImportExportScreen.ImportChoiceScreen(this,
			"Some waypoints will overlap in " + targetLabel + ". What would you like to do?",
			"Keep Existing",
			"Override Existing",
			() -> {
				int imported = WwImportExportScreen.applyImportSingleWorldAddToCurrent(world, WwImportExportScreen.MergeConflictPolicy.KEEP_CURRENT);
				setStatus(imported >= 0 ? ("Import complete (" + WwImportExportScreen.formatWaypointCount(imported) + ").") : "Import failed.");
				if (this.minecraft != null) {
					this.minecraft.setScreen(this);
				}
			},
			() -> {
				int imported = WwImportExportScreen.applyImportSingleWorldAddToCurrent(world, WwImportExportScreen.MergeConflictPolicy.OVERRIDE_CONFLICTS);
				setStatus(imported >= 0 ? ("Import complete (" + WwImportExportScreen.formatWaypointCount(imported) + ").") : "Import failed.");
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

	private void setStatus(String msg) {
		this.status = msg;
		this.statusUntilMs = System.currentTimeMillis() + 4000L;
	}

	private void closeToParent() {
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null) {
			event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		}
		if (event != null && event.button() == 0) {
			double mx = event.x();
			double my = event.y();
			if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
				int y = listY + 6 - scrollPx;
				for (Row row : rows) {
					if (row == null) continue;
					int h = row.header ? 16 : 30;
					if (!row.header && row.entry != null) {
						if (my >= y && my <= y + h) {
							selected = row.entry;
							return true;
						}
					}
					y += h;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		double mx = mouseX / screenScale;
		double my = mouseY / screenScale;
		if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
			int step = (int) Math.round(18 * Math.signum(deltaY));
			scrollPx = Mth.clamp(scrollPx - step, 0, maxScrollPx);
			return true;
		}
		return super.mouseScrolled(mx, my, deltaX, deltaY);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			closeToParent();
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

		guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(panelX, panelY, panelW, panelH, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + 24, GlassyTheme.PANEL_HEADER_BG);
		guiGraphics.drawCenteredString(this.font, this.title, panelX + panelW / 2, panelY + 8, GlassyTheme.TEXT);

		guiGraphics.fill(listX, listY, listX + listW, listY + listH, GlassyTheme.CONTROL_BG_DISABLED);
		guiGraphics.renderOutline(listX, listY, listW, listH, GlassyTheme.PANEL_BORDER);

		int y = listY + 6 - scrollPx;
		boolean anyEntries = false;
		for (Row row : rows) {
			if (row == null) continue;
			int h = row.header ? 16 : 30;
			if (y + h < listY) {
				y += h;
				continue;
			}
			if (y > listY + listH) {
				break;
			}

			if (row.header) {
				String label = row.headerText != null ? row.headerText : "";
				guiGraphics.drawString(this.font, Component.literal(label), listX + 10, y + 3, GlassyTheme.ACCENT, false);
			} else if (row.entry != null) {
				anyEntries = true;
				WorldEntry e = row.entry;
				boolean hovered = mx >= listX && mx <= listX + listW && my >= y && my <= y + h;
				boolean isSelected = selected != null && selected.worldId.equals(e.worldId);
				int bg = isSelected ? GlassyTheme.ROW_SELECTED_BG : hovered ? GlassyTheme.ROW_HOVER_BG : 0;
				if (bg != 0) {
					guiGraphics.fill(listX + 1, y, listX + listW - 1, y + h, bg);
				}
				if (isSelected) {
					guiGraphics.fill(listX + 1, y, listX + 3, y + h, GlassyTheme.ROW_SELECTED_STRIP);
				}

				String title = e.title != null ? e.title : "";
				String sub = e.subtitle != null ? e.subtitle : "";
				String countText = e.waypointCount + " wp";
				int countW = this.font.width(countText);
				int rightX = listX + listW - 10 - countW;

				int titleMaxW = Math.max(0, rightX - (listX + 10) - 10);
				String drawTitle = title;
				if (this.font.width(drawTitle) > titleMaxW && titleMaxW > this.font.width("ƒ?İ")) {
					drawTitle = this.font.plainSubstrByWidth(drawTitle, titleMaxW - this.font.width("ƒ?İ")) + "ƒ?İ";
				}
				guiGraphics.drawString(this.font, Component.literal(drawTitle), listX + 10, y + 6, GlassyTheme.TEXT, false);

				String drawSub = sub;
				if (this.font.width(drawSub) > titleMaxW && titleMaxW > this.font.width("ƒ?İ")) {
					drawSub = this.font.plainSubstrByWidth(drawSub, titleMaxW - this.font.width("ƒ?İ")) + "ƒ?İ";
				}
				guiGraphics.drawString(this.font, Component.literal(drawSub), listX + 10, y + 18, GlassyTheme.TEXT_SUBTLE, false);

				guiGraphics.drawString(this.font, Component.literal(countText), rightX, y + 12, GlassyTheme.TEXT_MUTED, false);
			}

			y += h;
		}

		if (!anyEntries) {
			guiGraphics.drawCenteredString(this.font, Component.literal("No worlds/servers with waypoints found."), listX + listW / 2, listY + listH / 2 - 4, GlassyTheme.TEXT_SUBTLE);
		}

		super.render(guiGraphics, mx, my, partialTick);

		if (status != null && System.currentTimeMillis() < statusUntilMs) {
			guiGraphics.drawCenteredString(this.font, Component.literal(status), panelX + panelW / 2, panelY + panelH - 46, GlassyTheme.TEXT_MUTED);
		}

		guiGraphics.pose().popMatrix();
	}
}
