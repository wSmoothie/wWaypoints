package com.wwaypoints.client.screen;

import com.wwaypoints.wWaypointsClient;
import com.wwaypoints.client.WaypointIcons;
import com.wwaypoints.client.WwUiScale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class IconPickerScreen extends CompatScreen {
	private static final int PANEL_W = 420;
	private static final int PANEL_H = 260;
	private static final int CELL = 20;
	private static final int PAD = 10;
	private static final int HEADER_H = 24;

	private final Screen parent;
	private final Consumer<String> onSelect;
	private final boolean returnToCreateMode;
	private final String returnSelectedId;

	private EditBox searchBox;
	private final List<Entry> all = new ArrayList<>();
	private final HashMap<String, Entry> byId = new HashMap<>();
	private final ArrayList<Entry> pinnedFiltered = new ArrayList<>();
	private final ArrayList<Entry> otherFiltered = new ArrayList<>();
	/** Grid "cells" including separators and padding (may include nulls). */
	private final ArrayList<Entry> cells = new ArrayList<>();
	private int scrollRow;
	private final HashSet<String> pinnedSet = new HashSet<>();
	private int cell;
	private int pad;
	private int separatorStartCell = -1;
	private int separatorEndCell = -1;
	private float screenScale = 1.0f;

	private boolean contextMenuOpen;
	private int contextX;
	private int contextY;
	private Entry contextEntry;

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private int gridX;
	private int gridY;
	private int gridW;
	private int gridH;
	private int cols;
	private int visibleRows;

	private record Entry(String id, String displayNameLower, String searchLower, ItemStack stack) {}

	public IconPickerScreen(Screen parent, Consumer<String> onSelect, boolean returnToCreateMode, String returnSelectedId) {
		super(Component.literal("Choose Icon"));
		this.parent = parent;
		this.onSelect = onSelect;
		this.returnToCreateMode = returnToCreateMode;
		this.returnSelectedId = returnSelectedId;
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

		pad = PAD;
		cell = CELL;
		int btnH = 20;
		int searchGap = 8;
		int headerGap = 4;

		panelW = Math.min(PANEL_W, Math.max(220, this.width - 24));
		panelH = Math.min(PANEL_H, Math.max(180, this.height - 24));
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int searchY = panelY + HEADER_H + headerGap;
		searchBox = new EditBox(this.font, panelX + pad, searchY, panelW - pad * 2, btnH, Component.literal("Search"));
		searchBox.setHint(Component.literal("Search items..."));
		searchBox.setResponder(v -> {
			applyFilter(v);
			scrollRow = 0;
		});
		addRenderableWidget(searchBox);

		gridX = panelX + pad;
		gridY = searchY + btnH + searchGap;
		gridW = panelW - pad * 2;
		int gridBottom = panelY + panelH - pad - btnH - searchGap;
		gridH = Math.max(0, gridBottom - gridY);

		cols = Math.max(1, gridW / cell);
		visibleRows = Math.max(1, gridH / cell);

		int backW = 60;
		GlassyButton done = new GlassyButton(panelX + panelW - pad - backW, panelY + panelH - pad - btnH, backW, btnH, Component.literal("Back"), this::closeScreen);
		addRenderableWidget(done);

		if (all.isEmpty()) {
			buildAllEntries();
		}
		applyFilter(searchBox.getValue());
	}

	private int sc(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	private int scCeil(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	private void buildAllEntries() {
		for (Item item : BuiltInRegistries.ITEM) {
			if (item == null || item == Items.AIR) {
				continue;
			}
			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			if (id == null) {
				continue;
			}
			ItemStack stack = new ItemStack(item);
			String name = stack.getHoverName().getString();
			String displayNameLower = name.toLowerCase(Locale.ROOT);
			String searchLower = (name + " " + id).toLowerCase(Locale.ROOT);
			Entry e = new Entry(id.toString(), displayNameLower, searchLower, stack);
			all.add(e);
			byId.put(e.id, e);
		}
	}

	private void syncPinnedCache() {
		pinnedSet.clear();
		var cfg = wWaypointsClient.getConfig();
		if (cfg == null || cfg.pinnedBlockIcons == null) {
			return;
		}
		for (String id : cfg.pinnedBlockIcons) {
			if (id == null) continue;
			String trimmed = id.trim();
			if (!trimmed.isEmpty()) {
				pinnedSet.add(trimmed);
			}
		}
	}

	private void applyFilter(String query) {
		syncPinnedCache();
		String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
		pinnedFiltered.clear();
		otherFiltered.clear();
		cells.clear();
		separatorStartCell = -1;
		separatorEndCell = -1;

		var cfg = wWaypointsClient.getConfig();
		if (cfg != null && cfg.pinnedBlockIcons != null) {
			for (String raw : cfg.pinnedBlockIcons) {
				if (raw == null) continue;
				String id = raw.trim();
				if (id.isEmpty()) continue;
				Entry e = byId.get(id);
				if (e == null) continue;
				if (!q.isEmpty() && !e.searchLower.contains(q)) continue;
				pinnedFiltered.add(e);
			}
		}

		if (q.isEmpty()) {
			for (Entry e : all) {
				if (!pinnedSet.contains(e.id)) {
					otherFiltered.add(e);
				}
			}
		} else {
			for (Entry e : all) {
				if (pinnedSet.contains(e.id)) continue;
				if (e.searchLower.contains(q)) {
					otherFiltered.add(e);
				}
			}
		}

		int pinnedRows = pinnedFiltered.isEmpty() ? 0 : (pinnedFiltered.size() + cols - 1) / cols;
		boolean hasSeparatorRow = pinnedRows > 0 && !otherFiltered.isEmpty();
		int totalRows = pinnedRows + (hasSeparatorRow ? 1 : 0) + ((otherFiltered.size() + cols - 1) / cols);
		int totalCells = Math.max(0, totalRows * cols);
		cells.ensureCapacity(totalCells);
		for (int i = 0; i < totalCells; i++) {
			cells.add(null);
		}

		int write = 0;
		for (Entry e : pinnedFiltered) {
			if (write >= cells.size()) break;
			cells.set(write++, e);
		}
		if (hasSeparatorRow) {
			separatorStartCell = pinnedRows * cols;
			separatorEndCell = separatorStartCell + cols;
			write = separatorEndCell;
		}
		for (Entry e : otherFiltered) {
			if (write >= cells.size()) break;
			cells.set(write++, e);
		}

		int maxRow = Math.max(0, rowsTotal() - visibleRows);
		scrollRow = Mth.clamp(scrollRow, 0, maxRow);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		double mx = mouseX / screenScale;
		double my = mouseY / screenScale;
		if (contextMenuOpen) {
			// Capture scroll while a popup is open so it doesn't leak to the grid behind it.
			closeContextMenu();
			return true;
		}
		if (isMouseOverGrid(mx, my)) {
			int maxRow = Math.max(0, rowsTotal() - visibleRows);
			scrollRow = Mth.clamp(scrollRow - (int) Math.signum(deltaY), 0, maxRow);
			return true;
		}
		return super.mouseScrolled(mx, my, deltaX, deltaY);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) {
			return false;
		}
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (contextMenuOpen) {
			if (handleContextMenuClick(e.x(), e.y(), e.button())) {
				return true;
			}
			if (e.button() == 0) {
				// Click outside closes menu and is captured (no click-through).
				closeContextMenu();
				return true;
			}
		}
		if (isMouseOverGrid(e.x(), e.y())) {
			int idx = indexAt(e.x(), e.y());
			if (idx >= 0 && idx < cells.size()) {
				Entry entry = cells.get(idx);
				if (entry != null) {
					if (e.button() == 0) {
						select(entry.id);
						return true;
					}
					if (e.button() == 1) {
						openContextMenu(entry, (int) e.x(), (int) e.y());
						return true;
					}
					return true;
				}
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	private void openContextMenu(Entry entry, int mouseX, int mouseY) {
		if (entry == null) return;
		contextMenuOpen = true;
		contextX = mouseX;
		contextY = mouseY;
		contextEntry = entry;
	}

	private void closeContextMenu() {
		contextMenuOpen = false;
		contextEntry = null;
	}

	private boolean handleContextMenuClick(double mouseX, double mouseY, int button) {
		if (!contextMenuOpen || contextEntry == null) {
			return false;
		}
		int w = contextMenuWidth();
		int h = contextMenuHeight();
		int x0 = contextMenuLeft(w);
		int y0 = contextMenuTop(h);
		if (mouseX < x0 || mouseX > x0 + w || mouseY < y0 || mouseY > y0 + h) {
			// Right click elsewhere repositions; left click elsewhere closes (handled above).
			if (button == 1) {
				contextX = (int) mouseX;
				contextY = (int) mouseY;
				return true;
			}
			return false;
		}
		if (button != 0) {
			return true;
		}
		togglePinned(contextEntry.id);
		applyFilter(searchBox != null ? searchBox.getValue() : "");
		closeContextMenu();
		return true;
	}

	private boolean isMouseOverContextMenu(double mouseX, double mouseY) {
		if (!contextMenuOpen || contextEntry == null) {
			return false;
		}
		int w = contextMenuWidth();
		int h = contextMenuHeight();
		int x0 = contextMenuLeft(w);
		int y0 = contextMenuTop(h);
		return mouseX >= x0 && mouseX <= x0 + w && mouseY >= y0 && mouseY <= y0 + h;
	}

	private int contextMenuWidth() {
		String label = pinnedSet.contains(contextEntry.id) ? "Unpin" : "Pin";
		return Math.max(60, this.font.width(label) + 14);
	}

	private int contextMenuHeight() {
		return Math.max(16, Math.round((cell > 0 ? cell : CELL) * 0.9f));
	}

	private int contextMenuLeft(int w) {
		int min = panelX + 6;
		int max = panelX + panelW - w - 6;
		return Math.min(Math.max(contextX, min), Math.max(min, max));
	}

	private int contextMenuTop(int h) {
		int min = panelY + HEADER_H + 4;
		int max = panelY + panelH - h - 6;
		return Math.min(Math.max(contextY, min), Math.max(min, max));
	}

	private void togglePinned(String id) {
		if (id == null || id.isBlank()) {
			return;
		}
		var cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}
		if (cfg.pinnedBlockIcons == null) {
			cfg.pinnedBlockIcons = new ArrayList<>();
		}

		String trimmed = id.trim();
		boolean wasPinned = cfg.pinnedBlockIcons.removeIf(s -> s != null && s.trim().equals(trimmed));
		if (!wasPinned) {
			cfg.pinnedBlockIcons.add(0, trimmed);
			if (cfg.pinnedBlockIcons.size() > 96) {
				cfg.pinnedBlockIcons = new ArrayList<>(cfg.pinnedBlockIcons.subList(0, 96));
			}
		}
		wWaypointsClient.saveConfig();
		syncPinnedCache();
	}

	private void select(String iconId) {
		String id = iconId != null ? iconId : "minecraft:grass_block";
		if (onSelect != null) {
			onSelect.accept(id);
		}
		closeScreen();
	}

	private boolean isMouseOverGrid(double mouseX, double mouseY) {
		return mouseX >= gridX && mouseX <= (gridX + gridW) && mouseY >= gridY && mouseY <= (gridY + gridH);
	}

	private int rowsTotal() {
		return (cells.size() + cols - 1) / cols;
	}

	private int indexAt(double mouseX, double mouseY) {
		int col = (int) ((mouseX - gridX) / cell);
		int row = (int) ((mouseY - gridY) / cell);
		if (col < 0 || col >= cols || row < 0 || row >= visibleRows) {
			return -1;
		}
		int globalRow = scrollRow + row;
		return globalRow * cols + col;
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		int mx = (int) Math.floor(mouseX / screenScale);
		int my = (int) Math.floor(mouseY / screenScale);
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);
		guiGraphics.fill(0, 0, this.width, this.height, 0xA0000000);
		guiGraphics.fill(panelX - 4, panelY - 4, panelX + panelW + 4, panelY + panelH + 4, 0x50000000);
		guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xC0101010);
		guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + 24, 0x80202020);
		guiGraphics.drawCenteredString(this.font, this.title, panelX + panelW / 2, panelY + 8, 0xFFFFFFFF);

		super.render(guiGraphics, mx, my, delta);

		// Grid
		boolean overContext = isMouseOverContextMenu(mx, my);
		int hoverIdx = (!overContext && isMouseOverGrid(mx, my)) ? indexAt(mx, my) : -1;
		guiGraphics.enableScissor(sc(gridX), sc(gridY), scCeil(gridX + gridW), scCeil(gridY + gridH));
		int start = scrollRow * cols;
		int end = Math.min(cells.size(), start + (visibleRows + 1) * cols);
		for (int i = start; i < end; i++) {
			int local = i - start;
			int row = local / cols;
			int col = local % cols;
			int x = gridX + col * cell;
			int y = gridY + row * cell;

			if (separatorStartCell >= 0 && i >= separatorStartCell && i < separatorEndCell) {
				if (col == 0) {
					int mid = y + cell / 2;
					guiGraphics.fill(gridX, mid, gridX + gridW, mid + 1, 0x304C9AFF);
					guiGraphics.drawString(this.font, Component.literal("All Items"), gridX + 2, y + 4, 0xFF8FA0B3, false);
				}
				continue;
			}

			Entry e = cells.get(i);
			if (e == null) {
				continue;
			}

			guiGraphics.fill(x, y, x + cell, y + cell, 0x12000000);
			guiGraphics.renderOutline(x, y, cell, cell, 0x20000000);
			boolean pinned = pinnedSet.contains(e.id);
			if (pinned) {
				guiGraphics.renderOutline(x + 1, y + 1, cell - 2, cell - 2, 0xFFE7C14D);
			}
			if (i == hoverIdx) {
				guiGraphics.fill(x, y, x + cell, y + cell, 0x204C9AFF);
				guiGraphics.renderOutline(x, y, cell, cell, 0xFF4C9AFF);
			}
			guiGraphics.renderItem(e.stack, x + 2, y + 2);
		}
		guiGraphics.disableScissor();

		// Scrollbar
		int rows = rowsTotal();
		if (rows > visibleRows) {
			int trackX = gridX + gridW + 3;
			int trackY0 = gridY;
			int trackY1 = gridY + gridH;
			int trackH = trackY1 - trackY0;
			int thumbH = Math.max(18, (int) Math.round((double) visibleRows / (double) rows * trackH));
			int maxRow = Math.max(1, rows - visibleRows);
			int thumbY = trackY0 + (int) Math.round((scrollRow / (double) maxRow) * (trackH - thumbH));
			guiGraphics.fill(trackX, trackY0, trackX + 2, trackY1, 0x3FFFFFFF);
			guiGraphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xB0FFFFFF);
		}

		// Hover tooltip
		if (!overContext && hoverIdx >= 0 && hoverIdx < cells.size()) {
			Entry e = cells.get(hoverIdx);
			if (e != null) {
				boolean pinned = pinnedSet.contains(e.id);
				String hint = pinned ? " (Pinned)" : "";
				guiGraphics.setTooltipForNextFrame(Component.literal(e.stack.getHoverName().getString() + hint), mouseX, mouseY);
			}
		}

		if (contextMenuOpen && contextEntry != null) {
			renderContextMenu(guiGraphics, mx, my);
		}
		guiGraphics.pose().popMatrix();
	}

	private void renderContextMenu(GuiGraphics g, int mouseX, int mouseY) {
		g.pose().pushMatrix();
		int w = contextMenuWidth();
		int h = contextMenuHeight();
		int x0 = contextMenuLeft(w);
		int y0 = contextMenuTop(h);
		String label = pinnedSet.contains(contextEntry.id) ? "Unpin" : "Pin";
		boolean hovered = isMouseOverContextMenu(mouseX, mouseY);
		int bg = hovered ? 0xFF1A2633 : 0xE0101010;
		g.fill(x0, y0, x0 + w, y0 + h, bg);
		g.fill(x0, y0, x0 + w, y0 + 1, 0xFF4C9AFF);
		g.fill(x0, y0 + h - 1, x0 + w, y0 + h, 0xFF4C9AFF);
		if (hovered) {
			g.renderOutline(x0, y0, w, h, 0xFF4C9AFF);
		}
		g.drawString(this.font, Component.literal(label), x0 + 7, y0 + Math.max(2, (h - 8) / 2), 0xFFE6E6E6, false);
		g.pose().popMatrix();
	}

	@Override
	public void onClose() {
		closeScreen();
	}

	private void closeScreen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			if (parent instanceof WaypointListScreen waypoints) {
				waypoints.prepareResumeAfterChild(returnToCreateMode, returnSelectedId);
			}
			mc.setScreen(parent);
		}
	}
}
