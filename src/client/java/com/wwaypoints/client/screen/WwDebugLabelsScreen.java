package com.wwaypoints.client.screen;

import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

public class WwDebugLabelsScreen extends CompatScreen {
	private static final int ACCENT = 0xFF4C9AFF;
	private static final int ACCENT_DIM = 0x804C9AFF;
	private static final int TEXT_MUTED = 0xFFBFC7D0;
	private static final int PANEL_BG = 0x50000000;
	private static final int HEADER_BG = 0x60000000;

	private final Screen parent;
	private Button debugToggleButton;

	private int panelLeft;
	private int panelTop;
	private int panelWidth;
	private int panelBottom;
	private int panelRight;

	private double scrollY;
	private int contentHeight;

	private final List<AbstractWidget> scrollWidgets = new ArrayList<>();
	private final Map<AbstractWidget, Integer> baseYByWidget = new IdentityHashMap<>();
	private final Map<AbstractWidget, List<Component>> tooltips = new IdentityHashMap<>();
	private final List<Header> headers = new ArrayList<>();
	private static final Component SLIDER_RIGHT_CLICK_HINT = Component.literal("Right click to set value.");
	private float screenScale = 1.0f;

	public WwDebugLabelsScreen(Screen parent) {
		super(Component.literal("wWaypoints Label Tuning"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		clearWidgets();
		scrollWidgets.clear();
		baseYByWidget.clear();
		tooltips.clear();
		headers.clear();
		debugToggleButton = null;

		Minecraft mc = Minecraft.getInstance();
		screenScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		float ui = 1.0f;
		int margin = 16;
		panelTop = 40;
		panelBottom = this.height - 46;
		panelWidth = Math.min(420, this.width - margin * 2);
		panelLeft = (this.width - panelWidth) / 2;
		panelRight = panelLeft + panelWidth;

		int headerHeight = 18;
		int headerGap = 6;
		int btnH = 20;
		int rowGap = 6;

		int y = panelTop + headerHeight + headerGap;
		addHeader(y - 16, "Debug label tuning");

		debugToggleButton = Button.builder(debugLabelsLabel(), b -> {
			wWaypointsClient.getConfig().debugLabels = !wWaypointsClient.getConfig().debugLabels;
			b.setMessage(debugLabelsLabel());
			wWaypointsClient.saveConfig();
			updateScrollPositions();
		}).bounds(panelLeft, y, panelWidth, btnH).build();
		addScrollWidget(debugToggleButton, y);
		putTip(debugToggleButton,
			"When ON, advanced label tuning controls become editable.",
			"When OFF, values remain applied but controls are locked.");
		y += btnH + rowGap;
		y += rowGap;
		addHeader(y - 12, "Overlap tuning");

		AbstractSliderButton frontBgOpacity = new PercentSlider(panelLeft, y, panelWidth, btnH,
			() -> alphaToPercent(wWaypointsClient.getConfig().debugLabelOverlapFrontBgOpacity),
			v -> {
				wWaypointsClient.getConfig().debugLabelOverlapFrontBgOpacity = percentToAlpha(v);
				wWaypointsClient.saveConfig();
			},
			v -> Component.literal("Front BG Opacity: " + v + "%")
		);
		addScrollWidget(frontBgOpacity, y);
		putTip(frontBgOpacity,
			"Background opacity for the closest label when two overlap.",
			"Raising this helps the front label cut through the back label.");
		y += btnH + rowGap;

		AbstractSliderButton frontBgPad = new RangedFloatSlider(panelLeft, y, panelWidth, btnH,
			() -> wWaypointsClient.getConfig().debugLabelOverlapFrontBgPad,
			v -> {
				wWaypointsClient.getConfig().debugLabelOverlapFrontBgPad = v;
				wWaypointsClient.saveConfig();
			},
			0.0f,
			24.0f,
			0.5f,
			v -> Component.literal(String.format(Locale.ROOT, "Front BG Pad: %.1fpx", v))
		);
		addScrollWidget(frontBgPad, y);
		putTip(frontBgPad, "Extra padding for the front label background when overlapped.");
		y += btnH + rowGap;

		AbstractSliderButton backBgOpacity = new PercentSlider(panelLeft, y, panelWidth, btnH,
			() -> alphaToPercent(wWaypointsClient.getConfig().debugLabelOverlapBackBgOpacity),
			v -> {
				wWaypointsClient.getConfig().debugLabelOverlapBackBgOpacity = percentToAlpha(v);
				wWaypointsClient.saveConfig();
			},
			v -> Component.literal("Back BG Opacity: " + v + "%")
		);
		addScrollWidget(backBgOpacity, y);
		putTip(backBgOpacity, "Background opacity for the farther label when two overlap.");
		y += btnH + rowGap;

		AbstractSliderButton backScale = new RangedFloatSlider(panelLeft, y, panelWidth, btnH,
			() -> wWaypointsClient.getConfig().debugLabelOverlapBackScale,
			v -> {
				wWaypointsClient.getConfig().debugLabelOverlapBackScale = v;
				wWaypointsClient.saveConfig();
			},
			0.1f,
			1.0f,
			0.01f,
			v -> Component.literal(String.format(Locale.ROOT, "Back Scale: %.2f", v))
		);
		addScrollWidget(backScale, y);
		putTip(backScale,
			"Scale multiplier for the farther label when two overlap.",
			"Lowering this makes the back label less distracting.");
		y += btnH + rowGap;

		AbstractSliderButton backDim = new PercentSlider(panelLeft, y, panelWidth, btnH,
			() -> alphaToPercent(wWaypointsClient.getConfig().debugLabelOverlapBackDimAlpha),
			v -> {
				wWaypointsClient.getConfig().debugLabelOverlapBackDimAlpha = percentToAlpha(v);
				wWaypointsClient.saveConfig();
			},
			v -> Component.literal("Back Dim: " + v + "%")
		);
		addScrollWidget(backDim, y);
		putTip(backDim, "Dark overlay applied to the farther label when overlapped.");
		y += btnH + rowGap;

		contentHeight = (y - (panelTop + headerHeight + headerGap)) + 30;

		Button doneButton = Button.builder(Component.literal("Done"), b -> closeScreen())
			.bounds(this.width / 2 - 40, this.height - 30, 80, 20).build();
		addRenderableWidget(doneButton);

		updateScrollPositions();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		mouseX = mouseX / screenScale;
		mouseY = mouseY / screenScale;
		if (isMouseOverPanel(mouseX, mouseY)) {
			double maxScroll = Math.max(0.0, contentHeight - (panelBottom - panelTop - 10));
			scrollY = clamp(scrollY - deltaY * 12.0, 0.0, maxScroll);
			updateScrollPositions();
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		int tooltipMouseX = mouseX;
		int tooltipMouseY = mouseY;
		int mx = (int) Math.round(mouseX / screenScale);
		int my = (int) Math.round(mouseY / screenScale);
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);
		guiGraphics.fill(0, 0, this.width, this.height, 0xA0000000);
		guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 15, 0xFFFFFFFF);

		guiGraphics.fill(panelLeft - 6, panelTop - 6, panelRight + 6, panelBottom, PANEL_BG);
		guiGraphics.hLine(panelLeft - 6, panelRight + 6, panelTop - 6, 0x404C9AFF);
		guiGraphics.fill(panelLeft - 6, panelTop - 6, panelRight + 6, panelTop + 18, HEADER_BG);
		guiGraphics.hLine(panelLeft - 6, panelRight + 6, panelTop + 18, 0x204C9AFF);

		super.render(guiGraphics, mx, my, delta);

		for (Header header : headers) {
			int y = (int) Math.round(header.baseY - scrollY);
			if (y < panelTop - 30 || y > panelBottom - 10) {
				continue;
			}
			guiGraphics.drawString(this.font, Component.literal(header.text), panelLeft, y, TEXT_MUTED, false);
		}

		renderFocusOutlines(guiGraphics);
		renderTooltips(guiGraphics, tooltipMouseX, tooltipMouseY);
		guiGraphics.pose().popMatrix();
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null) {
			event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event != null) {
			event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		}
		return super.mouseDragged(event, dragX / screenScale, dragY / screenScale);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event != null) {
			event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		}
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		closeScreen();
	}

	private void closeScreen() {
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	private void addHeader(int y, String text) {
		headers.add(new Header(y, text));
	}

	private void addScrollWidget(AbstractWidget widget, int baseY) {
		scrollWidgets.add(widget);
		baseYByWidget.put(widget, baseY);
		addRenderableWidget(widget);
	}

	private void updateScrollPositions() {
		boolean editable = wWaypointsClient.getConfig().debugLabels;
		for (AbstractWidget widget : scrollWidgets) {
			Integer baseY = baseYByWidget.get(widget);
			if (baseY == null) continue;
			int y = (int) Math.round(baseY - scrollY);
			widget.setY(y);
			boolean visible = y + widget.getHeight() >= panelTop + 18 && y <= panelBottom - 10;
			widget.visible = visible;
			if (widget == debugToggleButton) {
				widget.active = visible;
			} else {
				widget.active = visible && editable;
			}
		}
	}

	private void renderFocusOutlines(GuiGraphics guiGraphics) {
		for (var child : this.children()) {
			if (!(child instanceof AbstractWidget widget)) {
				continue;
			}
			if (!widget.visible || !widget.active) {
				continue;
			}
			if (!widget.isHovered() && !widget.isFocused()) {
				continue;
			}
			guiGraphics.renderOutline(widget.getX() - 1, widget.getY() - 1, widget.getWidth() + 2, widget.getHeight() + 2, ACCENT_DIM);
		}
	}

	private boolean isMouseOverPanel(double mouseX, double mouseY) {
		return mouseX >= panelLeft - 6 && mouseX <= panelRight + 6 && mouseY >= panelTop - 6 && mouseY <= panelBottom;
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

	private void renderTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		for (Map.Entry<AbstractWidget, List<Component>> entry : tooltips.entrySet()) {
			AbstractWidget widget = entry.getKey();
			if (widget == null || !widget.visible || !widget.isHovered()) {
				continue;
			}
			List<Component> lines = entry.getValue();
			if (lines != null && isSliderWidget(widget)) {
				lines = withSliderHint(lines);
			}
			guiGraphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
			return;
		}
		for (var child : this.children()) {
			if (!(child instanceof AbstractWidget widget) || !widget.visible) {
				continue;
			}
			if (!widget.isHovered()) {
				continue;
			}
			if (isSliderWidget(widget)) {
				guiGraphics.setTooltipForNextFrame(SLIDER_RIGHT_CLICK_HINT, mouseX, mouseY);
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

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	private static Component debugLabelsLabel() {
		return onOffLabel("Debug Labels", wWaypointsClient.getConfig().debugLabels);
	}

	private static Component onOffLabel(String label, boolean enabled) {
		return Component.literal(label + ": ")
			.append(Component.literal(enabled ? "ON" : "OFF").withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED));
	}

	private static int alphaToPercent(int alpha) {
		alpha = Math.max(0, Math.min(255, alpha));
		return Math.round(alpha / 255.0f * 100.0f);
	}

	private static int percentToAlpha(int percent) {
		percent = Math.max(0, Math.min(100, percent));
		return Math.round(percent / 100.0f * 255.0f);
	}

	private record Header(int baseY, String text) {}

	private static int clampPercent(int value) {
		return Math.max(0, Math.min(100, value));
	}

	private static final class PercentSlider extends CompatSliderButton {
		private final IntConsumer setter;
		private final IntFunction<Component> label;

		private PercentSlider(int x, int y, int width, int height, IntSupplier getter, IntConsumer setter, IntFunction<Component> label) {
			super(x, y, width, height, label.apply(clampPercent(getter.getAsInt())), clampPercent(getter.getAsInt()) / 100.0);
			this.setter = setter;
			this.label = label;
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
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				net.minecraft.client.gui.screens.Screen parent = mc.screen;
				int initial = clampPercent((int) Math.round(this.value * 100.0));
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Percent"),
					Integer.toString(initial),
					Integer.toString(initial),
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
			java.util.function.Function<Float, Component> label
		) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			this.min = min;
			this.max = max;
			this.step = step;
			this.label = label;
			float v = clamp(getter.get(), min, max);
			this.value = (v - min) / Math.max(0.0001f, (max - min));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			float raw = (float) (min + (max - min) * this.value);
			float stepped = step <= 0.0f ? raw : Math.round(raw / step) * step;
			stepped = clamp(stepped, min, max);
			this.setMessage(label.apply(stepped));
		}

		@Override
		protected void applyValue() {
			float raw = (float) (min + (max - min) * this.value);
			float stepped = step <= 0.0f ? raw : Math.round(raw / step) * step;
			stepped = clamp(stepped, min, max);
			setter.accept(stepped);
		}

		private static float clamp(float v, float min, float max) {
			return Math.max(min, Math.min(max, v));
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				net.minecraft.client.gui.screens.Screen parent = mc.screen;
				float got = getter != null ? getter.get() : Float.NaN;
				String initial = Float.isFinite(got) ? String.format(java.util.Locale.ROOT, "%.3f", got) : "";
				mc.setScreen(new NumericInputScreen(
					parent,
					Component.literal("Set Value"),
					Component.literal("Value"),
					initial,
					initial,
					false,
					NumericInputScreen.floatFilter(),
					s -> {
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
						try {
							float raw = Float.parseFloat(s);
							if (!Float.isFinite(raw)) {
								return "Invalid number.";
							}
							float stepped = step <= 0.0f ? raw : Math.round(raw / step) * step;
							float clamped = clamp(stepped, min, max);
							if (setter != null) {
								setter.accept(clamped);
							}
							this.value = (clamped - min) / Math.max(0.0001f, (max - min));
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
