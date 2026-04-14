package com.wwaypoints.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class GlassyToggle extends CompatAbstractWidget {
	private final BooleanSupplier getter;
	private final Consumer<Boolean> setter;
	private float anim = Float.NaN;

	public GlassyToggle(int x, int y, int w, int h, BooleanSupplier getter, Consumer<Boolean> setter) {
		super(x, y, w, h, Component.empty());
		this.getter = getter;
		this.setter = setter;
	}

	private boolean value() {
		return getter != null && getter.getAsBoolean();
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null && active && visible && event.button() == 0 && isMouseOver(event.x(), event.y())) {
			if (setter != null) {
				setter.accept(!value());
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		boolean on = value();
		float target = on ? 1.0f : 0.0f;
		if (!Float.isFinite(anim)) {
			anim = target;
		} else {
			float speed = (isHovered && active) ? 0.35f : 0.22f;
			anim = Mth.lerp(speed, anim, target);
		}

		int trackOff = active ? GlassyTheme.CONTROL_BG : GlassyTheme.CONTROL_BG_DISABLED;
		int trackOn = 0x404C9AFF;
		int track = lerpRgb(trackOff, trackOn, anim);

		int border = isHovered && active ? GlassyTheme.CONTROL_BORDER_HOVER : GlassyTheme.CONTROL_BORDER;
		int knob = on ? 0xFFEAF4FF : 0xFFE6E6E6;

		guiGraphics.fill(x, y, x + w, y + h, track);
		guiGraphics.renderOutline(x, y, w, h, border);

		int knobSize = Math.max(8, h - 6);
		int knobX = (int) Math.round(Mth.lerp(anim, x + 3, x + w - knobSize - 3));
		int knobY = y + (h - knobSize) / 2;
		guiGraphics.fill(knobX, knobY, knobX + knobSize, knobY + knobSize, knob);
		guiGraphics.renderOutline(knobX, knobY, knobSize, knobSize, 0x60FFFFFF);
	}

	private static int lerpRgb(int a, int b, float t) {
		t = Mth.clamp(t, 0.0f, 1.0f);
		int ar = (a >> 16) & 0xFF;
		int ag = (a >> 8) & 0xFF;
		int ab = a & 0xFF;
		int br = (b >> 16) & 0xFF;
		int bg = (b >> 8) & 0xFF;
		int bb = b & 0xFF;
		int r = (int) Math.round(Mth.lerp(t, ar, br));
		int g = (int) Math.round(Mth.lerp(t, ag, bg));
		int bl = (int) Math.round(Mth.lerp(t, ab, bb));
		int alpha = (a >>> 24);
		if (alpha == 0) {
			alpha = 0x40;
		}
		return (alpha << 24) | (r << 16) | (g << 8) | bl;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
		narrationElementOutput.add(NarratedElementType.TITLE, Component.literal(value() ? "Enabled" : "Disabled"));
	}
}
