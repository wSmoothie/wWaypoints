package com.wwaypoints.client.screen;

import com.wwaypoints.client.PartyLinkSync;
import com.wwaypoints.client.WwConfig;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

public final class PartyLinkSettingsScreen extends CompatScreen {
	private record Section(int y, String label, int color) {}
	private record RowText(int y, String label, String description, int x, int w, int labelColor, int descColor) {}

	private final Screen parent;
	private final List<Section> sections = new ArrayList<>();
	private final List<RowText> rowTexts = new ArrayList<>();

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private float screenScale = 1.0f;
	private String sessionHint = "";

	public PartyLinkSettingsScreen(Screen parent) {
		super(Component.literal("Party Link Settings"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.clearWidgets();
		sections.clear();
		rowTexts.clear();

		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}

		Minecraft mc = Minecraft.getInstance();
		screenScale = WwUiScale.menuScaleFactor(mc, cfg);
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		int pad = 14;
		int rowH = 20;
		int rowGap = 6;
		panelW = Math.min(540, Math.max(340, this.width - 24));
		panelH = Math.min(440, Math.max(320, this.height - 24));
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int y = panelY + 52;
		int labelX = panelX + pad;
		int controlW = 140;
		int controlX = panelX + panelW - pad - controlW;
		int labelW = Math.max(40, controlX - labelX - 12);

		PartyLinkSync partySync = wWaypointsClient.getPartyLinkSync();
		sessionHint = partySync != null
			? partySync.getSessionStatusDetail()
			: "No active Party Link. Run /wparty start.";

		sections.add(new Section(y - 12, "Behavior", GlassyTheme.ACCENT));
		final GlassyButton[] cooldownRef = new GlassyButton[1];
		GlassyButton cooldown = new GlassyButton(0, 0, 10, rowH, cooldownModeText(cfg), () -> {
			cfg.partyLinkCooldownMode = switch (cfg.partyLinkCooldownMode != null ? cfg.partyLinkCooldownMode : WwConfig.PartyLinkCooldownMode.NON) {
				case NON -> WwConfig.PartyLinkCooldownMode.VIP;
				case VIP -> WwConfig.PartyLinkCooldownMode.VIP_FAST;
				case VIP_FAST, CUSTOM -> WwConfig.PartyLinkCooldownMode.NON;
			};
			if (cooldownRef[0] != null) {
				cooldownRef[0].setMessage(cooldownModeText(cfg));
			}
			wWaypointsClient.saveConfig();
			init();
		});
		cooldownRef[0] = cooldown;
		y = addSettingRow(
			y,
			rowH,
			rowGap,
			labelX,
			labelW,
			controlX,
			controlW,
			"Delay profile",
			cooldownModeDescription(cfg),
			cooldown,
			GlassyTheme.TEXT,
			GlassyTheme.TEXT_SUBTLE
		);

		y = addToggleSettingRow(
			y,
			rowH,
			rowGap,
			labelX,
			labelW,
			controlX,
			controlW,
			"Payload progress",
			"Shows local payload progress and ETA in actionbar.",
			() -> cfg.partyLinkPayloadProgress,
			v -> {
				cfg.partyLinkPayloadProgress = v;
				wWaypointsClient.saveConfig();
			},
			GlassyTheme.TEXT,
			GlassyTheme.TEXT_SUBTLE
		);

		sections.add(new Section(y + 2, "Notifications", GlassyTheme.ACCENT));
		y += 14;

		y = addToggleSettingRow(
			y,
			rowH,
			rowGap,
			labelX,
			labelW,
			controlX,
			controlW,
			"Play sounds",
			"Plays sounds for inbound updates.",
			() -> cfg.partyLinkReceiveSoundNotifications,
			v -> {
				cfg.partyLinkReceiveSoundNotifications = v;
				wWaypointsClient.saveConfig();
			},
			GlassyTheme.TEXT,
			GlassyTheme.TEXT_SUBTLE
		);

		y = addToggleSettingRow(
			y,
			rowH,
			rowGap,
			labelX,
			labelW,
			controlX,
			controlW,
			"Send",
			"When OFF, this client is read-only for Party Link (useful when muted).",
			() -> cfg.partyLinkSendEnabled,
			v -> {
				cfg.partyLinkSendEnabled = v;
				wWaypointsClient.saveConfig();
			},
			0xFFCC8B4A,
			GlassyTheme.TEXT_SUBTLE
		);

		y = addToggleSettingRow(
			y,
			rowH,
			rowGap,
			labelX,
			labelW,
			controlX,
			controlW,
			"Hide payloads",
			"Recommended ON. Hides Party Link payload lines from chat.",
			() -> cfg.partyLinkHidePayloads,
			v -> {
				cfg.partyLinkHidePayloads = v;
				wWaypointsClient.saveConfig();
			},
			0xFFCC8B4A,
			GlassyTheme.TEXT_SUBTLE
		);

		int bottomY = Math.max(panelY + panelH - 30, y + 6);
		if (bottomY + 24 > panelY + panelH) {
			panelH = Math.min(this.height - 24, (bottomY + 24) - panelY + 10);
		}

		GlassyButton reset = new GlassyButton(panelX + 14, bottomY, 106, 20, Component.literal("Reset Page"), () -> {
			cfg.partyLinkSendEnabled = true;
			cfg.partyLinkCooldownMode = WwConfig.PartyLinkCooldownMode.NON;
			cfg.partyLinkCustomCooldownMs = 3050;
			cfg.partyLinkHidePayloads = true;
			cfg.partyLinkPayloadProgress = false;
			cfg.partyLinkReceiveSoundNotifications = true;
			cfg.partyLinkNickSignature = true;
			wWaypointsClient.saveConfig();
			init();
		});
		addRenderableWidget(reset);

		int backW = 96;
		int backX = panelX + panelW - 110;
		GlassyButton back = new GlassyButton(backX, bottomY, backW, 20, Component.literal("Back"), this::onClose);
		addRenderableWidget(back);
	}

	private int addSettingRow(
		int y,
		int rowH,
		int rowGap,
		int labelX,
		int labelW,
		int controlX,
		int controlW,
		String label,
		String description,
		AbstractWidget control,
		int labelColor,
		int descColor
	) {
		rowTexts.add(new RowText(y, label != null ? label : "", description != null && !description.isBlank() ? description : null, labelX, Math.max(0, labelW), labelColor, descColor));
		control.setX(controlX);
		control.setY(y);
		control.setWidth(controlW);
		control.setHeight(rowH);
		addRenderableWidget(control);
		int rows = 1;
		if (description != null && !description.isBlank()) {
			rows += wrapDescriptionLines(description, Math.max(0, labelW)).size();
		}
		return y + Math.max(1, rows) * rowH + rowGap;
	}

	private int addToggleSettingRow(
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
		int labelColor,
		int descColor
	) {
		rowTexts.add(new RowText(y, label != null ? label : "", description != null && !description.isBlank() ? description : null, labelX, Math.max(0, labelW), labelColor, descColor));
		int toggleW = Math.max(42, rowH * 2);
		int toggleH = Math.max(14, rowH - 2);
		int toggleX = controlX + Math.max(0, controlW - toggleW);
		GlassyToggle toggle = new GlassyToggle(toggleX, y + (rowH - toggleH) / 2, toggleW, toggleH, getter, setter);
		addRenderableWidget(toggle);
		int rows = 1;
		if (description != null && !description.isBlank()) {
			rows += wrapDescriptionLines(description, Math.max(0, labelW)).size();
		}
		return y + Math.max(1, rows) * rowH + rowGap;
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
		guiGraphics.drawCenteredString(this.font, Component.literal("Party Link Settings"), panelX + panelW / 2, panelY + 8, GlassyTheme.TEXT);
		PartyLinkSync partySync = wWaypointsClient.getPartyLinkSync();
		String statusLabel = partySync != null ? partySync.getSessionStatusLabel() : "Idle";
		int statusColor = partySync != null ? partySync.getSessionStatusColor() : GlassyTheme.TEXT_SUBTLE;
		drawStateBadge(guiGraphics, statusLabel, statusColor, panelX + panelW - 14, panelY + 28);
		int hintX = panelX + 14;
		int hintW = Math.max(60, panelW - 28);
		int hintY = panelY + 28;
		String detail = partySync != null ? partySync.getSessionStatusDetail() : sessionHint;
		for (FormattedCharSequence line : wrapDescriptionLines(detail, hintW - 118)) {
			guiGraphics.drawString(this.font, line, hintX, hintY, GlassyTheme.TEXT_SUBTLE, false);
			hintY += this.font.lineHeight + 1;
		}
		for (Section section : sections) {
			guiGraphics.drawString(this.font, Component.literal(section.label), panelX + 14, section.y, section.color, false);
		}

		for (RowText row : rowTexts) {
			String label = fitRowText(row.label, row.w);
			guiGraphics.drawString(this.font, Component.literal(label), row.x, row.y + 2, row.labelColor, false);
			if (row.description != null && !row.description.isBlank()) {
				List<FormattedCharSequence> lines = wrapDescriptionLines(row.description, row.w);
				int ty = row.y + 12;
				for (FormattedCharSequence line : lines) {
					guiGraphics.drawString(this.font, line, row.x, ty, row.descColor, false);
					ty += this.font.lineHeight + 1;
				}
			}
		}

		super.render(guiGraphics, mx, my, partialTick);
		guiGraphics.pose().popMatrix();
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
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
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	private void drawStateBadge(GuiGraphics guiGraphics, String label, int color, int rightX, int topY) {
		if (guiGraphics == null || label == null || label.isBlank()) {
			return;
		}
		int textW = this.font.width(label);
		int padX = 7;
		int badgeW = textW + padX * 2;
		int badgeH = 14;
		int leftX = rightX - badgeW;
		guiGraphics.fill(leftX, topY, rightX, topY + badgeH, 0x44101010);
		guiGraphics.renderOutline(leftX, topY, badgeW, badgeH, color);
		guiGraphics.drawCenteredString(this.font, Component.literal(label), leftX + badgeW / 2, topY + 3, color);
	}

	private Component cooldownModeText(WwConfig cfg) {
		WwConfig.PartyLinkCooldownMode mode = cfg.partyLinkCooldownMode != null ? cfg.partyLinkCooldownMode : WwConfig.PartyLinkCooldownMode.NON;
		return switch (mode) {
			case VIP -> Component.literal("VIP").withStyle(ChatFormatting.GOLD);
			case VIP_FAST -> Component.literal("VIP").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(" (fast)").withStyle(style -> style.withColor(0xFFD4D7DB)));
			case CUSTOM -> Component.literal("NON").withStyle(style -> style.withColor(0xFFD4D7DB));
			case NON -> Component.literal("NON").withStyle(style -> style.withColor(0xFFD4D7DB));
		};
	}

	private String cooldownModeDescription(WwConfig cfg) {
		WwConfig.PartyLinkCooldownMode mode = cfg.partyLinkCooldownMode != null ? cfg.partyLinkCooldownMode : WwConfig.PartyLinkCooldownMode.NON;
		return switch (mode) {
			case VIP -> "VIP: faster, safe updates.";
			case VIP_FAST -> "VIP (fast): fastest updates.";
			case CUSTOM, NON -> "NON: use if you do not have a rank. ~3s timed payloads.";
		};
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
		return lines.size() > 2 ? lines.subList(0, 2) : lines;
	}
}
