package com.wwaypoints.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

public final class GlassyIntSlider extends CompatSliderButton {
	private final IntSupplier getter;
	private final IntConsumer setter;
	private final int min;
	private final int max;
	private final int step;
	private final IntFunction<Component> label;
	private double animValue;
	private final double defaultValue01;
	private final int defaultValue;

	public GlassyIntSlider(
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

	public void refreshFromConfig() {
		updateMessage();
	}

	@Override
	protected void updateMessage() {
		int got = getter != null ? getter.getAsInt() : min;
		int knob = clamp(got, min, max);
		this.value = (knob - min) / Math.max(1.0, (max - min));
		if (label != null) {
			this.setMessage(label.apply(knob));
		} else {
			this.setMessage(Component.literal(Integer.toString(knob)));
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
			int initial = getter != null ? getter.getAsInt() : defaultValue;
			mc.setScreen(new NumericInputScreen(
				parent,
				Component.literal("Set Value"),
				Component.literal("Value"),
				Integer.toString(clamp(initial, min, max)),
				Integer.toString(clamp(defaultValue, min, max)),
				NumericInputScreen.intFilter(),
				s -> {
					try {
						int v = Integer.parseInt(s);
						v = clamp(v, min, max);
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

	private static boolean isShiftDown() {
		Window window = Minecraft.getInstance().getWindow();
		return InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT)
			|| InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	private static int clamp(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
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

