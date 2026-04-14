package com.wwaypoints.client.screen;

import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class PartyLinkEnableConfirmScreen extends CompatScreen {
	private static final String ACK_LABEL = "I understand and wish to proceed";

	private final Screen parent;
	private final Runnable onConfirm;
	private final Runnable onCancel;
	private final Component proceedLabel;

	private float screenScale = 1.0f;
	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private boolean acknowledged;
	private GlassyButton proceedButton;
	private int warningBoxY;
	private int warningBoxH;

	public PartyLinkEnableConfirmScreen(Screen parent, Runnable onConfirm) {
		this(parent, Component.literal("Enable"), onConfirm, null);
	}

	public PartyLinkEnableConfirmScreen(Screen parent, Runnable onConfirm, Runnable onCancel) {
		this(parent, Component.literal("Enable"), onConfirm, onCancel);
	}

	public PartyLinkEnableConfirmScreen(Screen parent, Component proceedLabel, Runnable onConfirm, Runnable onCancel) {
		super(Component.literal("Enable Party Link [BETA]"));
		this.parent = parent;
		this.onConfirm = onConfirm;
		this.onCancel = onCancel;
		this.proceedLabel = proceedLabel != null ? proceedLabel : Component.literal("Enable");
	}

	@Override
	protected void init() {
		this.clearWidgets();
		Minecraft mc = Minecraft.getInstance();
		screenScale = WwUiScale.menuScaleFactor(mc, wWaypointsClient.getConfig());
		int actualW = mc.getWindow().getGuiScaledWidth();
		int actualH = mc.getWindow().getGuiScaledHeight();
		this.width = Math.max(1, Math.round(actualW / screenScale));
		this.height = Math.max(1, Math.round(actualH / screenScale));

		panelW = Math.min(520, Math.max(360, this.width - 24));
		panelH = 224;
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int contentX = panelX + 16;
		int contentW = panelW - 32;
		int toggleW = 42;
		int toggleH = 18;
		int ackLabelW = Math.max(60, this.font.width(ACK_LABEL));
		int ackGroupW = ackLabelW + 12 + toggleW;
		int ackStartX = panelX + (panelW - ackGroupW) / 2;
		int toggleX = ackStartX + ackLabelW + 12;
		int toggleY = panelY + 136;

		addRenderableWidget(new GlassyToggle(toggleX, toggleY, toggleW, toggleH, () -> acknowledged, v -> {
			acknowledged = v;
			if (proceedButton != null) {
				proceedButton.active = acknowledged;
			}
		}));

		rowLabelY = toggleY + 4;
		rowLabelX = ackStartX;
		rowLabelW = ackLabelW;
		warningBoxY = panelY + 34;
		warningBoxH = 68;

		int btnY = panelY + panelH - 30;
		int proceedW = 132;
		int nevermindW = 102;
		int btnGap = 10;
		int btnTotalW = proceedW + btnGap + nevermindW;
		int btnStartX = panelX + (panelW - btnTotalW) / 2;

		proceedButton = new GlassyButton(btnStartX, btnY, proceedW, 20, proceedLabel, () -> {
			if (!acknowledged) {
				return;
			}
			if (onConfirm != null) {
				onConfirm.run();
			}
			if (this.minecraft != null) {
				this.minecraft.setScreen(parent);
			}
		});
		proceedButton.active = acknowledged;
		addRenderableWidget(proceedButton);

		addRenderableWidget(new GlassyButton(btnStartX + proceedW + btnGap, btnY, nevermindW, 20, Component.literal("Nevermind"), () -> {
			if (onCancel != null) {
				onCancel.run();
			}
			this.onClose();
		}));
	}

	private int rowLabelY;
	private int rowLabelX;
	private int rowLabelW;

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
		guiGraphics.drawCenteredString(this.font, Component.literal("Enable Party Link [BETA]?"), panelX + panelW / 2, panelY + 8, GlassyTheme.TEXT);

		int x = panelX + 16;
		int w = panelW - 32;
		int y = panelY + 42;
		guiGraphics.fill(panelX + 12, warningBoxY, panelX + panelW - 12, warningBoxY + warningBoxH, 0x221C1208);
		guiGraphics.fill(panelX + 12, warningBoxY, panelX + panelW - 12, warningBoxY + 1, 0xAAE0903A);
		guiGraphics.fill(panelX + 12, warningBoxY + warningBoxH - 1, panelX + panelW - 12, warningBoxY + warningBoxH, 0x66E0903A);
		for (var line : this.font.split(Component.literal("This feature is in beta, is experimental, and can trigger server-side spam prevention."), w)) {
			guiGraphics.drawString(this.font, line, x, y, 0xFFF2A65A, false);
			y += 10;
		}
		y += 8;
		for (var line : this.font.split(Component.literal("Only enable if you understand the risk."), w)) {
			guiGraphics.drawString(this.font, line, x, y, 0xFFD98080, false);
			y += 10;
		}

		guiGraphics.drawString(this.font, fitRowText(ACK_LABEL, rowLabelW), rowLabelX, rowLabelY, GlassyTheme.TEXT, false);

		super.render(guiGraphics, mx, my, partialTick);
		guiGraphics.pose().popMatrix();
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

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(
			event.x() / screenScale,
			event.y() / screenScale,
			event.buttonInfo()
		);
		return super.mouseClicked(scaled, doubleClick);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(
			event.x() / screenScale,
			event.y() / screenScale,
			event.buttonInfo()
		);
		return super.mouseReleased(scaled);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(
			event.x() / screenScale,
			event.y() / screenScale,
			event.buttonInfo()
		);
		return super.mouseDragged(scaled, dragX / screenScale, dragY / screenScale);
	}

	@Override
	public void onClose() {
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}
}
