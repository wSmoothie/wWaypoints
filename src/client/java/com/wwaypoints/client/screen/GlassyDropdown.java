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

public final class GlassyDropdown<T> extends CompatAbstractWidget {
	private static OpenMenu<?> openMenu;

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
		openMenu = new OpenMenu<>(this, getX(), getY() + getHeight() + 2, getWidth(), rowH, 0);
	}

	private void closeMenu() {
		if (isMenuOpen()) {
			openMenu = null;
		}
	}

	public static boolean isAnyMenuOpen() {
		return openMenu != null;
	}

	public static void closeAnyMenu() {
		openMenu = null;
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
		// When any dropdown menu is open, capture mouse input so clicks don't leak to UI behind it.
		if (event.button() != 0) {
			openMenu = null;
			return true;
		}

		@SuppressWarnings("unchecked")
		OpenMenu<Object> menu = (OpenMenu<Object>) openMenu;
		GlassyDropdown<Object> owner = menu.owner;
		if (owner == null) {
			openMenu = null;
			return false;
		}

		double mx = event.x();
		double my = event.y();

		int menuX = menuLeft(menu);
		int menuY = menuTop(menu);
		int menuW = menuWidth(menu);
		int menuH = menuHeight(menu);

		boolean overField = owner.isMouseOver(mx, my);
		boolean overMenu = mx >= menuX && mx <= (menuX + menuW) && my >= menuY && my <= (menuY + menuH);
		if (!overField && !overMenu) {
			openMenu = null;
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
		openMenu = null;
		return true;
	}

	public static boolean handleGlobalScroll(double mouseX, double mouseY, double deltaY) {
		if (openMenu == null) {
			return false;
		}

		@SuppressWarnings("unchecked")
		OpenMenu<Object> menu = (OpenMenu<Object>) openMenu;
		GlassyDropdown<Object> owner = menu.owner;
		if (owner == null) {
			openMenu = null;
			return true;
		}

		int menuX = menuLeft(menu);
		int menuY = menuTop(menu);
		int menuW = menuWidth(menu);
		int menuH = menuHeight(menu);
		boolean overMenu = mouseX >= menuX && mouseX <= (menuX + menuW) && mouseY >= menuY && mouseY <= (menuY + menuH);
		if (!overMenu) {
			openMenu = null;
			return true;
		}

		int visible = menuVisibleRows(menu);
		int maxRow = Math.max(0, owner.values.size() - visible);
		int next = Mth.clamp(menu.scrollRow - (int) Math.signum(deltaY), 0, maxRow);
		openMenu = new OpenMenu<>(owner, menu.x, menu.y, menu.w, menu.rowH, next);
		return true;
	}

	public static void renderGlobalMenu(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		if (openMenu == null) {
			return;
		}

		guiGraphics.pose().pushMatrix();
		@SuppressWarnings("unchecked")
		OpenMenu<Object> menu = (OpenMenu<Object>) openMenu;
		GlassyDropdown<Object> owner = menu.owner;
		if (owner == null) {
			openMenu = null;
			guiGraphics.pose().popMatrix();
			return;
		}

		int x = menuLeft(menu);
		int y = menuTop(menu);
		int w = menuWidth(menu);
		int h = menuHeight(menu);
		guiGraphics.fill(x, y, x + w, y + h, 0xE0101010);
		guiGraphics.renderOutline(x, y, w, h, GlassyTheme.PANEL_BORDER_STRONG);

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
			boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= rowY && mouseY <= rowY + menu.rowH;
			boolean selected = Objects.equals(v, owner.value);
			if (selected) {
				guiGraphics.fill(x + 1, rowY, x + w - 1, rowY + menu.rowH, GlassyTheme.ROW_SELECTED_BG);
			} else if (hovered) {
				guiGraphics.fill(x + 1, rowY, x + w - 1, rowY + menu.rowH, GlassyTheme.ROW_HOVER_BG);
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
			guiGraphics.drawString(mc.font, Component.literal(text), textX, rowY + textYPad, GlassyTheme.TEXT, false);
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
			guiGraphics.fill(trackX, trackY0, trackX + 2, trackY1, 0x3FFFFFFF);
			guiGraphics.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xB0FFFFFF);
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
		return menu.x;
	}

	private static int menuTop(OpenMenu<?> menu) {
		return menu.y;
	}

	@Override
	protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		if (style == Style.EMBEDDED_ROW) {
			WwUiStyle.drawRowBackground(guiGraphics, x, y, w, h, isHovered, isMenuOpen(), active);

			int segW = 26;
			int segX = x + w - segW;
			guiGraphics.fill(segX, y, x + w, y + h, 0x18000000);
			guiGraphics.fill(segX + 1, y + 1, x + w - 1, y + 2, 0x18FFFFFF);
			WwUiStyle.drawDropdownCaret(guiGraphics, segX, y, segW, h, active);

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

		// caret
		int cx = x + w - 10;
		int cy = y + h / 2;
		int caret = active ? 0xCCFFFFFF : 0x55FFFFFF;
		guiGraphics.fill(cx, cy - 1, cx + 6, cy, caret);
		guiGraphics.fill(cx + 1, cy, cx + 5, cy + 1, caret);
		guiGraphics.fill(cx + 2, cy + 1, cx + 4, cy + 2, caret);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
		narrationElementOutput.add(NarratedElementType.TITLE, Component.literal(labelFor(value)));
	}
}
