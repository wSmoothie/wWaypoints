package com.wwaypoints.importers.xaero;

import com.wwaypoints.client.WwConfig;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.client.screen.CompatScreen;
import com.wwaypoints.client.screen.GlassyButton;
import com.wwaypoints.client.screen.GlassyDropdown;
import com.wwaypoints.client.screen.GlassyTheme;
import com.wwaypoints.client.screen.GlassyToggle;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class XaeroImportScreen extends CompatScreen {
	private static final int HEADER_H = 24;
	private static final int PAD = 12;
	private static final int ROW_H = 20;
	private static final int GAP = 6;

	private static final int LIST_HEADER_H = 22;
	private static final int LIST_ROW_H = 18;
	private static final int LIST_CONTENT_PAD_X = 8;
	private static final int LIST_CONTENT_PAD_Y = 6;

	private final Screen parent;
	private float screenScale = 1.0f;

	private XaeroWaypointImporter.ScanResult scan;
	private boolean scanning;
	private String status;

	private enum ImportSource {
		CURRENT_WORLD,
		OTHER_WORLDS
	}

	private ImportSource importSource = ImportSource.CURRENT_WORLD;
	private XaeroWaypointImporter.DuplicateMode duplicateMode = XaeroWaypointImporter.DuplicateMode.SKIP;
	private boolean createImportedFolder = true;
	private String importedFolderName = "Xaero Import";

	private List<XaeroWaypointImporter.Profile> profiles = List.of();
	private int selectedProfileIndex = -1;
	private int listScroll;

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private int listX;
	private int listY;
	private int listW;
	private int listH;

	private int groupRowX;
	private int groupRowY;
	private int groupRowW;

	private GlassyButton importButton;

	public XaeroImportScreen(Screen parent) {
		super(Component.literal("Import Xaero Minimap Waypoints"));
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

		int margin = 16;
		int desiredH = HEADER_H
			+ PAD
			+ (ROW_H * 3) + (GAP * 2)
			+ 110
			+ GAP + 14
			+ GAP + ROW_H
			+ PAD;
		panelW = Math.min(560, Math.max(420, this.width - margin * 2));
		panelH = Math.min(Math.max(1, this.height - margin * 2), Math.max(320, desiredH));
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int pad = PAD;
		int rowH = ROW_H;
		int gap = GAP;

		int x = panelX + pad;
		int y = panelY + HEADER_H + 8;
		int w = panelW - pad * 2;

		GlassyDropdown<ImportSource> sourceDd = new GlassyDropdown<>(x, y, w, rowH,
			List.of(ImportSource.CURRENT_WORLD, ImportSource.OTHER_WORLDS),
			importSource,
			v -> v == ImportSource.OTHER_WORLDS ? "Import from other worlds" : "Import from current world",
			v -> {
				importSource = v != null ? v : ImportSource.CURRENT_WORLD;
				normalizeSelection();
				init();
			}
		);
		addRenderableWidget(sourceDd);
		y += rowH + gap;

		GlassyDropdown<XaeroWaypointImporter.DuplicateMode> dupDd = new GlassyDropdown<>(x, y, w, rowH,
			List.of(XaeroWaypointImporter.DuplicateMode.SKIP, XaeroWaypointImporter.DuplicateMode.OVERWRITE_EXISTING),
			duplicateMode,
			v -> v == XaeroWaypointImporter.DuplicateMode.OVERWRITE_EXISTING ? "Duplicates: Overwrite existing" : "Duplicates: Skip duplicates",
			v -> duplicateMode = v != null ? v : XaeroWaypointImporter.DuplicateMode.SKIP
		);
		addRenderableWidget(dupDd);
		y += rowH + gap;

		groupRowX = x;
		groupRowY = y;
		groupRowW = w;

		int labelW = 96;
		int toggleW = 44;
		int toggleH = 14;
		int fieldGap = 6;
		int fieldX = x + labelW + fieldGap;
		int fieldW = Math.max(80, w - labelW - fieldGap - toggleW - fieldGap);
		int toggleX = fieldX + fieldW + fieldGap;

		EditBox groupName = new EditBox(this.font, fieldX, y, fieldW, rowH, Component.literal("Folder name"));
		groupName.setValue(importedFolderName != null ? importedFolderName : "Xaero Import");
		groupName.setHint(Component.literal("Folder name"));
		groupName.setResponder(v -> importedFolderName = v != null ? v.trim() : "");
		groupName.visible = true;
		groupName.active = createImportedFolder;
		addRenderableWidget(groupName);

		GlassyToggle groupToggle = new GlassyToggle(toggleX, y + (rowH - toggleH) / 2, toggleW, toggleH,
			() -> createImportedFolder,
			v -> {
				createImportedFolder = v != null && v;
				groupName.active = createImportedFolder;
			}
		);
		addRenderableWidget(groupToggle);
		y += rowH + gap;

		listX = x;
		listY = y;
		listW = w;
		int btnH = rowH;
		int buttonsY = panelY + panelH - pad - btnH;
		int statusH = 14;
		int statusY = buttonsY - gap - statusH;
		int listBottom = statusY - gap;
		listH = Math.max(90, listBottom - listY);

		int doneW = 90;
		int rescanW = 100;
		int importW = 160;
		int buttonsGap = 8;

		GlassyButton doneBtn = new GlassyButton(panelX + pad, buttonsY, doneW, btnH, Component.literal("Done"), this::closeScreen);
		addRenderableWidget(doneBtn);

		GlassyButton rescanBtn = new GlassyButton(panelX + pad + doneW + buttonsGap, buttonsY, rescanW, btnH, Component.literal(scanning ? "Scanning..." : "Rescan"), this::startScan);
		rescanBtn.active = !scanning;
		addRenderableWidget(rescanBtn);

		importButton = new GlassyButton(panelX + panelW - pad - importW, buttonsY, importW, btnH, Component.literal("Import"), this::startImport, true, GlassyButton.Style.PRIMARY);
		importButton.active = false;
		addRenderableWidget(importButton);

		if (scan == null && !scanning) {
			startScan();
		} else {
			rebuildProfiles();
			normalizeSelection();
		}
	}

	private void startScan() {
		if (scanning) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		Path mcDir = mc.gameDirectory.toPath();
		scanning = true;
		status = "Scanning Xaero minimap folders...";
		scan = null;
		profiles = List.of();
		selectedProfileIndex = -1;
		importButton.active = false;
		CompletableFuture<XaeroWaypointImporter.ScanResult> fut = XaeroWaypointImporter.scanAsync(mcDir);
		fut.whenComplete((result, err) -> Minecraft.getInstance().execute(() -> {
			scanning = false;
			if (err != null || result == null) {
				status = "Scan failed";
				scan = null;
			} else {
				scan = result;
				status = "Found " + result.profiles().size() + " Xaero world folder(s)";
				rebuildProfiles();
				normalizeSelection();
			}
			init();
		}));
	}

	private void rebuildProfiles() {
		if (scan == null || scan.profiles() == null) {
			profiles = List.of();
			return;
		}
		profiles = scan.profiles();
		if (selectedProfileIndex >= profiles.size()) {
			selectedProfileIndex = profiles.isEmpty() ? -1 : 0;
		}
	}

	private void normalizeSelection() {
		if (scan == null || profiles == null || profiles.isEmpty()) {
			if (importButton != null) importButton.active = false;
			return;
		}
		if (importSource == ImportSource.CURRENT_WORLD) {
			if (importButton != null) importButton.active = XaeroWaypointImporter.resolveCurrentSessionProfile(scan) != null;
			return;
		}
		if (selectedProfileIndex < 0 || selectedProfileIndex >= profiles.size()) {
			selectedProfileIndex = 0;
		}
		if (importButton != null) importButton.active = selectedProfileIndex >= 0 && selectedProfileIndex < profiles.size();
	}

	private void startImport() {
		if (scan == null || scanning) return;
		wWaypointsClient.saveWaypoints();

		XaeroWaypointImporter.Profile sourceProfile;
		if (importSource == ImportSource.CURRENT_WORLD) {
			sourceProfile = XaeroWaypointImporter.resolveCurrentSessionProfile(scan);
			if (sourceProfile == null) {
				status = "Could not find Xaero folder for current world/server.";
				return;
			}
		} else {
			if (selectedProfileIndex < 0 || selectedProfileIndex >= profiles.size()) {
				status = "Select a world folder first.";
				return;
			}
			sourceProfile = profiles.get(selectedProfileIndex);
		}

		status = "Importing...";
		scanning = true;
		importButton.active = false;
		CompletableFuture.runAsync(() -> {
			XaeroWaypointImporter.ImportResult res = XaeroWaypointImporter.importIntoCurrentWorld(
				scan,
				sourceProfile,
				duplicateMode,
				createImportedFolder,
				importedFolderName
			);
			Minecraft.getInstance().execute(() -> {
				scanning = false;
				normalizeSelection();
				status = "Imported: " + res.imported()
					+ " | Skipped: " + res.skippedDuplicates()
					+ " | Overwritten: " + res.overwritten()
					+ " | Failed lines: " + res.failedLines();
				wWaypointsClient.toast("Xaero import complete: " + res.imported() + " imported");
			});
		});
	}

	private int sc(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		int mx = (int) Math.round(mouseX / screenScale);
		int my = (int) Math.round(mouseY / screenScale);

		WwConfig cfg = wWaypointsClient.getConfig();

		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);

		int darkness = cfg != null ? Math.max(0, Math.min(100, cfg.menuBackgroundDarknessPercent)) : 60;
		int alpha = (int) Math.round((darkness / 100.0) * 255.0);
		guiGraphics.fill(0, 0, this.width, this.height, (alpha << 24));

		int x0 = panelX - 6;
		int x1 = panelX + panelW + 6;
		int y0 = panelY - 6;
		int y1 = panelY + panelH;
		guiGraphics.fill(x0, y0, x1, y1, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(x0, y0, x1 - x0, y1 - y0, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(x0, y0, x1, panelY + HEADER_H, GlassyTheme.PANEL_HEADER_BG);
		guiGraphics.drawCenteredString(this.font, this.title, panelX + panelW / 2, panelY + 2, GlassyTheme.TEXT);

		if (groupRowW > 0) {
			guiGraphics.fill(groupRowX, groupRowY, groupRowX + groupRowW, groupRowY + ROW_H, 0x14000000);
			guiGraphics.hLine(groupRowX, groupRowX + groupRowW, groupRowY, 0x22000000);
			guiGraphics.hLine(groupRowX, groupRowX + groupRowW, groupRowY + ROW_H, 0x22000000);
			guiGraphics.drawString(this.font, Component.literal("Folder"), groupRowX + 2, groupRowY + 6, GlassyTheme.TEXT, false);
		}

		guiGraphics.fill(listX, listY, listX + listW, listY + listH, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(listX, listY, listW, listH, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(listX, listY, listX + listW, listY + LIST_HEADER_H, GlassyTheme.PANEL_HEADER_BG);
		guiGraphics.hLine(listX, listX + listW, listY + LIST_HEADER_H, GlassyTheme.ACCENT_DIM);
		String listTitle = importSource == ImportSource.OTHER_WORLDS ? "Select a Xaero world folder" : "Current world folder";
		guiGraphics.drawString(this.font, Component.literal(listTitle), listX + LIST_CONTENT_PAD_X, listY + 6, GlassyTheme.TEXT_MUTED, false);

		if (importSource == ImportSource.OTHER_WORLDS) {
			renderProfiles(guiGraphics, mx, my);
		} else {
			renderCurrentWorldInfo(guiGraphics);
		}

		if (status != null && !status.isBlank()) {
			guiGraphics.drawString(this.font, Component.literal(status), panelX + PAD + 2, panelY + panelH - PAD - ROW_H - GAP - 14, GlassyTheme.TEXT_SUBTLE, false);
		}

		super.render(guiGraphics, mx, my, delta);
		GlassyDropdown.renderGlobalMenu(guiGraphics, mx, my);
		guiGraphics.pose().popMatrix();
	}

	private void renderCurrentWorldInfo(GuiGraphics g) {
		int x = listX + LIST_CONTENT_PAD_X;
		int y = listY + LIST_HEADER_H + LIST_CONTENT_PAD_Y;
		if (scan == null) {
			g.drawString(this.font, Component.literal("Scan not ready."), x, y, GlassyTheme.TEXT_SUBTLE, false);
			return;
		}
		XaeroWaypointImporter.Profile p = XaeroWaypointImporter.resolveCurrentSessionProfile(scan);
		if (p == null) {
			g.drawString(this.font, Component.literal("No matching Xaero folder found for this session."), x, y, 0xFFDD6B6B, false);
			return;
		}
		g.drawString(this.font, Component.literal("Source: " + p.displayName()), x, y, GlassyTheme.TEXT_SUBTLE, false);
		y += 14;
		XaeroWaypointImporter.ProfileScan ps = scan.scansByProfile().get(p);
		if (ps != null) {
			int o = ps.byDimension().get(com.wwaypoints.client.WaypointStorage.DimensionKey.OVERWORLD).size();
			int n = ps.byDimension().get(com.wwaypoints.client.WaypointStorage.DimensionKey.NETHER).size();
			int en = ps.byDimension().get(com.wwaypoints.client.WaypointStorage.DimensionKey.END).size();
			g.drawString(
				this.font,
				Component.literal(String.format(Locale.ROOT, "Waypoints: %d (Overworld %d, Nether %d, End %d)", ps.total(), o, n, en)),
				x,
				y,
				GlassyTheme.TEXT_SUBTLE,
				false
			);
		}
	}

	private void renderProfiles(GuiGraphics g, int mouseX, int mouseY) {
		int totalH = profiles.size() * LIST_ROW_H;
		int maxScroll = Math.max(0, totalH - (listH - (LIST_HEADER_H + LIST_CONTENT_PAD_Y)));
		listScroll = Mth.clamp(listScroll, 0, maxScroll);

		g.enableScissor(sc(listX), sc(listY + LIST_HEADER_H), sc(listX + listW), sc(listY + listH));

		int y = listY + LIST_HEADER_H + LIST_CONTENT_PAD_Y - listScroll;
		for (int i = 0; i < profiles.size(); i++) {
			XaeroWaypointImporter.Profile p = profiles.get(i);
			int y0 = y + i * LIST_ROW_H;
			if (y0 + LIST_ROW_H < listY + LIST_HEADER_H || y0 > listY + listH) continue;
			boolean hovered = mouseX >= listX && mouseX <= listX + listW && mouseY >= y0 && mouseY <= y0 + LIST_ROW_H;
			boolean selected = i == selectedProfileIndex;
			if (hovered) {
				g.fill(listX, y0, listX + listW, y0 + LIST_ROW_H, GlassyTheme.ROW_HOVER_BG);
			}
			if (selected) {
				g.fill(listX, y0, listX + listW, y0 + LIST_ROW_H, 0x28335468);
			}

			String label = p != null ? p.displayName() : "";
			g.drawString(this.font, Component.literal(label), listX + LIST_CONTENT_PAD_X, y0 + 5, GlassyTheme.TEXT, false);

			if (scan != null) {
				XaeroWaypointImporter.ProfileScan ps = scan.scansByProfile().get(p);
				if (ps != null) {
					int o = ps.byDimension().get(com.wwaypoints.client.WaypointStorage.DimensionKey.OVERWORLD).size();
					int n = ps.byDimension().get(com.wwaypoints.client.WaypointStorage.DimensionKey.NETHER).size();
					int en = ps.byDimension().get(com.wwaypoints.client.WaypointStorage.DimensionKey.END).size();
					String counts = String.format(Locale.ROOT, "%d wp  Overworld %d, Nether %d, End %d", ps.total(), o, n, en);
					int ww = this.font.width(counts);
					g.drawString(this.font, Component.literal(counts), listX + listW - LIST_CONTENT_PAD_X - ww, y0 + 5, GlassyTheme.TEXT_SUBTLE, false);
				}
			}
		}

		g.disableScissor();
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());

		if (GlassyDropdown.handleGlobalClick(e)) {
			return true;
		}

		double mx = e.x();
		double my = e.y();
		if (importSource == ImportSource.OTHER_WORLDS && mx >= listX && mx <= listX + listW && my >= listY + LIST_HEADER_H && my <= listY + listH) {
			int idx = (int) ((my - (listY + LIST_HEADER_H + LIST_CONTENT_PAD_Y) + listScroll) / LIST_ROW_H);
			if (idx >= 0 && idx < profiles.size()) {
				selectedProfileIndex = idx;
				normalizeSelection();
				return true;
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		if (GlassyDropdown.handleGlobalScroll(mouseX / screenScale, mouseY / screenScale, deltaY)) {
			return true;
		}
		double mx = mouseX / screenScale;
		double my = mouseY / screenScale;
		if (importSource == ImportSource.OTHER_WORLDS && mx >= listX && mx <= listX + listW && my >= listY + LIST_HEADER_H && my <= listY + listH) {
			listScroll = (int) Mth.clamp(listScroll - deltaY * 12.0, 0.0, 1e9);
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
	public void onClose() {
		closeScreen();
	}

	private void closeScreen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			mc.setScreen(parent);
		}
	}
}
