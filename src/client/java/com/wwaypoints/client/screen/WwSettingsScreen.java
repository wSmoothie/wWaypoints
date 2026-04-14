package com.wwaypoints.client.screen;

import com.wwaypoints.client.ColorUtil;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointIcons;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.render.WaypointOverlayLabelRenderer;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.ConfirmScreen;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.EventQueue;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.awt.FileDialog;
import java.awt.Frame;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

public class WwSettingsScreen extends CompatScreen {
	private static final int ACCENT = GlassyTheme.ACCENT;
	private static final int ACCENT_DIM = GlassyTheme.ACCENT_DIM;
	private static final int TEXT_MUTED = GlassyTheme.TEXT_MUTED;
	private static final int TEXT_SUBTLE = GlassyTheme.TEXT_SUBTLE;
	private static final long TOGGLE_REFRESH_DELAY_MS = 140L;

	private enum Page {
		GENERAL("General"),
		KEYBINDS("Keybinds"),
		WAYPOINTS_LABEL_STYLIST("Label stylist"),
		DEFAULTS("Defaults"),
		DEFAULTS_SINGLE("Single"),
		DEFAULTS_CLUMP("Clumps"),
		DEFAULTS_GROUP("Groups"),
		QUICK_SETTINGS("Quick Settings"),
		TEMPLATES("Templates"),
		HOPLITE("Hoplite"),
		HOPLITE_EXTRAS("Extras"),
		IMPORT("Import / Export");

		final String label;

		Page(String label) {
			this.label = label;
		}
	}

	private record Header(int y, String text, Page targetPage, int color) {}
	private record SidebarEntry(Page page, int indentLevel) {}
	private record SidebarRow(Page page, int x, int y, int w, int h, int indentLevel) {}
	private record RowText(int y, String label, String description, String meta, int boxHeight, int x, int w, int labelColor, int descColor, Runnable action) {}
	private record SearchEntry(Page page, String section, String label, String description, int ordinal) {}
	private record SearchResult(SearchEntry entry, int score) {}
	private record SearchJumpTarget(Page page, String section, String label, int x, int y, int w, int h) {}
	private record RowActionTarget(int x, int y, int w, int h, Runnable action) {}

	private static final class TemplatesContextAction {
		private final String label;
		private final boolean destructive;
		private final Runnable action;

		private TemplatesContextAction(String label, boolean destructive, Runnable action) {
			this.label = label;
			this.destructive = destructive;
			this.action = action;
		}
	}

	private static List<SidebarEntry> sidebarEntries() {
		return List.of(
			new SidebarEntry(Page.GENERAL, 0),
			new SidebarEntry(Page.KEYBINDS, 0),
			new SidebarEntry(Page.WAYPOINTS_LABEL_STYLIST, 0),
			new SidebarEntry(Page.DEFAULTS, 0),
			new SidebarEntry(Page.DEFAULTS_SINGLE, 1),
			new SidebarEntry(Page.DEFAULTS_CLUMP, 1),
			new SidebarEntry(Page.DEFAULTS_GROUP, 1),
			new SidebarEntry(Page.QUICK_SETTINGS, 0),
			new SidebarEntry(Page.TEMPLATES, 0),
			new SidebarEntry(Page.HOPLITE, 0),
			new SidebarEntry(Page.HOPLITE_EXTRAS, 0),
			new SidebarEntry(Page.IMPORT, 0)
		);
	}

	private final Screen parent;
	private Page page = Page.GENERAL;
	private Component statusMessage;
	private long statusMessageUntilMs;
	private static volatile Path lastNativeDialogDir;

	private final Map<AbstractWidget, List<Component>> tooltips = new IdentityHashMap<>();
	private static final Component SLIDER_RIGHT_CLICK_HINT = Component.literal("Right click to set value.");
	private final List<Header> headers = new ArrayList<>();
	private final List<RowText> rowTexts = new ArrayList<>();
	private final List<RowText> stylistRowTexts = new ArrayList<>();
	private final List<AbstractWidget> fixedWidgets = new ArrayList<>();
	private final List<SidebarRow> sidebarRows = new ArrayList<>();
	private final Map<KeyMapping, GlassyButton> keybindButtons = new IdentityHashMap<>();
	private final List<SearchEntry> searchEntries = new ArrayList<>();
	private final List<SearchJumpTarget> searchJumpTargets = new ArrayList<>();
	private final List<RowActionTarget> rowActionTargets = new ArrayList<>();
	private final Set<String> activeSearchResultKeys = new LinkedHashSet<>();
	private List<Component> floatingTooltip;

	private static boolean isShiftDown() {
		Window window = Minecraft.getInstance().getWindow();
		return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT)
			|| InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	private static String sanitizeDefaultNameInput(String raw) {
		if (raw == null) {
			return "";
		}
		String s = raw.trim();
		if (s.equalsIgnoreCase("<default name>") || s.equalsIgnoreCase("<default empty>")) {
			return "";
		}
		return s;
	}

	private int panelLeft;
	private int panelTop;
	private int panelWidth;
	private int panelBottom;
	private int panelRight;
	private int sidebarLeft;
	private int sidebarRight;
	private int sidebarWidth;
	private int contentTop;
	private int contentBottom;
	private float screenScale = 1.0f;

	private int contentScroll;
	private int contentMaxScroll;
	private final Map<AbstractWidget, Integer> contentBaseY = new IdentityHashMap<>();
	private final Map<AbstractWidget, Boolean> contentBaseActive = new IdentityHashMap<>();
	private final Map<AbstractWidget, java.util.function.BooleanSupplier> contentActiveSuppliers = new IdentityHashMap<>();
	private Page lastPage = Page.GENERAL;
	private AbstractWidget fixedResetButton;
	private AbstractWidget fixedDoneButton;
	private long deferredRefreshAtMs;
	private KeyMapping editingKeyMapping;
	private Page editingKeybindPage;
	private EditBox settingsSearchBox;
	private String settingsSearchQuery = "";
	private int savedContentScrollBeforeSearch;
	private List<SearchResult> cachedSearchResults = List.of();
	private boolean searchFilterMode;
	private boolean searchRowTextAllowed;
	private boolean searchIndexingMode;
	private Page searchIndexPage;
	private String searchIndexSection;
	private Page searchBuildPage;
	private boolean searchBuildPageHeaderAdded;
	private String pendingSearchSectionHeader;
	private String currentSectionHeader;
	private Page jumpHighlightPage;
	private String jumpHighlightSection;
	private String jumpHighlightLabel;
	private long jumpHighlightUntilMs;
	private int jumpHighlightBaseX = -1;
	private int jumpHighlightBaseY = -1;
	private int jumpHighlightW;
	private int jumpHighlightH;
	private static long handCursorHandle;
	private static long arrowCursorHandle;

	private enum DefaultsKind {
		SINGLE,
		CLUMP,
		GROUP
	}

	// Templates page state (embedded TemplateEditorScreen-like UI)
	private java.util.List<com.wwaypoints.client.WaypointTemplates.Template> templates = java.util.List.of();
	private int templatesScrollRow;
	private int templatesSelectedIdx = -1;
	private int templatesListX;
	private int templatesListY;
	private int templatesListW;
	private int templatesListH;
	private int templatesVisibleRows;
	private int templatesRowH;
	private boolean templatesContextMenuOpen;
	private int templatesContextMenuX;
	private int templatesContextMenuY;
	private final List<TemplatesContextAction> templatesContextMenuActions = new ArrayList<>();
	private boolean templatesDragActive;
	private boolean templatesDragMoved;
	private int templatesDragStartIdx;
	private int templatesDragLastIdx;
	private double templatesDragStartY;

	// Waypoints > Label stylist page state (embedded preview + left-scroll controls)
	private static final int[] STYLIST_PREVIEW_DISTANCES = new int[] { 10, 50, 200, 1000, 10_000, 100_000 };
	private final Waypoint stylistPreviewWaypoint = new Waypoint("stylist_preview", BlockPos.ZERO, "Sample Waypoint", 0xFFFFFF, "minecraft:grass_block", false, Waypoint.Type.NORMAL);
	private float stylistPreviewHueDeg = 210.0f;
	private float stylistPreviewS = 0.65f;
	private float stylistPreviewV = 0.85f;
	private boolean stylistPreviewColorDirty;
	private long stylistLastPreviewColorChangeAtMs;

	private int stylistLeftX;
	private int stylistLeftY;
	private int stylistLeftW;
	private int stylistLeftH;
	private int stylistRightX;
	private int stylistRightY;
	private int stylistRightW;
	private int stylistRightH;
	private boolean stylistCompactRows;
	private int stylistRowGap;
	private int stylistRowLabelX;
	private int stylistRowLabelW;
	private int stylistRowControlX;
	private int stylistRowControlW;

	private int stylistHsvSquareX;
	private int stylistHsvSquareY;
	private int stylistHsvSquareSize;
	private int stylistHsvHueX;
	private int stylistHsvHueY;
	private int stylistHsvHueW;
	private boolean stylistHsvDragSv;
	private boolean stylistHsvDragHue;

	private double stylistLeftScroll;
	private int stylistLeftScrollTop;
	private int stylistLeftScrollBottom;
	private int stylistLeftScrollContentBottom;
	private int stylistHsvSquareBaseY;
	private int stylistHsvHueBaseY;
	private final List<AbstractWidget> stylistLeftScrollWidgets = new ArrayList<>();
	private final Map<AbstractWidget, Integer> stylistLeftScrollBaseYByWidget = new IdentityHashMap<>();
	private final Map<AbstractWidget, Boolean> stylistLeftScrollDesiredVisible = new IdentityHashMap<>();
	private final Map<AbstractWidget, Boolean> stylistLeftScrollDesiredActive = new IdentityHashMap<>();

	public WwSettingsScreen(Screen parent) {
		super(Component.literal("wWaypoints Settings"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		GlassyDropdown.closeAnyMenu();
		if (lastPage == Page.WAYPOINTS_LABEL_STYLIST && lastPage != page) {
			stylistMaybeSavePreviewColor(true);
		}
		if (lastPage != page) {
			contentScroll = 0;
			lastPage = page;
		}

		this.clearWidgets();
		tooltips.clear();
		headers.clear();
		rowTexts.clear();
		stylistRowTexts.clear();
		fixedWidgets.clear();
		keybindButtons.clear();
		contentBaseY.clear();
		contentBaseActive.clear();
		contentActiveSuppliers.clear();
		sidebarRows.clear();
		searchJumpTargets.clear();
		rowActionTargets.clear();
		stylistLeftScrollWidgets.clear();
		stylistLeftScrollBaseYByWidget.clear();
		stylistLeftScrollDesiredVisible.clear();
		stylistLeftScrollDesiredActive.clear();
		searchEntries.clear();
		settingsSearchBox = null;
		jumpHighlightBaseX = -1;
		jumpHighlightBaseY = -1;

		Minecraft mc = this.minecraft != null ? this.minecraft : Minecraft.getInstance();
		screenScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		float ui = computeUiScale();
		int margin = 8;
		panelTop = 32;
		panelBottom = this.height - 44;
		sidebarWidth = Math.min(190, Math.max(140, this.width / 6));
		int gap = 8;
		sidebarLeft = margin;
		sidebarRight = sidebarLeft + sidebarWidth;
		panelLeft = sidebarRight + gap;
		panelRight = Math.max(panelLeft + 1, this.width - margin);
		panelWidth = Math.max(1, panelRight - panelLeft);

		int headerHeight = Math.max(16, Math.round(18 * ui));
		int headerGap = Math.max(4, Math.round(6 * ui));
		int btnH = Math.max(14, Math.round(20 * ui));
		int rowGap = Math.max(3, Math.round(6 * ui));

		int bottomBtnH = btnH;
		int bottomMargin = Math.max(10, Math.round(12 * ui));
		int bottomGap = Math.max(8, Math.round(10 * ui));
		int fixedY = this.height - bottomMargin - bottomBtnH;
		contentBottom = fixedY - Math.max(8, Math.round(10 * ui));
		contentTop = panelTop + 2 + headerHeight + headerGap;
		searchEntries.addAll(buildSettingsSearchIndexSnapshot(contentTop, btnH, rowGap));

		int searchW = Math.min(360, Math.max(220, Math.round(panelWidth * 0.38f)));
		int searchX = panelLeft + 14;
		int searchY = panelTop - 1;

		settingsSearchBox = new OffsetEditBox(this.font, searchX, searchY, searchW, 16, Component.literal("Settings search"), 2);
		settingsSearchBox.setMaxLength(80);
		settingsSearchBox.setValue(settingsSearchQuery != null ? settingsSearchQuery : "");
		settingsSearchBox.setHint(Component.literal("Search settings..."));
		settingsSearchBox.setBordered(false);
		settingsSearchBox.setTextColor(GlassyTheme.TEXT);
		settingsSearchBox.setTextColorUneditable(TEXT_SUBTLE);
		settingsSearchBox.setResponder(this::onSearchQueryChanged);
		addRenderableWidget(settingsSearchBox);
		fixedWidgets.add(settingsSearchBox);

		int sidebarTop = panelTop + 2;
		int sidebarRowH = 18;
		int sidebarPad = 8;
		int sidebarY = sidebarTop + sidebarPad + headerHeight + headerGap;
		int sy = sidebarY;
		int indentStep = Math.max(10, Math.round(12 * ui));
		for (SidebarEntry entry : sidebarEntries()) {
			Page captured = entry.page;
			int indent = entry.indentLevel * indentStep;
			int bx = sidebarLeft + indent;
			int bw = Math.max(1, sidebarWidth - indent);
			sidebarRows.add(new SidebarRow(captured, bx, sy, bw, sidebarRowH, entry.indentLevel));
			sy += sidebarRowH + 2;
		}

		buildPageContent(contentTop, btnH, rowGap);

		GlassyButton resetButton = new GlassyButton(panelLeft, fixedY, 140, bottomBtnH, Component.literal("Reset Page"), () -> {
			if (this.minecraft == null) {
				return;
			}
			ConfirmScreen confirm = new ConfirmScreen(confirmed -> {
				if (confirmed) {
					resetThisPage();
					wWaypointsClient.saveConfig();
				}
				WwSettingsScreen next = new WwSettingsScreen(parent);
				next.page = this.page;
				this.minecraft.setScreen(next);
			}, Component.literal("Reset this page?"), Component.literal("This cannot be undone."));
			this.minecraft.setScreen(confirm);
		});
		resetButton.active = canResetPage(page);
		addRenderableWidget(resetButton);
		putTip(resetButton, "Resets settings owned by this page to defaults.");
		fixedResetButton = resetButton;
		fixedWidgets.add(resetButton);

		GlassyButton resetAllButton = new GlassyButton(sidebarLeft, fixedY, sidebarWidth, bottomBtnH, Component.literal("Reset All"), () -> {
			if (this.minecraft == null) {
				return;
			}
			ConfirmScreen confirm = new ConfirmScreen(confirmed -> {
				if (confirmed) {
					wWaypointsClient.resetConfigToDefaults();
				}
				WwSettingsScreen next = new WwSettingsScreen(parent);
				next.page = this.page;
				this.minecraft.setScreen(next);
			}, Component.literal("Reset all settings to default?"), Component.literal("This cannot be undone."));
			this.minecraft.setScreen(confirm);
		});
		addRenderableWidget(resetAllButton);
		putTip(resetAllButton, "Resets all wWaypoints settings to defaults.");
		fixedWidgets.add(resetAllButton);

		GlassyButton doneButton = new GlassyButton(panelRight - 90, fixedY, 90, bottomBtnH, Component.literal("Done"), this::closeScreen);
		addRenderableWidget(doneButton);
		fixedDoneButton = doneButton;
		fixedWidgets.add(doneButton);

		if (isSearchActive() && settingsSearchBox != null) {
			settingsSearchBox.setFocused(true);
			settingsSearchBox.setCursorPosition(settingsSearchBox.getValue().length());
			settingsSearchBox.setHighlightPos(settingsSearchBox.getCursorPosition());
		}

		captureContentBaseY();
		recomputeContentScrollBounds();
		if (!isSearchActive() && jumpHighlightUntilMs > System.currentTimeMillis() && jumpHighlightBaseY >= 0) {
			contentScroll = Mth.clamp(jumpHighlightBaseY - contentTop - 12, 0, contentMaxScroll);
		}
		if (!isSearchActive() && (page == Page.WAYPOINTS_LABEL_STYLIST || page == Page.TEMPLATES)) {
			contentScroll = 0;
			contentMaxScroll = 0;
		}
		applyContentScroll();
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		floatingTooltip = null;
		int mx = (int) Math.round(mouseX / screenScale);
		int my = (int) Math.round(mouseY / screenScale);

		WwConfig cfg = wWaypointsClient.getConfig();
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);
		int darkness = cfg != null ? Math.max(0, Math.min(100, cfg.menuBackgroundDarknessPercent)) : 55;
		int alpha = (int) Math.round((darkness / 100.0) * 255.0);
		guiGraphics.fill(0, 0, this.width, this.height, (alpha << 24));

		int sidebarX0 = sidebarLeft - 6;
		int sidebarX1 = sidebarRight + 6;
		int panelX0 = panelLeft - 6;
		int panelX1 = panelRight + 6;
		int y0 = panelTop - 6;
		int y1 = panelBottom;

		guiGraphics.fill(sidebarX0, y0, sidebarX1, y1, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(sidebarX0, y0, sidebarX1 - sidebarX0, y1 - y0, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(sidebarX0, y0, sidebarX1, y0 + 24, GlassyTheme.PANEL_HEADER_BG);

		guiGraphics.fill(panelX0, y0, panelX1, y1, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(panelX0, y0, panelX1 - panelX0, y1 - y0, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(panelX0, y0, panelX1, y0 + 24, GlassyTheme.PANEL_HEADER_BG);

		// Sidebar header
		guiGraphics.drawCenteredString(this.font, Component.literal("wWaypoints"), sidebarLeft + sidebarWidth / 2, panelTop + 2, GlassyTheme.TEXT);
		renderSearchBoxChrome(guiGraphics);

		// Sidebar rows
		for (SidebarRow row : sidebarRows) {
			boolean hovered = mx >= row.x && mx <= (row.x + row.w) && my >= row.y && my <= (row.y + row.h);
			boolean selected = !isSearchActive() && row.page == page;
			if (selected) {
				guiGraphics.fill(row.x, row.y, row.x + row.w, row.y + row.h, GlassyTheme.ROW_SELECTED_BG);
				guiGraphics.fill(row.x, row.y, row.x + 2, row.y + row.h, GlassyTheme.ROW_SELECTED_STRIP);
			} else if (hovered) {
				guiGraphics.fill(row.x, row.y, row.x + row.w, row.y + row.h, GlassyTheme.ROW_HOVER_BG);
			}
			String label = row.page.label;
			int color = selected ? GlassyTheme.TEXT : GlassyTheme.TEXT_MUTED;
			guiGraphics.drawString(this.font, Component.literal(label), row.x + 8, row.y + (row.h - 8) / 2, color, false);
		}

		applyContentScroll();

		// Render fixed widgets (tabs + bottom buttons) without clipping,
		// then render scrollable content with a scissor so it cannot overlap the header/tabs.
		for (var child : this.children()) {
			if (child instanceof AbstractWidget w && contentBaseY.containsKey(w)) {
				continue;
			}
			if (child instanceof Renderable r) {
				r.extractRenderState(guiGraphics.extractor(), mx, my, delta);
			}
		}

		guiGraphics.enableScissor(scFloor(panelX0), scFloor(contentTop), scCeil(panelX1), scCeil(contentBottom));
		if (!isSearchActive() && page == Page.WAYPOINTS_LABEL_STYLIST) {
			renderWaypointLabelStylistPanels(guiGraphics, mx, my);

			int leftClipX0 = stylistLeftX - 6;
			int leftClipY0 = stylistLeftY + 18;
			int leftClipX1 = stylistLeftX + stylistLeftW + 6;
			int leftClipY1 = stylistLeftY + stylistLeftH;

			guiGraphics.enableScissor(scFloor(leftClipX0), scFloor(leftClipY0), scCeil(leftClipX1), scCeil(leftClipY1));
			renderStylistRowTextsWrapped(guiGraphics);
			for (var child : this.children()) {
				if (child instanceof AbstractWidget w && stylistLeftScrollBaseYByWidget.containsKey(w)) {
					if (child instanceof Renderable r) {
						r.extractRenderState(guiGraphics.extractor(), mx, my, delta);
					}
				}
			}
			// Restore full content clipping for any remaining draws.
			guiGraphics.disableScissor();
		} else {
			if (page == Page.TEMPLATES) {
				renderTemplatesList(guiGraphics, mx, my);
				renderTemplatesContextMenu(guiGraphics, mx, my);
			}
			renderRowTextsWrapped(guiGraphics);
			for (var child : this.children()) {
				if (child instanceof AbstractWidget w && contentBaseY.containsKey(w)) {
					if (child instanceof Renderable r) {
						r.extractRenderState(guiGraphics.extractor(), mx, my, delta);
					}
				}
			}
			renderJumpHighlight(guiGraphics);
		}
		guiGraphics.disableScissor();

		for (Header header : headers) {
			int yy = header.y - contentScroll;
			if (yy < contentTop || yy > contentBottom) {
				continue;
			}
			Component text = header.targetPage() != null
				? Component.literal(header.text).withStyle(ChatFormatting.UNDERLINE)
				: Component.literal(header.text);
			guiGraphics.drawString(this.font, text, panelLeft + 14, yy, header.color(), false);
		}

		if (statusMessage != null && System.currentTimeMillis() < statusMessageUntilMs) {
			guiGraphics.drawCenteredString(this.font, statusMessage, this.width / 2, this.height - 72, 0xFFFFFFFF);
		}

		renderFocusOutlines(guiGraphics, mx, my);
		updatePointerCursor(mx, my);

		GlassyDropdown.renderGlobalMenu(guiGraphics, mx, my);
		guiGraphics.pose().popMatrix();
		// Tooltips are rendered after Screen#render returns; schedule them in unscaled screen space.
		renderTooltips(guiGraphics, mx, my, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());

		if (editingKeyMapping != null) {
			completeKeybindCapture(InputConstants.Type.MOUSE.getOrCreate(scaled.button()));
			return true;
		}

		if (GlassyDropdown.handleGlobalClick(scaled)) {
			return true;
		}

		if (!isSearchActive() && page == Page.WAYPOINTS_LABEL_STYLIST && scaled.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			WwConfig cfg = wWaypointsClient.getConfig();
			boolean colorEditable = cfg != null && cfg.colorLabels;
			if (stylistHitSv(scaled.x(), scaled.y())) {
				GlassyDropdown.closeAnyMenu();
				if (colorEditable) {
					stylistHsvDragSv = true;
					stylistUpdateSv(scaled.x(), scaled.y());
				}
				return true;
			}
			if (stylistHitHue(scaled.x(), scaled.y())) {
				GlassyDropdown.closeAnyMenu();
				if (colorEditable) {
					stylistHsvDragHue = true;
					stylistUpdateHue(scaled.y());
				}
				return true;
			}
		}

		if (scaled.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			RowActionTarget rowActionTarget = findRowActionTargetAt((int) scaled.x(), (int) scaled.y());
			if (rowActionTarget != null && rowActionTarget.action() != null) {
				cancelKeybindCapture(false);
				rowActionTarget.action().run();
				return true;
			}
			SearchJumpTarget searchTarget = findSearchJumpTargetAt((int) scaled.x(), (int) scaled.y());
			if (searchTarget != null) {
				cancelKeybindCapture(false);
				openSearchResult(new SearchEntry(searchTarget.page(), searchTarget.section(), searchTarget.label(), "", 0));
				return true;
			}
			Header headerLink = findClickableHeaderAt((int) scaled.x(), (int) scaled.y());
			if (headerLink != null && headerLink.targetPage() != null) {
				cancelKeybindCapture(false);
				clearSearchAndOpenPage(headerLink.targetPage());
				return true;
			}
			for (SidebarRow row : sidebarRows) {
				if (scaled.x() >= row.x && scaled.x() <= (row.x + row.w) && scaled.y() >= row.y && scaled.y() <= (row.y + row.h)) {
					GlassyDropdown.closeAnyMenu();
					closeTemplatesContextMenu();
					cancelKeybindCapture(false);
					if (isSearchActive() || page != row.page) {
						clearSearchAndOpenPage(row.page);
					}
					return true;
				}
			}
		}

		if (page == Page.TEMPLATES) {
			if (templatesContextMenuOpen && scaled.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
				if (handleTemplatesContextMenuClick(scaled.x(), scaled.y())) {
					return true;
				}
				if (!isMouseOverTemplatesContextMenu(scaled.x(), scaled.y())) {
					closeTemplatesContextMenu();
				}
			}

			if (scaled.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && isMouseOverTemplatesList(scaled.x(), scaled.y())) {
				int idx = templatesIndexAt(scaled.x(), scaled.y());
				if (idx >= 0) {
					templatesSelectedIdx = idx;
					init(); // refresh button enabled states
					openTemplatesContextMenu((int) scaled.x(), (int) scaled.y());
				}
				return true;
			}

			if (scaled.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && isMouseOverTemplatesList(scaled.x(), scaled.y())) {
				closeTemplatesContextMenu();
				int idx = templatesIndexAt(scaled.x(), scaled.y());
				if (idx >= 0) {
					templatesSelectedIdx = idx;
					if (doubleClick) {
						editSelectedTemplateGroup();
						return true;
					}
					templatesDragActive = true;
					templatesDragMoved = false;
					templatesDragStartIdx = idx;
					templatesDragLastIdx = idx;
					templatesDragStartY = scaled.y();
					init();
					return true;
				}
				return true;
			}
		}
		return runWithScrollableWidgetsDisabledIfOutside(scaled.y(), () -> super.mouseClicked(scaled, doubleClick));
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (page == Page.TEMPLATES && scaled.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			templatesDragActive = false;
			templatesDragMoved = false;
		}
		if (!isSearchActive() && page == Page.WAYPOINTS_LABEL_STYLIST && scaled.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			stylistHsvDragSv = false;
			stylistHsvDragHue = false;
		}
		return runWithScrollableWidgetsDisabledIfOutside(scaled.y(), () -> super.mouseReleased(scaled));
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (page == Page.TEMPLATES && scaled.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && templatesDragActive && templatesSelectedIdx >= 0 && templatesSelectedIdx < templates.size()) {
			int idx = templatesIndexForDrag(scaled.y());
			if (idx >= 0) {
				if (!templatesDragMoved && Math.abs(scaled.y() - templatesDragStartY) > 6.0) {
					templatesDragMoved = true;
				}
				if (templatesDragMoved && idx != templatesDragLastIdx) {
					moveSelectedTemplateToIndex(idx);
					templatesDragLastIdx = idx;
					return true;
				}
				maybeAutoScrollTemplatesForDrag(scaled.y());
			}
		}
		if (!isSearchActive() && page == Page.WAYPOINTS_LABEL_STYLIST && scaled.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			WwConfig cfg = wWaypointsClient.getConfig();
			boolean colorEditable = cfg != null && cfg.colorLabels;
			if (!colorEditable && (stylistHsvDragSv || stylistHsvDragHue)) {
				stylistHsvDragSv = false;
				stylistHsvDragHue = false;
				return true;
			}
			if (stylistHsvDragSv) {
				stylistUpdateSv(scaled.x(), scaled.y());
				return true;
			}
			if (stylistHsvDragHue) {
				stylistUpdateHue(scaled.y());
				return true;
			}
		}
		return runWithScrollableWidgetsDisabledIfOutside(scaled.y(), () -> super.mouseDragged(scaled, dragX / screenScale, dragY / screenScale));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		double mx = mouseX / screenScale;
		double my = mouseY / screenScale;
		if (GlassyDropdown.handleGlobalScroll(mx, my, deltaY)) {
			return true;
		}
		if (!isSearchActive() && page == Page.WAYPOINTS_LABEL_STYLIST && isMouseOverStylistLeftPanel(mx, my)) {
			int viewportH = stylistLeftScrollBottom - stylistLeftScrollTop;
			int contentH = Math.max(0, stylistLeftScrollContentBottom - stylistLeftScrollTop);
			double maxScroll = Math.max(0.0, contentH - viewportH);
			stylistLeftScroll = Mth.clamp(stylistLeftScroll - deltaY * 12.0, 0.0, maxScroll);
			updateStylistLeftScrollPositions();
			return true;
		}
		if (!isSearchActive() && page == Page.TEMPLATES) {
			boolean overTemplatesContent = mx >= panelLeft && mx <= panelRight && my >= contentTop && my <= contentBottom;
			if (overTemplatesContent) {
				closeTemplatesContextMenu();
				if (templates.size() > templatesVisibleRows) {
					int maxRow = Math.max(0, templates.size() - templatesVisibleRows);
					templatesScrollRow = Mth.clamp(templatesScrollRow - (int) Math.signum(deltaY), 0, maxRow);
				}
				return true;
			}
		}
		if (contentMaxScroll > 0) {
			int step = 12;
			contentScroll = Mth.clamp(contentScroll - (int) Math.round(deltaY * step), 0, contentMaxScroll);
			applyContentScroll();
			return true;
		}
		return super.mouseScrolled(mx, my, deltaX, deltaY);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (editingKeyMapping != null) {
			if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
				completeKeybindCapture(null);
				return true;
			}
			InputConstants.Key key = wWaypointsClient.resolveInputKey(event);
			if (key != null) {
				completeKeybindCapture(key);
				return true;
			}
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE && templatesContextMenuOpen) {
			closeTemplatesContextMenu();
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE && GlassyDropdown.isAnyMenuOpen()) {
			GlassyDropdown.closeAnyMenu();
			return true;
		}
		if (isSearchActive() && event != null && event.key() == GLFW.GLFW_KEY_ENTER && !cachedSearchResults.isEmpty()) {
			openSearchResult(cachedSearchResults.get(0).entry());
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(net.minecraft.client.input.KeyEvent event) {
		if (editingKeyMapping != null) {
			InputConstants.Key key = wWaypointsClient.resolveInputKey(event);
			if (key != null) {
				completeKeybindCapture(key);
				return true;
			}
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public void tick() {
		super.tick();
		if (deferredRefreshAtMs > 0L && System.currentTimeMillis() >= deferredRefreshAtMs) {
			deferredRefreshAtMs = 0L;
			init();
			return;
		}
		if (!isSearchActive() && page == Page.WAYPOINTS_LABEL_STYLIST) {
			stylistMaybeSavePreviewColor(false);
		}
	}

	private static final class OffsetEditBox extends EditBox {
		private final int textYOffset;

		private OffsetEditBox(net.minecraft.client.gui.Font font, int x, int y, int width, int height, Component message, int textYOffset) {
			super(font, x, y, width, height, message);
			this.textYOffset = textYOffset;
		}

		@Override
		public void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
			if (extractor == null || textYOffset == 0) {
				super.extractWidgetRenderState(extractor, mouseX, mouseY, delta);
				return;
			}
			extractor.pose().pushMatrix();
			extractor.pose().translate(0.0f, (float) textYOffset);
			super.extractWidgetRenderState(extractor, mouseX, mouseY, delta);
			extractor.pose().popMatrix();
		}
	}

	@Override
	public void onClose() {
		closeScreen();
	}

	private void closeScreen() {
		resetPointerCursor();
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	private static String normalizedSearchQuery(String query) {
		if (query == null) {
			return "";
		}
		return query.trim().toLowerCase(Locale.ROOT);
	}

	private static String normalizedSearchText(String value) {
		if (value == null) {
			return "";
		}
		String lower = value.toLowerCase(Locale.ROOT);
		StringBuilder sb = new StringBuilder(lower.length());
		boolean lastSpace = true;
		for (int i = 0; i < lower.length(); i++) {
			char c = lower.charAt(i);
			if (Character.isLetterOrDigit(c)) {
				sb.append(c);
				lastSpace = false;
			} else if (!lastSpace) {
				sb.append(' ');
				lastSpace = true;
			}
		}
		return sb.toString().trim();
	}

	private boolean isSearchActive() {
		return !normalizedSearchQuery(settingsSearchQuery).isEmpty();
	}

	private static String normalizedSettingKey(Page page, String section, String label) {
		return normalizedSearchText((page != null ? page.label : "") + " " + (section != null ? section : "") + " " + (label != null ? label : ""));
	}

	private boolean matchesSearchRow(String label, String description) {
		if (!searchFilterMode || !isSearchActive()) {
			return true;
		}
		if (!activeSearchResultKeys.isEmpty()) {
			return activeSearchResultKeys.contains(normalizedSettingKey(searchBuildPage, currentSectionHeader, label));
		}
		SearchEntry entry = new SearchEntry(searchBuildPage, currentSectionHeader, label, description, 0);
		String normalizedQuery = normalizedSearchText(settingsSearchQuery);
		if (normalizedQuery.isEmpty()) {
			return true;
		}
		return searchScore(entry, normalizedQuery, normalizedQuery.split("\\s+")) > Integer.MIN_VALUE;
	}

	private int flushSearchHeaders(int y) {
		if (!searchFilterMode || searchBuildPage == null) {
			return y;
		}
		searchBuildPageHeaderAdded = true;
		pendingSearchSectionHeader = null;
		return y;
	}

	private String currentSearchMetaLine() {
		if (!searchFilterMode || page == null) {
			return null;
		}
		String pageLabel = page.label;
		String section = currentSectionHeader;
		if (section == null || section.isBlank() || section.equalsIgnoreCase(pageLabel)) {
			return pageLabel;
		}
		return pageLabel + " / " + section;
	}

	private int searchMetaLineHeight(String meta, int width) {
		if (meta == null || meta.isBlank() || this.font == null) {
			return 0;
		}
		int w = Math.max(1, width);
		int lineH = this.font.lineHeight;
		int lineGap = 1;
		List<FormattedCharSequence> metaLines = this.font.split(Component.literal(meta), w);
		int metaCount = Math.max(1, metaLines.size());
		return metaCount * lineH + Math.max(0, metaCount - 1) * lineGap + 3;
	}

	private int searchTitleOffset(String meta, int width) {
		return 2 + searchMetaLineHeight(meta, width);
	}

	private int searchResultExtraGap() {
		return searchFilterMode ? 8 : 0;
	}

	private int resultCardX() {
		return panelLeft + 8;
	}

	private int resultCardW() {
		return Math.max(1, panelRight - panelLeft - 16);
	}

	private boolean matchesJumpHighlight(String label) {
		if (jumpHighlightUntilMs <= 0L || System.currentTimeMillis() > jumpHighlightUntilMs) {
			return false;
		}
		return page == jumpHighlightPage
			&& normalizedSettingKey(page, currentSectionHeader, label).equals(normalizedSettingKey(jumpHighlightPage, jumpHighlightSection, jumpHighlightLabel));
	}

	private void onSearchQueryChanged(String query) {
		String next = query != null ? query : "";
		if (next.equals(settingsSearchQuery)) {
			return;
		}
		boolean wasActive = isSearchActive();
		boolean wasFocused = settingsSearchBox != null && settingsSearchBox.isFocused();
		settingsSearchQuery = next;
		boolean nowActive = isSearchActive();
		if (!wasActive && nowActive) {
			savedContentScrollBeforeSearch = contentScroll;
			contentScroll = 0;
		} else if (wasActive && nowActive) {
			contentScroll = 0;
		} else if (wasActive) {
			contentScroll = savedContentScrollBeforeSearch;
		}
		init();
		if (wasFocused && settingsSearchBox != null) {
			settingsSearchBox.setFocused(true);
			settingsSearchBox.setCursorPosition(settingsSearchBox.getValue().length());
			settingsSearchBox.setHighlightPos(settingsSearchBox.getCursorPosition());
		}
	}

	private void recordSearchEntry(String label, String description) {
		if (!searchIndexingMode || searchIndexPage == null) {
			return;
		}
		String cleanLabel = label != null ? label.trim() : "";
		String cleanDescription = description != null ? description.trim() : "";
		if (cleanLabel.isEmpty() && cleanDescription.isEmpty()) {
			return;
		}
		searchEntries.add(new SearchEntry(searchIndexPage, searchIndexSection, cleanLabel, cleanDescription, searchEntries.size()));
	}

	private List<SearchEntry> buildSettingsSearchIndexSnapshot(int startY, int btnH, int rowGap) {
		Page previousPage = this.page;
		boolean previousIndexingMode = this.searchIndexingMode;
		Page previousIndexPage = this.searchIndexPage;
		String previousIndexSection = this.searchIndexSection;
		this.searchIndexingMode = true;
		for (SidebarEntry entry : sidebarEntries()) {
			this.page = entry.page;
			this.searchIndexPage = entry.page;
			this.searchIndexSection = entry.page.label;
			currentSectionHeader = entry.page.label;
			buildPageRows(startY, btnH, rowGap);
		}
		List<SearchEntry> snapshot = List.copyOf(this.searchEntries);
		this.searchEntries.clear();
		this.searchIndexingMode = previousIndexingMode;
		this.searchIndexPage = previousIndexPage;
		this.searchIndexSection = previousIndexSection;
		this.page = previousPage;
		this.clearWidgets();
		tooltips.clear();
		floatingTooltip = null;
		headers.clear();
		rowTexts.clear();
		stylistRowTexts.clear();
		fixedWidgets.clear();
		keybindButtons.clear();
		contentBaseY.clear();
		contentBaseActive.clear();
		contentActiveSuppliers.clear();
		sidebarRows.clear();
		searchJumpTargets.clear();
		rowActionTargets.clear();
		stylistLeftScrollWidgets.clear();
		stylistLeftScrollBaseYByWidget.clear();
		stylistLeftScrollDesiredVisible.clear();
		stylistLeftScrollDesiredActive.clear();
		return snapshot;
	}

	private int searchScore(SearchEntry entry, String normalizedQuery, String[] tokens) {
		if (entry == null) {
			return Integer.MIN_VALUE;
		}
		String label = normalizedSearchText(entry.label());
		String description = normalizedSearchText(entry.description());
		String section = normalizedSearchText(entry.section());
		String pageName = entry.page() != null ? normalizedSearchText(entry.page().label) : "";
		String whole = (label + " " + section + " " + pageName + " " + description).trim();
		if (whole.isEmpty()) {
			return Integer.MIN_VALUE;
		}

		int score = 0;
		if (!normalizedQuery.isEmpty()) {
			if (label.equals(normalizedQuery)) score += 1200;
			else if (label.startsWith(normalizedQuery)) score += 800;
			else if (label.contains(normalizedQuery)) score += 600;
			else if (whole.contains(normalizedQuery)) score += 250;
		}

		int matchedTokens = 0;
		for (String token : tokens) {
			if (token == null || token.isBlank()) {
				continue;
			}
			boolean matched = false;
			if (label.equals(token)) {
				score += 420;
				matched = true;
			} else if (label.startsWith(token)) {
				score += 260;
				matched = true;
			} else if (label.contains(token)) {
				score += 180;
				matched = true;
			}
			if (section.contains(token)) {
				score += 90;
				matched = true;
			}
			if (pageName.contains(token)) {
				score += 90;
				matched = true;
			}
			if (description.contains(token)) {
				score += 70;
				matched = true;
			}
			if (!matched) {
				return Integer.MIN_VALUE;
			}
			matchedTokens++;
		}

		if (matchedTokens == 0 && !normalizedQuery.isEmpty()) {
			return Integer.MIN_VALUE;
		}
		score -= entry.ordinal();
		return score;
	}

	private List<SearchResult> currentSearchResults() {
		String normalizedQuery = normalizedSearchText(settingsSearchQuery);
		if (normalizedQuery.isEmpty()) {
			cachedSearchResults = List.of();
			return cachedSearchResults;
		}
		String[] tokens = normalizedQuery.split("\\s+");
		List<SearchResult> results = new ArrayList<>();
		for (SearchEntry entry : searchEntries) {
			int score = searchScore(entry, normalizedQuery, tokens);
			if (score > Integer.MIN_VALUE) {
				results.add(new SearchResult(entry, score));
			}
		}
		results.sort(
			Comparator.comparingInt(SearchResult::score).reversed()
				.thenComparing(r -> r.entry().label(), String.CASE_INSENSITIVE_ORDER)
				.thenComparingInt(r -> r.entry().ordinal())
		);
		cachedSearchResults = List.copyOf(results);
		return cachedSearchResults;
	}

	private void openSearchResult(SearchEntry entry) {
		if (entry == null || entry.page() == null) {
			return;
		}
		page = entry.page();
		jumpHighlightPage = entry.page();
		jumpHighlightSection = entry.section();
		jumpHighlightLabel = entry.label();
		jumpHighlightUntilMs = System.currentTimeMillis() + 1000L;
		settingsSearchQuery = "";
		contentScroll = 0;
		init();
	}

	private void clearSearchAndOpenPage(Page targetPage) {
		if (targetPage == null) {
			return;
		}
		settingsSearchQuery = "";
		searchJumpTargets.clear();
		activeSearchResultKeys.clear();
		cachedSearchResults = List.of();
		contentScroll = 0;
		page = targetPage;
		init();
	}

	private SearchJumpTarget findSearchJumpTargetAt(int mouseX, int mouseY) {
		for (SearchJumpTarget target : searchJumpTargets) {
			int yy = target.y() - contentScroll;
			if (yy + target.h() < contentTop || yy > contentBottom) {
				continue;
			}
			if (mouseX >= target.x() && mouseX <= target.x() + target.w() && mouseY >= yy && mouseY <= yy + target.h()) {
				return target;
			}
		}
		return null;
	}

	private SearchJumpTarget findSearchJumpTargetForRow(RowText row) {
		if (row == null) {
			return null;
		}
		for (SearchJumpTarget target : searchJumpTargets) {
			if (target.page() == page
				&& target.x() == row.x
				&& target.label().equals(row.label)
				&& target.y() >= row.y
				&& target.y() <= row.y + Math.max(1, row.boxHeight)) {
				return target;
			}
		}
		return null;
	}

	private void renderJumpHighlight(GuiGraphics guiGraphics) {
		if (jumpHighlightUntilMs <= 0L || jumpHighlightBaseX < 0 || jumpHighlightBaseY < 0) {
			return;
		}
		long remaining = jumpHighlightUntilMs - System.currentTimeMillis();
		if (remaining <= 0L) {
			jumpHighlightUntilMs = 0L;
			jumpHighlightBaseX = -1;
			jumpHighlightBaseY = -1;
			return;
		}
		int y = jumpHighlightBaseY - contentScroll;
		if (y + jumpHighlightH < contentTop || y > contentBottom) {
			return;
		}
		float t = Mth.clamp(remaining / 1000.0f, 0.0f, 1.0f);
		int alpha = Mth.clamp(Math.round(255.0f * t), 0, 255);
		renderThickOutline(guiGraphics, jumpHighlightBaseX, y, jumpHighlightW, jumpHighlightH, (alpha << 24) | 0xFFFFFF, 2);
	}

	private void renderSearchBoxChrome(GuiGraphics guiGraphics) {
		if (settingsSearchBox == null) {
			return;
		}
		int x = settingsSearchBox.getX() - 4;
		int y = panelTop - 4;
		int w = settingsSearchBox.getWidth() + 8;
		int h = 20;
		boolean active = settingsSearchBox.isFocused() || isSearchActive();
		int bg = active ? 0x6A1B1F26 : 0x5014171C;
		int border = active ? 0x704C9AFF : GlassyTheme.PANEL_BORDER;
		guiGraphics.fill(x, y, x + w, y + h, bg);
		guiGraphics.renderOutline(x, y, w, h, border);
		guiGraphics.hLine(x + 1, x + w - 2, y + 1, 0x14FFFFFF);
	}

	private void scheduleDeferredRefresh() {
		deferredRefreshAtMs = System.currentTimeMillis() + TOGGLE_REFRESH_DELAY_MS;
	}

	private void beginKeybindCapture(KeyMapping mapping) {
		if (mapping == null) {
			return;
		}
		KeyMapping previous = editingKeyMapping;
		this.setFocused(null);
		if (settingsSearchBox != null) {
			settingsSearchBox.setFocused(false);
		}
		editingKeyMapping = mapping;
		editingKeybindPage = page;
		updateKeybindButton(previous);
		updateKeybindButton(mapping);
	}

	private void cancelKeybindCapture(boolean refreshButton) {
		KeyMapping previous = editingKeyMapping;
		editingKeyMapping = null;
		editingKeybindPage = null;
		if (refreshButton) {
			updateKeybindButton(previous);
		}
	}

	private void completeKeybindCapture(InputConstants.Key key) {
		KeyMapping mapping = editingKeyMapping;
		if (mapping == null) {
			return;
		}
		wWaypointsClient.rebindKeyMapping(mapping, key);
		cancelKeybindCapture(true);
	}

	private void updateKeybindButton(KeyMapping mapping) {
		if (mapping == null) {
			return;
		}
		GlassyButton button = keybindButtons.get(mapping);
		if (button != null) {
			button.setMessage(keybindButtonLabel(mapping));
		}
	}

	private Component keybindButtonLabel(KeyMapping mapping) {
		if (mapping != null && mapping == editingKeyMapping) {
			return Component.literal("> Press key <");
		}
		return wWaypointsClient.getKeybindDisplayLabel(mapping);
	}

	private Header findClickableHeaderAt(int mouseX, int mouseY) {
		for (Header header : headers) {
			if (header.targetPage() == null) {
				continue;
			}
			int yy = header.y - contentScroll;
			if (yy < contentTop || yy > contentBottom) {
				continue;
			}
			int x = panelLeft + 14;
			int w = this.font.width(header.text());
			int h = this.font.lineHeight;
			if (mouseX >= x && mouseX <= x + w && mouseY >= yy && mouseY <= yy + h) {
				return header;
			}
		}
		return null;
	}

	private RowActionTarget findRowActionTargetAt(int mouseX, int mouseY) {
		for (RowActionTarget target : rowActionTargets) {
			int yy = target.y() - contentScroll;
			if (yy + target.h() < contentTop || yy > contentBottom) {
				continue;
			}
			if (mouseX >= target.x() && mouseX <= target.x() + target.w() && mouseY >= yy && mouseY <= yy + target.h()) {
				return target;
			}
		}
		return null;
	}

	private void updatePointerCursor(int mouseX, int mouseY) {
		if (this.minecraft == null || this.minecraft.getWindow() == null) {
			return;
		}
		long windowHandle = this.minecraft.getWindow().handle();
		boolean useHand = findClickableHeaderAt(mouseX, mouseY) != null
			|| findSearchJumpTargetAt(mouseX, mouseY) != null
			|| findRowActionTargetAt(mouseX, mouseY) != null;
		if (useHand) {
			if (handCursorHandle == 0L) {
				handCursorHandle = GLFW.glfwCreateStandardCursor(GLFW.GLFW_HAND_CURSOR);
			}
			if (handCursorHandle != 0L) {
				GLFW.glfwSetCursor(windowHandle, handCursorHandle);
			}
			return;
		}
		resetPointerCursor();
	}

	private void resetPointerCursor() {
		if (this.minecraft == null || this.minecraft.getWindow() == null) {
			return;
		}
		long windowHandle = this.minecraft.getWindow().handle();
		if (arrowCursorHandle == 0L) {
			arrowCursorHandle = GLFW.glfwCreateStandardCursor(GLFW.GLFW_ARROW_CURSOR);
		}
		GLFW.glfwSetCursor(windowHandle, arrowCursorHandle);
	}

	private void buildPageContent(int startY, int btnH, int rowGap) {
		if (!searchIndexingMode && isSearchActive()) {
			buildSearchResultsPage(startY, btnH, rowGap);
			return;
		}
		buildPageRows(startY, btnH, rowGap);
	}

	private void buildPageRows(int startY, int btnH, int rowGap) {
		int y = startY;
		currentSectionHeader = page != null ? page.label : null;
		switch (page) {
			case GENERAL -> {
				y = addHeader(y, "General");
				WwConfig cfg = wWaypointsClient.getConfig();

				y += 6;
				String zoomLabel = Component.translatable("wwaypoints.setting.zoom_with_fov").getString();
				String zoomDesc = Component.translatable("wwaypoints.setting.zoom_with_fov.tip").getString();
				y = addToggleRow(
					y,
					btnH,
					rowGap,
					zoomLabel,
					zoomDesc,
					() -> cfg.ignoreFov,
					v -> {
						cfg.ignoreFov = v;
						if (cfg.ignoreFov) {
							Minecraft mc = Minecraft.getInstance();
							if (mc != null && mc.options != null) {
								cfg.ignoreFovBaselineDeg = (float) mc.options.fov().get();
							}
						}
						wWaypointsClient.saveConfig();
					},
					true
				);

				y = addToggleRowWithButton(y, btnH, rowGap,
					"Death waypoints",
					"Create a temporary waypoint at your death location.",
					() -> cfg.deathWaypoints,
					v -> {
						boolean prev = cfg.deathWaypoints;
						cfg.deathWaypoints = v;
						wWaypointsClient.saveConfig();
						if (prev != v) {
							wWaypointsClient.syncDeathWaypointsHiddenStateAfterToggle(v);
						}
					},
					true,
					"Configure",
					() -> {
						if (this.minecraft != null) {
							this.minecraft.setScreen(new HopliteAppearanceScreen(this, HopliteAppearanceScreen.Kind.DEATH));
						}
					}
				);

				y += 6;
				var sortOrder = new GlassyDropdown<>(0, 0, 10, btnH,
					List.of(WwConfig.WaypointMenuSortOrder.PROXIMITY, WwConfig.WaypointMenuSortOrder.ALPHABETICAL, WwConfig.WaypointMenuSortOrder.CUSTOM),
					cfg.waypointMenuSortOrder != null ? cfg.waypointMenuSortOrder : WwConfig.WaypointMenuSortOrder.PROXIMITY,
					v -> switch (v) {
						case PROXIMITY -> "Proximity";
						case ALPHABETICAL -> "Alphabetical";
						case CUSTOM -> "Custom";
					},
					v -> {
						cfg.waypointMenuSortOrder = v;
						wWaypointsClient.saveConfig();
					}
				);
				y = addSettingRow(y, btnH, rowGap, "Sort order", "Applies on new waypoints and when opening the Waypoints menu.", sortOrder);

				y += 10;
				y = addHeader(y, "UI");

				y = addToggleRow(
					y,
					btnH,
					rowGap,
					"Ignore Minecraft GUI scale",
					"When ON, waypoint-related menus use the configured UI scale instead.",
					() -> cfg.ignoreMinecraftGuiScale,
					v -> {
						cfg.ignoreMinecraftGuiScale = v;
						wWaypointsClient.saveConfig();
						scheduleDeferredRefresh();
					},
					true
				);

				final AbstractSliderButton menuScaleSlider = new RangedFloatSlider(0, 0, 10, btnH,
					() -> cfg.waypointMenuGuiScale,
					v -> {
						cfg.waypointMenuGuiScale = v;
						wWaypointsClient.saveConfig();
					},
					1.0f,
					5.0f,
					1.0f,
					v -> Component.literal(String.format(Locale.ROOT, "%d", Math.round(v))),
					2.0f
				);
				menuScaleSlider.active = cfg.ignoreMinecraftGuiScale;
				y = addSettingRow(
					y,
					btnH,
					rowGap,
					"Scale",
					cfg.ignoreMinecraftGuiScale ? "Only used when Ignore Minecraft GUI scale is ON." : "Disabled: enable Ignore Minecraft GUI scale.",
					menuScaleSlider
				);
				y += 6;

				AbstractSliderButton darkness = new PercentSlider(0, 0, 10, btnH,
					() -> cfg.menuBackgroundDarknessPercent,
					v -> {
						cfg.menuBackgroundDarknessPercent = Math.max(0, Math.min(100, v));
						wWaypointsClient.saveConfig();
					},
					v -> Component.literal(v + "%"),
					50
				);
				y = addSettingRow(y, btnH, rowGap, "Menu background darkness", "How dark the backdrop around menus is.", darkness);

				// Menu background blur removed in 0.3.0-dev.

				y += 10;
				y = addHeader(y, "Advanced");

				y = addToggleRow(y, btnH, rowGap,
					"Target ignores foliage",
					"When ON, sneak targeting ignores short/tall grass, flowers, etc.",
					() -> cfg.targetIgnoresFoliage == null || cfg.targetIgnoresFoliage,
					v -> {
						cfg.targetIgnoresFoliage = v;
						wWaypointsClient.saveConfig();
					},
					true
				);
			}
			case KEYBINDS -> buildKeybindsPage(startY, btnH, rowGap);
			case WAYPOINTS_LABEL_STYLIST -> buildWaypointLabelStylistPage(startY, btnH, rowGap);
			case DEFAULTS -> buildDefaultsLandingPage(startY, btnH, rowGap);
			case DEFAULTS_SINGLE -> buildDefaultsTypePage(startY, btnH, rowGap, DefaultsKind.SINGLE);
			case DEFAULTS_CLUMP -> buildDefaultsTypePage(startY, btnH, rowGap, DefaultsKind.CLUMP);
			case DEFAULTS_GROUP -> buildDefaultsTypePage(startY, btnH, rowGap, DefaultsKind.GROUP);
			case QUICK_SETTINGS -> buildQuickControlsPage(startY, btnH, rowGap);
			case TEMPLATES -> buildTemplatesEmbeddedPage(startY, btnH, rowGap);
			case HOPLITE -> buildHoplitePage(startY, btnH, rowGap);
			case HOPLITE_EXTRAS -> buildHopliteExtrasPage(startY, btnH, rowGap);
			case IMPORT -> buildImportPage(startY, btnH, rowGap);
		}
	}

	private void buildSearchResultsPage(int startY, int btnH, int rowGap) {
		List<SearchResult> results = currentSearchResults();
		int y = startY + 2;
		searchJumpTargets.clear();
		activeSearchResultKeys.clear();
		Page previousPage = page;
		boolean previousSearchFilterMode = searchFilterMode;
		Page previousSearchBuildPage = searchBuildPage;
		boolean previousSearchBuildPageHeaderAdded = searchBuildPageHeaderAdded;
		String previousPendingSearchSectionHeader = pendingSearchSectionHeader;
		String previousCurrentSectionHeader = currentSectionHeader;
		LinkedHashSet<Page> searchPages = new LinkedHashSet<>();
		String normalizedQuery = normalizedSearchText(settingsSearchQuery);
		int resultLimit = Math.min(results.size(), normalizedQuery.length() <= 1 ? 6 : 8);
		for (int i = 0; i < resultLimit; i++) {
			SearchEntry entry = results.get(i).entry();
			activeSearchResultKeys.add(normalizedSettingKey(entry.page(), entry.section(), entry.label()));
			if (entry.page() != null) {
				searchPages.add(entry.page());
			}
		}
		searchFilterMode = true;
		for (Page searchPage : searchPages) {
			page = searchPage;
			searchBuildPage = searchPage;
			searchBuildPageHeaderAdded = false;
			pendingSearchSectionHeader = searchPage.label;
			currentSectionHeader = searchPage.label;
			int before = currentBuiltContentBottom(startY);
			buildPageRows(y, btnH, rowGap);
			y = currentBuiltContentBottom(startY);
			if (y > before) {
				y += 4;
			}
		}
		searchFilterMode = previousSearchFilterMode;
		searchBuildPage = previousSearchBuildPage;
		searchBuildPageHeaderAdded = previousSearchBuildPageHeaderAdded;
		pendingSearchSectionHeader = previousPendingSearchSectionHeader;
		currentSectionHeader = previousCurrentSectionHeader;
		page = previousPage;
		activeSearchResultKeys.clear();
		if (searchJumpTargets.isEmpty()) {
			searchRowTextAllowed = true;
			addRowText(
				startY + 6,
				"No matches",
				"Try a narrower or different query.",
				panelLeft + 14,
				panelWidth - 28,
				btnH
			);
			searchRowTextAllowed = false;
		}
	}

	private int currentBuiltContentBottom(int floorY) {
		int maxY = floorY;
		for (RowText row : rowTexts) {
			maxY = Math.max(maxY, row.y + rowTextRenderHeight(row));
		}
		for (Header header : headers) {
			maxY = Math.max(maxY, header.y + this.font.lineHeight + 2);
		}
		for (var child : this.children()) {
			if (child instanceof AbstractWidget widget && !fixedWidgets.contains(widget)) {
				maxY = Math.max(maxY, widget.getY() + widget.getHeight());
			}
		}
		return maxY;
	}

	private static boolean canResetPage(Page page) {
		if (page == null) {
			return false;
		}
		return switch (page) {
			case KEYBINDS, DEFAULTS, TEMPLATES, IMPORT -> false;
			default -> true;
		};
	}

	private void resetThisPage() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}
		WwConfig defaults = com.wwaypoints.client.WwConfigStorage.createDefaultConfig();
		boolean prevDeathWaypoints = cfg.deathWaypoints;

		switch (page) {
			case GENERAL -> {
				cfg.deathWaypoints = defaults.deathWaypoints;
				cfg.deathWaypointAppearance = defaults.deathWaypointAppearance;
				cfg.deathWaypointDeleteOnArrivalDefault = defaults.deathWaypointDeleteOnArrivalDefault;
				cfg.targetIgnoresFoliage = defaults.targetIgnoresFoliage;
				cfg.waypointRenderMode = defaults.waypointRenderMode;
				cfg.ignoreFov = defaults.ignoreFov;
				cfg.ignoreFovBaselineDeg = defaults.ignoreFovBaselineDeg;
				cfg.ignoreMinecraftGuiScale = defaults.ignoreMinecraftGuiScale;
				cfg.waypointMenuGuiScale = defaults.waypointMenuGuiScale;
				cfg.menuBackgroundDarknessPercent = defaults.menuBackgroundDarknessPercent;
				cfg.hideWaypointsDistanceThreshold = defaults.hideWaypointsDistanceThreshold;
				cfg.waypointMenuSortOrder = defaults.waypointMenuSortOrder;
			}
			case KEYBINDS -> cfg.hideWaypointsDistanceThreshold = defaults.hideWaypointsDistanceThreshold;
			case WAYPOINTS_LABEL_STYLIST -> resetStylistDefaults(cfg, defaults);
			case DEFAULTS_SINGLE -> {
				cfg.singleWaypointDefaults = defaults.singleWaypointDefaults;
				cfg.labelEyeOffset = defaults.labelEyeOffset;
				cfg.labelFadeOutRange = defaults.labelFadeOutRange;
				cfg.labelFadeStartBlocks = defaults.labelFadeStartBlocks;
				cfg.labelFadeEndBlocks = defaults.labelFadeEndBlocks;
			}
			case DEFAULTS_CLUMP -> {
				cfg.clumpDefaults = defaults.clumpDefaults;
				cfg.clumpEditDefault = defaults.clumpEditDefault;
				cfg.labelEyeOffset = defaults.labelEyeOffset;
				cfg.labelFadeOutRange = defaults.labelFadeOutRange;
				cfg.labelFadeStartBlocks = defaults.labelFadeStartBlocks;
				cfg.labelFadeEndBlocks = defaults.labelFadeEndBlocks;
			}
			case DEFAULTS_GROUP -> {
				cfg.groupDefaults = defaults.groupDefaults;
				cfg.groupCollapseDistance = defaults.groupCollapseDistance;
			}
			case QUICK_SETTINGS -> cfg.perWaypointEditor = defaults.perWaypointEditor;
			case HOPLITE -> {
				cfg.hopliteEnabled = defaults.hopliteEnabled;
				cfg.partyLinkEnabled = defaults.partyLinkEnabled;
				cfg.hopliteAutoSupplyDropWaypoints = defaults.hopliteAutoSupplyDropWaypoints;
				cfg.hopliteAutoPickCreatesWaypoint = defaults.hopliteAutoPickCreatesWaypoint;
				cfg.hopliteSupplyDropAppearance = defaults.hopliteSupplyDropAppearance;
				cfg.hopliteAutoPickAppearance = defaults.hopliteAutoPickAppearance;
			}
			case HOPLITE_EXTRAS -> {
				cfg.toggleSneakImprovements = defaults.toggleSneakImprovements;
				cfg.sneakKeybindOverrides = defaults.sneakKeybindOverrides;
				cfg.crawlToggleSneakIndicator = defaults.crawlToggleSneakIndicator;
				cfg.signGuiPopup = defaults.signGuiPopup;
				cfg.showHiddenPotionEffectsOnHud = defaults.showHiddenPotionEffectsOnHud;
			}
			case DEFAULTS, TEMPLATES, IMPORT -> {
			}
		}
		com.wwaypoints.client.WwConfigStorage.sanitize(cfg);
		if (page == Page.GENERAL && prevDeathWaypoints != cfg.deathWaypoints) {
			wWaypointsClient.syncDeathWaypointsHiddenStateAfterToggle(cfg.deathWaypoints);
		}
		if (page == Page.HOPLITE && !cfg.partyLinkEnabled) {
			wWaypointsClient.getPartyLinkSync().stopSession(Minecraft.getInstance());
		}
	}

	private void buildKeybindsPage(int startY, int btnH, int rowGap) {
		int y = startY;
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}

		y = addHeader(y, "wWaypoints");
		y = addKeybindRow(
			y,
			btnH,
			rowGap,
			"Create waypoint",
			"Creates a waypoint at your target or current position.",
			wWaypointsClient.getCreateWaypointKey()
		);
		y = addKeybindRow(
			y,
			btnH,
			rowGap,
			"Open waypoint menu",
			"Opens the waypoint list/menu.",
			wWaypointsClient.getOpenWaypointMenuKey()
		);
		y = addKeybindRow(
			y,
			btnH,
			rowGap,
			"Open settings",
			"Opens wWaypoints settings.",
			wWaypointsClient.getOpenWaypointSettingsKey()
		);
		y = addKeybindRow(
			y,
			btnH,
			rowGap,
			"Clear unlocked",
			"Prompts to clear unlocked waypoints.",
			wWaypointsClient.getClearUnlockedKey()
		);

		y += 10;
		y = addHeader(y, "Hide Waypoints");
		y = addKeybindRow(
			y,
			btnH,
			rowGap,
			"Keybind",
			"Toggles the hide-threshold filter for waypoints.",
			wWaypointsClient.getHideWaypointsKey()
		);

		AbstractSliderButton hideThreshold = new RangedIntSlider(0, 0, 10, btnH,
			() -> Math.max(0, cfg.hideWaypointsDistanceThreshold),
			v -> {
				cfg.hideWaypointsDistanceThreshold = Math.max(0, Math.min(100_000, v));
				wWaypointsClient.saveConfig();
			},
			0,
			1000,
			1,
			v -> Component.literal(Integer.toString(Math.max(0, v))),
			0
		);
		y = addSettingRow(
			y,
			btnH,
			rowGap,
			"Threshold",
			"Used by the Hide Waypoints keybind: while active, hide items farther than this (0 = hide all).",
			hideThreshold
		);

		y += 10;
		y = addHeaderLink(y, "Extras", Page.HOPLITE_EXTRAS);
		y = addKeybindRow(
			y,
			btnH,
			rowGap,
			"Toggle Sneak",
			"Toggles sneak on or off.",
			wWaypointsClient.getToggleSneakKey(),
			() -> {
				if (this.minecraft != null) {
					this.minecraft.setScreen(new ToggleSneakConfigScreen(this));
				}
			}
		);
		y = addKeybindRow(
			y,
			btnH,
			rowGap,
			"Sign GUI popup",
			"Toggles the Sign GUI popup feature on or off.",
			wWaypointsClient.getSignGuiPopupToggleKey()
		);
	}

	private void buildDefaultsLandingPage(int startY, int btnH, int rowGap) {
		int y = startY;
		y = addHeader(y, "Defaults");
		addRowText(y, "Select a Defaults page in the sidebar", "Defaults affect newly created items.", panelLeft + 14, panelWidth - 28, btnH);
	}

	private WwConfig.TypeDefaults defaultsFor(DefaultsKind kind) {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return new WwConfig.TypeDefaults();
		}
		return switch (kind) {
			case SINGLE -> cfg.singleWaypointDefaults;
			case CLUMP -> cfg.clumpDefaults;
			case GROUP -> cfg.groupDefaults;
		};
	}

	private void buildDefaultsTypePage(int startY, int btnH, int rowGap, DefaultsKind kind) {
		int y = startY;
		WwConfig cfg = wWaypointsClient.getConfig();
		WwConfig.TypeDefaults d = defaultsFor(kind);
		String title = "Defaults: " + switch (kind) {
			case SINGLE -> "Single";
			case CLUMP -> "Clumps";
			case GROUP -> "Groups";
		};
		y = addHeader(y, title);

		if (kind == DefaultsKind.GROUP) {
			if (d.displayMode != com.wwaypoints.client.Waypoint.DisplayMode.LABEL_ONLY) {
				d.displayMode = com.wwaypoints.client.Waypoint.DisplayMode.LABEL_ONLY;
				wWaypointsClient.saveConfig();
			}

			y = addHeader(y, "Label");

			com.wwaypoints.client.Waypoint.LabelType stylistLabelType =
				(cfg != null && cfg.defaultLabelType != null && cfg.defaultLabelType != com.wwaypoints.client.Waypoint.LabelType.NONE)
					? cfg.defaultLabelType
					: com.wwaypoints.client.Waypoint.LabelType.INITIAL;
			boolean stylistShowDistance = cfg == null || cfg.showDistance;
			float stylistTotalScale = (cfg != null) ? cfg.iconScale : 1.0f;

			y = addToggleRow(
				y,
				btnH,
				rowGap,
				"Override label stylist",
				"When OFF, uses Label stylist for Label type, Total scale, and Show distance.",
				() -> d.overrideLabelStylist,
				v -> {
					d.overrideLabelStylist = v;
					if (v) {
						if (d.labelType == null || d.labelType == com.wwaypoints.client.Waypoint.LabelType.NONE) {
							d.labelType = stylistLabelType;
						}
						d.showDistance = stylistShowDistance;
						if (d.iconScale == null) {
							d.iconScale = stylistTotalScale;
						}
					}
					wWaypointsClient.saveConfig();
					scheduleDeferredRefresh();
				},
				true
			);

			if (d.overrideLabelStylist) {
				com.wwaypoints.client.Waypoint.LabelType ltValue =
					(d.labelType != null && d.labelType != com.wwaypoints.client.Waypoint.LabelType.NONE)
						? d.labelType
						: com.wwaypoints.client.Waypoint.LabelType.TEXT;
				var labelType = new GlassyDropdown<>(0, 0, 10, btnH,
					List.of(
						com.wwaypoints.client.Waypoint.LabelType.TEXT,
						com.wwaypoints.client.Waypoint.LabelType.ICON,
						com.wwaypoints.client.Waypoint.LabelType.INITIAL
					),
					ltValue,
					v -> switch (v) {
						case TEXT -> "Text";
						case ICON -> "Icon";
						case INITIAL -> "Initial";
						case NONE -> "None";
					},
					v -> {
						d.labelType = v;
						wWaypointsClient.saveConfig();
					}
				);
				y = addSettingRow(y, btnH, rowGap, "Label type", null, labelType);

				y = addToggleRow(
					y,
					btnH,
					rowGap,
					"Show distance",
					"Show distance under group labels.",
					() -> d.showDistance,
					v -> {
						d.showDistance = v;
						wWaypointsClient.saveConfig();
					},
					true
				);

				AbstractSliderButton totalScale = new RangedFloatSlider(0, 0, 10, btnH,
					() -> d.iconScale != null ? d.iconScale : stylistTotalScale,
					v -> {
						d.iconScale = v;
						wWaypointsClient.saveConfig();
					},
					0.5f,
					4.0f,
					0.1f,
					v -> Component.literal(String.format(Locale.ROOT, "%.1f", v)),
					stylistTotalScale
				);
				y = addSettingRow(y, btnH, rowGap, "Total scale", null, totalScale);
			}

			WwConfig.DefaultColorRule crValue = d.colorRule != null ? d.colorRule : WwConfig.DefaultColorRule.FIXED;
			if (crValue == WwConfig.DefaultColorRule.INHERIT) {
				crValue = WwConfig.DefaultColorRule.FIXED;
			}
			var colorRule = new GlassyDropdown<>(0, 0, 10, btnH,
				List.of(WwConfig.DefaultColorRule.FIXED, WwConfig.DefaultColorRule.RANDOM),
				crValue,
				v -> switch (v) {
					case FIXED -> "Fixed";
					case RANDOM -> "Random";
					case INHERIT -> "Fixed";
				},
				v -> {
					d.colorRule = (v == WwConfig.DefaultColorRule.INHERIT) ? WwConfig.DefaultColorRule.FIXED : v;
					wWaypointsClient.saveConfig();
					init();
				}
			);
			y = addSettingRow(y, btnH, rowGap, "Color rule", "How colors are chosen for new group labels.", colorRule);

			if (crValue == WwConfig.DefaultColorRule.FIXED) {
				int pad = 14;
				int innerX = panelLeft + pad;
				int innerW = Math.max(1, panelWidth - pad * 2);
				int controlW = controlWidthForRows();
				int gap = 12;
				int labelW = Math.min(380, Math.max(200, innerW - controlW - gap));
				int controlX = innerX + labelW + gap;
				if (controlX + controlW > panelRight - pad) {
					controlX = panelRight - pad - controlW;
					labelW = Math.max(0, controlX - innerX - gap);
				}
				int labelX = innerX;

				int fixedColorExtra = addRowText(y, "Fixed color", "Pick a fixed color for group labels.", labelX, labelW, btnH);
				Runnable openPicker = () -> {
					if (this.minecraft == null) return;
					this.minecraft.setScreen(new HsvColorPickerScreen(this, Component.literal("Pick Fixed Color"), d.fixedColorRgb, rgb -> {
						d.fixedColorRgb = rgb;
						wWaypointsClient.saveConfig();
					}));
				};

				int sw = Math.min(btnH, 18);
				int swX = controlX + controlW - sw;
				int pickW = Math.max(60, controlW - sw - 6);
				String hex = String.format(Locale.ROOT, "#%06X", d.fixedColorRgb & 0xFFFFFF);
				GlassyButton pick = new GlassyButton(controlX, y, pickW, btnH, Component.literal(hex), openPicker);
				ColorSwatchButton swatch = new ColorSwatchButton(swX, y + (btnH - sw) / 2, sw, () -> d.fixedColorRgb, openPicker);
				addRenderableWidget(pick);
				addRenderableWidget(swatch);
				y += btnH + rowGap + fixedColorExtra;
			}

			y += 10;
			y = addHeader(y, "Properties");
			if (cfg != null) {
				AbstractSliderButton groupCollapseDistanceSlider = new RangedFloatSlider(0, 0, 10, btnH,
					() -> cfg.groupCollapseDistance,
					v -> {
						cfg.groupCollapseDistance = v;
						wWaypointsClient.saveConfig();
					},
					8.0f,
					128.0f,
					1.0f,
					v -> Component.literal(String.format(Locale.ROOT, "%.0f", v)),
					32.0f
				);
				y = addSettingRow(
					y,
					btnH,
					rowGap,
					"Collapse Distance",
					"Beyond this distance, group members collapse into the group label.",
					groupCollapseDistanceSlider
				);
			}
			return;
		}

		com.wwaypoints.client.Waypoint.DisplayMode dmValue = d.displayMode != null ? d.displayMode : com.wwaypoints.client.Waypoint.DisplayMode.BOTH;
		if (dmValue == com.wwaypoints.client.Waypoint.DisplayMode.HIDDEN) {
			dmValue = com.wwaypoints.client.Waypoint.DisplayMode.BOTH;
		}
		boolean labelEnabled = dmValue.includesLabel();
		boolean blockEnabled = dmValue.includesBlock();

		var displayMode = new GlassyDropdown<>(0, 0, 10, btnH,
			List.of(
				com.wwaypoints.client.Waypoint.DisplayMode.BOTH,
				com.wwaypoints.client.Waypoint.DisplayMode.LABEL_ONLY,
				com.wwaypoints.client.Waypoint.DisplayMode.BLOCK_ONLY
			),
			dmValue,
			v -> switch (v) {
				case BOTH -> "Block + Label";
				case LABEL_ONLY -> "Label only";
				case BLOCK_ONLY -> "Block only";
				case HIDDEN -> "Hidden";
			},
			v -> {
				d.displayMode = (v == com.wwaypoints.client.Waypoint.DisplayMode.HIDDEN) ? com.wwaypoints.client.Waypoint.DisplayMode.BOTH : v;
				if (v != null && v.includesLabel() && (d.labelType == null || d.labelType == com.wwaypoints.client.Waypoint.LabelType.NONE)) {
					d.labelType = com.wwaypoints.client.Waypoint.LabelType.INITIAL;
				}
				wWaypointsClient.saveConfig();
				init();
			}
		);

		y += 10;
		y = addHeader(y, "Properties");
		y = addSettingRow(y, btnH, rowGap, "Display mode", "How new items render in-world.", displayMode);

		WwConfig.DefaultColorRule crValue = d.colorRule != null ? d.colorRule : WwConfig.DefaultColorRule.RANDOM;
		if (crValue == WwConfig.DefaultColorRule.INHERIT) {
			crValue = WwConfig.DefaultColorRule.FIXED;
		}
		var colorRule = new GlassyDropdown<>(0, 0, 10, btnH,
			List.of(WwConfig.DefaultColorRule.FIXED, WwConfig.DefaultColorRule.RANDOM),
			crValue,
			v -> switch (v) {
				case FIXED -> "Fixed";
				case RANDOM -> "Random";
				case INHERIT -> "Fixed";
			},
			v -> {
				d.colorRule = (v == WwConfig.DefaultColorRule.INHERIT) ? WwConfig.DefaultColorRule.FIXED : v;
				wWaypointsClient.saveConfig();
				init();
			}
		);
		y = addSettingRow(y, btnH, rowGap, "Color rule", "How colors are chosen for new items.", colorRule);

		if (crValue == WwConfig.DefaultColorRule.FIXED) {
			int pad = 14;
			int innerX = panelLeft + pad;
			int innerW = Math.max(1, panelWidth - pad * 2);
			int controlW = controlWidthForRows();
			int gap = 12;
			int labelW = Math.min(380, Math.max(200, innerW - controlW - gap));
			int controlX = innerX + labelW + gap;
			if (controlX + controlW > panelRight - pad) {
				controlX = panelRight - pad - controlW;
				labelW = Math.max(0, controlX - innerX - gap);
			}
			int labelX = innerX;

			int fixedColorExtra = addRowText(y, "Fixed color", "Pick a fixed color for new items.", labelX, labelW, btnH);
			Runnable openPicker = () -> {
				if (this.minecraft == null) return;
				this.minecraft.setScreen(new HsvColorPickerScreen(this, Component.literal("Pick Fixed Color"), d.fixedColorRgb, rgb -> {
					d.fixedColorRgb = rgb;
					wWaypointsClient.saveConfig();
				}));
			};

			int sw = Math.min(btnH, 18);
			int swX = controlX + controlW - sw;
			int pickW = Math.max(60, controlW - sw - 6);
			String hex = String.format(Locale.ROOT, "#%06X", d.fixedColorRgb & 0xFFFFFF);
			GlassyButton pick = new GlassyButton(controlX, y, pickW, btnH, Component.literal(hex), openPicker);
			ColorSwatchButton swatch = new ColorSwatchButton(swX, y + (btnH - sw) / 2, sw, () -> d.fixedColorRgb, openPicker);
			addRenderableWidget(pick);
			addRenderableWidget(swatch);
			putTip(pick, "Pick the fixed color for new items.");
			putTip(swatch, "Pick the fixed color for new items.");
			y += btnH + rowGap + fixedColorExtra;
		}

		if (kind == DefaultsKind.CLUMP && cfg != null) {
			y = addToggleRow(
				y,
				btnH,
				rowGap,
				"Edit clumps by default",
				"When ON, clumps open in the clump editor by default.",
				() -> cfg.clumpEditDefault,
				v -> {
					cfg.clumpEditDefault = v;
					wWaypointsClient.saveConfig();
				},
				true
			);
		}

		y += 10;
		y = addHeader(y, "Label");

		com.wwaypoints.client.Waypoint.LabelType stylistLabelType =
			(cfg != null && cfg.defaultLabelType != null && cfg.defaultLabelType != com.wwaypoints.client.Waypoint.LabelType.NONE)
				? cfg.defaultLabelType
				: com.wwaypoints.client.Waypoint.LabelType.INITIAL;
		boolean stylistShowDistance = cfg == null || cfg.showDistance;
		float stylistTotalScale = (cfg != null) ? cfg.iconScale : 1.0f;

		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Override label stylist",
			labelEnabled
				? "When OFF, uses Label stylist for Label type, Total scale, and Show distance."
				: "Disabled: Display mode does not include labels.",
			() -> d.overrideLabelStylist,
			v -> {
				d.overrideLabelStylist = v;
				if (v) {
					if (d.labelType == null || d.labelType == com.wwaypoints.client.Waypoint.LabelType.NONE) {
						d.labelType = stylistLabelType;
					}
					d.showDistance = stylistShowDistance;
					if (d.iconScale == null) {
						d.iconScale = stylistTotalScale;
					}
				}
				wWaypointsClient.saveConfig();
				scheduleDeferredRefresh();
			},
			labelEnabled
		);

		if (labelEnabled && d.overrideLabelStylist) {
			com.wwaypoints.client.Waypoint.LabelType ltValue =
				(d.labelType != null && d.labelType != com.wwaypoints.client.Waypoint.LabelType.NONE)
					? d.labelType
					: com.wwaypoints.client.Waypoint.LabelType.INITIAL;

			var labelType = new GlassyDropdown<>(0, 0, 10, btnH,
				List.of(
					com.wwaypoints.client.Waypoint.LabelType.TEXT,
					com.wwaypoints.client.Waypoint.LabelType.ICON,
					com.wwaypoints.client.Waypoint.LabelType.INITIAL
				),
				ltValue,
				v -> switch (v) {
					case TEXT -> "Text";
					case ICON -> "Icon";
					case INITIAL -> "Initial";
					case NONE -> "None";
				},
				v -> {
					d.labelType = v;
					wWaypointsClient.saveConfig();
				}
			);
			y = addSettingRow(y, btnH, rowGap, "Label type", "Only used when Display mode includes labels.", labelType);

			y = addToggleRow(
				y,
				btnH,
				rowGap,
				"Show distance",
				"Show distance under labels.",
				() -> d.showDistance,
				v -> {
					d.showDistance = v;
					wWaypointsClient.saveConfig();
				},
				true
			);

			AbstractSliderButton totalScale = new RangedFloatSlider(0, 0, 10, btnH,
				() -> d.iconScale != null ? d.iconScale : stylistTotalScale,
				v -> {
					d.iconScale = v;
					wWaypointsClient.saveConfig();
				},
				0.5f,
				4.0f,
				0.1f,
				v -> Component.literal(String.format(Locale.ROOT, "%.1f", v)),
				stylistTotalScale
			);
			y = addSettingRow(y, btnH, rowGap, "Total scale", null, totalScale);

			if ((kind == DefaultsKind.SINGLE || kind == DefaultsKind.CLUMP) && cfg != null) {
				float globalLabelHeight = cfg.labelEyeOffset;
				AbstractSliderButton labelHeight = new DefaultRangedFloatSlider(0, 0, 10, btnH,
					() -> d.labelEyeOffset,
					v -> {
						if (v == null || Math.abs(v - globalLabelHeight) < 0.01f) {
							d.labelEyeOffset = null;
						} else {
							d.labelEyeOffset = v;
						}
						wWaypointsClient.saveConfig();
					},
					0.0f,
					10.0f,
					0.1f,
					v -> Component.literal(String.format(Locale.ROOT, "%.1f", v)),
					globalLabelHeight
				);
				y = addSettingRow(y, btnH, rowGap, "Label height", "Overrides the global Label height for this type.", labelHeight);

				float rawGlobalFadeStart = cfg.labelFadeStartBlocks != null ? cfg.labelFadeStartBlocks : 0.0f;
				float rawGlobalFadeEnd = cfg.labelFadeEndBlocks != null ? cfg.labelFadeEndBlocks : 0.0f;
				float globalFadeStart = Math.max(rawGlobalFadeStart, rawGlobalFadeEnd);
				float globalFadeEnd = Math.min(rawGlobalFadeStart, rawGlobalFadeEnd);

				GlassyRangeSlider labelFade = new GlassyRangeSlider(0, 0, 10, btnH,
					0.0f,
					10.0f,
					0.1f,
					2.0f,
					() -> d.labelFadeStartBlocks != null ? d.labelFadeStartBlocks : globalFadeStart,
					() -> d.labelFadeEndBlocks != null ? d.labelFadeEndBlocks : globalFadeEnd,
					(start, end) -> {
						boolean matchesDefault = Math.abs(start - globalFadeStart) < 0.05f && Math.abs(end - globalFadeEnd) < 0.05f;
						if (matchesDefault) {
							d.labelFadeStartBlocks = null;
							d.labelFadeEndBlocks = null;
						} else {
							d.labelFadeStartBlocks = start;
							d.labelFadeEndBlocks = end;
						}
						wWaypointsClient.saveConfig();
					},
					() -> {
						float start = d.labelFadeStartBlocks != null ? d.labelFadeStartBlocks : globalFadeStart;
						float end = d.labelFadeEndBlocks != null ? d.labelFadeEndBlocks : globalFadeEnd;
						return Component.literal(String.format(Locale.ROOT, "Start %.1f  End %.1f", start, end));
					},
					() -> globalFadeStart,
					() -> globalFadeEnd
				);
				y = addSettingRow(y, btnH, rowGap, "Label fade range", "Fade labels when close (blocks). Set where fade starts and ends.", labelFade);
			}
		}

		y += 10;
		y = addHeader(y, "Block");

		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Block through walls",
			blockEnabled ? "Only affects block rendering." : "Disabled: Display mode does not include blocks.",
			() -> d.blockThroughWalls,
			v -> {
				d.blockThroughWalls = v;
				wWaypointsClient.saveConfig();
			},
			blockEnabled
		);

		int globalOutlineOpacity = cfg != null ? cfg.outlineOpacityPercent : 100;
		int globalFillOpacity = cfg != null ? cfg.fillOpacityPercent : 25;
		DefaultPercentSlider outlineOpacity = new DefaultPercentSlider(0, 0, 10, btnH,
			() -> d.outlineOpacityPercent,
			() -> globalOutlineOpacity,
			v -> {
				d.outlineOpacityPercent = v;
				wWaypointsClient.saveConfig();
			},
			v -> Component.literal(v + "%")
		);
		outlineOpacity.active = blockEnabled;
		y = addSettingRow(y, btnH, rowGap, "Outline opacity", blockEnabled ? null : "Disabled: Display mode does not include blocks.", outlineOpacity);

		DefaultPercentSlider fillOpacity = new DefaultPercentSlider(0, 0, 10, btnH,
			() -> d.fillOpacityPercent,
			() -> globalFillOpacity,
			v -> {
				d.fillOpacityPercent = v;
				wWaypointsClient.saveConfig();
			},
			v -> Component.literal(v + "%")
		);
		fillOpacity.active = blockEnabled;
		y = addSettingRow(y, btnH, rowGap, "Fill opacity", blockEnabled ? null : "Disabled: Display mode does not include blocks.", fillOpacity);

		DefaultRangedFloatSlider outlineThickness = new DefaultRangedFloatSlider(0, 0, 10, btnH,
			() -> d.outlineThickness,
			v -> {
				d.outlineThickness = v;
				wWaypointsClient.saveConfig();
			},
			0.0f,
			10.0f,
			0.5f,
			v -> Component.literal(String.format(Locale.ROOT, "%.1f", v)),
			2.0f
		);
		outlineThickness.active = blockEnabled;
		y = addSettingRow(y, btnH, rowGap, "Outline thickness", blockEnabled ? null : "Disabled: Display mode does not include blocks.", outlineThickness);
	}

	private void buildQuickControlsPage(int startY, int btnH, int rowGap) {
		int y = startY;
		y = addHeader(y, "Quick Settings");

		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}

		int pad = 14;
		int introExtra = addRowText(y, "Choose which overrides appear in the waypoint editor", "Unchecked controls are hidden in the waypoint editor.", panelLeft + pad, panelWidth - pad * 2, btnH);
		y += btnH + rowGap + 6 + introExtra;

		y += 6;

		y = addHeader(y, "Label");
		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Label Scale",
			"Quick override in the waypoint editor.",
			() -> cfg.perWaypointEditor.quickLabelScale,
			v -> {
				cfg.perWaypointEditor.quickLabelScale = v;
				wWaypointsClient.saveConfig();
			},
			true
		);

		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Show Distance",
			"Quick override in the waypoint editor.",
			() -> cfg.perWaypointEditor.quickShowDistance,
			v -> {
				cfg.perWaypointEditor.quickShowDistance = v;
				wWaypointsClient.saveConfig();
			},
			true
		);

		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Label Fade Range",
			"Quick override in the waypoint editor.",
			() -> cfg.perWaypointEditor.quickLabelFadeRange == null || cfg.perWaypointEditor.quickLabelFadeRange,
			v -> {
				cfg.perWaypointEditor.quickLabelFadeRange = v;
				wWaypointsClient.saveConfig();
			},
			true
		);

		y += 6;

		y = addHeader(y, "Block");
		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Render Through Walls",
			"Quick override in the waypoint editor.",
			() -> cfg.perWaypointEditor.quickBlockThroughWalls,
			v -> {
				cfg.perWaypointEditor.quickBlockThroughWalls = v;
				wWaypointsClient.saveConfig();
			},
			true
		);

		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Outline Thickness",
			"Quick override in the waypoint editor.",
			() -> cfg.perWaypointEditor.quickOutlineThickness,
			v -> {
				cfg.perWaypointEditor.quickOutlineThickness = v;
				wWaypointsClient.saveConfig();
			},
			true
		);
	}

	private void buildTemplatesEmbeddedPage(int startY, int btnH, int rowGap) {
		int y = startY;
		y = addHeader(y, "Templates");

		templates = new ArrayList<>(com.wwaypoints.client.WaypointTemplates.all());
		if (templatesSelectedIdx >= templates.size()) {
			templatesSelectedIdx = -1;
		}

		int listY = y + 4;
		int listH = Math.max(40, (contentBottom - listY) - (btnH + rowGap + 2));
		templatesRowH = Math.max(18, btnH + 6);
		templatesVisibleRows = Math.max(1, listH / templatesRowH);
		int maxRow = Math.max(0, templates.size() - templatesVisibleRows);
		templatesScrollRow = Mth.clamp(templatesScrollRow, 0, maxRow);

		templatesListX = panelLeft;
		templatesListY = listY;
		templatesListW = panelWidth;
		templatesListH = listH;

		int btnY = templatesListY + templatesListH + rowGap;
		int btnW = 92;
		int btnGap = 6;
		GlassyButton rename = new GlassyButton(panelLeft, btnY, btnW, btnH, Component.literal("Rename"), this::renameSelectedTemplate);
		addRenderableWidget(rename);

		GlassyButton editGroup = new GlassyButton(panelLeft + (btnW + btnGap), btnY, btnW, btnH, Component.literal("Edit"), this::editSelectedTemplateGroup);
		addRenderableWidget(editGroup);

		GlassyButton delete = new GlassyButton(panelLeft + (btnW + btnGap) * 2, btnY, btnW, btnH, Component.literal("Delete"), this::deleteSelectedTemplate, true, GlassyButton.Style.DANGER);
		addRenderableWidget(delete);

		boolean ok = templatesSelectedIdx >= 0 && templatesSelectedIdx < templates.size();
		rename.active = ok;
		editGroup.active = ok;
		delete.active = ok;
	}

	private boolean isMouseOverTemplatesList(double mouseX, double mouseY) {
		return page == Page.TEMPLATES
			&& templatesListW > 0 && templatesListH > 0
			&& mouseX >= templatesListX && mouseX <= templatesListX + templatesListW
			&& mouseY >= templatesListY && mouseY <= templatesListY + templatesListH;
	}

	private int templatesIndexAt(double mouseX, double mouseY) {
		if (!isMouseOverTemplatesList(mouseX, mouseY) || templatesRowH <= 0) {
			return -1;
		}
		int row = (int) ((mouseY - templatesListY) / templatesRowH);
		if (row < 0 || row >= templatesVisibleRows) return -1;
		int idx = templatesScrollRow + row;
		return idx >= 0 && idx < templates.size() ? idx : -1;
	}

	private com.wwaypoints.client.WaypointTemplates.Template selectedTemplate() {
		return (templatesSelectedIdx >= 0 && templatesSelectedIdx < templates.size()) ? templates.get(templatesSelectedIdx) : null;
	}

	private void applySelectedTemplate() {
		com.wwaypoints.client.WaypointTemplates.Template t = selectedTemplate();
		if (t == null) return;
		if (wWaypointsClient.applyTemplate(t)) {
			String name = t.name != null ? t.name : "Template";
			showStatus(Component.literal("Template applied: " + name), ChatFormatting.GREEN);
		} else {
			showStatus(Component.literal("Cannot apply template: waypoints in the way"), ChatFormatting.RED);
		}
	}

	private void renameSelectedTemplate() {
		com.wwaypoints.client.WaypointTemplates.Template t = selectedTemplate();
		if (t == null || t.name == null || this.minecraft == null) return;
		this.minecraft.setScreen(new TemplateRenameScreen(this, t.name, newName -> {
			if (newName != null && !newName.isBlank()) {
				com.wwaypoints.client.WaypointTemplates.renameTemplate(t.name, newName);
			}
		}));
	}

	private void editSelectedTemplateGroup() {
		com.wwaypoints.client.WaypointTemplates.Template t = selectedTemplate();
		if (t == null || t.name == null || this.minecraft == null) return;
		this.minecraft.setScreen(new TemplateGroupSettingsScreen(this, t.name, () -> {
			if (this.minecraft != null) {
				this.minecraft.setScreen(this);
			}
		}));
	}

	private void deleteSelectedTemplate() {
		com.wwaypoints.client.WaypointTemplates.Template t = selectedTemplate();
		if (t == null || t.name == null || this.minecraft == null) return;
		Screen prev = this;
		this.minecraft.setScreen(new ConfirmScreen(confirmed -> {
			Minecraft mc = Minecraft.getInstance();
			if (confirmed) {
				com.wwaypoints.client.WaypointTemplates.deleteTemplate(t.name);
				templatesSelectedIdx = -1;
			}
			if (mc != null) {
				mc.setScreen(prev);
			}
		}, Component.literal("Delete template?"), Component.literal("This cannot be undone.")));
	}

	private void openTemplatesContextMenu(int x, int y) {
		closeTemplatesContextMenu();
		if (selectedTemplate() == null) {
			return;
		}
		templatesContextMenuOpen = true;
		templatesContextMenuX = x;
		templatesContextMenuY = y;
		templatesContextMenuActions.clear();
		templatesContextMenuActions.add(new TemplatesContextAction("Rename", false, this::renameSelectedTemplate));
		templatesContextMenuActions.add(new TemplatesContextAction("Edit", false, this::editSelectedTemplateGroup));
		templatesContextMenuActions.add(new TemplatesContextAction("Delete", true, this::deleteSelectedTemplate));
	}

	private void closeTemplatesContextMenu() {
		templatesContextMenuOpen = false;
		templatesContextMenuActions.clear();
	}

	private int templatesContextMenuWidth() {
		int width = 0;
		for (TemplatesContextAction a : templatesContextMenuActions) {
			if (a != null) {
				width = Math.max(width, this.font.width(a.label));
			}
		}
		return Math.max(120, width + 16);
	}

	private int templatesContextMenuHeight() {
		int pad = 4;
		int rowH = 18;
		return pad * 2 + templatesContextMenuActions.size() * rowH;
	}

	private int templatesContextMenuLeft() {
		int width = templatesContextMenuWidth();
		int minX = templatesListX;
		int maxX = templatesListX + templatesListW - width;
		return Math.min(Math.max(templatesContextMenuX, minX), Math.max(minX, maxX));
	}

	private int templatesContextMenuTop() {
		int height = templatesContextMenuHeight();
		int bottom = templatesListY + templatesListH;
		int desiredTop = templatesContextMenuY;
		if (desiredTop + height > bottom) {
			desiredTop = templatesContextMenuY - height;
		}
		int minY = templatesListY;
		int maxY = bottom - height;
		return Math.min(Math.max(desiredTop, minY), Math.max(minY, maxY));
	}

	private int templatesIndexForDrag(double mouseY) {
		if (page != Page.TEMPLATES || templatesRowH <= 0 || templatesListW <= 0 || templatesListH <= 0 || templates.isEmpty()) {
			return -1;
		}
		int row = (int) ((mouseY - templatesListY) / templatesRowH);
		row = Mth.clamp(row, 0, Math.max(0, templatesVisibleRows - 1));
		int idx = templatesScrollRow + row;
		return Mth.clamp(idx, 0, templates.size() - 1);
	}

	private void moveSelectedTemplateToIndex(int toIdx) {
		com.wwaypoints.client.WaypointTemplates.Template t = selectedTemplate();
		if (t == null || t.name == null || t.name.isBlank()) {
			return;
		}
		int fromIdx = templatesSelectedIdx;
		toIdx = Mth.clamp(toIdx, 0, templates.size() - 1);
		if (fromIdx < 0 || fromIdx >= templates.size() || fromIdx == toIdx) {
			return;
		}
		com.wwaypoints.client.WaypointTemplates.moveTemplateToIndex(t.name, toIdx);
		java.util.ArrayList<com.wwaypoints.client.WaypointTemplates.Template> next = new java.util.ArrayList<>(templates);
		com.wwaypoints.client.WaypointTemplates.Template moved = next.remove(fromIdx);
		next.add(toIdx, moved);
		templates = next;
		templatesSelectedIdx = toIdx;
	}

	private void maybeAutoScrollTemplatesForDrag(double mouseY) {
		if (templates.isEmpty() || templatesVisibleRows <= 0) {
			return;
		}
		int maxRow = Math.max(0, templates.size() - templatesVisibleRows);
		int edge = 10;
		if (mouseY <= templatesListY + edge && templatesScrollRow > 0) {
			templatesScrollRow = Math.max(0, templatesScrollRow - 1);
		} else if (mouseY >= (templatesListY + templatesListH - edge) && templatesScrollRow < maxRow) {
			templatesScrollRow = Math.min(maxRow, templatesScrollRow + 1);
		}
	}

	private boolean isMouseOverTemplatesContextMenu(double mouseX, double mouseY) {
		if (!templatesContextMenuOpen || templatesContextMenuActions.isEmpty()) {
			return false;
		}
		int menuX = templatesContextMenuLeft();
		int menuY = templatesContextMenuTop();
		int width = templatesContextMenuWidth();
		int height = templatesContextMenuHeight();
		return mouseX >= menuX && mouseX <= menuX + width && mouseY >= menuY && mouseY <= menuY + height;
	}

	private boolean handleTemplatesContextMenuClick(double mouseX, double mouseY) {
		if (!templatesContextMenuOpen || templatesContextMenuActions.isEmpty()) {
			return false;
		}
		if (!isMouseOverTemplatesContextMenu(mouseX, mouseY)) {
			return false;
		}
		int rowH = 18;
		int pad = 4;
		int idx = (int) ((mouseY - templatesContextMenuTop() - pad) / rowH);
		if (idx < 0 || idx >= templatesContextMenuActions.size()) {
			return true;
		}
		TemplatesContextAction action = templatesContextMenuActions.get(idx);
		if (action != null && action.action != null) {
			action.action.run();
		}
		closeTemplatesContextMenu();
		return true;
	}

	private void renderTemplatesContextMenu(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		if (page != Page.TEMPLATES || !templatesContextMenuOpen || templatesContextMenuActions.isEmpty()) {
			return;
		}
		int menuX = templatesContextMenuLeft();
		int menuY = templatesContextMenuTop();
		int width = templatesContextMenuWidth();
		int height = templatesContextMenuHeight();
		guiGraphics.fill(menuX, menuY, menuX + width, menuY + height, 0xE0101010);
		guiGraphics.fill(menuX, menuY, menuX + width, menuY + 1, GlassyTheme.ACCENT);
		guiGraphics.fill(menuX, menuY + height - 1, menuX + width, menuY + height, GlassyTheme.ACCENT);

		int pad = 4;
		int rowH = 18;
		int rowY = menuY + pad;
		for (int i = 0; i < templatesContextMenuActions.size(); i++) {
			TemplatesContextAction action = templatesContextMenuActions.get(i);
			boolean hovered = mouseX >= menuX && mouseX <= menuX + width && mouseY >= rowY && mouseY <= rowY + rowH;
			if (hovered) {
				guiGraphics.fill(menuX + 1, rowY, menuX + width - 1, rowY + rowH, 0x2A4C9AFF);
			}
			int color = action != null && action.destructive ? 0xFFDD6B6B : 0xFFE6E6E6;
			String label = action != null ? action.label : "";
			guiGraphics.drawString(this.font, Component.literal(label), menuX + 8, rowY + 5, color, false);
			rowY += rowH;
		}
	}

	private void renderTemplatesList(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		if (templatesListW <= 0 || templatesListH <= 0) {
			return;
		}

		guiGraphics.fill(templatesListX, templatesListY, templatesListX + templatesListW, templatesListY + templatesListH, GlassyTheme.CONTROL_BG_DISABLED);
		guiGraphics.renderOutline(templatesListX, templatesListY, templatesListW, templatesListH, GlassyTheme.PANEL_BORDER);

		if (templates.isEmpty()) {
			guiGraphics.drawCenteredString(this.font, Component.literal("No templates yet"), templatesListX + templatesListW / 2, templatesListY + templatesListH / 2 - 4, TEXT_SUBTLE);
			return;
		}

		int end = Math.min(templates.size(), templatesScrollRow + templatesVisibleRows);
		for (int i = templatesScrollRow; i < end; i++) {
			int rowY = templatesListY + (i - templatesScrollRow) * templatesRowH;
			boolean hovered = isMouseOverTemplatesList(mouseX, mouseY) && mouseY >= rowY && mouseY <= rowY + templatesRowH;
			boolean selected = i == templatesSelectedIdx;
			int bg = selected ? GlassyTheme.ROW_SELECTED_BG : hovered ? GlassyTheme.ROW_HOVER_BG : 0;
			if (bg != 0) {
				guiGraphics.fill(templatesListX + 1, rowY, templatesListX + templatesListW - 1, rowY + templatesRowH, bg);
			}
			if (selected) {
				guiGraphics.fill(templatesListX + 1, rowY, templatesListX + 3, rowY + templatesRowH, GlassyTheme.ROW_SELECTED_STRIP);
			}

			com.wwaypoints.client.WaypointTemplates.Template t = templates.get(i);
			if (t == null) continue;
			String iconId = t.group != null ? (t.group.iconId != null ? t.group.iconId : "minecraft:grass_block") : "minecraft:grass_block";
			int iconX = templatesListX + 4;
			int iconY = rowY + Math.max(2, (templatesRowH - 16) / 2);
			com.wwaypoints.client.WaypointIcons.renderIcon(guiGraphics, iconId, iconX, iconY);

			int count = t.members != null ? t.members.size() : 0;
			String name = t.name != null ? t.name : "Template";
			String countText = count + " wp";
			int countW = this.font.width(countText);

			int textX = templatesListX + 26;
			int textY = rowY + Math.max(2, (templatesRowH - 8) / 2);
			int maxNameW = Math.max(0, templatesListW - 6 - countW - (textX - templatesListX) - 6);
			String drawName = name;
			if (this.font.width(name) > maxNameW && maxNameW > this.font.width("…")) {
				drawName = this.font.plainSubstrByWidth(name, maxNameW - this.font.width("…")) + "…";
			}
			guiGraphics.drawString(this.font, Component.literal(drawName), textX, textY, GlassyTheme.TEXT, false);
			guiGraphics.drawString(this.font, Component.literal(countText), templatesListX + templatesListW - 6 - countW, textY, TEXT_SUBTLE, false);
		}

		if (templates.size() > templatesVisibleRows) {
			int trackX = templatesListX + templatesListW - 3;
			int trackY0 = templatesListY + 1;
			int trackY1 = templatesListY + templatesListH - 1;
			int trackH = trackY1 - trackY0;
			int thumbH = Math.max(18, (int) Math.round((double) templatesVisibleRows / (double) templates.size() * trackH));
			int maxRow = Math.max(1, templates.size() - templatesVisibleRows);
			int thumbY = trackY0 + (int) Math.round((templatesScrollRow / (double) maxRow) * (trackH - thumbH));
			guiGraphics.fill(trackX, trackY0, trackX + 2, trackY1, 0x3FFFFFFF);
			guiGraphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xB0FFFFFF);
		}
	}

	private void buildHoplitePage(int startY, int btnH, int rowGap) {
		int y = startY;
		y = addHeader(y, "Hoplite");
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}

		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Enable Hoplite features",
			"Master switch for Hoplite-related waypoints and tagging.",
			() -> cfg.hopliteEnabled,
			v -> {
				cfg.hopliteEnabled = v;
				wWaypointsClient.saveConfig();
				scheduleDeferredRefresh();
			},
			true
		);

		if (!cfg.hopliteEnabled) {
			return;
		}

		y = addHeader(y, "Party Link");
		y = addToggleRowWithButton(
			y,
			btnH,
			rowGap,
			"Enable Party Link [BETA]",
			"Allows Party Link to be started. This feature is in beta and does not start a session by itself.",
			() -> cfg.partyLinkEnabled,
			v -> {
				if (v && !cfg.partyLinkEnabled && this.minecraft != null) {
					this.minecraft.setScreen(new PartyLinkEnableConfirmScreen(this, () -> {
						cfg.partyLinkEnabled = true;
						wWaypointsClient.saveConfig();
					}));
					return;
				}
				if (!v) {
					wWaypointsClient.getPartyLinkSync().stopSession(Minecraft.getInstance());
				}
				cfg.partyLinkEnabled = v;
				wWaypointsClient.saveConfig();
			},
			true,
			"Configure",
			() -> {
				if (this.minecraft != null) {
					this.minecraft.setScreen(new PartyLinkSettingsScreen(this));
				}
			}
		);
		y += 10;

		y = addHeader(y, "Auto supply drop");
		y = addToggleRowWithButton(
			y,
			btnH,
			rowGap,
			"Create waypoints",
			"Automatically creates supply drop waypoints.",
			() -> cfg.hopliteAutoSupplyDropWaypoints,
			v -> {
				cfg.hopliteAutoSupplyDropWaypoints = v;
				wWaypointsClient.saveConfig();
			},
			true,
			"Configure",
			() -> {
				if (this.minecraft != null) {
					this.minecraft.setScreen(new HopliteAppearanceScreen(this, HopliteAppearanceScreen.Kind.SUPPLY_DROP));
				}
			}
		);
		y += 10;

		y = addHeader(y, "Auto pick");
		y = addToggleRowWithButton(
			y,
			btnH,
			rowGap,
			"Create waypoints",
			"Creates a waypoint when you auto-pick an item.",
			() -> cfg.hopliteAutoPickCreatesWaypoint,
			v -> {
				cfg.hopliteAutoPickCreatesWaypoint = v;
				wWaypointsClient.saveConfig();
			},
			true,
			"Configure",
			() -> {
				if (this.minecraft != null) {
					this.minecraft.setScreen(new HopliteAppearanceScreen(this, HopliteAppearanceScreen.Kind.AUTO_PICK));
				}
			}
		);
	}

	private void buildHopliteExtrasPage(int startY, int btnH, int rowGap) {
		int y = startY;
		y = addHeader(y, "Extras");
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}

		y = addToggleRowWithButton(
			y,
			btnH,
			rowGap,
			"Toggle Sneak Improvements",
			"Improvements to toggle sneak.",
			() -> cfg.toggleSneakImprovements,
			v -> {
				cfg.toggleSneakImprovements = v;
				wWaypointsClient.saveConfig();
			},
			true,
			"Configure",
			() -> {
				if (this.minecraft != null) {
					this.minecraft.setScreen(new ToggleSneakConfigScreen(this));
				}
			}
		);
		y = addToggleRowWithKeybindButton(
			y,
			btnH,
			rowGap,
			"Sign GUI popup",
			"When OFF, placing signs will not open the sign editor.",
			() -> cfg.signGuiPopup,
			v -> {
				cfg.signGuiPopup = v;
				wWaypointsClient.saveConfig();
			},
			true,
			wWaypointsClient.getSignGuiPopupToggleKey()
		);
		y = addToggleRow(
			y,
			btnH,
			rowGap,
			"Show hidden potion effects (HUD)",
			"When ON, effects with hideParticles=true still show on the HUD.",
			() -> cfg.showHiddenPotionEffectsOnHud,
			v -> {
				cfg.showHiddenPotionEffectsOnHud = v;
				wWaypointsClient.saveConfig();
			},
			true
		);
	}

	private void buildImportPage(int startY, int btnH, int rowGap) {
		int y = startY;
		y = addHeader(y, "Waypoints");
		GlassyButton wwaypointsIo = new GlassyButton(0, 0, 10, btnH, Component.literal("Open"), () -> {
			if (this.minecraft != null) {
				this.minecraft.setScreen(new WwImportExportScreen(this));
			}
		});
		y = addSettingRow(
			y,
			btnH,
			rowGap,
			"wWaypoints",
			"Import/export your wWaypoints data to .wwaypoint files or clipboard.",
			wwaypointsIo
		);
		putTip(wwaypointsIo, "Exports current world or all worlds.", "Imports from clipboard or file.");

		GlassyButton otherWorld = new GlassyButton(0, 0, 10, btnH, Component.literal("Open"), () -> {
			if (this.minecraft != null) {
				this.minecraft.setScreen(new WwImportFromWorldScreen(this));
			}
		});
		y = addSettingRow(
			y,
			btnH,
			rowGap,
			"From Another World",
			"Import waypoints from a different world/server into the current one.",
			otherWorld
		);

		GlassyButton xaeroImport = new GlassyButton(0, 0, 10, btnH, Component.literal("Open"), () -> {
			if (this.minecraft != null) {
				this.minecraft.setScreen(new com.wwaypoints.importers.xaero.XaeroImportScreen(this));
			}
		});
		y = addSettingRow(y, btnH, rowGap, "Xaero's Minimap", "Imports Xaero minimap waypoints (xaero/minimap or mods/XaeroWaypoints).", xaeroImport);
		putTip(xaeroImport, "Read-only: does not modify Xaero files.");

		y += 10;
		y = addHeader(y, "Settings");

		GlassyButton exportSettings = new GlassyButton(0, 0, 10, btnH, Component.literal("Save"), this::exportConfigToFile);
		y = addSettingRow(
			y,
			btnH,
			rowGap,
			"Export settings",
			"Saves all settings/defaults/pinned icons to a .wsettings file.",
			exportSettings
		);

		GlassyButton importSettings = new GlassyButton(0, 0, 10, btnH, Component.literal("Open"), this::importConfigFromFile);
		y = addSettingRow(
			y,
			btnH,
			rowGap,
			"Import settings",
			"Loads settings/defaults/pinned icons from a .wsettings file.",
			importSettings
		);
	}

	private void buildWaypointLabelStylistPage(int startY, int rowH, int rowGap) {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}

		restoreStylistPreviewColorFromConfig(cfg);

		int padOuter = 10;
		int gap = 12;
		int rightPad = 10;

		stylistLeftX = panelLeft + padOuter;
		stylistLeftY = startY;
		stylistLeftH = Math.max(1, contentBottom - startY);
		int availableW = Math.max(1, (panelRight - rightPad) - stylistLeftX);
		boolean compactPreviewLayout = availableW < 860;
		int rightMinW = compactPreviewLayout ? 150 : 200;
		int rightMaxW = compactPreviewLayout ? 220 : 300;
		int leftMinW = compactPreviewLayout ? 320 : 460;
		int rightW = Mth.clamp((int) Math.round(availableW * 0.25), rightMinW, rightMaxW);
		int leftW = availableW - gap - rightW;
		if (leftW < leftMinW) {
			rightW = Math.max(rightMinW, availableW - gap - leftMinW);
			leftW = Math.max(1, availableW - gap - rightW);
		}
		stylistLeftW = Math.max(1, leftW);

		stylistRightX = stylistLeftX + stylistLeftW + gap;
		stylistRightY = stylistLeftY;
		stylistRightH = stylistLeftH;
		stylistRightW = Math.max(1, (panelRight - rightPad) - stylistRightX);

		stylistLeftScroll = 0.0;
		stylistLeftScrollWidgets.clear();
		stylistLeftScrollBaseYByWidget.clear();
		stylistLeftScrollDesiredVisible.clear();
		stylistLeftScrollDesiredActive.clear();
		stylistLeftScrollTop = stylistLeftY + 24;
		stylistLeftScrollBottom = stylistLeftY + stylistLeftH - 6;
		stylistLeftScrollContentBottom = stylistLeftScrollTop;

		int pad = 12;
		int innerX = stylistLeftX + pad;
		int innerW = Math.max(1, stylistLeftW - pad * 2);
		int gapRow = 10;
		int controlW = Math.min(260, Math.max(160, (int) Math.round(innerW * 0.42)));
		int labelW = Math.min(320, Math.max(180, innerW - controlW - gapRow));
		int controlX = innerX + labelW + gapRow;
		if (controlX + controlW > stylistLeftX + stylistLeftW - pad) {
			controlX = stylistLeftX + stylistLeftW - pad - controlW;
			labelW = Math.max(0, controlX - innerX - gapRow);
		}
		stylistCompactRows = innerW < 470 || labelW < 150;
		if (stylistCompactRows) {
			controlW = innerW;
			controlX = innerX;
			labelW = innerW;
		}
		stylistRowGap = gapRow;
		stylistRowLabelX = innerX;
		stylistRowLabelW = labelW;
		stylistRowControlX = controlX;
		stylistRowControlW = controlW;
		int labelX = stylistRowLabelX;

		int y = stylistLeftY + 34;

		y = addStylistSectionHeader(y, "Scaling", labelX, innerW);

		AbstractSliderButton totalScale = new RangedFloatSlider(0, 0, 10, rowH,
			() -> cfg.iconScale,
			v -> {
				cfg.iconScale = v;
				saveAfterStylistChange();
			},
			0.5f,
			4.0f,
			0.1f,
			v -> Component.literal(String.format(Locale.ROOT, "%.1f", v)),
			1.0f,
			true
		);
		y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Total scale", "Global multiplier applied on top of label/distance size.", totalScale);
		putTip(totalScale, "Global multiplier applied on top of label size, distance size, and distance scaling.", "Default: 1.0");

		AbstractSliderButton exponent = new WaypointScaleExponentSlider(0, 0, 10, rowH,
			() -> cfg.waypointScaleExponent,
			v -> {
				cfg.waypointScaleExponent = v;
				saveAfterStylistChange();
			}
			,
			0.10
		);
		y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Scale curve", "Controls how quickly size falls off with distance.", exponent);
		putTip(exponent, "Controls how quickly waypoint size falls off with distance.", "Lower = stays larger farther away.");

		AbstractSliderButton labelSize = new RangedFloatSlider(0, 0, 10, rowH,
			() -> cfg.labelContentScale,
			v -> {
				cfg.labelContentScale = v;
				saveAfterStylistChange();
			},
			0.50f,
			1.75f,
			0.05f,
			v -> Component.literal(String.format(Locale.ROOT, "%.2f", v)),
			1.0f
		);
		y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Label size", "Scales the main label content (text/icon).", labelSize);
		putTip(labelSize, "Scales the main label content (text/icon) inside the label box.");

		y = addStylistToggleRow(y, rowH, rowGap, labelX, labelW, controlX, controlW,
			"Show Distance",
			"Shows a separate small distance box under labels (e.g. \"[5m]\", \"[1.0K]\").",
			() -> cfg.showDistance,
			v -> {
				cfg.showDistance = v;
				saveAfterStylistChange();
				double prevScroll = stylistLeftScroll;
				init();
				stylistLeftScroll = prevScroll;
				updateStylistLeftScrollPositions();
			},
			true
		);

		if (cfg.showDistance) {
			y = addStylistToggleRow(y, rowH, rowGap, labelX, labelW, controlX, controlW,
				"Always Show Distance",
				"ON: current behavior. OFF: within 16 blocks, only the visual distance text fades out for a cleaner look.",
				() -> cfg.alwaysShowDistance,
				v -> {
					cfg.alwaysShowDistance = v;
					saveAfterStylistChange();
				},
				true
			);

			AbstractSliderButton distanceSize = new RangedFloatSlider(0, 0, 10, rowH,
				() -> cfg.distanceContentScale,
				v -> {
					cfg.distanceContentScale = v;
					saveAfterStylistChange();
				},
				0.50f,
				2.25f,
				0.05f,
				v -> Component.literal(String.format(Locale.ROOT, "%.2f", v)),
				0.80f
			);
			y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Distance size", "Scales the distance text inside the distance box.", distanceSize);
			putTip(distanceSize, "Scales the distance text inside the distance box.");
		}

		y += 10;
		y = addStylistSectionHeader(y, "Styling", labelX, innerW);

		Waypoint.LabelType defaultLt = (cfg.defaultLabelType != null && cfg.defaultLabelType != Waypoint.LabelType.NONE)
			? cfg.defaultLabelType
			: Waypoint.LabelType.INITIAL;
		GlassyDropdown<Waypoint.LabelType> defaultLabelType = new GlassyDropdown<>(0, 0, 10, rowH,
			List.of(Waypoint.LabelType.TEXT, Waypoint.LabelType.ICON, Waypoint.LabelType.INITIAL),
			defaultLt,
			v -> switch (v) {
				case TEXT -> "Text";
				case ICON -> "Icon";
				case INITIAL -> "Initial";
				case NONE -> "Initial";
			},
			v -> {
				cfg.defaultLabelType = v != null ? v : Waypoint.LabelType.INITIAL;
				saveAfterStylistChange();
				// Rebuild to show the label-type-specific options below.
				double prevScroll = stylistLeftScroll;
				init();
				stylistLeftScroll = prevScroll;
				updateStylistLeftScrollPositions();
			}
		);
		y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Label type", "Default label type for newly created waypoints.", defaultLabelType);
		putTip(defaultLabelType, "Default label type for newly created waypoints.");

		if (defaultLt == Waypoint.LabelType.INITIAL) {
			y = addStylistToggleRow(y, rowH, rowGap, labelX, labelW, controlX, controlW,
				"Always capitalize",
				"Always capitalize the displayed initial.",
				() -> cfg.initialAlwaysCapitalize,
				v -> {
					cfg.initialAlwaysCapitalize = v;
					saveAfterStylistChange();
				},
				true
			);
			y = addStylistToggleRow(y, rowH, rowGap, labelX, labelW, controlX, controlW,
				"Square background",
				"When ON, Initial labels use a square background box.",
				() -> cfg.initialSquareBackground,
				v -> {
					cfg.initialSquareBackground = v;
					saveAfterStylistChange();
				},
				true
			);
		} else if (defaultLt == Waypoint.LabelType.ICON) {
			GlassyIconButton fallbackIcon = new GlassyIconButton(0, 0, 10, rowH, () -> {
				if (this.minecraft == null) return;
				WwConfig c0 = wWaypointsClient.getConfig();
				String current = (c0 != null && c0.labelIconFallbackId != null && !c0.labelIconFallbackId.isBlank()) ? c0.labelIconFallbackId : "minecraft:grass_block";
				this.minecraft.setScreen(new IconPickerScreen(this, id -> {
					WwConfig c = wWaypointsClient.getConfig();
					if (c == null) return;
					c.labelIconFallbackId = id;
					saveAfterStylistChange();
				}, false, current));
			}, () -> {
				WwConfig c = wWaypointsClient.getConfig();
				return (c != null && c.labelIconFallbackId != null && !c.labelIconFallbackId.isBlank()) ? c.labelIconFallbackId : "minecraft:grass_block";
			}, () -> {
				WwConfig c = wWaypointsClient.getConfig();
				String id = (c != null && c.labelIconFallbackId != null && !c.labelIconFallbackId.isBlank()) ? c.labelIconFallbackId : "minecraft:grass_block";
				return Component.literal(WaypointIcons.displayName(id));
			});
			y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Fallback icon", null, fallbackIcon);
		} else if (defaultLt == Waypoint.LabelType.TEXT) {
			// Important: setValue() before the final width is applied can cause the edit box to scroll its text
			// all the way off-screen (making it look empty until it receives focus). Create it at the final size.
			EditBox defaultName = new EditBox(this.font, 0, y, controlW, rowH, Component.literal("Default name"));
			defaultName.setHint(Component.literal("Name"));
			defaultName.setResponder(v -> {
				WwConfig c = wWaypointsClient.getConfig();
				if (c == null) return;
				c.labelTextDefaultName = sanitizeDefaultNameInput(v);
				saveAfterStylistChange();
			});
			y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Default name", null, defaultName);
			defaultName.setValue(sanitizeDefaultNameInput(cfg.labelTextDefaultName));
		}

		AbstractSliderButton bgOpacity = new PercentSlider(0, 0, 10, rowH,
			() -> cfg.labelOpacityPercent,
			v -> {
				cfg.labelOpacityPercent = v;
				saveAfterStylistChange();
			},
			v -> Component.literal(v + "%"),
			50
		);
		y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Background opacity", null, bgOpacity);
		putTip(bgOpacity, "Default is 50%. Applies to both the label and distance backgrounds.");

		AbstractSliderButton bgPad = new RangedFloatSlider(0, 0, 10, rowH,
			() -> cfg.labelBgPad,
			v -> {
				cfg.labelBgPad = v;
				saveAfterStylistChange();
			},
			0.0f,
			12.0f,
			0.25f,
			v -> Component.literal(String.format(Locale.ROOT, "%.1fpx", v)),
			1.0f
		);
		y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Background padding", "Inner padding inside the label and distance boxes.", bgPad);
		putTip(bgPad, "Inner padding inside the label and distance boxes.", "Lower = tighter boxes.");

		y = addStylistToggleRow(y, rowH, rowGap, labelX, labelW, controlX, controlW,
			"Text shadow",
			"Drop shadow for readability.",
			() -> cfg.labelTextShadow == null || cfg.labelTextShadow,
			v -> {
				cfg.labelTextShadow = v;
				saveAfterStylistChange();
				double prevScroll = stylistLeftScroll;
				init();
				stylistLeftScroll = prevScroll;
				updateStylistLeftScrollPositions();
			},
			true
		);

		if (cfg.labelTextShadow == null || cfg.labelTextShadow) {
			AbstractSliderButton shadowOpacity = new PercentSlider(0, 0, 10, rowH,
				() -> cfg.labelTextShadowOpacityPercent,
				v -> {
					cfg.labelTextShadowOpacityPercent = v;
					saveAfterStylistChange();
				},
				v -> Component.literal(v + "%"),
				70
			);
			y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Shadow opacity", "Shadow alpha as a % of main text alpha.", shadowOpacity);
			putTip(shadowOpacity, "Shadow alpha as a percentage of main text alpha.");
		}

		y = addStylistToggleRow(y, rowH, rowGap, labelX, labelW, controlX, controlW,
			"Color labels",
			"When ON, label boxes tint using the waypoint color.",
			() -> cfg.colorLabels,
			v -> {
				cfg.colorLabels = v;
				updateStylistColorLabelsDependentUi();
				saveAfterStylistChange();
			},
			true
		);

		y += 10;

		int pickerSize = Math.min(130, Math.max(90, innerW - 72));
		int pickerGap = 6;
		int hueW = 12;
		int pickerW = pickerSize + pickerGap + hueW;
		int pickerX = stylistLeftX + Math.max(0, (stylistLeftW - pickerW) / 2);
		stylistHsvSquareSize = pickerSize;
		stylistHsvSquareX = pickerX;
		stylistHsvHueW = hueW;
		stylistHsvHueX = pickerX + pickerSize + pickerGap;
		stylistHsvSquareBaseY = y + 14;
		stylistHsvHueBaseY = y + 14;
		stylistHsvSquareY = stylistHsvSquareBaseY;
		stylistHsvHueY = stylistHsvHueBaseY;
		y = stylistHsvSquareBaseY + pickerSize + 10;

		y += 10;
		y = addStylistSectionHeader(y, "Properties", labelX, innerW);

		AbstractSliderButton labelHeight = new RangedFloatSlider(0, 0, 10, rowH,
			() -> cfg.labelEyeOffset,
			v -> {
				cfg.labelEyeOffset = v;
				saveAfterStylistChange();
			},
			0.0f,
			10.0f,
			0.1f,
			v -> Component.literal(String.format(Locale.ROOT, "%.1f", v)),
			2.6f,
			true
		);
		y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Label height", "How high above the waypoint label appears (blocks).", labelHeight);

		GlassyRangeSlider labelFade = new GlassyRangeSlider(0, 0, 10, rowH,
			0.0f,
			10.0f,
			0.1f,
			2.0f,
			() -> cfg.labelFadeStartBlocks != null ? cfg.labelFadeStartBlocks : 0.0f,
			() -> cfg.labelFadeEndBlocks != null ? cfg.labelFadeEndBlocks : 0.0f,
			(start, end) -> {
				cfg.labelFadeStartBlocks = start;
				cfg.labelFadeEndBlocks = end;
				saveAfterStylistChange();
			},
			() -> Component.literal(String.format(Locale.ROOT, "Start %.1f  End %.1f",
				cfg.labelFadeStartBlocks != null ? cfg.labelFadeStartBlocks : 0.0f,
				cfg.labelFadeEndBlocks != null ? cfg.labelFadeEndBlocks : 0.0f
			)),
			() -> 2.0f,
			() -> 1.0f
		);
		y = addStylistSettingRow(y, rowH, rowGap, labelX, labelW, controlX, controlW, "Label fade range", "Fade labels when close (blocks). Set where fade starts and ends.", labelFade);

		stylistLeftScrollContentBottom = Math.max(stylistLeftScrollContentBottom, y);
		stylistLeftScrollContentBottom = Math.max(stylistLeftScrollContentBottom, stylistHsvSquareBaseY + stylistHsvSquareSize + 10);
		updateStylistLeftScrollPositions();
	}

	private int addStylistSectionHeader(int y, String text, int x, int w) {
		if (text == null) text = "";
		currentSectionHeader = text;
		if (searchFilterMode) {
			pendingSearchSectionHeader = text;
			return y;
		}
		stylistRowTexts.add(new RowText(y, text, null, null, 0, x, Math.max(0, w), ACCENT, TEXT_SUBTLE, null));
		return y + 16;
	}

	private void updateStylistColorLabelsDependentUi() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) return;

		boolean enabled = cfg.colorLabels;
		if (!enabled) {
			stylistHsvDragSv = false;
			stylistHsvDragHue = false;
		}
		updateStylistLeftScrollPositions();
	}

	private int addStylistSettingRow(int y, int rowH, int rowGap, int labelX, int labelW, int controlX, int controlW, String label, String description, AbstractWidget control) {
		if (!matchesSearchRow(label, description)) {
			return y;
		}
		y = flushSearchHeaders(y);
		if (searchFilterMode) {
			int pad = 20;
			int innerX = panelLeft + pad;
			int innerW = Math.max(1, panelWidth - pad * 2);
			int searchControlW = preferredSearchControlWidth(control, Math.max(140, controlW));
			int gap = 18;
			int searchLabelW = Math.min(420, Math.max(200, innerW - searchControlW - gap));
			int searchControlX = innerX + searchLabelW + gap;
			if (searchControlX + searchControlW > panelRight - pad) {
				searchControlX = panelRight - pad - searchControlW;
				searchLabelW = Math.max(0, searchControlX - innerX - gap);
			}
			if (control != null) {
				control.setX(searchControlX);
				control.setY(y);
				control.setWidth(searchControlW);
				control.setHeight(rowH);
				addRenderableWidget(control);
				registerStylistLeftScrollWidget(control);
			}
			searchRowTextAllowed = true;
			int extra = addStylistRowText(y, label, description, innerX, searchLabelW, rowH);
			searchRowTextAllowed = false;
			int rowHeight = rowH + extra;
			if (control != null) {
				control.setY(y + Math.max(0, (rowHeight - rowH) / 2));
			}
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, searchLabelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, innerX, targetY, Math.max(18, searchLabelW), this.font != null ? this.font.lineHeight + 4 : rowH));
			return y + rowHeight + rowGap + searchResultExtraGap();
		}
		if (stylistCompactRows) {
			String meta = currentSearchMetaLine();
			searchRowTextAllowed = true;
			int extra = addStylistRowText(y, label, description, stylistRowLabelX, stylistRowLabelW, rowH);
			searchRowTextAllowed = false;
			int textBlockHeight = rowH + extra;
			int compactControlY = y + textBlockHeight + 4;
			if (control != null) {
				control.setX(stylistRowControlX);
				control.setY(compactControlY);
				control.setWidth(stylistRowControlW);
				control.setHeight(rowH);
				addRenderableWidget(control);
				registerStylistLeftScrollWidget(control);
			}
			int rowHeight = (compactControlY + rowH) - y;
			if (searchFilterMode) {
				int targetY = y + searchTitleOffset(meta, stylistRowLabelW);
				searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, stylistRowLabelX, targetY, Math.max(18, stylistRowLabelW), this.font != null ? this.font.lineHeight + 4 : rowH));
			} else if (matchesJumpHighlight(label)) {
				jumpHighlightBaseX = stylistRowLabelX - 6;
				jumpHighlightBaseY = y - 3;
				jumpHighlightW = Math.max(1, (stylistRowControlX + stylistRowControlW) - stylistRowLabelX + 12);
				jumpHighlightH = rowHeight + 6;
			}
			return compactControlY + rowH + rowGap + searchResultExtraGap();
		}
		if (control != null) {
			control.setX(controlX);
			control.setY(y);
			control.setWidth(controlW);
			control.setHeight(rowH);
			addRenderableWidget(control);
			registerStylistLeftScrollWidget(control);
		}
		searchRowTextAllowed = true;
		int extra = addStylistRowText(y, label, description, labelX, labelW, rowH);
		searchRowTextAllowed = false;
		int rowHeight = rowH + extra;
		if (searchFilterMode) {
			if (control != null) {
				control.setY(y + Math.max(0, (rowHeight - rowH) / 2));
			}
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, labelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, labelX, targetY, Math.max(18, labelW), this.font != null ? this.font.lineHeight + 4 : rowH));
		} else if (matchesJumpHighlight(label)) {
			jumpHighlightBaseX = labelX - 6;
			jumpHighlightBaseY = y - 3;
			jumpHighlightW = Math.max(1, (controlX + controlW) - labelX + 12);
			jumpHighlightH = rowHeight + 6;
		}
		return y + rowH + rowGap + extra + searchResultExtraGap();
	}

	private int addStylistToggleRow(
		int y,
		int rowH,
		int rowGap,
		int labelX,
		int labelW,
		int controlX,
		int controlW,
		String label,
		String description,
		java.util.function.BooleanSupplier getter,
		java.util.function.Consumer<Boolean> setter,
		boolean enabled
	) {
		if (!matchesSearchRow(label, description)) {
			return y;
		}
		y = flushSearchHeaders(y);
		if (searchFilterMode) {
			int pad = 20;
			int innerX = panelLeft + pad;
			int innerW = Math.max(1, panelWidth - pad * 2);
			int toggleW = Math.max(42, rowH * 2);
			int toggleH = Math.max(14, rowH - 2);
			int gap = 18;
			int searchLabelW = Math.min(420, Math.max(200, innerW - toggleW - gap));
			int searchControlX = innerX + searchLabelW + gap;
			if (searchControlX + toggleW > panelRight - pad) {
				searchControlX = panelRight - pad - toggleW;
				searchLabelW = Math.max(0, searchControlX - innerX - gap);
			}
			GlassyToggle toggle = new GlassyToggle(searchControlX, y + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
			toggle.active = enabled;
			addRenderableWidget(toggle);
			registerStylistLeftScrollWidget(toggle);
			searchRowTextAllowed = true;
			int extra = addStylistRowText(y, label, description, innerX, searchLabelW, rowH);
			searchRowTextAllowed = false;
			int rowHeight = rowH + extra;
			toggle.setY(y + Math.max(0, (rowHeight - toggleH) / 2));
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, searchLabelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, innerX, targetY, Math.max(18, searchLabelW), this.font != null ? this.font.lineHeight + 4 : rowH));
			return y + rowHeight + rowGap + searchResultExtraGap();
		}
		if (stylistCompactRows) {
			int toggleW = Math.max(42, rowH * 2);
			int toggleH = Math.max(14, rowH - 2);
			String meta = currentSearchMetaLine();
			searchRowTextAllowed = true;
			int extra = addStylistRowText(y, label, description, stylistRowLabelX, stylistRowLabelW, rowH);
			searchRowTextAllowed = false;
			int textBlockHeight = rowH + extra;
			int compactControlY = y + textBlockHeight + 4;
			GlassyToggle toggle = new GlassyToggle(stylistRowControlX, compactControlY + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
			toggle.active = enabled;
			addRenderableWidget(toggle);
			registerStylistLeftScrollWidget(toggle);
			int rowHeight = (compactControlY + rowH) - y;
			if (searchFilterMode) {
				int targetY = y + searchTitleOffset(meta, stylistRowLabelW);
				searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, stylistRowLabelX, targetY, Math.max(18, stylistRowLabelW), this.font != null ? this.font.lineHeight + 4 : rowH));
			} else if (matchesJumpHighlight(label)) {
				jumpHighlightBaseX = stylistRowLabelX - 6;
				jumpHighlightBaseY = y - 3;
				jumpHighlightW = Math.max(1, (stylistRowControlX + toggleW) - stylistRowLabelX + 12);
				jumpHighlightH = rowHeight + 6;
			}
			return compactControlY + rowH + rowGap + searchResultExtraGap();
		}
		int toggleW = Math.max(42, rowH * 2);
		int toggleH = Math.max(14, rowH - 2);
		int toggleX = controlX;
		GlassyToggle toggle = new GlassyToggle(toggleX, y + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
		toggle.active = enabled;
		addRenderableWidget(toggle);
		registerStylistLeftScrollWidget(toggle);
		searchRowTextAllowed = true;
		int extra = addStylistRowText(y, label, description, labelX, labelW, rowH);
		searchRowTextAllowed = false;
		int rowHeight = rowH + extra;
		if (searchFilterMode) {
			toggle.setY(y + Math.max(0, (rowHeight - toggleH) / 2));
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, labelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, labelX, targetY, Math.max(18, labelW), this.font != null ? this.font.lineHeight + 4 : rowH));
		} else if (matchesJumpHighlight(label)) {
			jumpHighlightBaseX = labelX - 6;
			jumpHighlightBaseY = y - 3;
			jumpHighlightW = Math.max(1, (controlX + toggleW) - labelX + 12);
			jumpHighlightH = rowHeight + 6;
		}
		return y + rowH + rowGap + extra + searchResultExtraGap();
	}

	private void registerStylistLeftScrollWidget(AbstractWidget widget) {
		if (widget == null) return;
		stylistLeftScrollWidgets.add(widget);
		stylistLeftScrollBaseYByWidget.put(widget, widget.getY());
		stylistLeftScrollDesiredVisible.put(widget, widget.visible);
		stylistLeftScrollDesiredActive.put(widget, widget.active);
		stylistLeftScrollContentBottom = Math.max(stylistLeftScrollContentBottom, widget.getY() + widget.getHeight());
	}

	private void updateStylistLeftScrollPositions() {
		int viewportH = stylistLeftScrollBottom - stylistLeftScrollTop;
		int contentH = Math.max(0, stylistLeftScrollContentBottom - stylistLeftScrollTop);
		double maxScroll = Math.max(0.0, contentH - viewportH);
		stylistLeftScroll = Mth.clamp(stylistLeftScroll, 0.0, maxScroll);

		for (AbstractWidget widget : stylistLeftScrollWidgets) {
			Integer baseY = stylistLeftScrollBaseYByWidget.get(widget);
			if (baseY == null) continue;
			int yy = (int) Math.round(baseY - stylistLeftScroll);
			widget.setY(yy);
			boolean inViewport = yy + widget.getHeight() >= stylistLeftScrollTop && yy <= stylistLeftScrollBottom;
			boolean desiredVisible = stylistLeftScrollDesiredVisible.getOrDefault(widget, widget.visible);
			boolean desiredActive = stylistLeftScrollDesiredActive.getOrDefault(widget, widget.active);
			widget.visible = desiredVisible && inViewport;
			widget.active = desiredActive && inViewport;
		}

		stylistHsvSquareY = (int) Math.round(stylistHsvSquareBaseY - stylistLeftScroll);
		stylistHsvHueY = (int) Math.round(stylistHsvHueBaseY - stylistLeftScroll);
	}

	private boolean isMouseOverStylistLeftPanel(double mouseX, double mouseY) {
		int x0 = stylistLeftX - 6;
		int y0 = stylistLeftY - 6;
		int x1 = stylistLeftX + stylistLeftW + 6;
		int y1 = stylistLeftY + stylistLeftH;
		return mouseX >= x0 && mouseX <= x1 && mouseY >= y0 && mouseY <= y1;
	}

	private void renderWaypointLabelStylistPanels(GuiGraphics g, int mouseX, int mouseY) {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) return;

		int leftX0 = stylistLeftX - 6;
		int leftY0 = stylistLeftY - 6;
		int leftX1 = stylistLeftX + stylistLeftW + 6;
		int leftY1 = stylistLeftY + stylistLeftH;
		g.fill(leftX0, leftY0, leftX1, leftY1, 0x20000000);
		g.renderOutline(leftX0, leftY0, leftX1 - leftX0, leftY1 - leftY0, GlassyTheme.PANEL_BORDER);
		g.fill(leftX0, leftY0, leftX1, leftY0 + 18, GlassyTheme.PANEL_HEADER_BG);
		g.drawString(this.font, Component.literal("Defaults"), stylistLeftX + 6, stylistLeftY + 4, TEXT_MUTED, false);

		int rightX0 = stylistRightX - 6;
		int rightY0 = stylistRightY - 6;
		int rightX1 = stylistRightX + stylistRightW + 6;
		int rightY1 = stylistRightY + stylistRightH;
		g.fill(rightX0, rightY0, rightX1, rightY1, 0x20000000);
		g.renderOutline(rightX0, rightY0, rightX1 - rightX0, rightY1 - rightY0, GlassyTheme.PANEL_BORDER);
		g.fill(rightX0, rightY0, rightX1, rightY0 + 18, GlassyTheme.PANEL_HEADER_BG);
		g.drawString(this.font, Component.literal("Live Preview"), stylistRightX + 6, stylistRightY + 4, TEXT_MUTED, false);

		renderStylistPreview(g, cfg);
		renderStylistHsvPicker(g, cfg, mouseX, mouseY);
	}

	private void renderStylistPreview(GuiGraphics g, WwConfig cfg) {
		if (cfg == null || stylistRightW <= 40 || stylistRightH <= 40) {
			return;
		}

		int cx = stylistRightX + stylistRightW / 2;
		int startY = stylistRightY + 40;
		int rowGap = 12;
		int rowH = 30;

		int previewRgb = ColorUtil.hsvToRgb(stylistPreviewHueDeg, stylistPreviewS, stylistPreviewV) & 0xFFFFFF;
		stylistPreviewWaypoint.setColor(previewRgb);

		Waypoint.LabelType labelType = (cfg.defaultLabelType != null && cfg.defaultLabelType != Waypoint.LabelType.NONE) ? cfg.defaultLabelType : Waypoint.LabelType.INITIAL;
		stylistPreviewWaypoint.setLabelType(labelType);
		stylistPreviewWaypoint.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
		if (labelType == Waypoint.LabelType.INITIAL) {
			// Use a lowercase sample so the "Always capitalize" option is visible in the preview.
			stylistPreviewWaypoint.setName("w");
		} else if (labelType == Waypoint.LabelType.ICON) {
			String fallback = (cfg.labelIconFallbackId == null || cfg.labelIconFallbackId.isBlank()) ? "minecraft:grass_block" : cfg.labelIconFallbackId;
			stylistPreviewWaypoint.setIconId(fallback);
		} else if (labelType == Waypoint.LabelType.TEXT) {
			String sample = (cfg.labelTextDefaultName != null && !cfg.labelTextDefaultName.isBlank()) ? cfg.labelTextDefaultName : "Sample Waypoint";
			stylistPreviewWaypoint.setName(sample);
		}

		g.drawCenteredString(this.font, Component.literal("Preview (in-game HUD renderer)"), cx, stylistRightY + 22, TEXT_SUBTLE);

		int y = startY;
		for (int i = 0; i < STYLIST_PREVIEW_DISTANCES.length; i++) {
			int dist = STYLIST_PREVIEW_DISTANCES[i];
			int labelY = y + rowH / 2;
			g.drawString(this.font, Component.literal(formatDistanceForUi(dist)), stylistRightX, labelY - this.font.lineHeight / 2, TEXT_SUBTLE, false);
			WaypointOverlayLabelRenderer.renderPreview(g, cfg, stylistPreviewWaypoint, cx, labelY, dist, cfg.iconScale, cfg.showDistance);
			y += rowH + rowGap;
			if (i == 0) {
				y += 18;
			}
			if (y > stylistRightY + stylistRightH - 10) {
				break;
			}
		}
	}

	private void renderStylistHsvPicker(GuiGraphics g, WwConfig cfg, int mouseX, int mouseY) {
		if (stylistHsvSquareSize <= 0) {
			return;
		}
		int x = stylistHsvSquareX;
		int y = stylistHsvSquareY;
		int size = stylistHsvSquareSize;
		int hueX = stylistHsvHueX;
		int hueY = stylistHsvHueY;
		int hueW = Math.max(10, stylistHsvHueW);

		boolean enabled = cfg != null && cfg.colorLabels;
		g.drawString(this.font, Component.literal("Preview color"), stylistLeftX + 6, y - 14, enabled ? TEXT_SUBTLE : TEXT_MUTED, false);

		int hueRgb = ColorUtil.hsvToRgb(stylistPreviewHueDeg, 1.0f, 1.0f) & 0xFFFFFF;
		g.fill(x, y, x + size, y + size, 0xFF000000 | hueRgb);

		int strips = Math.min(64, size);
		int stripW = Math.max(1, size / strips);
		for (int i = 0; i < strips; i++) {
			int x0 = x + i * stripW;
			int x1 = (i == strips - 1) ? (x + size) : Math.min(x + size, x0 + stripW);
			float t = strips <= 1 ? 1.0f : (float) i / (float) (strips - 1);
			int a = Mth.clamp(Math.round(255.0f * (1.0f - t)), 0, 255);
			g.fill(x0, y, x1, y + size, (a << 24) | 0xFFFFFF);
		}
		g.fillGradient(x, y, x + size, y + size, 0x00000000, 0xFF000000);
		g.renderOutline(x, y, size, size, 0x80FFFFFF);

		int[] hueStops = new int[] { 0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000 };
		int segH = Math.max(1, size / 6);
		for (int i = 0; i < 6; i++) {
			int y0 = hueY + i * segH;
			int y1 = (i == 5) ? (hueY + size) : Math.min(hueY + size, y0 + segH);
			g.fillGradient(hueX, y0, hueX + hueW, y1, hueStops[i], hueStops[i + 1]);
		}
		g.renderOutline(hueX, hueY, hueW, size, 0x80FFFFFF);

		int selX = x + Math.round(Mth.clamp(stylistPreviewS, 0.0f, 1.0f) * (size - 1));
		int selY = y + Math.round(Mth.clamp(1.0f - stylistPreviewV, 0.0f, 1.0f) * (size - 1));
		g.fill(selX - 3, selY - 3, selX + 4, selY + 4, 0xFFFFFFFF);
		g.fill(selX - 2, selY - 2, selX + 3, selY + 3, 0xFF000000);

		int hueSelY = hueY + Math.round(Mth.clamp(stylistPreviewHueDeg / 360.0f, 0.0f, 1.0f) * (size - 1));
		g.fill(hueX - 2, hueSelY - 2, hueX + hueW + 2, hueSelY + 3, 0xFFFFFFFF);
		g.fill(hueX - 1, hueSelY - 1, hueX + hueW + 1, hueSelY + 2, 0xFF000000);

		boolean hoverSv = mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
		boolean hoverHue = mouseX >= hueX && mouseX < hueX + hueW && mouseY >= hueY && mouseY < hueY + size;
		if (!enabled) {
			int shade = 0xA0000000;
			g.fill(x, y, x + size, y + size, shade);
			g.fill(hueX, hueY, hueX + hueW, hueY + size, shade);
		}
		if (hoverSv || hoverHue) {
			floatingTooltip = List.of(Component.literal(
				enabled ? (hoverHue ? "Drag to change Hue" : "Drag to change Saturation/Value") : "Enable Color labels to edit preview color"
			));
		}
	}

	private boolean stylistHitSv(double mouseX, double mouseY) {
		int x = stylistHsvSquareX;
		int y = stylistHsvSquareY;
		int s = stylistHsvSquareSize;
		return mouseX >= x && mouseX < x + s && mouseY >= y && mouseY < y + s;
	}

	private boolean stylistHitHue(double mouseX, double mouseY) {
		int x = stylistHsvHueX;
		int y = stylistHsvHueY;
		int s = stylistHsvSquareSize;
		int w = Math.max(10, stylistHsvHueW);
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + s;
	}

	private void stylistUpdateSv(double mouseX, double mouseY) {
		int x = stylistHsvSquareX;
		int y = stylistHsvSquareY;
		int s = stylistHsvSquareSize;
		double u = (mouseX - x) / Math.max(1.0, s - 1.0);
		double v = (mouseY - y) / Math.max(1.0, s - 1.0);
		stylistPreviewS = (float) Mth.clamp(u, 0.0, 1.0);
		stylistPreviewV = (float) Mth.clamp(1.0 - v, 0.0, 1.0);
		stylistOnPreviewColorChanged();
	}

	private void stylistUpdateHue(double mouseY) {
		int y = stylistHsvHueY;
		int s = stylistHsvSquareSize;
		double t = (mouseY - y) / Math.max(1.0, s - 1.0);
		stylistPreviewHueDeg = (float) (Mth.clamp(t, 0.0, 1.0) * 360.0);
		stylistOnPreviewColorChanged();
	}

	private void saveAfterStylistChange() {
		wWaypointsClient.saveConfig();
		WaypointOverlayLabelRenderer.clearSpriteCache();
	}

	private void restoreStylistPreviewColorFromConfig(WwConfig cfg) {
		if (cfg == null) {
			return;
		}
		int rgb = cfg.labelStylistPreviewColorRgb;
		if (rgb < 0) {
			return;
		}
		float[] hsv = ColorUtil.rgbToHsv(rgb & 0xFFFFFF);
		if (hsv == null || hsv.length < 3) {
			return;
		}
		stylistPreviewHueDeg = hsv[0];
		stylistPreviewS = hsv[1];
		stylistPreviewV = hsv[2];
	}

	private void stylistOnPreviewColorChanged() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}
		int rgb = ColorUtil.hsvToRgb(stylistPreviewHueDeg, stylistPreviewS, stylistPreviewV) & 0xFFFFFF;
		if (cfg.labelStylistPreviewColorRgb == rgb) {
			return;
		}
		cfg.labelStylistPreviewColorRgb = rgb;
		stylistPreviewColorDirty = true;
		stylistLastPreviewColorChangeAtMs = System.currentTimeMillis();
	}

	private void stylistMaybeSavePreviewColor(boolean force) {
		if (!stylistPreviewColorDirty) {
			return;
		}
		long now = System.currentTimeMillis();
		if (!force && now - stylistLastPreviewColorChangeAtMs < 250L) {
			return;
		}
		stylistPreviewColorDirty = false;
		wWaypointsClient.saveConfig();
	}

	private void resetStylistDefaults(WwConfig cfg, WwConfig defaults) {
		if (cfg == null) {
			return;
		}
		if (defaults == null) {
			defaults = com.wwaypoints.client.WwConfigStorage.createDefaultConfig();
		}
		cfg.defaultLabelType = defaults.defaultLabelType;
		cfg.initialAlwaysCapitalize = defaults.initialAlwaysCapitalize;
		cfg.initialSquareBackground = defaults.initialSquareBackground;
		cfg.labelIconFallbackId = defaults.labelIconFallbackId;
		cfg.labelTextDefaultName = defaults.labelTextDefaultName;
		cfg.showDistance = defaults.showDistance;
		cfg.alwaysShowDistance = defaults.alwaysShowDistance;
		cfg.labelOpacityPercent = defaults.labelOpacityPercent;
		cfg.labelBgPad = defaults.labelBgPad;
		cfg.labelContentScale = defaults.labelContentScale;
		cfg.distanceContentScale = defaults.distanceContentScale;
		cfg.iconScale = defaults.iconScale;
		cfg.colorLabels = defaults.colorLabels;
		cfg.labelTextShadow = defaults.labelTextShadow;
		cfg.labelTextShadowOpacityPercent = defaults.labelTextShadowOpacityPercent;
		cfg.labelTextShadowDarkenMul = defaults.labelTextShadowDarkenMul;
		cfg.waypointScaleExponent = defaults.waypointScaleExponent;
		cfg.labelStylistPreviewColorRgb = defaults.labelStylistPreviewColorRgb;
		restoreStylistPreviewColorFromConfig(cfg);
		WaypointOverlayLabelRenderer.clearSpriteCache();
	}

	private static String formatDistanceForUi(int blocks) {
		int m = Math.max(0, blocks);
		if (m < 1000) return m + "m";
		if (m < 10_000) {
			int tenths = (m + 50) / 100;
			int whole = tenths / 10;
			int frac = tenths % 10;
			if (whole >= 10) return "10K";
			return whole + "." + frac + "K";
		}
		if (m < 1_000_000) return ((m + 500) / 1000) + "K";
		int tenths = (m + 50_000) / 100_000;
		int whole = tenths / 10;
		int frac = tenths % 10;
		if (whole >= 10) return whole + "M";
		return whole + "." + frac + "M";
	}

	private void captureContentBaseY() {
		contentBaseY.clear();
		contentBaseActive.clear();
		for (var child : this.children()) {
			if (!(child instanceof AbstractWidget w)) continue;
			int y = w.getY();
			// Exclude non-content widgets (sidebar + fixed footer buttons) from scrolling.
			if (y < contentTop) continue;
			if (fixedWidgets.contains(w)) continue;
			contentBaseY.put(w, y);
			contentBaseActive.put(w, w.active);
		}
	}

	private void recomputeContentScrollBounds() {
		int viewH = Math.max(1, contentBottom - contentTop);
		int maxY = contentTop;
		for (Map.Entry<AbstractWidget, Integer> e : contentBaseY.entrySet()) {
			AbstractWidget w = e.getKey();
			int by = e.getValue();
			maxY = Math.max(maxY, by + w.getHeight());
		}
		// Wrapped helper text can extend below widget bounds; include it in scroll range.
		for (RowText row : rowTexts) {
			int rowBottom = row.y + rowTextRenderHeight(row);
			maxY = Math.max(maxY, rowBottom);
		}
		for (Header header : headers) {
			maxY = Math.max(maxY, header.y + this.font.lineHeight + 2);
		}
		int contentH = Math.max(0, maxY - contentTop);
		contentMaxScroll = Math.max(0, contentH - viewH + 8);
		contentScroll = Mth.clamp(contentScroll, 0, contentMaxScroll);
	}

	private int rowTextRenderHeight(RowText row) {
		if (row == null || this.font == null) {
			return 14;
		}
		final int lineH = this.font.lineHeight;
		final int lineGap = 1;
		final int padTop = 2;
		int h = 14;
		int cursorY = padTop;
		if (row.meta != null && !row.meta.isBlank()) {
			List<FormattedCharSequence> metaLines = this.font.split(Component.literal(row.meta), Math.max(1, row.w));
			int metaCount = Math.max(1, metaLines.size());
			cursorY += metaCount * lineH + Math.max(0, metaCount - 1) * lineGap + 3;
			h = Math.max(h, cursorY);
		}
		cursorY += lineH + 1;
		h = Math.max(h, cursorY);
		if (row.description != null && !row.description.isBlank()) {
			List<FormattedCharSequence> lines = this.font.split(Component.literal(row.description), Math.max(1, row.w));
			int n = Math.max(1, lines.size());
			h = Math.max(h, cursorY + n * lineH + Math.max(0, n - 1) * lineGap + 2);
		}
		return h;
	}

	private void applyContentScroll() {
		for (Map.Entry<AbstractWidget, Integer> e : contentBaseY.entrySet()) {
			AbstractWidget w = e.getKey();
			if (!isSearchActive() && page == Page.WAYPOINTS_LABEL_STYLIST && stylistLeftScrollBaseYByWidget.containsKey(w)) {
				continue;
			}
			int by = e.getValue();
			int ny = by - contentScroll;
			w.setY(ny);
			boolean visible = ny + w.getHeight() >= contentTop && ny <= contentBottom;
			w.visible = visible;
			java.util.function.BooleanSupplier activeSupplier = contentActiveSuppliers.get(w);
			boolean baseActive = activeSupplier != null
				? activeSupplier.getAsBoolean()
				: contentBaseActive.getOrDefault(w, Boolean.TRUE);
			w.active = visible && baseActive;
		}
	}

	private void bindContentActive(AbstractWidget widget, java.util.function.BooleanSupplier activeSupplier) {
		if (widget == null) {
			return;
		}
		if (activeSupplier == null) {
			contentActiveSuppliers.remove(widget);
			return;
		}
		contentActiveSuppliers.put(widget, activeSupplier);
	}

	private int addHeader(int y, String text) {
		currentSectionHeader = text;
		if (searchIndexingMode) {
			searchIndexSection = text;
		}
		if (searchFilterMode) {
			pendingSearchSectionHeader = text;
			return y;
		}
		headers.add(new Header(y, text, null, ACCENT));
		return y + 16;
	}

	private int addHeaderLink(int y, String text, Page targetPage) {
		currentSectionHeader = text;
		if (searchIndexingMode) {
			searchIndexSection = text;
		}
		if (searchFilterMode) {
			pendingSearchSectionHeader = text;
			return y;
		}
		headers.add(new Header(y, text, targetPage, ACCENT));
		return y + 16;
	}

	private int controlWidthForRows() {
		int innerW = Math.max(1, panelWidth - 28);
		return Math.min(260, Math.max(160, (int) Math.round(innerW * 0.34)));
	}

	private int preferredSearchControlWidth(AbstractWidget control, int fallback) {
		if (!searchFilterMode || control == null) {
			return fallback;
		}
		String className = control.getClass().getSimpleName();
		if (control instanceof AbstractSliderButton) {
			return Math.min(320, Math.max(240, fallback));
		}
		if (className != null && className.toLowerCase(Locale.ROOT).contains("dropdown")) {
			return Math.min(320, Math.max(240, fallback));
		}
		if (control instanceof GlassyButton button) {
			int textW = this.font != null ? this.font.width(button.getMessage()) : 80;
			return Math.min(220, Math.max(132, textW + 34));
		}
		return Math.min(220, Math.max(164, fallback));
	}

	private int addSettingRow(int y, int rowH, int rowGap, String label, String description, AbstractWidget control) {
		return addSettingRow(y, rowH, rowGap, label, description, control, null);
	}

	private int addSettingRow(int y, int rowH, int rowGap, String label, String description, AbstractWidget control, Runnable labelAction) {
		if (!matchesSearchRow(label, description)) {
			return y;
		}
		y = flushSearchHeaders(y);
		int pad = searchFilterMode ? 20 : 14;
		int innerX = panelLeft + pad;
		int innerW = Math.max(1, panelWidth - pad * 2);
		int controlW = searchFilterMode ? preferredSearchControlWidth(control, controlWidthForRows()) : controlWidthForRows();
		int gap = searchFilterMode ? 18 : 12;
		int labelW = Math.min(380, Math.max(200, innerW - controlW - gap));
		int controlX = innerX + labelW + gap;
		if (controlX + controlW > panelRight - pad) {
			controlX = panelRight - pad - controlW;
			labelW = Math.max(0, controlX - innerX - gap);
		}
		int labelX = innerX;

		if (control != null) {
			control.setX(controlX);
			control.setY(y);
			control.setWidth(controlW);
			control.setHeight(rowH);
			addRenderableWidget(control);
		}
		searchRowTextAllowed = true;
		int extra = addRowText(y, label, description, labelX, labelW, rowH, labelAction);
		searchRowTextAllowed = false;
		int rowHeight = rowH + extra;
		if (searchFilterMode) {
			if (control != null) {
				control.setY(y + Math.max(0, (rowHeight - rowH) / 2));
			}
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, labelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, labelX, targetY, Math.max(18, labelW), this.font != null ? this.font.lineHeight + 4 : rowH));
		} else if (matchesJumpHighlight(label)) {
			jumpHighlightBaseX = labelX - 6;
			jumpHighlightBaseY = y - 3;
			jumpHighlightW = Math.max(1, (controlX + controlW) - labelX + 12);
			jumpHighlightH = rowHeight + 6;
		}
		if (!searchFilterMode && labelAction != null && this.font != null) {
			rowActionTargets.add(new RowActionTarget(
				labelX,
				y + 2,
				Math.max(18, Math.min(labelW, this.font.width(label != null ? label : ""))),
				this.font.lineHeight + 4,
				labelAction
			));
		}
		return y + rowH + rowGap + extra + searchResultExtraGap();
	}

	private int addKeybindRow(int y, int rowH, int rowGap, String label, String description, KeyMapping mapping) {
		return addKeybindRow(y, rowH, rowGap, label, description, mapping, null);
	}

	private int addKeybindRow(int y, int rowH, int rowGap, String label, String description, KeyMapping mapping, Runnable labelAction) {
		GlassyButton button = new GlassyButton(
			0,
			0,
			10,
			rowH,
			keybindButtonLabel(mapping),
			() -> beginKeybindCapture(mapping)
		);
		keybindButtons.put(mapping, button);
		putTip(button,
			"Click, then press a key or mouse button to bind it.",
			"Press Esc while rebinding to clear it to Unbound.");
		return addSettingRow(y, rowH, rowGap, label, description, button, labelAction);
	}

	private int addToggleRow(int y, int rowH, int rowGap, String label, String description, java.util.function.BooleanSupplier getter, java.util.function.Consumer<Boolean> setter, boolean enabled) {
		if (!matchesSearchRow(label, description)) {
			return y;
		}
		y = flushSearchHeaders(y);
		int pad = searchFilterMode ? 20 : 14;
		int innerX = panelLeft + pad;
		int innerW = Math.max(1, panelWidth - pad * 2);
		int toggleW = Math.max(42, rowH * 2);
		int toggleH = Math.max(14, rowH - 2);
		int controlW = searchFilterMode ? toggleW : Math.max(toggleW, controlWidthForRows());
		int gap = searchFilterMode ? 18 : 12;
		int labelW = Math.min(380, Math.max(200, innerW - controlW - gap));
		int controlX = innerX + labelW + gap;
		if (controlX + controlW > panelRight - pad) {
			controlX = panelRight - pad - controlW;
			labelW = Math.max(0, controlX - innerX - gap);
		}
		int toggleX = controlX;
		int labelX = innerX;

		GlassyToggle toggle = new GlassyToggle(toggleX, y + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
		toggle.active = enabled;
		addRenderableWidget(toggle);
		searchRowTextAllowed = true;
		int extra = addRowText(y, label, description, labelX, labelW, rowH);
		searchRowTextAllowed = false;
		int rowHeight = rowH + extra;
		if (searchFilterMode) {
			toggle.setY(y + Math.max(0, (rowHeight - toggleH) / 2));
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, labelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, labelX, targetY, Math.max(18, labelW), this.font != null ? this.font.lineHeight + 4 : rowH));
		} else if (matchesJumpHighlight(label)) {
			jumpHighlightBaseX = labelX - 6;
			jumpHighlightBaseY = y - 3;
			jumpHighlightW = Math.max(1, (controlX + controlW) - labelX + 12);
			jumpHighlightH = rowHeight + 6;
		}
		return y + rowH + rowGap + extra + searchResultExtraGap();
	}

	private int addToggleRowWithButton(
		int y,
		int rowH,
		int rowGap,
		String label,
		String description,
		java.util.function.BooleanSupplier getter,
		java.util.function.Consumer<Boolean> setter,
		boolean enabled,
		String buttonLabel,
		Runnable buttonAction
	) {
		if (!matchesSearchRow(label, description)) {
			return y;
		}
		y = flushSearchHeaders(y);
		int pad = searchFilterMode ? 20 : 14;
		int innerX = panelLeft + pad;
		int innerW = Math.max(1, panelWidth - pad * 2);
		int toggleW = Math.max(42, rowH * 2);
		int toggleH = Math.max(14, rowH - 2);
		int preferredButtonW = searchFilterMode
			? Math.max(92, Math.min(164, (this.font != null ? this.font.width(Component.literal(buttonLabel != null ? buttonLabel : "Edit")) : 48) + 34))
			: 74;
		int controlW = searchFilterMode
			? toggleW + 12 + preferredButtonW
			: Math.max(controlWidthForRows(), toggleW + 8 + preferredButtonW);
		int gap = searchFilterMode ? 18 : 12;
		int labelW = Math.min(380, Math.max(200, innerW - controlW - gap));
		int controlX = innerX + labelW + gap;
		if (controlX + controlW > panelRight - pad) {
			controlX = panelRight - pad - controlW;
			labelW = Math.max(0, controlX - innerX - gap);
		}
		int toggleX = controlX;
		int buttonX = toggleX + toggleW + (searchFilterMode ? 12 : 8);
		int buttonW = Math.max(54, Math.min(96, (controlX + controlW) - buttonX));
		int labelX = innerX;

		GlassyToggle toggle = new GlassyToggle(toggleX, y + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
		toggle.active = enabled;
		addRenderableWidget(toggle);

		GlassyButton btn = new GlassyButton(buttonX, y, buttonW, rowH, Component.literal(buttonLabel != null ? buttonLabel : "Edit"), buttonAction != null ? buttonAction : () -> {
		});
		btn.active = enabled && getter.getAsBoolean();
		addRenderableWidget(btn);
		bindContentActive(btn, () -> enabled && getter.getAsBoolean());

		searchRowTextAllowed = true;
		int extra = addRowText(y, label, description, labelX, labelW, rowH);
		searchRowTextAllowed = false;
		int rowHeight = rowH + extra;
		if (searchFilterMode) {
			int centeredY = y + Math.max(0, (rowHeight - rowH) / 2);
			toggle.setY(centeredY + (rowH - toggleH) / 2);
			btn.setY(centeredY);
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, labelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, labelX, targetY, Math.max(18, labelW), this.font != null ? this.font.lineHeight + 4 : rowH));
		} else if (matchesJumpHighlight(label)) {
			jumpHighlightBaseX = labelX - 6;
			jumpHighlightBaseY = y - 3;
			jumpHighlightW = Math.max(1, (controlX + controlW) - labelX + 12);
			jumpHighlightH = rowHeight + 6;
		}
		return y + rowH + rowGap + extra + searchResultExtraGap();
	}

	private int addToggleRowWithKeybindButton(
		int y,
		int rowH,
		int rowGap,
		String label,
		String description,
		java.util.function.BooleanSupplier getter,
		java.util.function.Consumer<Boolean> setter,
		boolean enabled,
		KeyMapping mapping
	) {
		if (!matchesSearchRow(label, description)) {
			return y;
		}
		y = flushSearchHeaders(y);
		int pad = searchFilterMode ? 20 : 14;
		int innerX = panelLeft + pad;
		int innerW = Math.max(1, panelWidth - pad * 2);
		int toggleW = Math.max(42, rowH * 2);
		int toggleH = Math.max(14, rowH - 2);
		int preferredButtonW = searchFilterMode
			? Math.max(92, Math.min(164, (this.font != null ? this.font.width(keybindButtonLabel(mapping)) : 48) + 34))
			: 74;
		int controlW = searchFilterMode
			? toggleW + 12 + preferredButtonW
			: Math.max(controlWidthForRows(), toggleW + 8 + preferredButtonW);
		int gap = searchFilterMode ? 18 : 12;
		int labelW = Math.min(380, Math.max(200, innerW - controlW - gap));
		int controlX = innerX + labelW + gap;
		if (controlX + controlW > panelRight - pad) {
			controlX = panelRight - pad - controlW;
			labelW = Math.max(0, controlX - innerX - gap);
		}
		int toggleX = controlX;
		int buttonX = toggleX + toggleW + (searchFilterMode ? 12 : 8);
		int buttonW = Math.max(54, Math.min(96, (controlX + controlW) - buttonX));
		int labelX = innerX;

		GlassyToggle toggle = new GlassyToggle(toggleX, y + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
		toggle.active = enabled;
		addRenderableWidget(toggle);

		GlassyButton btn = new GlassyButton(buttonX, y, buttonW, rowH, keybindButtonLabel(mapping), () -> beginKeybindCapture(mapping));
		keybindButtons.put(mapping, btn);
		btn.active = enabled;
		addRenderableWidget(btn);
		putTip(btn,
			"Click, then press a key or mouse button to bind it.",
			"Press Esc while rebinding to clear it to Unbound.");

		searchRowTextAllowed = true;
		int extra = addRowText(y, label, description, labelX, labelW, rowH);
		searchRowTextAllowed = false;
		int rowHeight = rowH + extra;
		if (searchFilterMode) {
			int centeredY = y + Math.max(0, (rowHeight - rowH) / 2);
			toggle.setY(centeredY + (rowH - toggleH) / 2);
			btn.setY(centeredY);
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, labelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, labelX, targetY, Math.max(18, labelW), this.font != null ? this.font.lineHeight + 4 : rowH));
		} else if (matchesJumpHighlight(label)) {
			jumpHighlightBaseX = labelX - 6;
			jumpHighlightBaseY = y - 3;
			jumpHighlightW = Math.max(1, (controlX + controlW) - labelX + 12);
			jumpHighlightH = rowHeight + 6;
		}
		return y + rowH + rowGap + extra + searchResultExtraGap();
	}

	private int addToggleRowColored(
		int y,
		int rowH,
		int rowGap,
		String label,
		String description,
		java.util.function.BooleanSupplier getter,
		java.util.function.Consumer<Boolean> setter,
		boolean enabled,
		int labelColor,
		int descColor
	) {
		if (!matchesSearchRow(label, description)) {
			return y;
		}
		y = flushSearchHeaders(y);
		int pad = searchFilterMode ? 20 : 14;
		int innerX = panelLeft + pad;
		int innerW = Math.max(1, panelWidth - pad * 2);
		int toggleW = Math.max(42, rowH * 2);
		int toggleH = Math.max(14, rowH - 2);
		int controlW = searchFilterMode ? toggleW : Math.max(toggleW, controlWidthForRows());
		int gap = searchFilterMode ? 18 : 12;
		int labelW = Math.min(380, Math.max(200, innerW - controlW - gap));
		int controlX = innerX + labelW + gap;
		if (controlX + controlW > panelRight - pad) {
			controlX = panelRight - pad - controlW;
			labelW = Math.max(0, controlX - innerX - gap);
		}
		int toggleX = controlX;
		int labelX = innerX;

		GlassyToggle toggle = new GlassyToggle(toggleX, y + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
		toggle.active = enabled;
		addRenderableWidget(toggle);
		searchRowTextAllowed = true;
		int extra = addRowText(y, label, description, labelX, labelW, labelColor, descColor, rowH);
		searchRowTextAllowed = false;
		int rowHeight = rowH + extra;
		if (searchFilterMode) {
			toggle.setY(y + Math.max(0, (rowHeight - toggleH) / 2));
			String meta = currentSearchMetaLine();
			int targetY = y + searchTitleOffset(meta, labelW);
			searchJumpTargets.add(new SearchJumpTarget(page, currentSectionHeader, label, labelX, targetY, Math.max(18, labelW), this.font != null ? this.font.lineHeight + 4 : rowH));
		} else if (matchesJumpHighlight(label)) {
			jumpHighlightBaseX = labelX - 6;
			jumpHighlightBaseY = y - 3;
			jumpHighlightW = Math.max(1, (controlX + controlW) - labelX + 12);
			jumpHighlightH = rowHeight + 6;
		}
		return y + rowH + rowGap + extra + searchResultExtraGap();
	}

	private int addRowText(int y, String label, String description, int x, int w, int rowH) {
		return addRowText(y, label, description, x, w, GlassyTheme.TEXT, GlassyTheme.TEXT_SUBTLE, rowH, null);
	}

	private int addRowText(int y, String label, String description, int x, int w, int labelColor, int descColor, int rowH) {
		return addRowText(y, label, description, x, w, labelColor, descColor, rowH, null);
	}

	private int addRowText(int y, String label, String description, int x, int w, int rowH, Runnable action) {
		return addRowText(y, label, description, x, w, GlassyTheme.TEXT, GlassyTheme.TEXT_SUBTLE, rowH, action);
	}

	private int addRowText(int y, String label, String description, int x, int w, int labelColor, int descColor, int rowH, Runnable action) {
		if (label == null) label = "";
		if (description != null && description.isBlank()) description = null;
		if (searchFilterMode && !searchRowTextAllowed) {
			return 0;
		}
		recordSearchEntry(label, description);
		int width = Math.max(0, w);
		String meta = currentSearchMetaLine();
		int extra = computeRowTextExtraHeight(meta, description, width, rowH);
		rowTexts.add(new RowText(y, label, description, meta, rowH + extra, x, width, labelColor, descColor, action));
		return extra;
	}

	private void addRowText(int y, String label, String description, int x, int w) {
		addRowText(y, label, description, x, w, 20);
	}

	private void addRowText(int y, String label, String description, int x, int w, int labelColor, int descColor) {
		addRowText(y, label, description, x, w, labelColor, descColor, 20);
	}

	private int addStylistRowText(int y, String label, String description, int x, int w, int rowH) {
		if (label == null) label = "";
		if (description != null && description.isBlank()) description = null;
		if (searchFilterMode && !searchRowTextAllowed) {
			return 0;
		}
		recordSearchEntry(label, description);
		int width = Math.max(0, w);
		String meta = currentSearchMetaLine();
		int extra = computeRowTextExtraHeight(meta, description, width, rowH);
		stylistRowTexts.add(new RowText(y, label, description, meta, rowH + extra, x, width, GlassyTheme.TEXT, GlassyTheme.TEXT_SUBTLE, null));
		return extra;
	}

	private void addStylistRowText(int y, String label, String description, int x, int w) {
		addStylistRowText(y, label, description, x, w, 20);
	}

	private int computeRowTextExtraHeight(String meta, String description, int w, int rowH) {
		if ((description == null || description.isBlank()) && (meta == null || meta.isBlank()) || this.font == null) {
			return 0;
		}
		int base = Math.max(1, rowH);
		int width = Math.max(1, w);
		int lineH = this.font.lineHeight;
		int lineGap = 1;
		int padTop = 2;
		int needed = padTop + lineH + 2;
		if (meta != null && !meta.isBlank()) {
			List<FormattedCharSequence> metaLines = this.font.split(Component.literal(meta), width);
			int metaCount = Math.max(1, metaLines.size());
			needed += metaCount * lineH + Math.max(0, metaCount - 1) * lineGap + 3;
		}
		if (description != null && !description.isBlank()) {
			List<FormattedCharSequence> lines = this.font.split(Component.literal(description), width);
			int n = Math.max(1, lines.size());
			needed += n * lineH + Math.max(0, n - 1) * lineGap + 2;
		}
		return Math.max(0, needed - base);
	}

	private void renderRowTextsWrapped(GuiGraphics guiGraphics) {
		if (guiGraphics == null || this.font == null) {
			return;
		}
		final String ellipsis = "...";
		final int lineH = this.font.lineHeight;
		final int lineGap = 1;
		final int padTop = 2;

		for (RowText row : rowTexts) {
			int yy = row.y - contentScroll;
			int h = 14;
			int cursorY = yy + padTop;
			List<FormattedCharSequence> metaLines = List.of();
			if (row.meta != null && !row.meta.isBlank()) {
				metaLines = this.font.split(Component.literal(row.meta), Math.max(1, row.w));
				int metaCount = Math.max(1, metaLines.size());
				h = Math.max(h, padTop + metaCount * lineH + Math.max(0, metaCount - 1) * lineGap);
			}
			int labelY = cursorY;
			if (!metaLines.isEmpty()) {
				labelY += metaLines.size() * lineH + Math.max(0, metaLines.size() - 1) * lineGap + 3;
				h = Math.max(h, labelY - yy);
			}
			int descStartOff = (labelY - yy) + lineH + 1;
			if (row.description != null && !row.description.isBlank()) {
				List<FormattedCharSequence> lines = this.font.split(Component.literal(row.description), Math.max(1, row.w));
				int n = Math.max(1, lines.size());
				h = Math.max(h, descStartOff + n * lineH + Math.max(0, n - 1) * lineGap + 2);
			}
			if (yy + h < contentTop || yy > contentBottom) {
				continue;
			}

			int x = row.x;
			int w = row.w;
			if (searchFilterMode && row.boxHeight > 0) {
				int cardX = resultCardX();
				int cardW = resultCardW();
				int cardY = yy - 6;
				int cardH = Math.max(row.boxHeight, h) + 10;
				guiGraphics.fill(cardX, cardY, cardX + cardW, cardY + cardH, 0x26171B22);
				guiGraphics.renderOutline(cardX, cardY, cardW, cardH, 0x36515C68);
				guiGraphics.hLine(cardX + 1, cardX + cardW - 2, cardY + 1, 0x18FFFFFF);
			}

			for (int i = 0; i < metaLines.size(); i++) {
				guiGraphics.drawString(this.font, metaLines.get(i), x, cursorY + i * (lineH + lineGap), TEXT_MUTED, false);
			}

			String label = row.label != null ? row.label : "";
			if (w > 0 && this.font.width(label) > w && w > this.font.width(ellipsis)) {
				label = this.font.plainSubstrByWidth(label, w - this.font.width(ellipsis)) + ellipsis;
			}
			SearchJumpTarget jumpTarget = searchFilterMode ? findSearchJumpTargetForRow(row) : null;
			Component labelComponent = searchFilterMode
				? Component.literal(label).withStyle(ChatFormatting.BOLD)
				: Component.literal(label);
			int labelColor = jumpTarget != null ? GlassyTheme.TEXT : row.labelColor;
			guiGraphics.drawString(this.font, labelComponent, x, labelY, labelColor, false);

			if (row.description != null && !row.description.isBlank()) {
				List<FormattedCharSequence> lines = this.font.split(Component.literal(row.description), Math.max(1, w));
				int ty = yy + descStartOff;
				int dy = lineH + lineGap;
				for (int i = 0; i < lines.size(); i++) {
					guiGraphics.drawString(this.font, lines.get(i), x, ty + i * dy, row.descColor, false);
				}
			}
		}
	}

	private void renderStylistRowTextsWrapped(GuiGraphics guiGraphics) {
		if (guiGraphics == null || this.font == null || stylistRowTexts.isEmpty()) {
			return;
		}
		final String ellipsis = "...";
		final int lineH = this.font.lineHeight;
		final int lineGap = 1;
		final int padTop = 2;

		for (RowText row : stylistRowTexts) {
			int yy = (int) Math.round(row.y - stylistLeftScroll);
			int h = 14;
			int cursorY = yy + padTop;
			List<FormattedCharSequence> metaLines = List.of();
			if (row.meta != null && !row.meta.isBlank()) {
				metaLines = this.font.split(Component.literal(row.meta), Math.max(1, row.w));
				int metaCount = Math.max(1, metaLines.size());
				h = Math.max(h, padTop + metaCount * lineH + Math.max(0, metaCount - 1) * lineGap);
			}
			int labelY = cursorY;
			if (!metaLines.isEmpty()) {
				labelY += metaLines.size() * lineH + Math.max(0, metaLines.size() - 1) * lineGap + 3;
				h = Math.max(h, labelY - yy);
			}
			int descStartOff = (labelY - yy) + lineH + 1;
			if (row.description != null && !row.description.isBlank()) {
				List<FormattedCharSequence> lines = this.font.split(Component.literal(row.description), Math.max(1, row.w));
				int n = Math.max(1, lines.size());
				h = Math.max(h, descStartOff + n * lineH + Math.max(0, n - 1) * lineGap + 2);
			}
			if (yy + h < stylistLeftScrollTop || yy > stylistLeftScrollBottom) {
				continue;
			}

			int x = row.x;
			int w = row.w;
			if (searchFilterMode && row.boxHeight > 0) {
				int cardX = resultCardX();
				int cardW = resultCardW();
				int cardY = yy - 6;
				int cardH = Math.max(row.boxHeight, h) + 10;
				guiGraphics.fill(cardX, cardY, cardX + cardW, cardY + cardH, 0x26171B22);
				guiGraphics.renderOutline(cardX, cardY, cardW, cardH, 0x36515C68);
				guiGraphics.hLine(cardX + 1, cardX + cardW - 2, cardY + 1, 0x18FFFFFF);
			}

			for (int i = 0; i < metaLines.size(); i++) {
				guiGraphics.drawString(this.font, metaLines.get(i), x, cursorY + i * (lineH + lineGap), TEXT_MUTED, false);
			}

			String label = row.label != null ? row.label : "";
			if (w > 0 && this.font.width(label) > w && w > this.font.width(ellipsis)) {
				label = this.font.plainSubstrByWidth(label, w - this.font.width(ellipsis)) + ellipsis;
			}
			SearchJumpTarget jumpTarget = searchFilterMode ? findSearchJumpTargetForRow(row) : null;
			Component labelComponent = searchFilterMode
				? Component.literal(label).withStyle(ChatFormatting.BOLD)
				: Component.literal(label);
			int labelColor = jumpTarget != null ? GlassyTheme.TEXT : row.labelColor;
			guiGraphics.drawString(this.font, labelComponent, x, labelY, labelColor, false);

			if (row.description != null && !row.description.isBlank()) {
				List<FormattedCharSequence> lines = this.font.split(Component.literal(row.description), Math.max(1, w));
				int ty = yy + descStartOff;
				int dy = lineH + lineGap;
				for (int i = 0; i < lines.size(); i++) {
					guiGraphics.drawString(this.font, lines.get(i), x, ty + i * dy, row.descColor, false);
				}
			}
		}
	}

	private void renderRowTexts(GuiGraphics guiGraphics) {
		if (guiGraphics == null || this.font == null) {
			return;
		}
		for (RowText row : rowTexts) {
			int yy = row.y - contentScroll;
			if (yy + 14 < contentTop || yy > contentBottom) {
				continue;
			}
			int x = row.x;
			int w = row.w;

			String label = row.label != null ? row.label : "";
			if (w > 0 && this.font.width(label) > w && w > this.font.width("…")) {
				label = this.font.plainSubstrByWidth(label, w - this.font.width("…")) + "…";
			}
			guiGraphics.drawString(this.font, Component.literal(label), x, yy + 2, row.labelColor, false);

			if (row.description != null && !row.description.isBlank()) {
				String desc = row.description;
				if (w > 0 && this.font.width(desc) > w && w > this.font.width("…")) {
					desc = this.font.plainSubstrByWidth(desc, w - this.font.width("…")) + "…";
				}
				guiGraphics.drawString(this.font, Component.literal(desc), x, yy + 12, row.descColor, false);
			}
		}
	}

	private float computeUiScale() {
		// Prefer fitting to smaller scaled resolutions (higher GUI scales) by shrinking our spacing slightly.
		if (this.width <= 0) return 1.0f;
		float t = this.width / 520.0f;
		return Math.max(0.75f, Math.min(1.0f, t));
	}

	private void renderFocusOutlines(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		int thickness = screenScale < 1.0f ? Math.max(1, (int) Math.ceil(1.0f / screenScale)) : 1;
		for (var child : this.children()) {
			if (!(child instanceof AbstractWidget widget)) {
				continue;
			}
			if (widget == settingsSearchBox) {
				continue;
			}
			if (!widget.visible || !widget.active) {
				continue;
			}
			boolean hovered = widget.isMouseOver(mouseX, mouseY);
			if (!hovered && !widget.isFocused()) {
				continue;
			}
			renderThickOutline(guiGraphics, widget.getX() - 1, widget.getY() - 1, widget.getWidth() + 2, widget.getHeight() + 2, ACCENT_DIM, thickness);
		}
	}

	private static void renderThickOutline(GuiGraphics guiGraphics, int x, int y, int w, int h, int color, int thickness) {
		if (guiGraphics == null || w <= 0 || h <= 0) {
			return;
		}
		int t = Math.max(1, thickness);
		int x2 = x + w;
		int y2 = y + h;
		// Top/bottom
		guiGraphics.fill(x, y, x2, Math.min(y2, y + t), color);
		guiGraphics.fill(x, Math.max(y, y2 - t), x2, y2, color);
		// Left/right
		guiGraphics.fill(x, y, Math.min(x2, x + t), y2, color);
		guiGraphics.fill(Math.max(x, x2 - t), y, x2, y2, color);
	}

	private int scFloor(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	private int scCeil(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	private boolean runWithScrollableWidgetsDisabledIfOutside(double mouseY, java.util.function.BooleanSupplier action) {
		if (action == null) {
			return false;
		}
		if (mouseY >= contentTop && mouseY <= contentBottom) {
			return action.getAsBoolean();
		}
		java.util.ArrayList<AbstractWidget> disabled = new java.util.ArrayList<>();
		java.util.ArrayList<Boolean> prev = new java.util.ArrayList<>();
		for (AbstractWidget w : contentBaseY.keySet()) {
			if (w == null) continue;
			disabled.add(w);
			prev.add(w.active);
			w.active = false;
		}
		try {
			return action.getAsBoolean();
		} finally {
			for (int i = 0; i < disabled.size(); i++) {
				disabled.get(i).active = prev.get(i);
			}
		}
	}


	private static Component onOffLabel(String label, boolean enabled) {
		return Component.literal(label + ": ")
			.append(Component.literal(enabled ? "ON" : "OFF").withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
	}

	private static Component onOffLabel(Component label, boolean enabled) {
		net.minecraft.network.chat.MutableComponent base = (label != null ? label.copy() : Component.empty().copy())
			.append(Component.literal(": "));
		return base.append(Component.literal(enabled ? "ON" : "OFF").withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
	}

	private static com.wwaypoints.client.WwConfig.WaypointRenderMode nextRenderMode(com.wwaypoints.client.WwConfig.WaypointRenderMode cur) {
		com.wwaypoints.client.WwConfig.WaypointRenderMode mode = cur != null ? cur : com.wwaypoints.client.WwConfig.WaypointRenderMode.ALL;
		return switch (mode) {
			case ALL -> com.wwaypoints.client.WwConfig.WaypointRenderMode.LABELS_ONLY;
			case LABELS_ONLY -> com.wwaypoints.client.WwConfig.WaypointRenderMode.BLOCKS_ONLY;
			case BLOCKS_ONLY -> com.wwaypoints.client.WwConfig.WaypointRenderMode.NONE;
			case NONE -> com.wwaypoints.client.WwConfig.WaypointRenderMode.ALL;
		};
	}

	private static Component renderModeLabel() {
		com.wwaypoints.client.WwConfig.WaypointRenderMode mode = wWaypointsClient.getConfig().waypointRenderMode;
		mode = mode != null ? mode : com.wwaypoints.client.WwConfig.WaypointRenderMode.ALL;
		return Component.literal("Render Waypoints: " + switch (mode) {
			case ALL -> "Render All";
			case LABELS_ONLY -> "Labels Only";
			case BLOCKS_ONLY -> "Blocks Only";
			case NONE -> "None";
		});
	}

	private static WwConfig.RandomColorsMode nextRandomColorsMode(WwConfig.RandomColorsMode cur) {
		WwConfig.RandomColorsMode mode = cur != null ? cur : WwConfig.RandomColorsMode.ON;
		return switch (mode) {
			case ON -> WwConfig.RandomColorsMode.CLUMPS_ONLY;
			case CLUMPS_ONLY -> WwConfig.RandomColorsMode.OFF;
			case OFF -> WwConfig.RandomColorsMode.ON;
		};
	}

	private static Component randomColorsModeLabel() {
		WwConfig.RandomColorsMode mode = wWaypointsClient.getConfig().randomColorsMode;
		mode = mode != null ? mode : WwConfig.RandomColorsMode.ON;
		return Component.literal("Random Colors: " + switch (mode) {
			case ON -> "Always";
			case CLUMPS_ONLY -> "Clumps Only";
			case OFF -> "Never";
		});
	}

	private void showStatus(Component message, ChatFormatting color) {
		this.statusMessage = message.copy().withStyle(color);
		this.statusMessageUntilMs = System.currentTimeMillis() + 4000L;
	}

	private void exportConfigToClipboard() {
		if (this.minecraft == null || this.minecraft.keyboardHandler == null) {
			showStatus(Component.literal("Clipboard not available."), ChatFormatting.RED);
			return;
		}
		String json = com.wwaypoints.client.WwConfigStorage.toJson(wWaypointsClient.getConfig());
		this.minecraft.keyboardHandler.setClipboard(json);
		showStatus(Component.literal("Exported settings to clipboard."), ChatFormatting.GREEN);
	}

	private void importConfigFromClipboard() {
		if (this.minecraft == null || this.minecraft.keyboardHandler == null) {
			showStatus(Component.literal("Clipboard not available."), ChatFormatting.RED);
			return;
		}
		String text = this.minecraft.keyboardHandler.getClipboard();
		com.wwaypoints.client.WwConfig cfg;
		try {
			cfg = com.wwaypoints.client.WwConfigStorage.fromJson(text);
		} catch (Exception e) {
			cfg = null;
		}
		if (cfg == null) {
			showStatus(Component.literal("Invalid JSON in clipboard."), ChatFormatting.RED);
			return;
		}
		wWaypointsClient.applyConfig(cfg);
		showStatus(Component.literal("Imported settings from clipboard."), ChatFormatting.GREEN);
		init();
	}

	private void exportConfigToFile() {
		if (this.minecraft == null) {
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		String json = com.wwaypoints.client.WwConfigStorage.toJson(cfg);
		showStatus(Component.literal("Opening save dialog..."), ChatFormatting.GRAY);

		Minecraft mc = this.minecraft;
		new Thread(() -> {
			syncLastNativeDialogDirFromConfig();
			Path chosen = openSettingsFileDialog("Export wWaypoints settings", FileDialog.SAVE, suggestedSettingsFileName());
			mc.execute(() -> {
				if (chosen == null) {
					showStatus(Component.literal("Save canceled."), ChatFormatting.GRAY);
					return;
				}
				Path out = ensureExtension(chosen, ".wsettings");
				persistLastImportExportDir(out);
				try {
					Path parent = out.toAbsolutePath().getParent();
					if (parent != null) {
						Files.createDirectories(parent);
					}
					Files.writeString(out, json != null ? json : "");
					showStatus(Component.literal("Saved: " + out.getFileName()), ChatFormatting.GREEN);
				} catch (Exception e) {
					showStatus(Component.literal("Save failed."), ChatFormatting.RED);
				}
			});
		}, "wwaypoints-settings-export-dialog").start();
	}

	private void importConfigFromFile() {
		if (this.minecraft == null) {
			return;
		}
		showStatus(Component.literal("Opening open dialog..."), ChatFormatting.GRAY);
		Minecraft mc = this.minecraft;
		new Thread(() -> {
			syncLastNativeDialogDirFromConfig();
			Path chosen = openSettingsFileDialog("Import wWaypoints settings", FileDialog.LOAD, null);
			if (chosen == null) {
				mc.execute(() -> showStatus(Component.literal("Open canceled."), ChatFormatting.GRAY));
				return;
			}
			String text;
			try {
				text = Files.readString(chosen);
			} catch (Exception e) {
				mc.execute(() -> showStatus(Component.literal("Failed to read file."), ChatFormatting.RED));
				return;
			}
			WwConfig importedTemp;
			try {
				importedTemp = com.wwaypoints.client.WwConfigStorage.fromJson(text);
			} catch (Exception e) {
				importedTemp = null;
			}
			final WwConfig imported = importedTemp;
			mc.execute(() -> {
				persistLastImportExportDir(chosen);
				if (imported == null) {
					showStatus(Component.literal("Invalid .wsettings file."), ChatFormatting.RED);
					return;
				}
				wWaypointsClient.applyConfig(imported);
				showStatus(Component.literal("Imported settings."), ChatFormatting.GREEN);
				init();
			});
		}, "wwaypoints-settings-import-dialog").start();
	}

	private static String suggestedSettingsFileName() {
		String base = "wwaypoints";
		try {
			Minecraft mc = Minecraft.getInstance();
			String user = null;
			try {
				if (mc != null && mc.getUser() != null) {
					user = mc.getUser().getName();
				}
			} catch (Throwable ignored) {
			}
			if (user != null && !user.isBlank()) {
				String safe = user.replaceAll("[^a-zA-Z0-9_.-]", "_");
				if (!safe.isBlank()) {
					base = safe;
				}
			}
		} catch (Exception ignored) {
		}
		return base + ".wsettings";
	}

	private static Path ensureExtension(Path path, String ext) {
		if (path == null) {
			return null;
		}
		if (ext == null || ext.isBlank()) {
			return path;
		}
		String name = path.getFileName() != null ? path.getFileName().toString() : "";
		String lower = name.toLowerCase(Locale.ROOT);
		String want = ext.toLowerCase(Locale.ROOT);
		if (lower.endsWith(want)) {
			return path;
		}
		return path.resolveSibling(name + ext);
	}

	private static Path openSettingsFileDialog(String title, int mode, String defaultFile) {
		FileDialogPick tiny = openTinySettingsFileDialog(title, mode, defaultFile);
		if (tiny.isPicked()) return tiny.path();
		if (tiny.isCanceled()) return null;

		FileDialogPick awt = openAwtSettingsFileDialog(title, mode, defaultFile);
		if (awt.isPicked()) return awt.path();
		if (awt.isCanceled()) return null;

		return openSwingSettingsFileDialog(title, mode, defaultFile);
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

	private static FileDialogPick openTinySettingsFileDialog(String title, int mode, String defaultFile) {
		try {
			String initialDir = null;
			Path initial = lastNativeDialogDir;
			if (initial == null) {
				try {
					initial = com.wwaypoints.client.WwPaths.baseDir();
				} catch (Exception ignored) {
				}
			}
			if (initial != null) {
				initialDir = initial.toAbsolutePath().toString();
			}

			String[] patterns = new String[] {"*.wsettings"};
			String filterDesc = "wWaypoints settings (*.wsettings)";
			String chosen;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				PointerBuffer filterPatterns = stack.mallocPointer(patterns.length);
				for (String p : patterns) {
					if (p == null || p.isBlank()) continue;
					filterPatterns.put(MemoryUtil.memAddress(stack.UTF8(p)));
				}
				filterPatterns.flip();

				if (mode == FileDialog.SAVE) {
					String suggested = defaultFile != null && !defaultFile.isBlank() ? defaultFile : "wwaypoints-settings.wsettings";
					if (!suggested.toLowerCase(Locale.ROOT).endsWith(".wsettings")) {
						suggested = suggested + ".wsettings";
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

	private static FileDialogPick openAwtSettingsFileDialog(String title, int mode, String defaultFile) {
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
						return name.toLowerCase(Locale.ROOT).endsWith(".wsettings");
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

	private static Path openSwingSettingsFileDialog(String title, int mode, String defaultFile) {
		try {
			if (java.awt.GraphicsEnvironment.isHeadless()) {
				return null;
			}
			JFileChooser chooser = new JFileChooser();
			Path initialDir = lastNativeDialogDir;
			if (initialDir != null) {
				chooser.setCurrentDirectory(initialDir.toFile());
			}
			chooser.setDialogTitle(title);
			chooser.setFileFilter(new FileNameExtensionFilter("wWaypoints settings (*.wsettings)", "wsettings"));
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

	private static void syncLastNativeDialogDirFromConfig() {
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

	private static void persistLastImportExportDir(Path pickedFile) {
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

	private void putTip(AbstractWidget widget, String... lines) {
		if (widget == null || lines == null || lines.length == 0) {
			return;
		}
		List<Component> components = new ArrayList<>();
		for (String line : lines) {
			if (line == null || line.isBlank()) continue;
			components.add(Component.literal(line));
		}
		if (components.isEmpty()) {
			return;
		}
		tooltips.put(widget, components);
	}

	private void putTip(AbstractWidget widget, Component... lines) {
		if (widget == null || lines == null || lines.length == 0) {
			return;
		}
		List<Component> components = new ArrayList<>();
		for (Component line : lines) {
			if (line == null) continue;
			String s = line.getString();
			if (s == null || s.isBlank()) continue;
			components.add(line);
		}
		if (components.isEmpty()) {
			return;
		}
		tooltips.put(widget, components);
	}

	private void renderTooltips(GuiGraphics guiGraphics, int hoverMouseX, int hoverMouseY, int tooltipMouseX, int tooltipMouseY) {
		if (floatingTooltip != null && !floatingTooltip.isEmpty()) {
			guiGraphics.setComponentTooltipForNextFrame(this.font, floatingTooltip, tooltipMouseX, tooltipMouseY);
			return;
		}
		for (Map.Entry<AbstractWidget, List<Component>> entry : tooltips.entrySet()) {
			AbstractWidget widget = entry.getKey();
			if (widget == null || !widget.visible || !widget.isMouseOver(hoverMouseX, hoverMouseY)) {
				continue;
			}
			List<Component> lines = entry.getValue();
			if (lines != null && isSliderWidget(widget)) {
				lines = withSliderHint(lines);
			}
			guiGraphics.setComponentTooltipForNextFrame(this.font, lines, tooltipMouseX, tooltipMouseY);
			return;
		}
		for (var child : this.children()) {
			if (!(child instanceof AbstractWidget widget) || !widget.visible) {
				continue;
			}
			if (!widget.isMouseOver(hoverMouseX, hoverMouseY)) {
				continue;
			}
			if (isSliderWidget(widget)) {
				guiGraphics.setTooltipForNextFrame(SLIDER_RIGHT_CLICK_HINT, tooltipMouseX, tooltipMouseY);
				return;
			}
		}
	}

	private static boolean isSliderWidget(AbstractWidget widget) {
		return widget instanceof AbstractSliderButton || widget instanceof GlassyRangeSlider;
	}

	private static List<Component> withSliderHint(List<Component> existing) {
		if (existing == null || existing.isEmpty()) {
			return List.of(SLIDER_RIGHT_CLICK_HINT);
		}
		for (Component c : existing) {
			if (c == null) continue;
			if (SLIDER_RIGHT_CLICK_HINT.getString().equals(c.getString())) {
				return existing;
			}
		}
		ArrayList<Component> out = new ArrayList<>(existing.size() + 1);
		out.addAll(existing);
		out.add(SLIDER_RIGHT_CLICK_HINT);
		return out;
	}

	private static String keyName(net.minecraft.client.KeyMapping mapping) {
		if (mapping == null) {
			return "?";
		}
		Component c = mapping.getTranslatedKeyMessage();
		String s = c != null ? c.getString() : null;
		return (s == null || s.isBlank()) ? "?" : s;
	}

	private static Integer parseRgb(String hex) {
		if (hex == null) return null;
		String s = hex.trim();
		if (s.startsWith("#")) s = s.substring(1);
		if (s.length() != 6) return null;
		try {
			return Integer.parseInt(s, 16) & 0xFFFFFF;
		} catch (Exception ignored) {
			return null;
		}
	}

	private static int clampPercent(int value) {
		return Math.max(0, Math.min(100, value));
	}

	private static final class DefaultPercentSlider extends CompatSliderButton {
		private final IntSupplier getter;
		private final IntSupplier defaultValue;
		private final IntConsumer setter;
		private final IntFunction<Component> label;
		private double animValue;
		private final double defaultValue01;

		private DefaultPercentSlider(int x, int y, int width, int height, IntSupplier getter, IntSupplier defaultValue, IntConsumer setter, IntFunction<Component> label) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.defaultValue = defaultValue;
			this.setter = setter;
			this.label = label;
			int shown = shownPercent();
			this.value = Mth.clamp(shown / 100.0, 0.0, 1.0);
			this.animValue = this.value;
			this.defaultValue01 = shownDefaultPercent() / 100.0;
			updateMessage();
		}

		private int shownDefaultPercent() {
			return defaultValue != null ? clampPercent(defaultValue.getAsInt()) : 50;
		}

		private int shownPercent() {
			int v = getter != null ? getter.getAsInt() : -1;
			return v < 0 ? shownDefaultPercent() : clampPercent(v);
		}

		private void resetToDefault() {
			if (setter != null) {
				setter.accept(-1);
			}
			this.value = defaultValue01;
			this.animValue = this.value;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			int shown = shownPercent();
			this.value = Mth.clamp(shown / 100.0, 0.0, 1.0);
			this.setMessage(label != null ? label.apply(shown) : Component.literal("Opacity"));
		}

		@Override
		protected void applyValue() {
			int v = (int) Math.round(this.value * 100.0);
			v = clampPercent(v);
			if (setter != null) {
				setter.accept(v);
			}
			updateMessage();
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null && this.active && this.visible && event.button() == 0 && isShiftDown()) {
				resetToDefault();
				return true;
			}
			return super.mouseDragged(event, dragX, dragY);
		}

		@Override
		public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			double speed = this.isHovered ? 0.55 : 0.30;
			this.animValue = Mth.lerp(speed, this.animValue, this.value);
			renderGlassySlider(guiGraphics, mouseX, mouseY, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.animValue, defaultValue01, this.getMessage(), this.active, this.isHovered);
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				int initialPct = shownPercent();
				int defaultPct = shownDefaultPercent();
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Percent"),
					Integer.toString(initialPct),
					Integer.toString(defaultPct),
					true,
					NumericInputScreen.intFilter(),
					s -> {
						if (s == null || s.isBlank()) {
							return null;
						}
						try {
							int v = Integer.parseInt(s);
							if (v < 0 || v > 100) {
								return "Value outside allowed range (0-100).";
							}
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					},
					s -> {
						if (s == null || s.isBlank()) {
							resetToDefault();
							return null;
						}
						try {
							int v = Integer.parseInt(s);
							v = clampPercent(v);
							if (setter != null) {
								setter.accept(v);
							}
							this.value = v / 100.0;
							this.animValue = this.value;
							updateMessage();
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}
				));
				return true;
			}
			if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y()) && isShiftDown()) {
				resetToDefault();
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}
	}

	private static final class DefaultRangedFloatSlider extends CompatSliderButton {
		private final java.util.function.Supplier<Float> getter;
		private final java.util.function.Consumer<Float> setter;
		private final float min;
		private final float max;
		private final float step;
		private final java.util.function.Function<Float, Component> label;
		private final float defaultValue;
		private final double defaultValue01;
		private double animValue;

		private DefaultRangedFloatSlider(
			int x,
			int y,
			int width,
			int height,
			java.util.function.Supplier<Float> getter,
			java.util.function.Consumer<Float> setter,
			float min,
			float max,
			float step,
			java.util.function.Function<Float, Component> label,
			float defaultValue
		) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.min = min;
			this.max = max;
			this.step = step;
			this.label = label;
			this.defaultValue = clamp(defaultValue, min, max);
			this.defaultValue01 = (this.defaultValue - min) / Math.max(0.0001f, (max - min));
			float shown = shownValue();
			this.value = (shown - min) / Math.max(0.0001f, (max - min));
			this.animValue = this.value;
			updateMessage();
		}

		private float shownValue() {
			Float got = getter != null ? getter.get() : null;
			return got != null && Float.isFinite(got) ? clamp(got, min, max) : defaultValue;
		}

		private void resetToDefault() {
			if (setter != null) {
				setter.accept(null);
			}
			this.value = defaultValue01;
			this.animValue = this.value;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			float shown = shownValue();
			this.value = (shown - min) / Math.max(0.0001f, (max - min));
			this.setMessage(label != null ? label.apply(shown) : Component.literal(String.format(Locale.ROOT, "%.1f", shown)));
		}

		@Override
		protected void applyValue() {
			float raw = (float) (min + (max - min) * this.value);
			float stepped = step <= 0.0f ? raw : Math.round(raw / step) * step;
			float clamped = clamp(stepped, min, max);
			this.value = (clamped - min) / Math.max(0.0001f, (max - min));
			if (setter != null) {
				setter.accept(clamped);
			}
			updateMessage();
		}

		@Override
		public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			double speed = this.isHovered ? 0.55 : 0.30;
			this.animValue = Mth.lerp(speed, this.animValue, this.value);
			renderGlassySlider(guiGraphics, mouseX, mouseY, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.animValue, defaultValue01, this.getMessage(), this.active, this.isHovered);
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				float shown = shownValue();
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Value"),
					String.format(Locale.ROOT, "%.3f", shown),
					String.format(Locale.ROOT, "%.3f", defaultValue),
					true,
					NumericInputScreen.floatFilter(),
					s -> {
						if (s == null || s.isBlank()) {
							return null;
						}
						try {
							float v = Float.parseFloat(s);
							if (!Float.isFinite(v)) {
								return "Invalid number.";
							}
							if (v < min || v > max) {
								return "Value outside allowed range.";
							}
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					},
					s -> {
						if (s == null || s.isBlank()) {
							resetToDefault();
							return null;
						}
						try {
							float v = Float.parseFloat(s);
							if (!Float.isFinite(v)) {
								return "Invalid number.";
							}
							float stepped = step <= 0.0f ? v : Math.round(v / step) * step;
							float next = clamp(stepped, min, max);
							if (setter != null) {
								setter.accept(next);
							}
							updateMessage();
							this.animValue = this.value;
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}
				));
				return true;
			}
			if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y()) && isShiftDown()) {
				resetToDefault();
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null && this.active && this.visible && event.button() == 0 && isShiftDown()) {
				resetToDefault();
				return true;
			}
			return super.mouseDragged(event, dragX, dragY);
		}

		private static float clamp(float v, float min, float max) {
			return Math.max(min, Math.min(max, v));
		}
	}

	private void renderStylistRowTexts(GuiGraphics guiGraphics) {
		if (guiGraphics == null || this.font == null || stylistRowTexts.isEmpty()) {
			return;
		}
		for (RowText row : stylistRowTexts) {
			int yy = (int) Math.round(row.y - stylistLeftScroll);
			if (yy + 14 < stylistLeftScrollTop || yy > stylistLeftScrollBottom) {
				continue;
			}
			int x = row.x;
			int w = row.w;

			String label = row.label != null ? row.label : "";
			if (w > 0 && this.font.width(label) > w && w > this.font.width("ƒ?İ")) {
				label = this.font.plainSubstrByWidth(label, w - this.font.width("ƒ?İ")) + "ƒ?İ";
			}
			guiGraphics.drawString(this.font, Component.literal(label), x, yy + 2, row.labelColor, false);

			if (row.description != null && !row.description.isBlank()) {
				String desc = row.description;
				if (w > 0 && this.font.width(desc) > w && w > this.font.width("ƒ?İ")) {
					desc = this.font.plainSubstrByWidth(desc, w - this.font.width("ƒ?İ")) + "ƒ?İ";
				}
				guiGraphics.drawString(this.font, Component.literal(desc), x, yy + 12, row.descColor, false);
			}
		}
	}

	private static final class PercentSlider extends CompatSliderButton {
		private final IntConsumer setter;
		private final IntFunction<Component> label;
		private double animValue;
		private final double defaultValue01;

		private PercentSlider(int x, int y, int width, int height, IntSupplier getter, IntConsumer setter, IntFunction<Component> label, int defaultPercent) {
			super(x, y, width, height, label.apply(clampPercent(getter.getAsInt())), clampPercent(getter.getAsInt()) / 100.0);
			this.setter = setter;
			this.label = label;
			this.animValue = this.value;
			this.defaultValue01 = clampPercent(defaultPercent) / 100.0;
		}

		@Override
		protected void updateMessage() {
			int pct = (int) Math.round(this.value * 100.0);
			this.setMessage(label.apply(clampPercent(pct)));
		}

		@Override
		protected void applyValue() {
			int pct = (int) Math.round(this.value * 100.0);
			setter.accept(clampPercent(pct));
		}

		@Override
		public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			double speed = this.isHovered ? 0.55 : 0.30;
			this.animValue = Mth.lerp(speed, this.animValue, this.value);
			renderGlassySlider(guiGraphics, mouseX, mouseY, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.animValue, defaultValue01, this.getMessage(), this.active, this.isHovered);
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				int initialPct = clampPercent((int) Math.round(this.value * 100.0));
				int defaultPct = Double.isFinite(defaultValue01) ? clampPercent((int) Math.round(defaultValue01 * 100.0)) : initialPct;
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Percent"),
					Integer.toString(initialPct),
					Integer.toString(defaultPct),
					false,
					NumericInputScreen.intFilter(),
					s -> {
						try {
							int v = Integer.parseInt(s);
							if (v < 0 || v > 100) {
								return "Value outside allowed range (0-100).";
							}
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					},
					s -> {
						try {
							int v = Integer.parseInt(s);
							v = clampPercent(v);
							this.value = v / 100.0;
							applyValue();
							updateMessage();
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}
				));
				return true;
			}
			if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y()) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				updateMessage();
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null && this.active && this.visible && event.button() == 0 && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				updateMessage();
				return true;
			}
			return super.mouseDragged(event, dragX, dragY);
		}
	}

	private static final class RangedIntSlider extends CompatSliderButton {
		private final IntSupplier getter;
		private final IntConsumer setter;
		private final int min;
		private final int max;
		private final int step;
		private final IntFunction<Component> label;
		private double animValue;
		private final double defaultValue01;
		private final int defaultValue;

		private RangedIntSlider(
			int x,
			int y,
			int width,
			int height,
			IntSupplier getter,
			IntConsumer setter,
			int min,
			int max,
			int step,
			IntFunction<Component> label,
			int defaultValue
		) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.min = min;
			this.max = max;
			this.step = step;
			this.label = label;
			this.defaultValue = defaultValue;
			this.defaultValue01 = (clamp(defaultValue, min, max) - min) / Math.max(1.0, (max - min));

			int got = getter != null ? getter.getAsInt() : min;
			int knob = clamp(got, min, max);
			this.value = (knob - min) / Math.max(1.0, (max - min));
			this.animValue = this.value;
			updateMessage();
		}

		void refreshFromConfig() {
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			int got = getter != null ? getter.getAsInt() : min;
			int knob = clamp(got, min, max);
			this.value = (knob - min) / Math.max(1.0, (max - min));
			if (label != null) {
				this.setMessage(label.apply(got));
			} else {
				this.setMessage(Component.literal(Integer.toString(got)));
			}
		}

		@Override
		protected void applyValue() {
			int raw = (int) Math.round(min + (max - min) * this.value);
			int stepped = step <= 1 ? raw : (int) Math.round(raw / (double) step) * step;
			int clamped = clamp(stepped, min, max);
			this.value = (clamped - min) / Math.max(1.0, (max - min));
			if (setter != null) {
				setter.accept(clamped);
			}
			updateMessage();
		}

		private static int clamp(int v, int min, int max) {
			return Math.max(min, Math.min(max, v));
		}

		@Override
		public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			double speed = this.isHovered ? 0.55 : 0.30;
			this.animValue = Mth.lerp(speed, this.animValue, this.value);
			renderGlassySlider(guiGraphics, mouseX, mouseY, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.animValue, defaultValue01, this.getMessage(), this.active, this.isHovered);
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				int initial = getter != null ? getter.getAsInt() : 0;
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Value"),
					Integer.toString(Math.max(0, initial)),
					Integer.toString(defaultValue),
					NumericInputScreen.intFilter(),
					s -> {
						try {
							int v = Integer.parseInt(s);
							v = Math.max(0, Math.min(100_000, v));
							if (setter != null) {
								setter.accept(v);
							}
							updateMessage();
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}
				));
				return true;
			}
			if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y()) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				updateMessage();
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null && this.active && this.visible && event.button() == 0 && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				updateMessage();
				return true;
			}
			return super.mouseDragged(event, dragX, dragY);
		}
	}

	private static final class WaypointScaleExponentSlider extends CompatSliderButton {
		private static final double UI_MIN = 0.01;
		private static final double UI_MAX = 0.60;
		private static final double LN_MIN = Math.log(UI_MIN);
		private static final double LN_RANGE = Math.log(UI_MAX) - LN_MIN;

		private final java.util.function.DoubleSupplier getter;
		private final java.util.function.DoubleConsumer setter;
		private double animValue;
		private final double defaultValue01;
		private final double defaultExponent;

		private WaypointScaleExponentSlider(
			int x,
			int y,
			int width,
			int height,
			java.util.function.DoubleSupplier getter,
			java.util.function.DoubleConsumer setter,
			double defaultExponent
		) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.defaultExponent = defaultExponent;
			refreshFromConfig();
			this.animValue = this.value;
			this.defaultValue01 = exponentToSlider(defaultExponent);
		}

		void refreshFromConfig() {
			double exp = getter != null ? getter.getAsDouble() : UI_MIN;
			if (exp <= 0.0) {
				exp = UI_MIN;
			}
			this.value = exponentToSlider(exp);
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			double exp = sliderToExponent(this.value);
			this.setMessage(Component.literal(formatExponentForUi(exp)));
		}

		@Override
		protected void applyValue() {
			double exp = sliderToExponent(this.value);
			if (setter != null) {
				setter.accept(exp);
			}
		}

		@Override
		public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			double speed = this.isHovered ? 0.55 : 0.30;
			this.animValue = Mth.lerp(speed, this.animValue, this.value);
			renderGlassySlider(guiGraphics, mouseX, mouseY, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.animValue, defaultValue01, this.getMessage(), this.active, this.isHovered);
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				double got = getter != null ? getter.getAsDouble() : UI_MIN;
				if (!Double.isFinite(got) || got <= 0.0) {
					got = UI_MIN;
				}
				String initial = formatExponentForUi(got);
				String def = formatExponentForUi(defaultExponent);
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Value"),
					initial,
					def,
					false,
					NumericInputScreen.floatFilter(),
					s -> {
						try {
							double v = Double.parseDouble(s);
							if (!Double.isFinite(v) || v <= 0.0) {
								return "Enter a positive number.";
							}
							if (v < UI_MIN || v > UI_MAX) {
								return "Value outside allowed range.";
							}
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					},
					s -> {
						try {
							double v = Double.parseDouble(s);
							if (!Double.isFinite(v) || v <= 0.0) {
								return "Enter a positive number.";
							}
							double clamped = Mth.clamp(v, UI_MIN, UI_MAX);
							if (setter != null) {
								setter.accept(clamped);
							}
							refreshFromConfig();
							this.animValue = this.value;
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}
				));
				return true;
			}
			if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y()) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				updateMessage();
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null && this.active && this.visible && event.button() == 0 && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				updateMessage();
				return true;
			}
			return super.mouseDragged(event, dragX, dragY);
		}

		private static double sliderToExponent(double p01) {
			double p = Mth.clamp(p01, 0.0, 1.0);
			return Math.exp(LN_MIN + p * LN_RANGE);
		}

		private static double exponentToSlider(double exponent) {
			double exp = Mth.clamp(exponent, UI_MIN, UI_MAX);
			return Mth.clamp((Math.log(exp) - LN_MIN) / LN_RANGE, 0.0, 1.0);
		}

		private static String formatExponentForUi(double exponent) {
			if (!Double.isFinite(exponent)) {
				return "?";
			}
			String raw = String.format(Locale.ROOT, "%.2f", exponent);
			int i = raw.length();
			while (i > 0 && raw.charAt(i - 1) == '0') i--;
			if (i > 0 && raw.charAt(i - 1) == '.') i--;
			return raw.substring(0, Math.max(1, i));
		}
	}

	private static final class RangedFloatSlider extends CompatSliderButton {
		private final java.util.function.Supplier<Float> getter;
		private final java.util.function.Consumer<Float> setter;
		private final float min;
		private final float max;
		private final float step;
		private final java.util.function.Function<Float, Component> label;
		private final boolean allowTypedOutsideRange;
		private double animValue;
		private final double defaultValue01;
		private boolean defaultState;
		private final float defaultValue;

		private RangedFloatSlider(
			int x,
			int y,
			int width,
			int height,
			java.util.function.Supplier<Float> getter,
			java.util.function.Consumer<Float> setter,
			float min,
			float max,
			float step,
			java.util.function.Function<Float, Component> label,
			float defaultValue
		) {
			this(x, y, width, height, getter, setter, min, max, step, label, defaultValue, false);
		}

		private RangedFloatSlider(
			int x,
			int y,
			int width,
			int height,
			java.util.function.Supplier<Float> getter,
			java.util.function.Consumer<Float> setter,
			float min,
			float max,
			float step,
			java.util.function.Function<Float, Component> label,
			float defaultValue,
			boolean allowTypedOutsideRange
		) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.min = min;
			this.max = max;
			this.step = step;
			this.label = label;
			this.allowTypedOutsideRange = allowTypedOutsideRange;
			this.defaultValue = defaultValue;
			this.defaultValue01 = Float.isFinite(defaultValue) ? ((clamp(defaultValue, min, max) - min) / Math.max(0.0001f, (max - min))) : Double.NaN;

			updateMessage();
			this.animValue = this.value;
		}

		@Override
		protected void updateMessage() {
			float got = getter != null ? getter.get() : Float.NaN;
			this.defaultState = !Float.isFinite(got);
			if (defaultState) {
				if (Double.isFinite(defaultValue01)) {
					this.value = defaultValue01;
				}
				this.setMessage(label.apply(Float.NaN));
				return;
			}

			float knob = clamp(got, min, max);
			if (!Float.isFinite(knob)) {
				knob = (min + max) / 2.0f;
			}
			float denom = Math.max(0.0001f, (max - min));
			this.value = (knob - min) / denom;
			this.setMessage(label.apply(got));
		}

		@Override
		protected void applyValue() {
			defaultState = false;
			float raw = (float) (min + (max - min) * this.value);
			float stepped = step <= 0.0f ? raw : Math.round(raw / step) * step;
			float clamped = clamp(stepped, min, max);
			float denom = Math.max(0.0001f, (max - min));
			this.value = (clamped - min) / denom;
			setter.accept(clamped);
			updateMessage();
		}

		private static float clamp(float v, float min, float max) {
			return Math.max(min, Math.min(max, v));
		}

		@Override
		public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
			double speed = this.isHovered ? 0.55 : 0.30;
			this.animValue = Mth.lerp(speed, this.animValue, this.value);
			renderGlassySlider(guiGraphics, mouseX, mouseY, this.getX(), this.getY(), this.getWidth(), this.getHeight(), this.animValue, defaultValue01, this.getMessage(), this.active, this.isHovered);
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				Minecraft mc = Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				float got = getter != null ? getter.get() : Float.NaN;
				String initial = Float.isFinite(got) ? String.format(Locale.ROOT, "%.3f", got) : "";
				String def = Float.isFinite(defaultValue) ? String.format(Locale.ROOT, "%.3f", defaultValue) : "";
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Value"),
					initial,
					def,
					false,
					NumericInputScreen.floatFilter(),
					allowTypedOutsideRange ? null : (s -> {
						try {
							float v = Float.parseFloat(s);
							if (!Float.isFinite(v)) {
								return "Invalid number.";
							}
							if (v < min || v > max) {
								return "Value outside allowed range.";
							}
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}),
					s -> {
						try {
							float v = Float.parseFloat(s);
							if (!Float.isFinite(v)) {
								return "Invalid number.";
							}
							float next;
							if (allowTypedOutsideRange) {
								next = v;
							} else {
								float raw = v;
								float stepped = step <= 0.0f ? raw : Math.round(raw / step) * step;
								next = clamp(stepped, min, max);
							}
							if (setter != null) {
								setter.accept(next);
							}
							updateMessage();
							this.animValue = this.value;
							return null;
						} catch (NumberFormatException ignored) {
							return "Invalid number.";
						}
					}
				));
				return true;
			}
			if (event != null && this.active && this.visible && event.button() == 0 && this.isMouseOver(event.x(), event.y()) && Double.isFinite(defaultValue01) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				updateMessage();
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
			if (event != null && this.active && this.visible && event.button() == 0 && Double.isFinite(defaultValue01) && isShiftDown()) {
				this.value = defaultValue01;
				applyValue();
				updateMessage();
				return true;
			}
			return super.mouseDragged(event, dragX, dragY);
		}
	}

	private static void renderGlassySlider(
		GuiGraphics guiGraphics,
		int mouseX,
		int mouseY,
		int x,
		int y,
		int w,
		int h,
		double value,
		double defaultValue01,
		Component message,
		boolean active,
		boolean hovered
	) {
		int bg;
		if (!active) {
			bg = GlassyTheme.CONTROL_BG_DISABLED;
		} else if (hovered) {
			bg = GlassyTheme.CONTROL_BG_HOVER;
		} else {
			bg = GlassyTheme.CONTROL_BG;
		}
		int border;
		if (!active) {
			border = 0x20FFFFFF;
		} else {
			border = hovered ? GlassyTheme.CONTROL_BORDER_HOVER : GlassyTheme.CONTROL_BORDER;
		}
		guiGraphics.fill(x, y, x + w, y + h, bg);
		guiGraphics.renderOutline(x, y, w, h, border);

		int pad = 6;
		int trackH = 3;
		int trackX0 = x + pad;
		int trackX1 = x + w - pad;
		int trackY = y + h - 7;
		int trackBg = active ? 0x30FFFFFF : 0x14FFFFFF;
		guiGraphics.fill(trackX0, trackY, trackX1, trackY + trackH, trackBg);

		int knobW = 6;
		int knobH = 7;
		int knobHalf = knobW / 2;
		double clampedValue = Mth.clamp(value, 0.0, 1.0);
		int centerMin = trackX0 + knobHalf;
		int centerMax = trackX1 - knobHalf;
		int centerX = (int) Math.round(Mth.lerp(clampedValue, centerMin, Math.max(centerMin, centerMax)));

		if (Double.isFinite(defaultValue01)) {
			int notchX = (int) Math.round(Mth.lerp(Mth.clamp(defaultValue01, 0.0, 1.0), centerMin, Math.max(centerMin, centerMax)));
			guiGraphics.fill(notchX, trackY - 4, notchX + 1, trackY + trackH + 4, active ? 0x80FFFFFF : 0x40FFFFFF);
		}

		int knobX = centerX - knobHalf;
		int knobY = trackY - 2;
		int fillX = knobX + knobW / 2;
		if (fillX > trackX0) {
			int fill = active ? GlassyTheme.ACCENT_DIM : 0x204C9AFF;
			guiGraphics.fill(trackX0, trackY, Math.min(fillX, trackX1), trackY + trackH, fill);
		}

		int knob;
		if (!active) {
			knob = 0x40FFFFFF;
		} else if (hovered) {
			knob = 0xFF69B0FF;
		} else {
			knob = GlassyTheme.ACCENT;
		}
		guiGraphics.fill(knobX, knobY, knobX + knobW, knobY + knobH, knob);
		guiGraphics.renderOutline(knobX, knobY, knobW, knobH, active ? 0x80FFFFFF : 0x30FFFFFF);

		if (message != null) {
			int color = active ? GlassyTheme.TEXT : 0xFF6C7A8B;
			var font = Minecraft.getInstance().font;
			guiGraphics.drawCenteredString(font, message, x + w / 2, y + 4, color);
		}
	}
}
