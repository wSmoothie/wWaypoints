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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

public final class WaypointStylistScreen extends Screen {
	private static final int TEXT_MUTED = 0xFFBFC7D0;
	private static final int TEXT_SUBTLE = 0xFF8FA0B3;
	private static final int PANEL_BG = 0x50000000;
	private static final int HEADER_BG = 0x60000000;

	private static final int[] PREVIEW_DISTANCES = new int[] { 10, 50, 200, 1000, 10_000, 100_000 };

	private final Screen parent;

	private final Map<AbstractWidget, List<Component>> tooltips = new IdentityHashMap<>();
	private static final Component SLIDER_RIGHT_CLICK_HINT = Component.literal("Right click to set value.");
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

	private WwConfig cfg;
	private final Waypoint previewWaypoint = new Waypoint("stylist_preview", BlockPos.ZERO, "Sample Waypoint", 0xFFFFFF, "minecraft:grass_block", false, Waypoint.Type.NORMAL);

	private float previewHueDeg = 210.0f;
	private float previewS = 0.65f;
	private float previewV = 0.85f;
	private boolean previewColorDirty;
	private long lastPreviewColorChangeAtMs;

	private int leftX;
	private int leftY;
	private int leftW;
	private int leftH;

	private int rightX;
	private int rightY;
	private int rightW;
	private int rightH;

	private int hsvSquareX;
	private int hsvSquareY;
	private int hsvSquareSize;
	private int hsvHueX;
	private int hsvHueY;
	private int hsvHueWidth;
	private boolean hsvDragSv;
	private boolean hsvDragHue;

	// Left-side scrolling (for high GUI scales / small windows).
	private double leftScroll;
	private int leftScrollTop;
	private int leftScrollBottom;
	private int leftScrollContentBottom;
	private int hsvSquareBaseY;
	private int hsvHueBaseY;
	private final List<AbstractWidget> leftScrollWidgets = new ArrayList<>();
	private final Map<AbstractWidget, Integer> leftScrollBaseYByWidget = new IdentityHashMap<>();
	private final Map<AbstractWidget, Boolean> leftScrollDesiredVisible = new IdentityHashMap<>();
	private final Map<AbstractWidget, Boolean> leftScrollDesiredActive = new IdentityHashMap<>();
	private float screenScale = 1.0f;

	private int sc(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	private int scCeil(int v) {
		// GuiGraphics.enableScissor applies the current pose transform, so use unscaled coords here.
		return v;
	}

	public WaypointStylistScreen(Screen parent) {
		super(Component.literal("Label Stylist"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.clearWidgets();
		tooltips.clear();

		this.cfg = wWaypointsClient.getConfig();
		if (this.cfg == null) {
			wWaypointsClient.applyConfig(new WwConfig());
			this.cfg = wWaypointsClient.getConfig();
		}
		if (this.cfg == null) {
			// Fallback (shouldn't happen).
			this.cfg = new WwConfig();
		}
		restorePreviewColorFromConfig();

		Minecraft mc = Minecraft.getInstance();
		screenScale = WwUiScale.menuScaleFactor(mc, this.cfg);
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		float ui = 1.0f;
		int margin = 14;
		int bottomBarH = 28;
		leftX = margin;
		leftY = 40;
		leftW = Math.min(420, Math.max(320, (int) Math.round(this.width * 0.42)));
		leftH = this.height - leftY - bottomBarH - margin;

		rightX = leftX + leftW + margin;
		rightY = leftY;
		rightW = this.width - rightX - margin;
		rightH = leftH;

		int x = leftX;
		int y = leftY;
		int w = leftW;
		int btnH = 20;
		int rowGap = 6;

		leftScroll = 0.0;
		leftScrollWidgets.clear();
		leftScrollBaseYByWidget.clear();
		leftScrollDesiredVisible.clear();
		leftScrollDesiredActive.clear();
		leftScrollTop = leftY;
		leftScrollBottom = leftY + leftH - 6;
		leftScrollContentBottom = leftScrollTop;

		CycleButton.Builder<Waypoint.LabelType> labelTypeBuilder = CycleButton.builder(
			v -> Component.literal(switch (v) {
				case NONE -> "None";
				case TEXT -> "Text";
				case ICON -> "Icon";
				case INITIAL -> "Initial";
			}),
			(cfg.defaultLabelType != null && cfg.defaultLabelType != Waypoint.LabelType.NONE) ? cfg.defaultLabelType : Waypoint.LabelType.INITIAL
		);
		labelTypeBuilder.withValues(List.of(Waypoint.LabelType.TEXT, Waypoint.LabelType.ICON, Waypoint.LabelType.INITIAL));
		CycleButton<Waypoint.LabelType> labelType = labelTypeBuilder.create(x, y, w, btnH, Component.literal("Default Label Type"), (b, v) -> {
			cfg.defaultLabelType = (v != null && v != Waypoint.LabelType.NONE) ? v : Waypoint.LabelType.INITIAL;
			saveAfterChange();
			if (this.minecraft != null) {
				this.minecraft.setScreen(new WaypointStylistScreen(parent));
			}
		});
		addRenderableWidget(labelType);
		registerLeftScrollWidget(labelType);
		putTip(labelType, "Sets the default label type for newly created waypoints.", "Preview updates live.");
		y += btnH + rowGap;

		Waypoint.LabelType ltNow = (cfg.defaultLabelType != null && cfg.defaultLabelType != Waypoint.LabelType.NONE) ? cfg.defaultLabelType : Waypoint.LabelType.INITIAL;
		if (ltNow == Waypoint.LabelType.INITIAL) {
			Button cap = Button.builder(onOffLabel("Always Capitalize", cfg.initialAlwaysCapitalize), b -> {
				cfg.initialAlwaysCapitalize = !cfg.initialAlwaysCapitalize;
				b.setMessage(onOffLabel("Always Capitalize", cfg.initialAlwaysCapitalize));
				saveAfterChange();
			}).bounds(x, y, w, btnH).build();
			addRenderableWidget(cap);
			registerLeftScrollWidget(cap);
			putTip(cap, "When ON, initial labels force-uppercase the displayed letter.");
			y += btnH + rowGap;

			Button squareBg = Button.builder(onOffLabel("Square Background", cfg.initialSquareBackground), b -> {
				cfg.initialSquareBackground = !cfg.initialSquareBackground;
				b.setMessage(onOffLabel("Square Background", cfg.initialSquareBackground));
				saveAfterChange();
			}).bounds(x, y, w, btnH).build();
			addRenderableWidget(squareBg);
			registerLeftScrollWidget(squareBg);
			putTip(squareBg, "When ON, initial labels use a square background box.");
			y += btnH + rowGap;
		} else if (ltNow == Waypoint.LabelType.ICON) {
			GlassyIconButton fallback = new GlassyIconButton(x, y, w, btnH, () -> {
				if (this.minecraft == null) return;
				WwConfig c0 = wWaypointsClient.getConfig();
				String current = (c0 != null && c0.labelIconFallbackId != null && !c0.labelIconFallbackId.isBlank()) ? c0.labelIconFallbackId : "minecraft:grass_block";
				this.minecraft.setScreen(new IconPickerScreen(this, id -> {
					WwConfig c = wWaypointsClient.getConfig();
					if (c == null) return;
					c.labelIconFallbackId = id;
					saveAfterChange();
					if (this.minecraft != null) {
						this.minecraft.setScreen(new WaypointStylistScreen(parent));
					}
				}, false, current));
			}, () -> {
				WwConfig c = wWaypointsClient.getConfig();
				return (c != null && c.labelIconFallbackId != null && !c.labelIconFallbackId.isBlank()) ? c.labelIconFallbackId : "minecraft:grass_block";
			}, () -> {
				WwConfig c = wWaypointsClient.getConfig();
				String id = (c != null && c.labelIconFallbackId != null && !c.labelIconFallbackId.isBlank()) ? c.labelIconFallbackId : "minecraft:grass_block";
				return Component.literal("Fallback Icon: " + WaypointIcons.displayName(id));
			});
			addRenderableWidget(fallback);
			registerLeftScrollWidget(fallback);
			putTip(fallback, "Fallback icon used when an ICON label can't resolve its icon.");
			y += btnH + rowGap;
		} else if (ltNow == Waypoint.LabelType.TEXT) {
			EditBox defaultName = new EditBox(this.font, x, y, w, btnH, Component.literal("Default name"));
			defaultName.setHint(Component.literal("Name"));
			defaultName.setResponder(v -> {
				cfg.labelTextDefaultName = sanitizeDefaultNameInput(v);
				saveAfterChange();
			});
			addRenderableWidget(defaultName);
			registerLeftScrollWidget(defaultName);
			putTip(defaultName, "Used for the live preview when Label type is Text.");
			defaultName.setValue(sanitizeDefaultNameInput(cfg.labelTextDefaultName));
			y += btnH + rowGap;
		}

		Button showDistance = Button.builder(onOffLabel("Show Distance", cfg.showDistance), b -> {
			cfg.showDistance = !cfg.showDistance;
			b.setMessage(onOffLabel("Show Distance", cfg.showDistance));
			saveAfterChange();
			if (this.minecraft != null) {
				this.minecraft.setScreen(new WaypointStylistScreen(parent));
			}
		}).bounds(x, y, w, btnH).build();
		addRenderableWidget(showDistance);
		registerLeftScrollWidget(showDistance);
		putTip(showDistance, "Shows a separate small distance box under labels (e.g. \"[5m]\", \"[1.0K]\").");
		y += btnH + rowGap;

		if (cfg.showDistance) {
			Button alwaysShowDistance = Button.builder(onOffLabel("Always Show Distance", cfg.alwaysShowDistance), b -> {
				cfg.alwaysShowDistance = !cfg.alwaysShowDistance;
				b.setMessage(onOffLabel("Always Show Distance", cfg.alwaysShowDistance));
				saveAfterChange();
			}).bounds(x, y, w, btnH).build();
			addRenderableWidget(alwaysShowDistance);
			registerLeftScrollWidget(alwaysShowDistance);
			putTip(alwaysShowDistance,
				"ON: current behavior.",
				"OFF: within 16 blocks, only the visual distance text fades out for a cleaner look.",
				"Does not change the waypoint's actual Show Distance setting.");
			y += btnH + rowGap;
		}

		AbstractSliderButton bgOpacity = new PercentSlider(x, y, w, btnH,
			() -> cfg.labelOpacityPercent,
			v -> {
				cfg.labelOpacityPercent = v;
				saveAfterChange();
			},
			v -> Component.literal("Background Opacity: " + v + "%")
		);
		addRenderableWidget(bgOpacity);
		registerLeftScrollWidget(bgOpacity);
		putTip(bgOpacity, "Default is 50%. Applies to both the label and distance backgrounds.");
		y += btnH + rowGap;

		AbstractSliderButton bgPad = new RangedFloatSlider(x, y, w, btnH,
			() -> cfg.labelBgPad,
			v -> {
				cfg.labelBgPad = v;
				saveAfterChange();
			},
			0.0f,
			12.0f,
			0.25f,
			v -> Component.literal(String.format(Locale.ROOT, "Padding: %.1fpx", v))
		);
		addRenderableWidget(bgPad);
		registerLeftScrollWidget(bgPad);
		putTip(bgPad, "Inner padding inside the label and distance boxes.", "Lower = tighter boxes.");
		y += btnH + rowGap;

		AbstractSliderButton labelSize = new RangedFloatSlider(x, y, w, btnH,
			() -> cfg.labelContentScale,
			v -> {
				cfg.labelContentScale = v;
				saveAfterChange();
			},
			0.50f,
			1.75f,
			0.05f,
			v -> Component.literal(String.format(Locale.ROOT, "Label Size: %.2f", v))
		);
		addRenderableWidget(labelSize);
		registerLeftScrollWidget(labelSize);
		putTip(labelSize, "Scales the main label content (text/icon) inside the label box.");
		y += btnH + rowGap;

		if (cfg.showDistance) {
			AbstractSliderButton distanceSize = new RangedFloatSlider(x, y, w, btnH,
				() -> cfg.distanceContentScale,
				v -> {
					cfg.distanceContentScale = v;
					saveAfterChange();
				},
				0.50f,
				2.25f,
				0.05f,
				v -> Component.literal(String.format(Locale.ROOT, "Distance Size: %.2f", v))
			);
			addRenderableWidget(distanceSize);
			registerLeftScrollWidget(distanceSize);
			putTip(distanceSize, "Scales the distance text inside the distance box.");
			y += btnH + rowGap;
		}

		AbstractSliderButton totalScale = new RangedFloatSlider(x, y, w, btnH,
			() -> cfg.iconScale,
			v -> {
				cfg.iconScale = v;
				saveAfterChange();
			},
			0.5f,
			4.0f,
			0.1f,
			v -> Component.literal(String.format(Locale.ROOT, "Total Scale: %.1f", v)),
			true
		);
		addRenderableWidget(totalScale);
		registerLeftScrollWidget(totalScale);
		putTip(totalScale,
			"Global multiplier applied on top of label size, distance size, and distance scaling.",
			"Default: 1.0");
		y += btnH + rowGap;

		AbstractSliderButton exponent = new WaypointScaleExponentSlider(x, y, w, btnH,
			() -> cfg.waypointScaleExponent,
			v -> {
				cfg.waypointScaleExponent = v;
				saveAfterChange();
			}
		);
		addRenderableWidget(exponent);
		registerLeftScrollWidget(exponent);
		putTip(exponent, "Controls how quickly waypoint size falls off with distance.", "Lower = stays larger farther away.");
		y += btnH + rowGap;
		y += 10;

		Button colorLabels = Button.builder(onOffLabel("Color Labels", cfg.colorLabels), b -> {
			cfg.colorLabels = !cfg.colorLabels;
			b.setMessage(onOffLabel("Color Labels", cfg.colorLabels));
			saveAfterChange();
		}).bounds(x, y, w, btnH).build();
		addRenderableWidget(colorLabels);
		registerLeftScrollWidget(colorLabels);
		putTip(colorLabels, "When ON, label boxes tint using the waypoint color.");
		y += btnH + rowGap;

		boolean shadowOn = cfg.labelTextShadow == null || cfg.labelTextShadow;
		Button shadow = Button.builder(onOffLabel("Text Shadow", shadowOn), b -> {
			boolean next = !(cfg.labelTextShadow == null || cfg.labelTextShadow);
			cfg.labelTextShadow = next;
			b.setMessage(onOffLabel("Text Shadow", next));
			saveAfterChange();
		}).bounds(x, y, w, btnH).build();
		addRenderableWidget(shadow);
		registerLeftScrollWidget(shadow);
		putTip(shadow, "Drop shadow for readability.");
		y += btnH + rowGap;

		if (shadowOn) {
			AbstractSliderButton shadowOpacity = new PercentSlider(x, y, w, btnH,
				() -> cfg.labelTextShadowOpacityPercent,
				v -> {
					cfg.labelTextShadowOpacityPercent = v;
					saveAfterChange();
				},
				v -> Component.literal("Shadow Opacity: " + v + "%")
			);
			addRenderableWidget(shadowOpacity);
			registerLeftScrollWidget(shadowOpacity);
			putTip(shadowOpacity, "Shadow alpha as a percentage of main text alpha.");
			y += btnH + rowGap;
		}
		y += 10;

		int pickerSize = Math.min(WwUiScale.s(130, ui, 96), Math.max(WwUiScale.s(90, ui, 72), leftW - WwUiScale.s(60, ui, 44)));
		hsvSquareSize = pickerSize;
		hsvSquareX = leftX + (leftW - pickerSize) / 2 - WwUiScale.s(14, ui, 8);
		hsvSquareBaseY = y;
		hsvHueBaseY = y;
		hsvSquareY = hsvSquareBaseY;
		hsvHueX = hsvSquareX + pickerSize + WwUiScale.s(8, ui, 5);
		hsvHueY = hsvHueBaseY;
		hsvHueWidth = WwUiScale.s(12, ui, 8);
		y += pickerSize + WwUiScale.s(10, ui, 6);

		Button resetGlobalButton = Button.builder(Component.literal("Reset Defaults"), b -> {
			resetDefaults();
			if (this.minecraft != null) {
				this.minecraft.setScreen(new WaypointStylistScreen(parent));
			}
		}).bounds(x, y, w, btnH).build();
		addRenderableWidget(resetGlobalButton);
		registerLeftScrollWidget(resetGlobalButton);
		putTip(resetGlobalButton, "Resets global label defaults to built-in defaults.");
		y += btnH + rowGap;

		// Scroll bounds (include HSV picker region).
		leftScrollContentBottom = Math.max(leftScrollContentBottom, y);
		leftScrollContentBottom = Math.max(leftScrollContentBottom, hsvSquareBaseY + hsvSquareSize + 10);
		updateLeftScrollPositions();

		int bottomY = this.height - bottomBarH;
		int bottomW = this.width - margin * 2;
		int bw = WwUiScale.s(90, ui, 70);

		Button backButton = Button.builder(Component.literal("Back"), b -> closeToParent())
			.bounds(margin + bottomW - bw, bottomY, bw, btnH).build();
		addRenderableWidget(backButton);
	}

	private void closeToParent() {
		maybeSavePreviewColor(true);
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	@Override
	public void tick() {
		super.tick();
		maybeSavePreviewColor(false);
	}

	private void saveAfterChange() {
		wWaypointsClient.saveConfig();
		WaypointOverlayLabelRenderer.clearSpriteCache();
	}

	private void restorePreviewColorFromConfig() {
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
		previewHueDeg = hsv[0];
		previewS = hsv[1];
		previewV = hsv[2];
	}

	private void onPreviewColorChanged() {
		if (cfg == null) {
			return;
		}
		int rgb = ColorUtil.hsvToRgb(previewHueDeg, previewS, previewV) & 0xFFFFFF;
		if (cfg.labelStylistPreviewColorRgb == rgb) {
			return;
		}
		cfg.labelStylistPreviewColorRgb = rgb;
		previewColorDirty = true;
		lastPreviewColorChangeAtMs = System.currentTimeMillis();
	}

	private void maybeSavePreviewColor(boolean force) {
		if (!previewColorDirty) {
			return;
		}
		long now = System.currentTimeMillis();
		if (!force && now - lastPreviewColorChangeAtMs < 250L) {
			return;
		}
		previewColorDirty = false;
		wWaypointsClient.saveConfig();
	}

	private void resetDefaults() {
		WwConfig defaults = new WwConfig();
		cfg.defaultLabelType = defaults.defaultLabelType;
		cfg.defaultIconLabelMode = defaults.defaultIconLabelMode;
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
		restorePreviewColorFromConfig();
		saveAfterChange();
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

		guiGraphics.fill(leftX - 6, leftY - 6, leftX + leftW + 6, leftY + leftH, PANEL_BG);
		guiGraphics.fill(leftX - 6, leftY - 6, leftX + leftW + 6, leftY + 18, HEADER_BG);
		guiGraphics.hLine(leftX - 6, leftX + leftW + 6, leftY + 18, 0x204C9AFF);
		guiGraphics.drawString(this.font, Component.literal("Defaults"), leftX, leftY - 18, TEXT_MUTED, false);

		guiGraphics.fill(rightX - 6, rightY - 6, rightX + rightW + 6, rightY + rightH, PANEL_BG);
		guiGraphics.fill(rightX - 6, rightY - 6, rightX + rightW + 6, rightY + 18, HEADER_BG);
		guiGraphics.hLine(rightX - 6, rightX + rightW + 6, rightY + 18, 0x204C9AFF);
		guiGraphics.drawString(this.font, Component.literal("Live Preview"), rightX, rightY - 18, TEXT_MUTED, false);

		super.render(guiGraphics, mx, my, delta);

		renderPreview(guiGraphics);
		guiGraphics.enableScissor(sc(leftX - 6), sc(leftY - 6), scCeil(leftX + leftW + 6), scCeil(leftY + leftH));
		renderHsvPicker(guiGraphics, mx, my, tooltipMouseX, tooltipMouseY);
		guiGraphics.disableScissor();
		renderTooltips(guiGraphics, tooltipMouseX, tooltipMouseY);
		guiGraphics.pose().popMatrix();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		mouseX = mouseX / screenScale;
		mouseY = mouseY / screenScale;
		if (isMouseOverLeftPanel(mouseX, mouseY)) {
			int viewportH = leftScrollBottom - leftScrollTop;
			int contentH = Math.max(0, leftScrollContentBottom - leftScrollTop);
			double maxScroll = Math.max(0.0, contentH - viewportH);
			leftScroll = Mth.clamp(leftScroll - deltaY * 12.0, 0.0, maxScroll);
			updateLeftScrollPositions();
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
	}

	private boolean isMouseOverLeftPanel(double mouseX, double mouseY) {
		return mouseX >= (leftX - 6) && mouseX <= (leftX + leftW + 6) && mouseY >= (leftY - 6) && mouseY <= (leftY + leftH);
	}

	private void registerLeftScrollWidget(AbstractWidget widget) {
		if (widget == null) return;
		leftScrollWidgets.add(widget);
		leftScrollBaseYByWidget.put(widget, widget.getY());
		leftScrollDesiredVisible.put(widget, widget.visible);
		leftScrollDesiredActive.put(widget, widget.active);
		leftScrollContentBottom = Math.max(leftScrollContentBottom, widget.getY() + widget.getHeight());
	}

	private void updateLeftScrollPositions() {
		for (AbstractWidget widget : leftScrollWidgets) {
			Integer baseY = leftScrollBaseYByWidget.get(widget);
			if (baseY == null) continue;
			int y = (int) Math.round(baseY - leftScroll);
			widget.setY(y);
			boolean inViewport = y + widget.getHeight() >= leftScrollTop && y <= leftScrollBottom;
			boolean desiredVisible = leftScrollDesiredVisible.getOrDefault(widget, widget.visible);
			boolean desiredActive = leftScrollDesiredActive.getOrDefault(widget, widget.active);
			widget.visible = desiredVisible && inViewport;
			widget.active = desiredActive && inViewport;
		}
		hsvSquareY = (int) Math.round(hsvSquareBaseY - leftScroll);
		hsvHueY = (int) Math.round(hsvHueBaseY - leftScroll);
	}

	private void renderPreview(GuiGraphics g) {
		if (cfg == null || rightW <= 40 || rightH <= 40) {
			return;
		}

		int cx = rightX + rightW / 2;
		int startY = rightY + 46;
		int rowGap = 14;
		int rowH = 30;

		int previewRgb = ColorUtil.hsvToRgb(previewHueDeg, previewS, previewV) & 0xFFFFFF;
		previewWaypoint.setColor(previewRgb);

		Waypoint.LabelType labelType = (cfg.defaultLabelType != null && cfg.defaultLabelType != Waypoint.LabelType.NONE) ? cfg.defaultLabelType : Waypoint.LabelType.INITIAL;
		previewWaypoint.setLabelType(labelType);
		previewWaypoint.setIconLabelMode(Waypoint.IconLabelMode.BLOCK);
		if (labelType == Waypoint.LabelType.INITIAL) {
			previewWaypoint.setName("w");
		} else if (labelType == Waypoint.LabelType.ICON) {
			String fallback = (cfg.labelIconFallbackId == null || cfg.labelIconFallbackId.isBlank()) ? "minecraft:grass_block" : cfg.labelIconFallbackId;
			previewWaypoint.setIconId(fallback);
		} else if (labelType == Waypoint.LabelType.TEXT) {
			String sample = (cfg.labelTextDefaultName != null && !cfg.labelTextDefaultName.isBlank()) ? cfg.labelTextDefaultName : "Sample Waypoint";
			previewWaypoint.setName(sample);
		}

		g.drawCenteredString(this.font, Component.literal("Preview (in-game HUD renderer)"), cx, rightY + 26, TEXT_SUBTLE);

		int y = startY;
		for (int i = 0; i < PREVIEW_DISTANCES.length; i++) {
			int dist = PREVIEW_DISTANCES[i];
			int labelY = y + rowH / 2;
			g.drawString(this.font, Component.literal(formatDistanceForUi(dist)), rightX, labelY - this.font.lineHeight / 2, TEXT_SUBTLE, false);
			WaypointOverlayLabelRenderer.renderPreview(g, cfg, previewWaypoint, cx, labelY, dist, cfg.iconScale, cfg.showDistance);
			y += rowH + rowGap;
			if (i == 0) {
				// Extra separation so the near (10m) preview never overlaps the 50m preview at large sizes.
				y += 18;
			}
			if (y > rightY + rightH - 10) {
				break;
			}
		}
	}

	private void renderHsvPicker(GuiGraphics guiGraphics, int mouseX, int mouseY, int tooltipMouseX, int tooltipMouseY) {
		if (hsvSquareSize <= 0) {
			return;
		}

		int x = hsvSquareX;
		int y = hsvSquareY;
		int size = hsvSquareSize;
		int hueX = hsvHueX;
		int hueY = hsvHueY;
		int hueW = Math.max(10, hsvHueWidth);

		guiGraphics.drawString(this.font, Component.literal("Default Color"), leftX, y - 12, TEXT_SUBTLE, false);

		int hueRgb = ColorUtil.hsvToRgb(previewHueDeg, 1.0f, 1.0f) & 0xFFFFFF;
		guiGraphics.fill(x, y, x + size, y + size, 0xFF000000 | hueRgb);

		int strips = Math.min(64, size);
		int stripW = Math.max(1, size / strips);
		for (int i = 0; i < strips; i++) {
			int x0 = x + i * stripW;
			int x1 = (i == strips - 1) ? (x + size) : Math.min(x + size, x0 + stripW);
			float t = strips <= 1 ? 1.0f : (float) i / (float) (strips - 1);
			int a = Mth.clamp(Math.round(255.0f * (1.0f - t)), 0, 255);
			guiGraphics.fill(x0, y, x1, y + size, (a << 24) | 0xFFFFFF);
		}
		guiGraphics.fillGradient(x, y, x + size, y + size, 0x00000000, 0xFF000000);
		guiGraphics.renderOutline(x, y, size, size, 0x80FFFFFF);

		int[] hueStops = new int[] { 0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000 };
		int segH = Math.max(1, size / 6);
		for (int i = 0; i < 6; i++) {
			int y0 = hueY + i * segH;
			int y1 = (i == 5) ? (hueY + size) : Math.min(hueY + size, y0 + segH);
			guiGraphics.fillGradient(hueX, y0, hueX + hueW, y1, hueStops[i], hueStops[i + 1]);
		}
		guiGraphics.renderOutline(hueX, hueY, hueW, size, 0x80FFFFFF);

		int selX = x + Math.round(Mth.clamp(previewS, 0.0f, 1.0f) * (size - 1));
		int selY = y + Math.round(Mth.clamp(1.0f - previewV, 0.0f, 1.0f) * (size - 1));
		guiGraphics.fill(selX - 3, selY - 3, selX + 4, selY + 4, 0xFFFFFFFF);
		guiGraphics.fill(selX - 2, selY - 2, selX + 3, selY + 3, 0xFF000000);

		int hueSelY = hueY + Math.round(Mth.clamp(previewHueDeg / 360.0f, 0.0f, 1.0f) * (size - 1));
		guiGraphics.fill(hueX - 2, hueSelY - 2, hueX + hueW + 2, hueSelY + 3, 0xFFFFFFFF);
		guiGraphics.fill(hueX - 1, hueSelY - 1, hueX + hueW + 1, hueSelY + 2, 0xFF000000);

		boolean hoverSv = mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
		boolean hoverHue = mouseX >= hueX && mouseX < hueX + hueW && mouseY >= hueY && mouseY < hueY + size;
		if (hoverSv || hoverHue) {
			guiGraphics.setTooltipForNextFrame(Component.literal(hoverHue ? "Drag to change Hue" : "Drag to change Saturation/Value"), tooltipMouseX, tooltipMouseY);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) {
			return false;
		}
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		double mouseX = e.x();
		double mouseY = e.y();
		int button = e.button();
		if (button == 0) {
			if (hitSv(mouseX, mouseY)) {
				hsvDragSv = true;
				updateSv(mouseX, mouseY);
				return true;
			}
			if (hitHue(mouseX, mouseY)) {
				hsvDragHue = true;
				updateHue(mouseY);
				return true;
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event == null) {
			return false;
		}
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		dragX = dragX / screenScale;
		dragY = dragY / screenScale;
		double mouseX = e.x();
		double mouseY = e.y();
		int button = e.button();
		if (button == 0) {
			if (hsvDragSv) {
				updateSv(mouseX, mouseY);
				return true;
			}
			if (hsvDragHue) {
				updateHue(mouseY);
				return true;
			}
		}
		return super.mouseDragged(e, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event == null) {
			return false;
		}
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		int button = e.button();
		if (button == 0) {
			hsvDragSv = false;
			hsvDragHue = false;
		}
		return super.mouseReleased(e);
	}

	private boolean hitSv(double mouseX, double mouseY) {
		int x = hsvSquareX;
		int y = hsvSquareY;
		int s = hsvSquareSize;
		return mouseX >= x && mouseX < x + s && mouseY >= y && mouseY < y + s;
	}

	private boolean hitHue(double mouseX, double mouseY) {
		int x = hsvHueX;
		int y = hsvHueY;
		int s = hsvSquareSize;
		int w = Math.max(10, hsvHueWidth);
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + s;
	}

	private void updateSv(double mouseX, double mouseY) {
		int x = hsvSquareX;
		int y = hsvSquareY;
		int s = hsvSquareSize;
		double u = (mouseX - x) / Math.max(1.0, s - 1.0);
		double v = (mouseY - y) / Math.max(1.0, s - 1.0);
		previewS = (float) Mth.clamp(u, 0.0, 1.0);
		previewV = (float) Mth.clamp(1.0 - v, 0.0, 1.0);
		onPreviewColorChanged();
	}

	private void updateHue(double mouseY) {
		int y = hsvHueY;
		int s = hsvSquareSize;
		double t = (mouseY - y) / Math.max(1.0, s - 1.0);
		previewHueDeg = (float) (Mth.clamp(t, 0.0, 1.0) * 360.0);
		onPreviewColorChanged();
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

	private static Component onOffLabel(String label, boolean enabled) {
		ChatFormatting color = enabled ? ChatFormatting.GREEN : ChatFormatting.RED;
		return Component.literal(label + ": ")
			.append(Component.literal(enabled ? "ON" : "OFF").withStyle(color));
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

	private static final class PercentSlider extends AbstractSliderButton {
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

	private static final class WaypointScaleExponentSlider extends AbstractSliderButton {
		private static final double UI_MIN = 0.01;
		private static final double UI_MAX = 0.60;
		private static final double LN_MIN = Math.log(UI_MIN);
		private static final double LN_RANGE = Math.log(UI_MAX) - LN_MIN;

		private final java.util.function.DoubleSupplier getter;
		private final java.util.function.DoubleConsumer setter;

		private WaypointScaleExponentSlider(
			int x,
			int y,
			int width,
			int height,
			java.util.function.DoubleSupplier getter,
			java.util.function.DoubleConsumer setter
		) {
			super(x, y, width, height, Component.empty(), 0.0);
			this.getter = getter;
			this.setter = setter;
			refreshFromConfig();
		}

		void refreshFromConfig() {
			double exp = getter.getAsDouble();
			if (exp <= 0.0) {
				exp = UI_MIN;
			}
			this.value = exponentToSlider(exp);
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			double exp = sliderToExponent(this.value);
			int curve = (int) Math.round(exp * 100.0);
			String msg = "Waypoint Scale Exponent: " + formatExponentForUi(exp) + " (Curve: " + curve + ")";
			this.setMessage(Component.literal(msg));
		}

		@Override
		protected void applyValue() {
			double exp = sliderToExponent(this.value);
			setter.accept(exp);
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && this.active && this.visible && event.button() == 1 && this.isMouseOver(event.x(), event.y())) {
				net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
				if (mc == null) {
					return true;
				}
				net.minecraft.client.gui.screens.Screen parent = mc.screen;
				double got = getter.getAsDouble();
				if (!Double.isFinite(got) || got <= 0.0) {
					got = UI_MIN;
				}
				String initial = formatExponentForUi(got);
				String def = formatExponentForUi(0.10);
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
							setter.accept(Mth.clamp(v, UI_MIN, UI_MAX));
							refreshFromConfig();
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

		private static double sliderToExponent(double p01) {
			double p = Mth.clamp(p01, 0.0, 1.0);
			return Math.exp(LN_MIN + p * LN_RANGE);
		}

		private static double exponentToSlider(double exponent) {
			double exp = Mth.clamp(exponent, UI_MIN, UI_MAX);
			return Mth.clamp((Math.log(exp) - LN_MIN) / LN_RANGE, 0.0, 1.0);
		}
	}

	private static final class RangedFloatSlider extends AbstractSliderButton {
		private final java.util.function.Supplier<Float> getter;
		private final java.util.function.Consumer<Float> setter;
		private final float min;
		private final float max;
		private final float step;
		private final java.util.function.Function<Float, Component> label;
		private final boolean allowTypedOutsideRange;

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
			this(x, y, width, height, getter, setter, min, max, step, label, false);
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
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			float got = getter != null ? getter.get() : Float.NaN;
			float knob = Float.isFinite(got) ? clamp(got, min, max) : min;
			this.value = (knob - min) / Math.max(0.0001f, (max - min));
			this.setMessage(label.apply(got));
		}

		@Override
		protected void applyValue() {
			float raw = (float) (min + (max - min) * this.value);
			float stepped = step <= 0.0f ? raw : Math.round(raw / step) * step;
			float clamped = clamp(stepped, min, max);
			setter.accept(clamped);
			updateMessage();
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
								float stepped = step <= 0.0f ? raw : Math.round(raw / step) * step;
								next = clamp(stepped, min, max);
							}
							setter.accept(next);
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

	private static int clampPercent(int value) {
		return Math.max(0, Math.min(100, value));
	}
}
