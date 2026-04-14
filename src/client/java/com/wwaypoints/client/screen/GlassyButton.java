package com.wwaypoints.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

public final class GlassyButton extends CompatAbstractWidget {
	public enum Style {
		DEFAULT,
		PRIMARY,
		DANGER
	}

	private final Runnable onPress;
	private final boolean strong;
	private final Style style;
	private boolean pressedVisual;

	public GlassyButton(int x, int y, int w, int h, Component message, Runnable onPress) {
		this(x, y, w, h, message, onPress, false);
	}

	public GlassyButton(int x, int y, int w, int h, Component message, Runnable onPress, boolean strong) {
		this(x, y, w, h, message, onPress, strong, Style.DEFAULT);
	}

	public GlassyButton(int x, int y, int w, int h, Component message, Runnable onPress, boolean strong, Style style) {
		super(x, y, w, h, message != null ? message : Component.empty());
		this.onPress = onPress;
		this.strong = strong;
		this.style = style != null ? style : Style.DEFAULT;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null && active && visible && event.button() == 0 && isMouseOver(event.x(), event.y())) {
			pressedVisual = true;
			if (onPress != null) {
				onPress.run();
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event != null && event.button() == 0) {
			pressedVisual = false;
		}
		return super.mouseReleased(event);
	}

	@Override
	protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		int bg;
		int border;
		if (!active) {
			bg = GlassyTheme.CONTROL_BG_DISABLED;
			border = strong ? GlassyTheme.CONTROL_BORDER_STRONG : GlassyTheme.CONTROL_BORDER;
		} else if (pressedVisual && isHovered) {
			bg = styleBgPressed();
			border = styleBorderHover();
		} else if (isHovered) {
			bg = styleBgHover();
			border = styleBorderHover();
		} else {
			bg = styleBg();
			border = styleBorder();
		}

		guiGraphics.fill(x, y, x + w, y + h, bg);
		guiGraphics.renderOutline(x, y, w, h, border);
		// Subtle highlight to avoid the "thin outlined box" look.
		guiGraphics.hLine(x + 1, x + w - 2, y + 1, 0x16FFFFFF);
		if (pressedVisual && isHovered) {
			guiGraphics.hLine(x + 1, x + w - 2, y + 1, 0x24000000);
			guiGraphics.vLine(x + 1, y + 1, y + h - 2, 0x24000000);
		}

		Component msg = getMessage();
		if (msg == null) {
			return;
		}

		var font = net.minecraft.client.Minecraft.getInstance().font;
		int maxW = Math.max(0, w - 12);
		String rawLabel = msg.getString();
		boolean onOffToggle = "ON".equals(rawLabel) || "OFF".equals(rawLabel);
		int textY = y + Math.max(0, (h - font.lineHeight) / 2) + (onOffToggle ? 4 : 2);

		if (font.width(msg) <= maxW) {
			int baseColor = active ? 0xFFFFFFFF : GlassyTheme.TEXT_SUBTLE;
			guiGraphics.drawCenteredString(font, msg, x + w / 2, textY, baseColor);
			return;
		}

		// Fallback truncation path for overlong labels. This loses per-span styles, but preserves layout.
		int color = active ? GlassyTheme.TEXT : GlassyTheme.TEXT_SUBTLE;
		String s = msg.getString();
		String ellipsis = "…";
		if (font.width(s) > maxW && maxW > font.width(ellipsis)) {
			s = font.plainSubstrByWidth(s, maxW - font.width(ellipsis)) + ellipsis;
		}
		guiGraphics.drawCenteredString(font, Component.literal(s), x + w / 2, textY, color);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
		narrationElementOutput.add(NarratedElementType.TITLE, getMessage());
	}

	private int styleBg() {
		return switch (style) {
			case PRIMARY -> strong ? 0x7A2F4A72 : 0x60304058;
			case DANGER -> strong ? 0x7A3A2020 : 0x60382020;
			default -> strong ? 0x70303030 : GlassyTheme.CONTROL_BG;
		};
	}

	private int styleBgHover() {
		return switch (style) {
			case PRIMARY -> strong ? 0x8C3A5A86 : 0x703A4A72;
			case DANGER -> strong ? 0x8C4A2424 : 0x70402020;
			default -> strong ? 0x8A404040 : GlassyTheme.CONTROL_BG_HOVER;
		};
	}

	private int styleBgPressed() {
		return switch (style) {
			case PRIMARY -> strong ? 0x9A41648F : 0x80406078;
			case DANGER -> strong ? 0x9A5A2A2A : 0x804A2424;
			default -> strong ? 0xA03A3A3A : 0x60202020;
		};
	}

	private int styleBorder() {
		return switch (style) {
			case PRIMARY -> 0x4069B0FF;
			case DANGER -> 0x40FF6B6B;
			default -> strong ? 0x45FFFFFF : GlassyTheme.CONTROL_BORDER;
		};
	}

	private int styleBorderHover() {
		return switch (style) {
			case PRIMARY -> 0x8069B0FF;
			case DANGER -> 0x80FF6B6B;
			default -> strong ? 0x70FFFFFF : GlassyTheme.CONTROL_BORDER_HOVER;
		};
	}
}
