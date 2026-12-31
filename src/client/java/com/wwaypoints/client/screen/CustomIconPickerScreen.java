package com.wwaypoints.client.screen;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ModPaths;
import com.wwaypoints.client.PinnedItems;
import com.wwaypoints.client.UiScale;
import com.wwaypoints.client.label.CustomIconFiles;
import com.wwaypoints.client.label.CustomIcons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class CustomIconPickerScreen extends com.wwaypoints.client.compat.CompatScreen {
	private static final Logger LOGGER = LoggerFactory.getLogger("wwaypoints");
	private static final int PANEL_W = 620;
	private static final int PANEL_H = 420;
	private static final int CELL = 32;
	private static final int PAD = 10;
	private static final int HEADER_H = 24;
	private static final int TILE_INSET = 2;
	private static final float[] ZOOM_PRESETS = {0.5F, 0.75F, 1.0F, 1.5F, 2.0F, 3.0F};
	private static final float ZOOM_MIN = 0.5F;
	private static final float ZOOM_MAX = 3.0F;

	private final Screen parent;
	private final Consumer<String> onSelect;
	private String currentSelected;

	private EditBox searchBox;
	private final List<String> all = new ArrayList<>();
	private final List<String> pinnedFiltered = new ArrayList<>();
	private final List<String> otherFiltered = new ArrayList<>();
	private final List<String> cells = new ArrayList<>();
	private final HashSet<String> pinnedSet = new HashSet<>();
	private int scrollRow;
	private int keyboardCell = -1;
	private int cell;
	private int pad;
	private float screenScale = 1.0f;
	private float zoom = 1.0F;
	private boolean zoomMenuOpen;
	private final int[] zoomButtonRect = new int[4];
	private boolean draggingScrollbar;
	private double scrollbarGrabOffset;
	private int separatorStartCell = -1;
	private int separatorEndCell = -1;
	private boolean contextMenuOpen;
	private int contextX;
	private int contextY;
	private String contextEntry;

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

	public CustomIconPickerScreen(Screen parent, Consumer<String> onSelect, String currentSelected) {
		super(Component.literal("Choose Custom Icon"));
		this.parent = parent;
		this.onSelect = onSelect;
		this.currentSelected = currentSelected;
	}

	@Override
	protected void init() {
		this.clearWidgets();
		Minecraft mc = Minecraft.getInstance();
		screenScale = parent instanceof ImportUiChrome.ScaleOwner owner ? owner.importUiScale()
			: UiScale.menuScaleFactor(mc, WaypointsClient.getConfig());
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		pad = PAD;
		cell = CELL;
		int btnH = 20;
		int searchGap = 8;
		int headerGap = 4;

		panelW = Math.min(PANEL_W, Math.max(260, this.width - 24));
		panelH = Math.min(PANEL_H, Math.max(220, this.height - 24));
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int searchY = panelY + HEADER_H + headerGap;
		int openW = 90;
		int refreshW = 72;
		int zoomW = 58;
		int actionGap = 5;
		int actionsW = openW + refreshW + zoomW + actionGap * 3;
		searchBox = SearchEditBoxFactory.create(this.font, panelX + pad, searchY, Math.max(60, panelW - pad * 2 - actionsW), btnH, Component.literal("Search"));
		searchBox.setHint(CompatEditBox.hint("Search files (Enter selects first match)..."));
		searchBox.setResponder(v -> {
			applyFilter(v);
			scrollRow = 0;
		});
		addRenderableWidget(searchBox);

		int actionsX = panelX + panelW - pad - openW - refreshW - zoomW - actionGap * 2;
		UiButton openFolder = new UiButton(actionsX, searchY, openW, btnH, Component.literal("Open folder"), ModPaths::openCustomIconsInExplorer);
		addRenderableWidget(openFolder);
		UiButton refresh = new UiButton(actionsX + openW + actionGap, searchY, refreshW, btnH, Component.literal("Refresh"), () -> {
			CustomIcons.invalidateAll();
			rebuildList();
			applyFilter(searchBox != null ? searchBox.getValue() : "");
		});
		addRenderableWidget(refresh);
		UiButton zoomButton = new UiButton(actionsX + openW + refreshW + actionGap * 2, searchY, zoomW, btnH, Component.literal(zoomLabel()), () -> zoomMenuOpen = !zoomMenuOpen);
		zoomButtonRect[0] = zoomButton.getX();
		zoomButtonRect[1] = zoomButton.getY();
		zoomButtonRect[2] = zoomButton.getWidth();
		zoomButtonRect[3] = zoomButton.getHeight();
		addRenderableWidget(zoomButton);

		gridX = panelX + pad;
		gridY = searchY + btnH + searchGap;
		gridW = panelW - pad * 2;
		int gridBottom = panelY + panelH - pad - btnH - searchGap;
		gridH = Math.max(0, gridBottom - gridY);

		recomputeGrid();

		int backW = 60;
		UiButton done = new UiButton(panelX + panelW - pad - backW, panelY + panelH - pad - btnH, backW, btnH, Component.literal("Back"), this::closeScreen);
		addRenderableWidget(done);

		rebuildList();
		applyFilter(searchBox.getValue());
	}

	private void rebuildList() {
		all.clear();
		all.addAll(CustomIcons.listAvailable());
	}

	private void syncPinnedCache() {
		pinnedSet.clear();
		var cfg = WaypointsClient.getConfig();
		if (cfg == null || cfg.pinnedCustomIcons == null) {
			return;
		}
		for (String name : cfg.pinnedCustomIcons) {
			if (name == null) continue;
			String trimmed = name.trim();
			if (!trimmed.isEmpty()) {
				pinnedSet.add(trimmed);
			}
		}
	}

	private void recomputeGrid() {
		cell = Math.max(8, Math.round(CELL * zoom));
		cols = Math.max(1, gridW / cell);
		visibleRows = Math.max(1, gridH / cell);
		scrollRow = UiListViewport.clampScrollRow(scrollRow, rowsTotal(), visibleRows);
	}

	private void setZoom(float v) {
		zoom = Mth.clamp(v, ZOOM_MIN, ZOOM_MAX);
		recomputeGrid();
	}

	private String zoomLabel() {
		return Math.round(zoom * 100.0F) + "%";
	}

	private void applyFilter(String query) {
		syncPinnedCache();
		String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
		pinnedFiltered.clear();
		otherFiltered.clear();
		cells.clear();
		keyboardCell = -1;
		separatorStartCell = -1;
		separatorEndCell = -1;
		var cfg = WaypointsClient.getConfig();
		if (cfg != null && cfg.pinnedCustomIcons != null) {
			for (String raw : cfg.pinnedCustomIcons) {
				if (raw == null) continue;
				String name = raw.trim();
				if (name.isEmpty() || !all.contains(name)) continue;
				if (!IconSearchQuery.matches(name.toLowerCase(Locale.ROOT), q)) continue;
				pinnedFiltered.add(name);
			}
		}
		for (String name : all) {
			if (pinnedSet.contains(name)) continue;
			if (IconSearchQuery.matches(name.toLowerCase(Locale.ROOT), q)) {
				otherFiltered.add(name);
			}
		}

		int pinnedRows = pinnedFiltered.isEmpty() ? 0 : (pinnedFiltered.size() + cols - 1) / cols;
		boolean hasSeparatorRow = pinnedRows > 0 && !otherFiltered.isEmpty();
		int totalRows = pinnedRows + (hasSeparatorRow ? 1 : 0) + ((otherFiltered.size() + cols - 1) / cols);
		int totalCells = Math.max(0, totalRows * cols);
		for (int i = 0; i < totalCells; i++) {
			cells.add(null);
		}
		int write = 0;
		for (String name : pinnedFiltered) {
			if (write >= cells.size()) break;
			cells.set(write++, name);
		}
		if (hasSeparatorRow) {
			separatorStartCell = pinnedRows * cols;
			separatorEndCell = separatorStartCell + cols;
			write = separatorEndCell;
		}
		for (String name : otherFiltered) {
			if (write >= cells.size()) break;
			cells.set(write++, name);
		}
		scrollRow = UiListViewport.clampScrollRow(scrollRow, rowsTotal(), visibleRows);
	}

	@Override
	public boolean mouseScrolled(
		double mouseX,
		double mouseY,
		//? if >=1.20.2
		double deltaX,
		double deltaY
	) {
		//? if <1.20.2
		//double deltaX = 0.0;
		double mx = mouseX / screenScale;
		double my = mouseY / screenScale;
		if (contextMenuOpen) {
			closeContextMenu();
			return true;
		}
		if (zoomMenuOpen) {
			zoomMenuOpen = false;
			return true;
		}
		if (isOverZoomButton(mx, my)) {
			float factor = deltaY > 0 ? 1.1F : (deltaY < 0 ? 1.0F / 1.1F : 1.0F);
			setZoom(zoom * factor);
			this.init();
			return true;
		}
		if (isMouseOverGrid(mx, my)) {
			if (UiInputUtil.isCtrlDown()) {
				float factor = deltaY > 0 ? 1.1F : (deltaY < 0 ? 1.0F / 1.1F : 1.0F);
				setZoom(zoom * factor);
				this.init();
				return true;
			}
			scrollRow = UiListViewport.scrollRowByWheel(scrollRow, deltaY, rowsTotal(), visibleRows);
			return true;
		}
		//? if >=1.20.2 {
		return super.mouseScrolled(mx, my, deltaX, deltaY);
		//?} else {
		/*return super.mouseScrolled(mx, my, deltaY);
		*///?}
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event != null && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
			if (contextMenuOpen) {
				closeContextMenu();
				return true;
			}
			if (zoomMenuOpen) {
				zoomMenuOpen = false;
				return true;
			}
		}
		if (event != null && !contextMenuOpen && !zoomMenuOpen) {
			if (keyboardCell >= 0 && getFocused() == null && UiKeyActivation.isActivation(event)) {
				select(cells.get(keyboardCell));
				return true;
			}
			int step = IconGridLayout.arrowStep(event.key(), cols);
			boolean fromSearch = searchBox != null && searchBox.isFocused()
				&& event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
			if (step != 0 && cols > 0 && (getFocused() == null || fromSearch)) {
				keyboardCell = IconGridLayout.moveFocus(cells, keyboardCell, step);
				if (keyboardCell >= 0) {
					setFocused(null);
					scrollRow = IconGridLayout.revealRow(keyboardCell / cols, scrollRow, visibleRows, rowsTotal());
					return true;
				}
			}
		}
		if (event != null && (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)
			&& searchBox != null && searchBox.isFocused() && !searchBox.getValue().isBlank()) {
			for (var entry : cells) if (entry != null) { select(entry); return true; }
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) {
			return false;
		}
		keyboardCell = -1;
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (contextMenuOpen) {
			if (handleContextMenuClick(e.x(), e.y(), e.button())) {
				return true;
			}
			if (e.button() == 0) {
				closeContextMenu();
				return true;
			}
		}
		if (zoomMenuOpen && e.button() == 0) {
			int idx = zoomMenuIndexAt(e.x(), e.y());
			if (idx >= 0) {
				setZoom(ZOOM_PRESETS[idx]);
				zoomMenuOpen = false;
				this.init();
				return true;
			}
			zoomMenuOpen = false;
			// fall through so a click can still hit the badge or grid below
		}
		if (e.button() == 0 && isOverZoomButton(e.x(), e.y())) {
			if (doubleClick) {
				setZoom(1.0F);
				zoomMenuOpen = false;
				this.init();
			} else {
				zoomMenuOpen = !zoomMenuOpen;
			}
			return true;
		}
		if (e.button() == 0 && handleScrollbarClick(e.x(), e.y())) {
			return true;
		}
		if (isMouseOverGrid(e.x(), e.y())) {
			int idx = indexAt(e.x(), e.y());
			if (idx >= 0 && idx < cells.size()) {
				String name = cells.get(idx);
				if (name == null) return true;
				if (e.button() == 0) {
					select(name);
					return true;
				}
				if (e.button() == 1) {
					openContextMenu(name, (int)e.x(), (int)e.y());
					return true;
				}
				return true;
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event == null) {
			return false;
		}
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (e.button() == 0 && draggingScrollbar) {
			scrollbarDragTo(e.y());
			return true;
		}
		return super.mouseDragged(e, dragX / screenScale, dragY / screenScale);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event == null) {
			return false;
		}
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (e.button() == 0 && draggingScrollbar) {
			draggingScrollbar = false;
			return true;
		}
		return super.mouseReleased(e);
	}

	private boolean isOverZoomButton(double mx, double my) {
		return zoomButtonRect[2] > 0
			&& mx >= zoomButtonRect[0] && mx <= zoomButtonRect[0] + zoomButtonRect[2]
			&& my >= zoomButtonRect[1] && my <= zoomButtonRect[1] + zoomButtonRect[3];
	}

	private int zoomMenuIndexAt(double mx, double my) {
		return IconGridLayout.menuIndexAt(mx, my, zoomMenuOpen, zoomButtonRect, zoomMenuWidth(), 14, ZOOM_PRESETS.length);
	}

	private int zoomMenuWidth() {
		return 64;
	}

	private void openContextMenu(String name, int mouseX, int mouseY) {
		if (name == null || name.isBlank()) return;
		contextMenuOpen = true;
		contextX = mouseX;
		contextY = mouseY;
		contextEntry = name;
	}

	private void closeContextMenu() {
		contextMenuOpen = false;
		contextEntry = null;
	}

	private boolean handleContextMenuClick(double mouseX, double mouseY, int button) {
		if (!contextMenuOpen || contextEntry == null) return false;
		int w = contextMenuWidth();
		int h = contextMenuHeight();
		int x0 = contextMenuLeft(w);
		int y0 = contextMenuTop(h);
		if (mouseX < x0 || mouseX > x0 + w || mouseY < y0 || mouseY > y0 + h) {
			if (button == 1) {
				contextX = (int)mouseX;
				contextY = (int)mouseY;
				return true;
			}
			return false;
		}
		if (button != 0) return true;
		togglePinned(contextEntry);
		applyFilter(searchBox != null ? searchBox.getValue() : "");
		closeContextMenu();
		return true;
	}

	private boolean isMouseOverContextMenu(double mouseX, double mouseY) {
		if (!contextMenuOpen || contextEntry == null) return false;
		int w = contextMenuWidth();
		int h = contextMenuHeight();
		int x0 = contextMenuLeft(w);
		int y0 = contextMenuTop(h);
		return mouseX >= x0 && mouseX <= x0 + w && mouseY >= y0 && mouseY <= y0 + h;
	}

	private int contextMenuWidth() {
		String label = pinnedSet.contains(contextEntry) ? "Unfavorite" : "Favorite";
		return Math.max(82, this.font.width(label) + 14);
	}

	private int contextMenuHeight() {
		return Math.max(16, Math.round((cell > 0 ? cell : CELL) * 0.5f));
	}

	private int contextMenuLeft(int w) {
		return IconGridLayout.clampPopupX(contextX, w, panelX, panelW);
	}

	private int contextMenuTop(int h) {
		return IconGridLayout.clampPopupY(contextY, h, panelY, panelH, HEADER_H);
	}

	private void togglePinned(String name) {
		if (name == null || name.isBlank()) return;
		var cfg = WaypointsClient.getConfig();
		if (cfg == null) return;
		if (cfg.pinnedCustomIcons == null) {
			cfg.pinnedCustomIcons = new ArrayList<>();
		}
		PinnedItems.toggle(cfg.pinnedCustomIcons, name, 96);
		WaypointsClient.saveConfig();
		syncPinnedCache();
	}

	private void select(String filename) {
		if (onSelect != null) {
			onSelect.accept(filename != null ? filename : "");
		}
		closeScreen();
	}

	private boolean isMouseOverGrid(double mouseX, double mouseY) {
		return IconGridLayout.contains(mouseX, mouseY, gridX, gridY, gridW, gridH);
	}

	private boolean handleScrollbarClick(double mouseX, double mouseY) {
		int rows = rowsTotal();
		if (rows <= visibleRows) {
			return false;
		}
		int trackX = gridX + gridW + 3;
		if (!UiListViewport.scrollbarTrackContains(mouseX, mouseY, trackX, gridY, gridH, 5)) {
			return false;
		}
		UiListViewport.ScrollbarThumb thumb = UiListViewport.scrollbarThumb(gridY, gridH, visibleRows, rows, scrollRow, 18);
		if (thumb == null) {
			return false;
		}
		if (mouseY >= thumb.y() && mouseY <= thumb.y() + thumb.height()) {
			scrollbarGrabOffset = mouseY - thumb.y();
		} else {
			scrollbarGrabOffset = thumb.height() / 2.0;
			scrollbarDragTo(mouseY);
		}
		draggingScrollbar = true;
		return true;
	}

	private void scrollbarDragTo(double mouseY) {
		scrollRow = UiListViewport.scrollRowForScrollbarClick(mouseY, scrollbarGrabOffset, gridY, gridH, visibleRows, rowsTotal(), 18);
	}

	private int rowsTotal() {
		return IconGridLayout.rowCount(cells.size(), cols);
	}

	private int indexAt(double mouseX, double mouseY) {
		return IconGridLayout.indexAt(mouseX, mouseY, gridX, gridY, cell, cols, gridH, scrollRow);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		int mx = IconGridRenderer.scaledMouse(mouseX, screenScale);
		int my = IconGridRenderer.scaledMouse(mouseY, screenScale);
		IconGridRenderer.renderFrame(guiGraphics, this.font, this.title, this.width, this.height, screenScale, panelX, panelY, panelW, panelH);

		super.render(guiGraphics, mx, my, delta);

		boolean overContext = isMouseOverContextMenu(mx, my);
		int hoverIdx = (!overContext && isMouseOverGrid(mx, my)) ? indexAt(mx, my) : -1;
		IconGridRenderer.render(
			guiGraphics,
			this.font,
			cells,
			new IconGridRenderer.Grid(gridX, gridY, gridW, gridH, cell, cols, visibleRows, scrollRow, gridX, gridY, gridX + gridW, gridY + gridH),
			keyboardCell >= 0 && getFocused() == null ? keyboardCell : hoverIdx,
			separatorStartCell,
			separatorEndCell,
			"All Images",
			new IconGridRenderer.CellState<>() {
				@Override
				public boolean pinned(String name) {
					return pinnedSet.contains(name);
				}

				@Override
				public boolean selected(String name) {
					return currentSelected != null && currentSelected.equals(name);
				}
			},
			(g, name, x, y, cellSize) -> drawTile(g, name, x + TILE_INSET, y + TILE_INSET, cellSize - TILE_INSET * 2)
		);

		// Empty state
		if (cells.isEmpty()) {
			String add = "Drag image files here, or click \"Open folder\".";
			//? if ornithe
			//add = "Click \"Open folder\" to add images, then \"Refresh\".";
			String msg = all.isEmpty() ? add : "No matches.";
			guiGraphics.drawCenteredString(this.font, Component.literal(msg), gridX + gridW / 2, gridY + Math.max(8, gridH / 2 - 4), 0xFFAAB0B6);
		}

		// Scrollbar
		IconGridLayout.renderScrollbar(guiGraphics, rowsTotal(), visibleRows, scrollRow, gridX, gridY, gridW, gridH);


		if (contextMenuOpen && contextEntry != null) {
			renderContextMenu(guiGraphics, mx, my);
		}
		if (zoomMenuOpen) {
			renderZoomMenu(guiGraphics, mx, my);
		}

		com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
		// Hover tooltip
		if (!overContext && hoverIdx >= 0 && hoverIdx < cells.size()) {
			String name = cells.get(hoverIdx);
			if (name != null) {
				String hint = pinnedSet.contains(name) ? " (Favorited)" : "";
				com.wwaypoints.client.compat.GuiCompat.tooltip(guiGraphics, Component.literal(name + hint), mouseX, mouseY);
			}
		}

	}

	private void renderZoomMenu(GuiGraphics g, int mx, int my) {
		int badgeX = zoomButtonRect[0];
		int badgeY = zoomButtonRect[1];
		int badgeW = zoomButtonRect[2];
		int badgeH = zoomButtonRect[3];

		if (zoomMenuOpen) {
			int rowH = 14;
			int w = zoomMenuWidth();
			int x0 = badgeX + badgeW - w;
			int y0 = badgeY + badgeH + 2;
			int h = rowH * ZOOM_PRESETS.length;
			g.fill(x0, y0, x0 + w, y0 + h, 0xE8101010);
			com.wwaypoints.client.compat.GuiCompat.renderOutline(g, x0, y0, w, h, 0xFF4C9AFF);
			for (int i = 0; i < ZOOM_PRESETS.length; i++) {
				int rowY = y0 + i * rowH;
				boolean rowHover = mx >= x0 && mx <= x0 + w && my >= rowY && my < rowY + rowH;
				if (rowHover) {
					g.fill(x0 + 1, rowY, x0 + w - 1, rowY + rowH, 0x404C9AFF);
				}
				boolean current = Math.abs(zoom - ZOOM_PRESETS[i]) < 0.005F;
				String pct = (current ? "• " : "  ") + Math.round(ZOOM_PRESETS[i] * 100.0F) + "%";
				g.drawString(this.font, Component.literal(pct), x0 + 6, rowY + 3, 0xFFE6E6E6, false);
			}
		}
	}

	private void renderContextMenu(GuiGraphics g, int mouseX, int mouseY) {
		int w = contextMenuWidth();
		int h = contextMenuHeight();
		int x0 = contextMenuLeft(w);
		int y0 = contextMenuTop(h);
		String label = pinnedSet.contains(contextEntry) ? "Unfavorite" : "Favorite";
		boolean hovered = isMouseOverContextMenu(mouseX, mouseY);
		int bg = hovered ? 0xFF1A2633 : 0xE0101010;
		g.fill(x0, y0, x0 + w, y0 + h, bg);
		g.fill(x0, y0, x0 + w, y0 + 1, 0xFF4C9AFF);
		g.fill(x0, y0 + h - 1, x0 + w, y0 + h, 0xFF4C9AFF);
		if (hovered) {
			com.wwaypoints.client.compat.GuiCompat.renderOutline(g, x0, y0, w, h, 0xFF4C9AFF);
		}
		g.drawString(this.font, Component.literal(label), x0 + 7, y0 + Math.max(2, (h - 8) / 2), 0xFFE6E6E6, false);
	}

	private void drawTile(GuiGraphics g, String filename, int x, int y, int size) {
		Identifier tex = CustomIcons.resolve(filename);
		if (tex == null) {
			g.fill(x, y, x + size, y + size, 0x40FF4040);
			g.drawCenteredString(this.font, Component.literal("?"), x + size / 2, y + (size - 9) / 2, 0xFFFF8080);
			return;
		}
		int[] dims = CustomIcons.pixelSize(filename);
		int texW = dims != null ? dims[0] : size;
		int texH = dims != null ? dims[1] : size;
		float fit = Math.min(size / (float) Math.max(1, texW), size / (float) Math.max(1, texH));
		int drawW = Math.max(1, Math.round(texW * fit));
		int drawH = Math.max(1, Math.round(texH * fit));
		int drawX = x + (size - drawW) / 2;
		int drawY = y + (size - drawH) / 2;
		com.wwaypoints.client.compat.GuiCompat.blit(g, tex, drawX, drawY, 0.0F, 0.0F, drawW, drawH, texW, texH, texW, texH);
	}

	@Override
	public void onFilesDrop(List<Path> paths) {
		if (paths == null || paths.isEmpty()) {
			return;
		}
		Path destDir = ModPaths.ensureCustomIconsDir();
		String lastImported = null;
		for (Path src : paths) {
			try {
				String name = CustomIconFiles.importImage(src, destDir);
				if (name == null) continue;
				CustomIcons.invalidate(name);
				lastImported = name;
			} catch (IOException e) {
				LOGGER.warn("Failed to import dropped image {} into {}", src, destDir, e);
			}
		}
		if (lastImported != null) {
			currentSelected = lastImported;
			rebuildList();
			applyFilter(searchBox != null ? searchBox.getValue() : "");
			int index = cells.indexOf(lastImported);
			if (index >= 0) scrollRow = IconGridLayout.revealRow(index / cols, scrollRow, visibleRows, rowsTotal());
		}
	}

	@Override
	public void onClose() {
		closeScreen();
	}

	private void closeScreen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			ScreenPopupHost.closeTo(parent);
		}
	}
}
