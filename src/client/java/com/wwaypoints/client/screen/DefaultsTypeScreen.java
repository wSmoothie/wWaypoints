package com.wwaypoints.client.screen;

import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Locale;

public final class DefaultsTypeScreen extends CompatScreen {
	public enum Kind {
		SINGLE_WAYPOINT("Single Waypoint Defaults"),
		CLUMP("Clump Defaults"),
		GROUP("Group Defaults");

		final String label;

		Kind(String label) {
			this.label = label;
		}
	}

	private final Screen parent;
	private final Kind kind;

	private CycleButton<Waypoint.DisplayMode> displayMode;
	private CycleButton<Waypoint.LabelType> labelType;
	private CycleButton<WwConfig.DefaultColorRule> colorRule;
	private EditBox fixedColor;
	private Button showDistance;
	private Button blockThroughWalls;
	private Button clumpEditDefault;

	private AbstractSliderButton outlineOpacity;
	private AbstractSliderButton fillOpacity;
	private AbstractSliderButton outlineThickness;
	private AbstractSliderButton iconScale;

	public DefaultsTypeScreen(Screen parent, Kind kind) {
		super(Component.literal(kind != null ? kind.label : "Defaults"));
		this.parent = parent;
		this.kind = kind != null ? kind : Kind.SINGLE_WAYPOINT;
	}

	private WwConfig.TypeDefaults defaults() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return new WwConfig.TypeDefaults();
		}
		return switch (kind) {
			case SINGLE_WAYPOINT -> cfg.singleWaypointDefaults;
			case CLUMP -> cfg.clumpDefaults;
			case GROUP -> cfg.groupDefaults;
		};
	}

	@Override
	protected void init() {
		this.clearWidgets();
		WwConfig cfg = wWaypointsClient.getConfig();
		WwConfig.TypeDefaults d = defaults();

		int w = Math.min(this.width - 16, 420);
		int x = (this.width - w) / 2;
		int y = 34;
		int btnH = 20;
		int gap = 6;

		CycleButton.Builder<Waypoint.DisplayMode> dmBuilder = CycleButton.builder(v -> Component.literal(v.name()), d.displayMode != null ? d.displayMode : Waypoint.DisplayMode.BOTH);
		dmBuilder.withValues(List.of(Waypoint.DisplayMode.BOTH, Waypoint.DisplayMode.LABEL_ONLY, Waypoint.DisplayMode.BLOCK_ONLY));
		displayMode = dmBuilder.create(x, y, w, btnH, Component.literal("Display Mode"), (b, v) -> {
			d.displayMode = v;
			if ((v == Waypoint.DisplayMode.BOTH || v == Waypoint.DisplayMode.LABEL_ONLY) && (d.labelType == null || d.labelType == Waypoint.LabelType.NONE)) {
				d.labelType = Waypoint.LabelType.INITIAL;
			}
			wWaypointsClient.saveConfig();
			init();
		});
		addRenderableWidget(displayMode);
		y += btnH + gap;

		CycleButton.Builder<Waypoint.LabelType> ltBuilder = CycleButton.builder(v -> Component.literal(v.name()), d.labelType != null ? d.labelType : Waypoint.LabelType.INITIAL);
		ltBuilder.withValues(List.of(Waypoint.LabelType.TEXT, Waypoint.LabelType.ICON, Waypoint.LabelType.INITIAL));
		labelType = ltBuilder.create(x, y, w, btnH, Component.literal("Label Type"), (b, v) -> {
			d.labelType = v;
			wWaypointsClient.saveConfig();
		});
		labelType.active = d.displayMode == Waypoint.DisplayMode.BOTH || d.displayMode == Waypoint.DisplayMode.LABEL_ONLY;
		addRenderableWidget(labelType);
		y += btnH + gap;

		CycleButton.Builder<WwConfig.DefaultColorRule> crBuilder = CycleButton.builder(v -> Component.literal(v.name()), d.colorRule != null ? d.colorRule : WwConfig.DefaultColorRule.RANDOM);
		crBuilder.withValues(List.of(WwConfig.DefaultColorRule.FIXED, WwConfig.DefaultColorRule.RANDOM));
		colorRule = crBuilder.create(x, y, w, btnH, Component.literal("Color Rule"), (b, v) -> {
			d.colorRule = v;
			wWaypointsClient.saveConfig();
			init();
		});
		addRenderableWidget(colorRule);
		y += btnH + gap;

		fixedColor = new EditBox(this.font, x, y, w, btnH, Component.literal("Fixed color"));
		fixedColor.setHint(Component.literal("#RRGGBB"));
		fixedColor.setValue(String.format(Locale.ROOT, "#%06X", d.fixedColorRgb & 0xFFFFFF));
		fixedColor.setResponder(v -> {
			Integer rgb = parseRgb(v);
			if (rgb != null) {
				d.fixedColorRgb = rgb;
				wWaypointsClient.saveConfig();
			}
		});
		fixedColor.visible = d.colorRule == WwConfig.DefaultColorRule.FIXED;
		fixedColor.active = fixedColor.visible;
		addRenderableWidget(fixedColor);
		y += btnH + gap;

		showDistance = Button.builder(Component.literal(onOff("Show Distance", d.showDistance)), b -> {
			d.showDistance = !d.showDistance;
			b.setMessage(Component.literal(onOff("Show Distance", d.showDistance)));
			wWaypointsClient.saveConfig();
		}).bounds(x, y, w, btnH).build();
		addRenderableWidget(showDistance);
		y += btnH + gap;

		blockThroughWalls = Button.builder(Component.literal(onOff("Block Through Walls", d.blockThroughWalls)), b -> {
			d.blockThroughWalls = !d.blockThroughWalls;
			b.setMessage(Component.literal(onOff("Block Through Walls", d.blockThroughWalls)));
			wWaypointsClient.saveConfig();
		}).bounds(x, y, w, btnH).build();
		addRenderableWidget(blockThroughWalls);
		y += btnH + gap;

		if (kind == Kind.CLUMP) {
			boolean on = cfg != null && cfg.clumpEditDefault;
			clumpEditDefault = Button.builder(Component.literal(onOff("Edit clumps by default", on)), b -> {
				WwConfig c = wWaypointsClient.getConfig();
				c.clumpEditDefault = !c.clumpEditDefault;
				b.setMessage(Component.literal(onOff("Edit clumps by default", c.clumpEditDefault)));
				wWaypointsClient.saveConfig();
			}).bounds(x, y, w, btnH).build();
			addRenderableWidget(clumpEditDefault);
			y += btnH + gap;
		}

		int globalOutlineOpacity = cfg != null ? cfg.outlineOpacityPercent : 100;
		int globalFillOpacity = cfg != null ? cfg.fillOpacityPercent : 25;
		float globalOutlineThickness = cfg != null ? cfg.outlineThickness : 2.0f;
		float globalIconScale = cfg != null ? cfg.iconScale : 1.0f;

		outlineOpacity = new PercentSlider(x, y, w, btnH, () -> d.outlineOpacityPercent, v -> {
			d.outlineOpacityPercent = v;
			wWaypointsClient.saveConfig();
		}, v -> Component.literal((v < 0 ? globalOutlineOpacity : v) + "%"));
		addRenderableWidget(outlineOpacity);
		y += btnH + gap;

		fillOpacity = new PercentSlider(x, y, w, btnH, () -> d.fillOpacityPercent, v -> {
			d.fillOpacityPercent = v;
			wWaypointsClient.saveConfig();
		}, v -> Component.literal((v < 0 ? globalFillOpacity : v) + "%"));
		addRenderableWidget(fillOpacity);
		y += btnH + gap;

		outlineThickness = new RangedFloatSlider(x, y, w, btnH, () -> d.outlineThickness != null ? d.outlineThickness : globalOutlineThickness, v -> {
			if (Math.abs(v - globalOutlineThickness) < 0.001f) {
				d.outlineThickness = null;
			} else {
				d.outlineThickness = v;
			}
			wWaypointsClient.saveConfig();
		}, 0.0f, 10.0f, 0.5f, v -> Component.literal(String.format(Locale.ROOT, "Outline Thickness: %.1f", v)));
		addRenderableWidget(outlineThickness);
		y += btnH + gap;

		iconScale = new RangedFloatSlider(x, y, w, btnH, () -> d.iconScale != null ? d.iconScale : globalIconScale, v -> {
			if (Math.abs(v - globalIconScale) < 0.001f) {
				d.iconScale = null;
			} else {
				d.iconScale = v;
			}
			wWaypointsClient.saveConfig();
		}, 0.5f, 4.0f, 0.1f, v -> Component.literal(String.format(Locale.ROOT, "Label Scale: %.1f", v)));
		addRenderableWidget(iconScale);
		y += btnH + gap;

		Button done = Button.builder(Component.literal("Done"), b -> {
			if (this.minecraft != null) {
				this.minecraft.setScreen(parent);
			}
		}).bounds(x, this.height - 28, w, 20).build();
		addRenderableWidget(done);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		guiGraphics.fill(0, 0, this.width, this.height, 0xA0000000);
		super.render(guiGraphics, mouseX, mouseY, partialTick);
		guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 14, 0xFFFFFFFF);
		// INHERIT is no longer used.

		if (outlineOpacity != null && outlineOpacity.visible && outlineOpacity.isMouseOver(mouseX, mouseY)) {
			guiGraphics.drawString(this.font, Component.literal("Outline opacity"), outlineOpacity.getX(), outlineOpacity.getY() - 10, 0xFF8FA0B3, false);
		} else if (fillOpacity != null && fillOpacity.visible && fillOpacity.isMouseOver(mouseX, mouseY)) {
			guiGraphics.drawString(this.font, Component.literal("Fill opacity"), fillOpacity.getX(), fillOpacity.getY() - 10, 0xFF8FA0B3, false);
		}
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	private static String onOff(String label, boolean on) {
		return label + ": " + (on ? "ON" : "OFF");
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

	private static final class PercentSlider extends CompatSliderButton {
		private final java.util.function.IntSupplier getter;
		private final java.util.function.IntConsumer setter;
		private final java.util.function.IntFunction<Component> label;

		PercentSlider(int x, int y, int w, int h, java.util.function.IntSupplier getter, java.util.function.IntConsumer setter, java.util.function.IntFunction<Component> label) {
			super(x, y, w, h, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.label = label;
			int v = getter != null ? getter.getAsInt() : -1;
			this.value = v < 0 ? 0.5 : Mth.clamp(v / 100.0, 0.0, 1.0);
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			int v = getter != null ? getter.getAsInt() : -1;
			this.setMessage(label != null ? label.apply(v) : Component.literal("Opacity"));
		}

		@Override
		protected void applyValue() {
			int v = (int) Math.round(this.value * 100.0);
			v = Mth.clamp(v, 0, 100);
			if (setter != null) {
				setter.accept(v);
			}
			updateMessage();
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				int got = getter != null ? getter.getAsInt() : -1;
				String initial = got < 0 ? "" : Integer.toString(Mth.clamp(got, 0, 100));
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Percent"),
					initial,
					"",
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
							if (setter != null) {
								setter.accept(-1);
							}
							this.value = 0.5;
							updateMessage();
							return null;
						}
						try {
							int v = Integer.parseInt(s);
							v = Mth.clamp(v, 0, 100);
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
			return super.mouseClicked(event, doubleClick);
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

		RangedFloatSlider(int x, int y, int w, int h, java.util.function.Supplier<Float> getter, java.util.function.Consumer<Float> setter, float min, float max, float step, java.util.function.Function<Float, Component> label) {
			this(x, y, w, h, getter, setter, min, max, step, label, false);
		}

		RangedFloatSlider(
			int x,
			int y,
			int w,
			int h,
			java.util.function.Supplier<Float> getter,
			java.util.function.Consumer<Float> setter,
			float min,
			float max,
			float step,
			java.util.function.Function<Float, Component> label,
			boolean allowTypedOutsideRange
		) {
			super(x, y, w, h, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.min = min;
			this.max = max;
			this.step = step;
			this.label = label;
			this.allowTypedOutsideRange = allowTypedOutsideRange;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			float v = getter != null ? getter.get() : Float.NaN;
			float knob = Float.isFinite(v) ? Mth.clamp(v, min, max) : min;
			this.value = (knob - min) / Math.max(0.000001f, (max - min));
			if (label != null) {
				this.setMessage(label.apply(v));
			}
		}

		@Override
		protected void applyValue() {
			float v = (float) (min + this.value * (max - min));
			if (Float.isFinite(step) && step > 0.0f) {
				v = Math.round(v / step) * step;
			}
			v = Mth.clamp(v, min, max);
			if (setter != null) {
				setter.accept(v);
			}
			updateMessage();
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				Screen parent = mc.screen;
				float got = getter != null ? getter.get() : Float.NaN;
				String initial = Float.isFinite(got) ? String.format(Locale.ROOT, "%.3f", got) : "";
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Value"),
					initial,
					initial,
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
							float raw = Float.parseFloat(s);
							if (!Float.isFinite(raw)) {
								return "Invalid number.";
							}
							float next;
							if (allowTypedOutsideRange) {
								next = raw;
							} else {
								float stepped = (Float.isFinite(step) && step > 0.0f) ? (Math.round(raw / step) * step) : raw;
								next = Mth.clamp(stepped, min, max);
							}
							if (setter != null) {
								setter.accept(next);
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
			return super.mouseClicked(event, doubleClick);
		}
	}
}
