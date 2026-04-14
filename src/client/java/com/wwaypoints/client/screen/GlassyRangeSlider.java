package com.wwaypoints.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

public final class GlassyRangeSlider extends CompatAbstractWidget {
	private enum Handle {
		START,
		END
	}

	private final float min;
	private final float max;
	private final float step;
	private final float exponent;

	private final Supplier<Float> startGetter;
	private final Supplier<Float> endGetter;
	private final BiConsumer<Float, Float> setter;
	private final Supplier<Component> messageSupplier;
	private final Supplier<Float> defaultStartGetter;
	private final Supplier<Float> defaultEndGetter;

	private boolean pressedVisual;
	private Handle draggingHandle;

	public GlassyRangeSlider(
		int x,
		int y,
		int w,
		int h,
		float min,
		float max,
		float step,
		float exponent,
		Supplier<Float> startGetter,
		Supplier<Float> endGetter,
		BiConsumer<Float, Float> setter,
		Supplier<Component> messageSupplier
	) {
		this(x, y, w, h, min, max, step, exponent, startGetter, endGetter, setter, messageSupplier, null, null);
	}

	public GlassyRangeSlider(
		int x,
		int y,
		int w,
		int h,
		float min,
		float max,
		float step,
		float exponent,
		Supplier<Float> startGetter,
		Supplier<Float> endGetter,
		BiConsumer<Float, Float> setter,
		Supplier<Component> messageSupplier,
		Supplier<Float> defaultStartGetter,
		Supplier<Float> defaultEndGetter
	) {
		super(x, y, w, h, Component.empty());
		this.min = min;
		this.max = Math.max(min + 0.001f, max);
		this.step = Math.max(0.0f, step);
		this.exponent = exponent > 0.0f ? exponent : 1.0f;
		this.startGetter = Objects.requireNonNull(startGetter, "startGetter");
		this.endGetter = Objects.requireNonNull(endGetter, "endGetter");
		this.setter = Objects.requireNonNull(setter, "setter");
		this.messageSupplier = messageSupplier;
		this.defaultStartGetter = defaultStartGetter;
		this.defaultEndGetter = defaultEndGetter;
	}

	private float getStart() {
		Float v = startGetter.get();
		return sanitize(v != null ? v : 0.0f);
	}

	private float getEnd() {
		Float v = endGetter.get();
		return sanitize(v != null ? v : 0.0f);
	}

	private float sanitize(float v) {
		if (!Float.isFinite(v)) {
			return min;
		}
		return Mth.clamp(v, min, max);
	}

	private float roundStep(float v) {
		if (step <= 0.0f) {
			return v;
		}
		return Math.round(v / step) * step;
	}

	private float toT(float v) {
		float vv = Mth.clamp((v - min) / (max - min), 0.0f, 1.0f);
		if (exponent == 1.0f) {
			return vv;
		}
		return (float) Math.pow(vv, 1.0 / exponent);
	}

	private float fromT(float t) {
		float tt = Mth.clamp(t, 0.0f, 1.0f);
		if (exponent != 1.0f) {
			tt = (float) Math.pow(tt, exponent);
		}
		return min + tt * (max - min);
	}

	private int trackX() {
		return getX() + 10;
	}

	private int trackW() {
		return Math.max(1, getWidth() - 20);
	}

	private int handleXForValue(float v) {
		float t = toT(v);
		// Inverted axis: larger values are further left (matches "Start -> End" mental model for fade ranges).
		return trackX() + Math.round((1.0f - t) * trackW());
	}

	private float valueForMouse(double mx) {
		double t = 1.0 - ((mx - trackX()) / Math.max(1.0, trackW()));
		float v = fromT((float) t);
		return roundStep(sanitize(v));
	}

	private Handle pickHandle(double mx) {
		int sx = handleXForValue(getStart());
		int ex = handleXForValue(getEnd());
		double ds = Math.abs(mx - sx);
		double de = Math.abs(mx - ex);
		if (ds == de) {
			return mx >= sx ? Handle.START : Handle.END;
		}
		return ds < de ? Handle.START : Handle.END;
	}

	private void applyDrag(double mx, Handle handle) {
		float start = getStart();
		float end = getEnd();
		float next = valueForMouse(mx);

		if (handle == Handle.END) {
			end = Math.min(next, start);
		} else {
			start = Math.max(next, end);
		}
		setter.accept(start, end);
	}

	private Component sliderMessage() {
		if (messageSupplier != null) {
			Component c = messageSupplier.get();
			if (c != null) {
				return c;
			}
		}
		float start = getStart();
		float end = getEnd();
		return Component.literal(String.format(java.util.Locale.ROOT, "%.1f -> %.1f", start, end));
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null && active && visible && event.button() == 1 && isMouseOver(event.x(), event.y())) {
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			if (mc == null) {
				return true;
			}
			Screen parent = mc.screen;

			Float gotStart = startGetter.get();
			Float gotEnd = endGetter.get();
			float curStart = gotStart != null && Float.isFinite(gotStart) ? gotStart : 0.0f;
			float curEnd = gotEnd != null && Float.isFinite(gotEnd) ? gotEnd : 0.0f;

			float defStart = curStart;
			float defEnd = curEnd;
			if (defaultStartGetter != null) {
				Float ds = defaultStartGetter.get();
				if (ds != null && Float.isFinite(ds)) {
					defStart = ds;
				}
			}
			if (defaultEndGetter != null) {
				Float de = defaultEndGetter.get();
				if (de != null && Float.isFinite(de)) {
					defEnd = de;
				}
			}

			mc.setScreen(new RangeInputScreen(
				parent,
				Component.literal("Set Value"),
				Component.literal("Start"),
				Component.literal("End"),
				String.format(java.util.Locale.ROOT, "%.3f", curStart),
				String.format(java.util.Locale.ROOT, "%.3f", curEnd),
				String.format(java.util.Locale.ROOT, "%.3f", defStart),
				String.format(java.util.Locale.ROOT, "%.3f", defEnd),
				NumericInputScreen.floatFilter(),
				(startText, endText) -> {
					try {
						float start = Float.parseFloat(startText);
						float end = Float.parseFloat(endText);
						if (!Float.isFinite(start) || !Float.isFinite(end)) {
							return "Invalid number.";
						}
						if (start < min) {
							return "Start must be \u2265 " + min + ".";
						}
						if (end < min) {
							return "End must be \u2265 " + min + ".";
						}
						if (start < end) {
							return "Start must be \u2265 End.";
						}
						return null;
					} catch (NumberFormatException ignored) {
						return "Invalid number.";
					}
				},
				(startText, endText) -> {
					try {
						float start = Float.parseFloat(startText);
						float end = Float.parseFloat(endText);
						if (!Float.isFinite(start) || !Float.isFinite(end)) {
							return "Invalid number.";
						}
						start = Math.max(min, start);
						end = Math.max(min, end);
						if (step > 0.0f) {
							start = Math.round(start / step) * step;
							end = Math.round(end / step) * step;
						}
						if (start < end) {
							return "Start must be \u2265 End.";
						}
						setter.accept(start, end);
						return null;
					} catch (NumberFormatException ignored) {
						return "Invalid number.";
					}
				}
			));
			return true;
		}
		if (event != null && active && visible && event.button() == 0 && isMouseOver(event.x(), event.y())) {
			pressedVisual = true;
			draggingHandle = pickHandle(event.x());
			applyDrag(event.x(), draggingHandle);
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event != null && event.button() == 0) {
			pressedVisual = false;
			draggingHandle = null;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event != null && active && visible && draggingHandle != null) {
			applyDrag(event.x(), draggingHandle);
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		boolean hovered = isMouseOver(mouseX, mouseY);
		WwUiStyle.drawRowBackground(guiGraphics, x, y, w, h, hovered, pressedVisual, active);

		float start = getStart();
		float end = getEnd();
		if (start < end) {
			float tmp = start;
			start = end;
			end = tmp;
		}

		int tx = trackX();
		int tw = trackW();
		int th = 3;
		int ty = y + h - 7;
		guiGraphics.fill(tx, ty, tx + tw, ty + th, 0x3AFFFFFF);
		guiGraphics.hLine(tx, tx + tw, ty, 0x22000000);
		guiGraphics.hLine(tx, tx + tw, ty + th, 0x22000000);

		int startX = Mth.clamp(handleXForValue(start), tx, tx + tw);
		int endX = Mth.clamp(handleXForValue(end), tx, tx + tw);
		int rangeX0 = Math.min(startX, endX);
		int rangeX1 = Math.max(startX, endX);
		guiGraphics.fill(rangeX0, ty, rangeX1, ty + th, GlassyTheme.ACCENT_DIM);

		int knobW = 6;
		int knobH = Math.max(9, Math.min(12, h - 8));
		int knobY = (ty + th / 2) - knobH / 2;
		knobY = Mth.clamp(knobY, y + 2, y + h - knobH - 2);

		drawKnob(guiGraphics, startX - knobW / 2, knobY, knobW, knobH, active);
		drawKnob(guiGraphics, endX - knobW / 2, knobY, knobW, knobH, active);

		int textColor = active ? GlassyTheme.TEXT : GlassyTheme.TEXT_SUBTLE;
		guiGraphics.drawCenteredString(
			net.minecraft.client.Minecraft.getInstance().font,
			sliderMessage(),
			x + w / 2,
			y + 2,
			textColor
		);
	}

	private static void drawKnob(GuiGraphics g, int x, int y, int w, int h, boolean active) {
		int bg = active ? 0xFF8FA0B3 : 0xFF5A626B;
		g.fill(x, y, x + w, y + h, bg);
		g.renderOutline(x, y, w, h, 0xFF000000);
	}

	@Override
	protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput narrationElementOutput) {
	}
}
