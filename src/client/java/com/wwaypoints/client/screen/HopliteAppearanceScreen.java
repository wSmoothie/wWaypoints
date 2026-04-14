package com.wwaypoints.client.screen;

import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointIcons;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class HopliteAppearanceScreen extends CompatScreen {
	public enum Kind {
		SUPPLY_DROP("Auto Supply Drop Appearance"),
		AUTO_PICK("Auto Pick Appearance"),
		DEATH("Death Waypoint Settings");

		final String label;

		Kind(String label) {
			this.label = label;
		}
	}

	private final Screen parent;
	private final Kind kind;

	private record Section(int y, String label) {}
	private record RowText(int y, String label, String description, int x, int w) {}

	private final List<Section> sections = new ArrayList<>();
	private final List<RowText> rowTexts = new ArrayList<>();

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private float screenScale = 1.0f;

	public HopliteAppearanceScreen(Screen parent, Kind kind) {
		super(Component.literal(kind != null ? kind.label : "Hoplite Appearance"));
		this.parent = parent;
		this.kind = kind != null ? kind : Kind.SUPPLY_DROP;
	}

	private WwConfig.HopliteAppearance appearance() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return new WwConfig.HopliteAppearance();
		}
		return switch (kind) {
			case AUTO_PICK -> cfg.hopliteAutoPickAppearance;
			case DEATH -> cfg.deathWaypointAppearance;
			case SUPPLY_DROP -> cfg.hopliteSupplyDropAppearance;
		};
	}

	@Override
	protected void init() {
		this.clearWidgets();
		sections.clear();
		rowTexts.clear();
		GlassyDropdown.closeAnyMenu();
		WwConfig.HopliteAppearance a = appearance();

		Minecraft mc = Minecraft.getInstance();
		screenScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		int pad = 14;
		int rowH = 21;
		int gap = 6;
		int sectionGap = 14;

		panelW = Math.min(440, Math.max(260, this.width - 24));
		panelH = Math.min(420, Math.max(240, this.height - 24));
		if (kind == Kind.AUTO_PICK) {
			panelH = Math.min(this.height - 24, panelH + 26);
		}
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int contentX = panelX + pad;
		int contentW = panelW - pad * 2;
		int controlW = Math.min(200, Math.max(140, contentW / 2));
		int controlX = panelX + panelW - pad - controlW;
		int labelX = contentX;
		int labelW = Math.max(0, controlX - labelX - 10);
		int y = panelY + 34;

		boolean isDeath = kind == Kind.DEATH;
		sections.add(new Section(y - 12, isDeath ? "Label" : "Display"));
		boolean forceLabelOnly = kind == Kind.SUPPLY_DROP;
		if (isDeath) {
			forceLabelOnly = true;
		}
		Waypoint.DisplayMode dmValue = a.displayMode != null ? a.displayMode : Waypoint.DisplayMode.BOTH;
		if (forceLabelOnly) {
			dmValue = Waypoint.DisplayMode.LABEL_ONLY;
			if (a.displayMode != Waypoint.DisplayMode.LABEL_ONLY) {
				a.displayMode = Waypoint.DisplayMode.LABEL_ONLY;
				wWaypointsClient.saveConfig();
			}
		} else if (dmValue == Waypoint.DisplayMode.HIDDEN) {
			dmValue = Waypoint.DisplayMode.BOTH;
		}
		boolean labelEnabled = dmValue.includesLabel();
		boolean blockEnabled = !forceLabelOnly && dmValue.includesBlock();

		if (!forceLabelOnly) {
			var displayMode = new GlassyDropdown<>(0, 0, 10, rowH,
				List.of(Waypoint.DisplayMode.BOTH, Waypoint.DisplayMode.LABEL_ONLY, Waypoint.DisplayMode.BLOCK_ONLY),
				dmValue,
				v -> switch (v) {
					case BOTH -> "Block + Label";
					case LABEL_ONLY -> "Label only";
					case BLOCK_ONLY -> "Block only";
					case HIDDEN -> "Hidden";
				},
				v -> {
					a.displayMode = (v == Waypoint.DisplayMode.HIDDEN) ? Waypoint.DisplayMode.BOTH : v;
					if (v != null && v.includesLabel() && (a.labelType == null || a.labelType == Waypoint.LabelType.NONE)) {
						a.labelType = Waypoint.LabelType.INITIAL;
					}
					wWaypointsClient.saveConfig();
					init();
				}
			);
			y = addSettingRow(y, rowH, gap, labelX, labelW, "Display mode", null, displayMode, controlX, controlW);
		}

		if (labelEnabled) {
			Waypoint.LabelType ltValue = (a.labelType != null && a.labelType != Waypoint.LabelType.NONE) ? a.labelType : Waypoint.LabelType.INITIAL;
			var labelType = new GlassyDropdown<>(0, 0, 10, rowH,
				List.of(Waypoint.LabelType.TEXT, Waypoint.LabelType.ICON, Waypoint.LabelType.INITIAL),
				ltValue,
				v -> switch (v) {
					case TEXT -> "Text";
					case ICON -> "Icon";
					case INITIAL -> "Initial";
					case NONE -> "None";
				},
				v -> {
					a.labelType = v;
					wWaypointsClient.saveConfig();
					init();
				}
			);
			y = addSettingRow(y, rowH, gap, labelX, labelW, "Label type", "Only used when Display mode includes labels.", labelType, controlX, controlW);

			if (ltValue == Waypoint.LabelType.ICON) {
				AbstractWidget iconButton = new IconPickerRowWidget(0, 0, 10, rowH, Component.empty(), () -> {
					if (this.minecraft == null) return;
					this.minecraft.setScreen(new IconPickerScreen(this, id -> {
						WwConfig.HopliteAppearance ap = appearance();
						ap.iconId = id;
						wWaypointsClient.saveConfig();
						this.minecraft.setScreen(this);
					}, true, null));
				}, () -> {
					WwConfig.HopliteAppearance ap = appearance();
					return ap.iconId != null && !ap.iconId.isBlank() ? ap.iconId : "minecraft:grass_block";
				});
				y = addSettingRow(y, rowH, gap, labelX, labelW, "Icon", "Only used when Label type is Icon.", iconButton, controlX, controlW);
			}
		}

		if (isDeath) {
			if (a.displayMode != Waypoint.DisplayMode.LABEL_ONLY) {
				a.displayMode = Waypoint.DisplayMode.LABEL_ONLY;
				wWaypointsClient.saveConfig();
			}
			a.blockThroughWalls = false;
			a.outlineOpacityPercent = 0;
			a.fillOpacityPercent = 0;

			y += sectionGap;
			sections.add(new Section(y - 12, "Color"));
			WwConfig.DefaultColorRule crValue = a.colorRule != null ? a.colorRule : WwConfig.DefaultColorRule.FIXED;
			if (crValue == WwConfig.DefaultColorRule.INHERIT) {
				crValue = WwConfig.DefaultColorRule.FIXED;
			}
			var colorRule = new GlassyDropdown<>(0, 0, 10, rowH,
				List.of(WwConfig.DefaultColorRule.FIXED, WwConfig.DefaultColorRule.RANDOM),
				crValue,
				v -> switch (v) {
					case FIXED -> "Fixed";
					case RANDOM -> "Random";
					case INHERIT -> "Fixed";
				},
				v -> {
					a.colorRule = (v == WwConfig.DefaultColorRule.INHERIT) ? WwConfig.DefaultColorRule.FIXED : v;
					wWaypointsClient.saveConfig();
					init();
				}
			);
			y = addSettingRow(y, rowH, gap, labelX, labelW, "Color rule", null, colorRule, controlX, controlW);

			if (crValue == WwConfig.DefaultColorRule.FIXED) {
				Runnable openPicker = () -> {
					if (this.minecraft == null) return;
					this.minecraft.setScreen(new HsvColorPickerScreen(this, Component.literal("Pick Fixed Color"), a.fixedColorRgb, rgb -> {
						WwConfig.HopliteAppearance ap = appearance();
						ap.fixedColorRgb = rgb;
						wWaypointsClient.saveConfig();
					}));
				};

				addRowText(y, labelX, labelW, "Fixed color", null);
				int sw = Math.min(rowH, 18);
				int swX = controlX + controlW - sw;
				int pickW = Math.max(60, controlW - sw - 6);
				String hex = String.format(Locale.ROOT, "#%06X", a.fixedColorRgb & 0xFFFFFF);
				GlassyButton pick = new GlassyButton(controlX, y, pickW, rowH, Component.literal(hex), openPicker);
				ColorSwatchButton swatch = new ColorSwatchButton(swX, y + (rowH - sw) / 2, sw, () -> a.fixedColorRgb, openPicker);
				addRenderableWidget(pick);
				addRenderableWidget(swatch);
				y += rowH + gap;
			}

			y += sectionGap;
			sections.add(new Section(y - 12, "Label"));
			y = addToggleRow(
				y,
				rowH,
				gap,
				labelX,
				labelW,
				controlX,
				controlW,
				"Show distance",
				null,
				() -> a.showDistance,
				v -> {
					a.showDistance = v;
					wWaypointsClient.saveConfig();
				},
				true
			);

			float defStart = (float) com.wwaypoints.client.WaypointFadeDefaults.DEATH_LABEL_FADE_START_BLOCKS;
			float defEnd = (float) com.wwaypoints.client.WaypointFadeDefaults.DEATH_LABEL_FADE_END_BLOCKS;
			GlassyRangeSlider fadeRange = new GlassyRangeSlider(0, 0, 10, rowH,
				0.0f,
				10.0f,
				0.1f,
				2.0f,
				() -> a.labelFadeStartBlocks != null ? a.labelFadeStartBlocks : defStart,
				() -> a.labelFadeEndBlocks != null ? a.labelFadeEndBlocks : defEnd,
				(start, end) -> {
					a.labelFadeStartBlocks = start;
					a.labelFadeEndBlocks = end;
					wWaypointsClient.saveConfig();
				},
				() -> Component.literal(String.format(Locale.ROOT, "Start %.1f  End %.1f",
					a.labelFadeStartBlocks != null ? a.labelFadeStartBlocks : defStart,
					a.labelFadeEndBlocks != null ? a.labelFadeEndBlocks : defEnd
				)),
				() -> defStart,
				() -> defEnd
			);
			y = addSettingRow(y, rowH, gap, labelX, labelW, "Label fade range", "Delete-on-arrival uses the End value.", fadeRange, controlX, controlW);

			y += sectionGap;
			sections.add(new Section(y - 12, "Properties"));

			GlassyIntSlider limit = new GlassyIntSlider(0, 0, 10, rowH,
				() -> {
					WwConfig cfg = wWaypointsClient.getConfig();
					return cfg != null ? cfg.deathWaypointLimit : 8;
				},
				v -> {
					WwConfig cfg = wWaypointsClient.getConfig();
					if (cfg == null) return;
					cfg.deathWaypointLimit = v;
					wWaypointsClient.saveConfig();
					wWaypointsClient.enforceDeathWaypointLimitNow();
				},
				1,
				32,
				1,
				v -> Component.literal(Integer.toString(v)),
				8
			);
			y = addSettingRow(y, rowH, gap, labelX, labelW, "Death waypoint limit", "Maximum number of death waypoints to keep.", limit, controlX, controlW);

			y = addToggleRow(
				y,
				rowH,
				gap,
				labelX,
				labelW,
				controlX,
				controlW,
				"Delete on arrival",
				"When ON, death waypoints delete automatically when you return.",
				() -> {
					WwConfig cfg = wWaypointsClient.getConfig();
					return cfg == null || cfg.deathWaypointDeleteOnArrivalDefault == null || cfg.deathWaypointDeleteOnArrivalDefault;
				},
				v -> {
					WwConfig cfg = wWaypointsClient.getConfig();
					if (cfg == null) return;
					cfg.deathWaypointDeleteOnArrivalDefault = v;
					wWaypointsClient.saveConfig();
				},
				true
			);
		} else {
			y += sectionGap;
			sections.add(new Section(y - 12, "Color"));
			WwConfig.DefaultColorRule crValue = a.colorRule != null ? a.colorRule : WwConfig.DefaultColorRule.FIXED;
			if (crValue == WwConfig.DefaultColorRule.INHERIT) {
				crValue = WwConfig.DefaultColorRule.FIXED;
			}
			var colorRule = new GlassyDropdown<>(0, 0, 10, rowH,
				List.of(WwConfig.DefaultColorRule.FIXED, WwConfig.DefaultColorRule.RANDOM),
				crValue,
				v -> switch (v) {
					case FIXED -> "Fixed";
					case RANDOM -> "Random";
					case INHERIT -> "Fixed";
				},
				v -> {
					a.colorRule = (v == WwConfig.DefaultColorRule.INHERIT) ? WwConfig.DefaultColorRule.FIXED : v;
					wWaypointsClient.saveConfig();
					init();
				}
			);
			y = addSettingRow(y, rowH, gap, labelX, labelW, "Color rule", null, colorRule, controlX, controlW);

			if (crValue == WwConfig.DefaultColorRule.FIXED) {
				Runnable openPicker = () -> {
					if (this.minecraft == null) return;
					this.minecraft.setScreen(new HsvColorPickerScreen(this, Component.literal("Pick Fixed Color"), a.fixedColorRgb, rgb -> {
						WwConfig.HopliteAppearance ap = appearance();
						ap.fixedColorRgb = rgb;
						wWaypointsClient.saveConfig();
					}));
				};

				addRowText(y, labelX, labelW, "Fixed color", null);
				int sw = Math.min(rowH, 18);
				int swX = controlX + controlW - sw;
				int pickW = Math.max(60, controlW - sw - 6);
				String hex = String.format(Locale.ROOT, "#%06X", a.fixedColorRgb & 0xFFFFFF);
				GlassyButton pick = new GlassyButton(controlX, y, pickW, rowH, Component.literal(hex), openPicker);
				ColorSwatchButton swatch = new ColorSwatchButton(swX, y + (rowH - sw) / 2, sw, () -> a.fixedColorRgb, openPicker);
				addRenderableWidget(pick);
				addRenderableWidget(swatch);
				y += rowH + gap;
			}

			y += sectionGap;
			sections.add(new Section(y - 12, "Label"));
			y = addToggleRow(
				y,
				rowH,
				gap,
				labelX,
				labelW,
				controlX,
				controlW,
				"Show distance",
				labelEnabled ? null : "Disabled: Display mode does not include labels.",
				() -> a.showDistance,
				v -> {
					a.showDistance = v;
					wWaypointsClient.saveConfig();
				},
				labelEnabled
			);

			float defStart = (float) (kind == Kind.SUPPLY_DROP
				? com.wwaypoints.client.WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_START_BLOCKS
				: com.wwaypoints.client.WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_START_BLOCKS);
			float defEnd = (float) (kind == Kind.SUPPLY_DROP
				? com.wwaypoints.client.WaypointFadeDefaults.HOPLITE_SUPPLY_LABEL_FADE_END_BLOCKS
				: com.wwaypoints.client.WaypointFadeDefaults.HOPLITE_AUTO_PICK_LABEL_FADE_END_BLOCKS);
			GlassyRangeSlider fadeRange = new GlassyRangeSlider(0, 0, 10, rowH,
				0.0f,
				10.0f,
				0.1f,
				2.0f,
				() -> a.labelFadeStartBlocks != null ? a.labelFadeStartBlocks : defStart,
				() -> a.labelFadeEndBlocks != null ? a.labelFadeEndBlocks : defEnd,
				(start, end) -> {
					a.labelFadeStartBlocks = start;
					a.labelFadeEndBlocks = end;
					wWaypointsClient.saveConfig();
				},
				() -> Component.literal(String.format(Locale.ROOT, "Start %.1f  End %.1f",
					a.labelFadeStartBlocks != null ? a.labelFadeStartBlocks : defStart,
					a.labelFadeEndBlocks != null ? a.labelFadeEndBlocks : defEnd
				)),
				() -> defStart,
				() -> defEnd
			);
			fadeRange.active = labelEnabled;
			y = addSettingRow(
				y,
				rowH,
				gap,
				labelX,
				labelW,
				"Label fade range",
				labelEnabled ? "Delete-on-arrival uses the End value." : "Disabled: Display mode does not include labels.",
				fadeRange,
				controlX,
				controlW
			);

			y += sectionGap;
			sections.add(new Section(y - 12, "Properties"));
			y = addToggleRow(
				y,
				rowH,
				gap,
				labelX,
				labelW,
				controlX,
				controlW,
				"Delete on arrival",
				(kind == Kind.AUTO_PICK)
					? "When ON, auto pick waypoints delete automatically when you arrive."
					: "When ON, supply drop waypoints delete automatically when you arrive.",
				() -> {
					WwConfig cfg = wWaypointsClient.getConfig();
					if (cfg == null) return true;
					if (kind == Kind.AUTO_PICK) {
						return cfg.hopliteAutoPickDeleteOnArrivalDefault == null || cfg.hopliteAutoPickDeleteOnArrivalDefault;
					}
					return cfg.hopliteSupplyDropDeleteOnArrivalDefault == null || cfg.hopliteSupplyDropDeleteOnArrivalDefault;
				},
				v -> {
					WwConfig cfg = wWaypointsClient.getConfig();
					if (cfg == null) return;
					if (kind == Kind.AUTO_PICK) {
						cfg.hopliteAutoPickDeleteOnArrivalDefault = v;
					} else {
						cfg.hopliteSupplyDropDeleteOnArrivalDefault = v;
					}
					wWaypointsClient.saveConfig();
				},
				true
			);

			if (!forceLabelOnly) {
				y += sectionGap;
				sections.add(new Section(y - 12, "Block"));
				y = addToggleRow(
					y,
					rowH,
					gap,
					labelX,
					labelW,
					controlX,
					controlW,
					"Block through walls",
					blockEnabled ? null : "Disabled: Display mode does not include blocks.",
					() -> a.blockThroughWalls,
					v -> {
						a.blockThroughWalls = v;
						wWaypointsClient.saveConfig();
					},
					blockEnabled
				);
			}
		}

		int backY = panelY + panelH - pad - rowH;
		GlassyButton back = new GlassyButton(panelX + panelW - pad - 90, backY, 90, rowH, Component.literal("Back"), () -> {
			if (this.minecraft != null) {
				this.minecraft.setScreen(parent);
			}
		});
		addRenderableWidget(back);

		GlassyButton reset = new GlassyButton(panelX + pad, backY, 110, rowH, Component.literal("Reset page"), () -> {
			WwConfig cfg = wWaypointsClient.getConfig();
			if (cfg == null) {
				return;
			}
			if (kind == Kind.AUTO_PICK) {
				cfg.hopliteAutoPickAppearance = WwConfig.defaultHopliteAutoPickAppearance();
				cfg.hopliteAutoPickDeleteOnArrivalDefault = true;
			} else if (kind == Kind.DEATH) {
				cfg.deathWaypointAppearance = WwConfig.defaultDeathWaypointAppearance();
				cfg.deathWaypointDeleteOnArrivalDefault = true;
				cfg.deathWaypointLimit = 8;
			} else {
				cfg.hopliteSupplyDropAppearance = WwConfig.defaultHopliteSupplyDropAppearance();
				cfg.hopliteSupplyDropDeleteOnArrivalDefault = true;
			}
			wWaypointsClient.saveConfig();
			init();
		});
		addRenderableWidget(reset);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
		int mx = (int) Math.round(mouseX / screenScale);
		int my = (int) Math.round(mouseY / screenScale);
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);
		guiGraphics.fill(0, 0, this.width, this.height, GlassyTheme.OVERLAY_DIM);
		guiGraphics.fill(panelX - 6, panelY - 6, panelX + panelW + 6, panelY + panelH + 6, 0x30000000);
		guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(panelX, panelY, panelW, panelH, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(panelX, panelY, panelX + panelW, panelY + 24, GlassyTheme.PANEL_HEADER_BG);
		guiGraphics.drawCenteredString(this.font, this.title, panelX + panelW / 2, panelY + 8, GlassyTheme.TEXT);

		for (Section s : sections) {
			guiGraphics.drawString(this.font, Component.literal(s.label), panelX + 14, s.y, GlassyTheme.ACCENT, false);
		}

		for (RowText row : rowTexts) {
			String label = fitRowText(row.label, row.w);
			guiGraphics.drawString(this.font, Component.literal(label), row.x, row.y + 2, GlassyTheme.TEXT, false);
			if (row.description != null && !row.description.isBlank()) {
				List<FormattedCharSequence> descriptionLines = wrapDescriptionLines(row.description, row.w);
				int ty = row.y + 12;
				for (FormattedCharSequence line : descriptionLines) {
					guiGraphics.drawString(this.font, line, row.x, ty, GlassyTheme.TEXT_SUBTLE, false);
					ty += this.font.lineHeight + 1;
				}
			}
		}

		super.render(guiGraphics, mx, my, partialTick);
		GlassyDropdown.renderGlobalMenu(guiGraphics, mx, my);
		guiGraphics.pose().popMatrix();
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (GlassyDropdown.handleGlobalClick(scaled)) {
			return true;
		}
		return super.mouseClicked(scaled, doubleClick);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		return super.mouseReleased(scaled);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		return super.mouseDragged(scaled, dragX / screenScale, dragY / screenScale);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		double mx = mouseX / screenScale;
		double my = mouseY / screenScale;
		if (GlassyDropdown.handleGlobalScroll(mx, my, deltaY)) {
			return true;
		}
		return super.mouseScrolled(mx, my, deltaX, deltaY);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event != null && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && GlassyDropdown.isAnyMenuOpen()) {
			GlassyDropdown.closeAnyMenu();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	private void addRowText(int y, int x, int w, String label, String description) {
		if (label == null) label = "";
		if (description != null && description.isBlank()) description = null;
		rowTexts.add(new RowText(y, label, description, x, Math.max(0, w)));
	}

	private String fitRowText(String text, int maxWidth) {
		if (text == null || text.isEmpty() || maxWidth <= 0) {
			return "";
		}
		if (this.font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "...";
		int ellipsisWidth = this.font.width(ellipsis);
		if (maxWidth <= ellipsisWidth) {
			return this.font.plainSubstrByWidth(text, maxWidth);
		}
		return this.font.plainSubstrByWidth(text, maxWidth - ellipsisWidth) + ellipsis;
	}

	private List<FormattedCharSequence> wrapDescriptionLines(String text, int maxWidth) {
		if (text == null || text.isBlank() || maxWidth <= 0) {
			return java.util.Collections.emptyList();
		}
		List<FormattedCharSequence> lines = this.font.split(Component.literal(text), maxWidth);
		if (lines.isEmpty()) {
			return java.util.Collections.emptyList();
		}
		if (lines.size() <= 2) {
			return lines;
		}
		return lines.subList(0, 2);
	}

	private int descriptionExtraRowHeight(String description, int maxWidth) {
		if (description == null || description.isBlank() || maxWidth <= 0) {
			return 0;
		}
		int lines = Math.min(2, this.font.split(Component.literal(description), maxWidth).size());
		if (lines <= 1) {
			return 0;
		}
		return (lines - 1) * (this.font.lineHeight + 1);
	}

	private int addSettingRow(int y, int rowH, int rowGap, int labelX, int labelW, String label, String description, net.minecraft.client.gui.components.AbstractWidget control, int controlX, int controlW) {
		if (control != null) {
			control.setX(controlX);
			control.setY(y);
			control.setWidth(controlW);
			control.setHeight(rowH);
			addRenderableWidget(control);
		}
		addRowText(y, labelX, labelW, label, description);
		return y + rowH + rowGap + descriptionExtraRowHeight(description, labelW);
	}

	private int addToggleRow(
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
		int toggleW = Math.max(42, rowH * 2);
		int toggleH = Math.max(14, rowH - 2);
		int toggleX = controlX + controlW - toggleW;
		GlassyToggle toggle = new GlassyToggle(toggleX, y + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
		toggle.active = enabled;
		addRenderableWidget(toggle);
		addRowText(y, labelX, labelW, label, description);
		return y + rowH + rowGap + descriptionExtraRowHeight(description, labelW);
	}

	private final class IconPickerRowWidget extends CompatAbstractWidget {
		private final Runnable onClick;
		private final java.util.function.Supplier<String> iconIdSupplier;
		private boolean pressedVisual;

		private IconPickerRowWidget(int x, int y, int w, int h, Component message, Runnable onClick, java.util.function.Supplier<String> iconIdSupplier) {
			super(x, y, w, h, message != null ? message : Component.empty());
			this.onClick = onClick;
			this.iconIdSupplier = iconIdSupplier;
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (event != null && active && visible && event.button() == 0 && isMouseOver(event.x(), event.y())) {
				pressedVisual = true;
				if (onClick != null) {
					onClick.run();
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

			WwUiStyle.drawRowBackground(guiGraphics, x, y, w, h, isHovered, pressedVisual, active);

			// Right caret segment.
			int segW = 26;
			int segX = x + w - segW;
			guiGraphics.fill(segX - 1, y + 1, segX, y + h - 1, WwUiStyle.SEGMENT_DIVIDER);
			guiGraphics.fill(segX, y, x + w, y + h, 0x18000000);
			guiGraphics.fill(segX + 1, y + 1, x + w - 1, y + 2, 0x18FFFFFF);
			WwUiStyle.drawDropdownCaret(guiGraphics, segX, y, segW, h, active);

			// Icon + text.
			int iconX = x + 10;
			int iconY = y + (h - 16) / 2;
			String iconId = iconIdSupplier != null ? iconIdSupplier.get() : null;
			if (iconId == null || iconId.isBlank()) {
				iconId = "minecraft:grass_block";
			}
			try {
				WaypointIcons.renderIcon(guiGraphics, iconId, iconX, iconY);
			} catch (Exception ignored) {
			}

			var font = HopliteAppearanceScreen.this.font;
			int textX = iconX + 18 + 6;
			int textW = Math.max(0, segX - 8 - textX);
			String raw = readableIconLabel(iconId);
			String s = raw;
			String ellipsis = "...";
			if (font.width(s) > textW && textW > font.width(ellipsis)) {
				s = font.plainSubstrByWidth(s, textW - font.width(ellipsis)) + ellipsis;
			} else {
				s = font.plainSubstrByWidth(s, textW);
			}
			int color = active ? GlassyTheme.TEXT : GlassyTheme.TEXT_SUBTLE;
			guiGraphics.drawString(font, Component.literal(s), textX, y + (h - 8) / 2, color, false);
		}

		private String readableIconLabel(String iconId) {
			if (iconId == null || iconId.isBlank()) {
				return "Autopick";
			}
			if ("wwaypoints:autopick".equalsIgnoreCase(iconId)) {
				return "Autopick";
			}
			String label = WaypointIcons.displayName(iconId);
			if (label == null || label.isBlank()) {
				return iconId;
			}
			return label;
		}

		@Override
		protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput narrationElementOutput) {
		}
	}
}
