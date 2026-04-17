package com.wwaypoints.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public final class GlassyDropdown<T> extends AbstractWidget {
	private static OpenMenu<?> openMenu;
	private static OpenMenu<?> renderedMenu;
	private static float menuVisualProgress;
	private static long menuAnimLastMillis = -1L;
	private static final float MENU_OPEN_MS = 150.0f;
	private static final float MENU_CLOSE_MS = 110.0f;

	public enum Style {
		DEFAULT,
		EMBEDDED_ROW
	}

	private final List<T> values;
	private final Function<T, String> labeler;
	private final Function<T, ItemStack> iconer;
	private final java.util.function.Consumer<T> onChanged;
	private final Style style;
	private T value;

	private record OpenMenu<T>(
		GlassyDropdown<T> owner,
		int x,
		int y,
		int w,
		int rowH,
		int scrollRow
	) {}

	public GlassyDropdown(int x, int y, int w, int h, List<T> values, T initialValue, Function<T, String> labeler, java.util.function.Consumer<T> onChanged) {
		this(x, y, w, h, values, initialValue, labeler, null, onChanged, Style.DEFAULT);
	}

	public GlassyDropdown(
		int x,
		int y,
		int w,
		int h,
		List<T> values,
		T initialValue,
		Function<T, String> labeler,
		java.util.function.Consumer<T> onChanged,
		Style style
	) {
		this(x, y, w, h, values, initialValue, labeler, null, onChanged, style);
	}

	public GlassyDropdown(
		int x,
		int y,
		int w,
		int h,
		List<T> values,
		T initialValue,
		Function<T, String> labeler,
		Function<T, ItemStack> iconer,
		java.util.function.Consumer<T> onChanged
	) {
		this(x, y, w, h, values, initialValue, labeler, iconer, onChanged, Style.DEFAULT);
	}

	public GlassyDropdown(
		int x,
		int y,
		int w,
		int h,
		List<T> values,
		T initialValue,
		Function<T, String> labeler,
		Function<T, ItemStack> iconer,
		java.util.function.Consumer<T> onChanged,
		Style style
	) {
		super(x, y, w, h, Component.empty());
		this.values = values != null ? values : List.of();
		this.value = initialValue;
		this.labeler = labeler != null ? labeler : (v -> v != null ? v.toString() : "");
		this.iconer = iconer;
		this.onChanged = onChanged;
		this.style = style != null ? style : Style.DEFAULT;
	}

	public T getValue() {
		return value;
	}

	public void setValue(T value) {
		this.value = value;
	}

	private String labelFor(T v) {
		String s = labeler.apply(v);
		return s != null ? s : "";
	}

	private ItemStack iconFor(T v) {
		if (iconer == null) {
			return null;
		}
		try {
			ItemStack stack = iconer.apply(v);
			return (stack == null || stack.isEmpty()) ? null : stack;
		} catch (Exception ignored) {
			return null;
		}
	}

	private boolean isMenuOpen() {
		return openMenu != null && openMenu.owner == this;
	}

	private void openMenu() {
		if (!active || !visible || values.isEmpty()) {
			return;
		}
		int rowH = Math.max(14, getHeight());
		setOpenMenu(new OpenMenu<>(this, getX(), getY() + getHeight() + 2, getWidth(), rowH, 0), true);
	}

	private void closeMenu() {
		if (isMenuOpen()) {
			animateCloseMenu();
		}
	}

	public static boolean isAnyMenuOpen() {
		return openMenu != null;
	}

	public static void closeAnyMenu() {
		openMenu = null;
		renderedMenu = null;
		menuVisualProgress = 0.0f;
		menuAnimLastMillis = -1L;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		if (!active || !visible) return false;
		if (event.button() == 0 && isMouseOver(event.x(), event.y())) {
			if (isMenuOpen()) {
				closeMenu();
			} else {
				openMenu();
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	public static boolean handleGlobalClick(net.minecraft.client.input.MouseButtonEvent event) {
		if (openMenu == null || event == null) {
			return false;
		}
		tickMenuAnimation();
		// When any dropdown menu is open, capture mouse input so clicks don't leak to UI behind it.
		if (event.button() != 0) {
			animateCloseMenu();
			return true;
		}

		@SuppressWarnings("unchecked")
		OpenMenu<Object> menu = (OpenMenu<Object>) openMenu;
		GlassyDropdown<Object> owner = menu.owner;
		if (owner == null) {
			closeAnyMenu();
			return false;
		}

		double mx = event.x();
		double my = event.y();

		int menuX = menuLeft(menu);
		int menuY = renderedMenuTop(menu);
		int menuW = menuWidth(menu);
		int menuH = menuHeight(menu);

		boolean overField = owner.isMouseOver(mx, my);
		boolean overMenu = mx >= menuX && mx <= (menuX + menuW) && my >= menuY && my <= (menuY + menuH);
		if (!overField && !overMenu) {
			animateCloseMenu();
			return true;
		}
		if (!overMenu) {
			return false;
		}

		int visible = menuVisibleRows(menu);
		int rowIndex = (int) ((my - menuY - 3) / menu.rowH);
		if (rowIndex < 0 || rowIndex >= visible) {
			return true;
		}
		int idx = menu.scrollRow + rowIndex;
		if (idx < 0 || idx >= owner.values.size()) {
			return true;
		}
		Object chosen = owner.values.get(idx);
		if (!Objects.equals(chosen, owner.value)) {
			owner.value = chosen;
			if (owner.onChanged != null) {
				owner.onChanged.accept(chosen);
			}
		}
		animateCloseMenu();
		return true;
	}

	public static boolean handleGlobalScroll(double mouseX, double mouseY, double deltaY) {
		if (openMenu == null) {
			return false;
		}
		tickMenuAnimation();

		@SuppressWarnings("unchecked")
		OpenMenu<Object> menu = (OpenMenu<Object>) openMenu;
		GlassyDropdown<Object> owner = menu.owner;
		if (owner == null) {
			closeAnyMenu();
			return true;
		}

		int menuX = menuLeft(menu);
		int menuY = renderedMenuTop(menu);
		int menuW = menuWidth(menu);
		int menuH = menuHeight(menu);
		boolean overMenu = mouseX >= menuX && mouseX <= (menuX + menuW) && mouseY >= menuY && mouseY <= (menuY + menuH);
		if (!overMenu) {
			animateCloseMenu();
			return true;
		}

		int visible = menuVisibleRows(menu);
		int maxRow = Math.max(0, owner.values.size() - visible);
		int next = Mth.clamp(menu.scrollRow - (int) Math.signum(deltaY), 0, maxRow);
		setOpenMenu(new OpenMenu<>(owner, menu.x, menu.y, menu.w, menu.rowH, next), false);
		return true;
	}

	public static void renderGlobalMenu(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		tickMenuAnimation();
		if (openMenu == null && renderedMenu == null) {
			return;
		}

		guiGraphics.pose().pushMatrix();
		@SuppressWarnings("unchecked")
		OpenMenu<Object> menu = (OpenMenu<Object>) (openMenu != null ? openMenu : renderedMenu);
		GlassyDropdown<Object> owner = menu.owner;
		if (owner == null) {
			openMenu = null;
			renderedMenu = null;
			menuVisualProgress = 0.0f;
			guiGraphics.pose().popMatrix();
			return;
		}

		int x = menuLeft(menu);
		int y = menuTop(menu);
		int w = menuWidth(menu);
		int h = menuHeight(menu);
		float reveal = easedMenuProgress();
		if (reveal <= 0.001f) {
			guiGraphics.pose().popMatrix();
			return;
		}
		float slideY = currentMenuSlideY();
		double hoverMouseY = mouseY - slideY;
		guiGraphics.pose().translate(0.0f, slideY);
		guiGraphics.fill(x, y, x + w, y + h, multiplyAlpha(0xE0101010, 0.76f + 0.24f * reveal));
		guiGraphics.fill(x + 1, y + 1, x + w - 1, y + 2, multiplyAlpha(0x30FFFFFF, 0.45f + 0.35f * reveal));
		guiGraphics.renderOutline(x, y, w, h, multiplyAlpha(GlassyTheme.PANEL_BORDER_STRONG, 0.65f + 0.35f * reveal));

		Minecraft mc = Minecraft.getInstance();
		int textYPad = Math.max(0, (menu.rowH - mc.font.lineHeight) / 2);
		int visible = menuVisibleRows(menu);
		int rowY = y + 3;
		for (int i = 0; i < visible; i++) {
			int idx = menu.scrollRow + i;
			if (idx < 0 || idx >= owner.values.size()) {
				break;
			}
			Object v = owner.values.get(idx);
			boolean hovered = mouseX >= x && mouseX <= x + w && hoverMouseY >= rowY && hoverMouseY <= rowY + menu.rowH;
			boolean selected = Objects.equals(v, owner.value);
			if (selected) {
				guiGraphics.fill(x + 1, rowY, x + w - 1, rowY + menu.rowH, multiplyAlpha(GlassyTheme.ROW_SELECTED_BG, 0.60f + 0.40f * reveal));
				guiGraphics.fill(x + 1, rowY, x + 3, rowY + menu.rowH, multiplyAlpha(GlassyTheme.ROW_SELECTED_STRIP, 0.80f + 0.20f * reveal));
			} else if (hovered) {
				guiGraphics.fill(x + 1, rowY, x + w - 1, rowY + menu.rowH, multiplyAlpha(GlassyTheme.ROW_HOVER_BG, 0.55f + 0.45f * reveal));
			}
			ItemStack icon = owner.iconFor(v);
			int textX = x + 8;
			if (icon != null) {
				try {
					guiGraphics.renderItem(icon, x + 4, rowY + (menu.rowH - 16) / 2);
				} catch (Exception ignored) {
				}
				textX = x + 24;
			}
			String text = owner.labelFor(v);
			guiGraphics.drawString(mc.font, Component.literal(text), textX, rowY + textYPad, multiplyAlpha(GlassyTheme.TEXT, 0.55f + 0.45f * reveal), false);
			rowY += menu.rowH;
		}

		if (owner.values.size() > visible) {
			int trackX = x + w - 4;
			int trackY0 = y + 2;
			int trackY1 = y + h - 2;
			int trackH = trackY1 - trackY0;
			int thumbH = Math.max(18, (int) Math.round((double) visible / (double) owner.values.size() * trackH));
			int maxRow = Math.max(1, owner.values.size() - visible);
			int thumbY = trackY0 + (int) Math.round((menu.scrollRow / (double) maxRow) * (trackH - thumbH));
			guiGraphics.fill(trackX, trackY0, trackX + 2, trackY1, multiplyAlpha(0x3FFFFFFF, 0.40f + 0.25f * reveal));
			guiGraphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, multiplyAlpha(0xB0FFFFFF, 0.60f + 0.40f * reveal));
		}
		guiGraphics.pose().popMatrix();
	}

	private static int menuVisibleRows(OpenMenu<?> menu) {
		int max = 10;
		GlassyDropdown<?> owner = menu.owner;
		int size = owner != null ? owner.values.size() : 0;
		return Math.min(max, size);
	}

	private static int menuWidth(OpenMenu<?> menu) {
		GlassyDropdown<?> owner = menu.owner;
		if (owner == null) return menu.w;
		@SuppressWarnings("unchecked")
		GlassyDropdown<Object> typed = (GlassyDropdown<Object>) owner;
		Minecraft mc = Minecraft.getInstance();
		int w = menu.w;
		for (Object v : owner.values) {
			String s = typed.labelFor(v);
			int extra = typed.iconFor(v) != null ? 20 : 0;
			w = Math.max(w, mc.font.width(s) + 16 + extra);
		}
		return Math.max(menu.w, w);
	}

	private static int menuHeight(OpenMenu<?> menu) {
		return 6 + menuVisibleRows(menu) * menu.rowH;
	}

	private static int menuLeft(OpenMenu<?> menu) {
		int menuW = menuWidth(menu);
		Minecraft mc = Minecraft.getInstance();
		int screenW = mc.screen != null ? mc.screen.width : mc.getWindow().getGuiScaledWidth();
		int maxLeft = Math.max(0, screenW - menuW - 2);
		return Mth.clamp(menu.x, 2, maxLeft);
	}

	private static int menuTop(OpenMenu<?> menu) {
		return menu.y;
	}

	private static int renderedMenuTop(OpenMenu<?> menu) {
		return Math.round(menuTop(menu) + currentMenuSlideY());
	}

	@Override
	protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		float openVisual = visualOpenAmount(this);

		if (style == Style.EMBEDDED_ROW) {
			WwUiStyle.drawRowBackground(guiGraphics, x, y, w, h, isHovered, openVisual > 0.0f, active);

			int segW = 26;
			int segX = x + w - segW;
			guiGraphics.fill(segX, y, x + w, y + h, lerpArgb(0x18000000, 0x244C9AFF, openVisual * 0.55f));
			guiGraphics.fill(segX + 1, y + 1, x + w - 1, y + 2, lerpArgb(0x18FFFFFF, 0x32FFFFFF, openVisual * 0.40f));
			drawDropdownCaret(guiGraphics, segX, y, segW, h, active, openVisual);

			Minecraft mc = Minecraft.getInstance();
			ItemStack icon = iconFor(value);
			int iconPad = icon != null ? 18 : 0;
			if (icon != null) {
				try {
					guiGraphics.renderItem(icon, x + 10, y + (h - 16) / 2);
				} catch (Exception ignored) {
				}
			}
			String label = labelFor(value);
			int maxW = Math.max(0, segX - 10 - (x + 10 + iconPad) - 8);
			if (mc.font.width(label) > maxW && maxW > mc.font.width("...")) {
				label = mc.font.plainSubstrByWidth(label, maxW - mc.font.width("...")) + "...";
			}
			int textY = y + Math.max(0, (h - mc.font.lineHeight) / 2);
			guiGraphics.drawString(mc.font, Component.literal(label), x + 10 + iconPad, textY, active ? GlassyTheme.TEXT : GlassyTheme.TEXT_SUBTLE, false);
			return;
		}

		int bg;
		if (!active) {
			bg = GlassyTheme.CONTROL_BG_DISABLED;
		} else if (isHovered) {
			bg = GlassyTheme.CONTROL_BG_HOVER;
		} else {
			bg = GlassyTheme.CONTROL_BG;
		}
		int border = isHovered && active ? GlassyTheme.CONTROL_BORDER_HOVER : GlassyTheme.CONTROL_BORDER;
		bg = lerpArgb(bg, GlassyTheme.CONTROL_BG_STRONG, openVisual * 0.28f);
		border = lerpArgb(border, GlassyTheme.ACCENT_DIM, openVisual * 0.65f);
		guiGraphics.fill(x, y, x + w, y + h, bg);
		guiGraphics.renderOutline(x, y, w, h, border);

		Minecraft mc = Minecraft.getInstance();
		ItemStack icon = iconFor(value);
		int iconPad = icon != null ? 18 : 0;
		if (icon != null) {
			try {
				guiGraphics.renderItem(icon, x + 4, y + (h - 16) / 2);
			} catch (Exception ignored) {
			}
		}

		String label = labelFor(value);
		int textW = mc.font.width(label);
		int maxW = Math.max(0, w - 18 - 6 - iconPad);
		if (textW > maxW && maxW > mc.font.width("…")) {
			label = mc.font.plainSubstrByWidth(label, maxW - mc.font.width("…")) + "…";
		}
		int textY = y + Math.max(0, (h - mc.font.lineHeight) / 2);
		guiGraphics.drawString(mc.font, Component.literal(label), x + 6 + iconPad, textY, active ? GlassyTheme.TEXT : GlassyTheme.TEXT_SUBTLE, false);

		drawDropdownCaret(guiGraphics, x + w - 13, y, 10, h, active, openVisual);
	}

	private static void setOpenMenu(OpenMenu<?> menu, boolean restarting) {
		openMenu = menu;
		if (menu != null) {
			renderedMenu = menu;
		}
		if (restarting) {
			menuVisualProgress = 0.0f;
		}
		menuAnimLastMillis = System.currentTimeMillis();
	}

	private static void animateCloseMenu() {
		if (renderedMenu == null) {
			renderedMenu = openMenu;
		}
		openMenu = null;
		menuAnimLastMillis = System.currentTimeMillis();
	}

	private static void tickMenuAnimation() {
		long now = System.currentTimeMillis();
		if (menuAnimLastMillis < 0L) {
			menuAnimLastMillis = now;
		}
		float deltaMs = Math.max(0L, now - menuAnimLastMillis);
		menuAnimLastMillis = now;
		float target = openMenu != null ? 1.0f : 0.0f;
		float duration = target > menuVisualProgress ? MENU_OPEN_MS : MENU_CLOSE_MS;
		if (duration <= 0.0f) {
			menuVisualProgress = target;
		} else if (target > menuVisualProgress) {
			menuVisualProgress = Math.min(target, menuVisualProgress + (deltaMs / duration));
		} else if (target < menuVisualProgress) {
			menuVisualProgress = Math.max(target, menuVisualProgress - (deltaMs / duration));
		}
		if (openMenu != null) {
			renderedMenu = openMenu;
		} else if (menuVisualProgress <= 0.001f) {
			renderedMenu = null;
			menuVisualProgress = 0.0f;
		}
	}

	private static float visualOpenAmount(GlassyDropdown<?> dropdown) {
		if (openMenu != null && openMenu.owner == dropdown) {
			return easedMenuProgress();
		}
		if (renderedMenu != null && renderedMenu.owner == dropdown) {
			return easedMenuProgress();
		}
		return 0.0f;
	}

	private static float easedMenuProgress() {
		float t = Mth.clamp(menuVisualProgress, 0.0f, 1.0f);
		float inv = 1.0f - t;
		return 1.0f - inv * inv * inv;
	}

	private static float currentMenuSlideY() {
		return (1.0f - easedMenuProgress()) * -4.0f;
	}

	private static int multiplyAlpha(int color, float alphaScale) {
		alphaScale = Mth.clamp(alphaScale, 0.0f, 1.0f);
		int alpha = (color >>> 24) & 0xFF;
		int scaledAlpha = Mth.clamp(Math.round(alpha * alphaScale), 0, 255);
		return (scaledAlpha << 24) | (color & 0x00FFFFFF);
	}

	private static int lerpArgb(int from, int to, float t) {
		t = Mth.clamp(t, 0.0f, 1.0f);
		int fromA = (from >>> 24) & 0xFF;
		int fromR = (from >>> 16) & 0xFF;
		int fromG = (from >>> 8) & 0xFF;
		int fromB = from & 0xFF;
		int toA = (to >>> 24) & 0xFF;
		int toR = (to >>> 16) & 0xFF;
		int toG = (to >>> 8) & 0xFF;
		int toB = to & 0xFF;
		int outA = fromA + Math.round((toA - fromA) * t);
		int outR = fromR + Math.round((toR - fromR) * t);
		int outG = fromG + Math.round((toG - fromG) * t);
		int outB = fromB + Math.round((toB - fromB) * t);
		return (outA << 24) | (outR << 16) | (outG << 8) | outB;
	}

	private static void drawDropdownCaret(GuiGraphics guiGraphics, int x, int y, int w, int h, boolean active, float openAmount) {
		if (guiGraphics == null || w <= 0 || h <= 0) {
			return;
		}
		openAmount = Mth.clamp(openAmount, 0.0f, 1.0f);
		int caret = active
			? lerpArgb(0xCCFFFFFF, GlassyTheme.ACCENT, openAmount * 0.30f)
			: 0x55FFFFFF;
		int cx = x + w / 2;
		int cy = y + h / 2 + Math.round(openAmount * 0.6f);
		drawCaretRow(guiGraphics, cx, cy - 1, 6, caret);
		drawCaretRow(guiGraphics, cx, cy, 4, caret);
		drawCaretRow(guiGraphics, cx, cy + 1, 2, caret);
	}

	private static void drawCaretRow(GuiGraphics guiGraphics, int centerX, int y, int width, int color) {
		int rowWidth = Math.max(2, width);
		int left = centerX - rowWidth / 2;
		guiGraphics.fill(left, y, left + rowWidth, y + 1, color);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
		narrationElementOutput.add(NarratedElementType.TITLE, Component.literal(labelFor(value)));
	}
}
