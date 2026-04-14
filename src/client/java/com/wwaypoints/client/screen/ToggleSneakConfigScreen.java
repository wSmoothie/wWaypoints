package com.wwaypoints.client.screen;

import com.wwaypoints.client.WwConfig;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public final class ToggleSneakConfigScreen extends CompatScreen {
	private static final int PANEL_W = 520;
	private static final int PANEL_H = 278;
	private static final int HEADER_H = 24;
	private static final int PAD = 12;
	private static final int ROW_H = 20;
	private static final int GAP = 10;

	private final Screen parent;
	private float screenScale = 1.0f;

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;

	private GlassyToggle sneakKeybindOverridesToggle;
	private GlassyToggle crawlIndicatorToggle;
	private GlassyButton toggleSneakKeybindButton;
	private boolean capturingToggleSneakKeybind;

	public ToggleSneakConfigScreen(Screen parent) {
		super(Component.literal("Toggle Sneak Improvements"));
		this.parent = parent;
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

		panelW = Math.min(PANEL_W, Math.max(320, this.width - 24));
		panelH = Math.min(PANEL_H, Math.max(180, this.height - 24));
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}

		int x = panelX + PAD;
		int y = panelY + HEADER_H + PAD;
		int w = panelW - PAD * 2;

		int toggleW = 44;
		int toggleH = 14;
		int buttonW = 120;
		int controlW = Math.max(toggleW, buttonW);
		int controlX = x + w - controlW;
		int toggleX = controlX + controlW - toggleW;

		sneakKeybindOverridesToggle = new GlassyToggle(
			toggleX,
			y + (ROW_H - toggleH) / 2,
			toggleW,
			toggleH,
			() -> cfg.sneakKeybindOverrides,
			v -> {
				cfg.sneakKeybindOverrides = v != null && v;
				wWaypointsClient.saveConfig();
			}
		);
		addRenderableWidget(sneakKeybindOverridesToggle);
		y += ROW_H + GAP + 16;

		crawlIndicatorToggle = new GlassyToggle(
			toggleX,
			y + (ROW_H - toggleH) / 2,
			toggleW,
			toggleH,
			() -> cfg.crawlToggleSneakIndicator,
			v -> {
				cfg.crawlToggleSneakIndicator = v == null || v;
				wWaypointsClient.saveConfig();
			}
		);
		addRenderableWidget(crawlIndicatorToggle);
		y += ROW_H + GAP + 16;

		toggleSneakKeybindButton = new GlassyButton(
			controlX,
			y,
			controlW,
			ROW_H,
			toggleSneakKeybindLabel(),
			this::beginToggleSneakKeybindCapture
		);
		addRenderableWidget(toggleSneakKeybindButton);

		int doneW = 90;
		GlassyButton done = new GlassyButton(panelX + panelW - PAD - doneW, panelY + panelH - PAD - ROW_H, doneW, ROW_H, Component.literal("Done"), this::closeScreen);
		addRenderableWidget(done);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		mouseX = (int) Math.round(mouseX / screenScale);
		mouseY = (int) Math.round(mouseY / screenScale);
		guiGraphics.pose().pushMatrix();
		guiGraphics.pose().scale(screenScale, screenScale);

		WwConfig cfg = wWaypointsClient.getConfig();
		int darkness = cfg != null ? Math.max(0, Math.min(100, cfg.menuBackgroundDarknessPercent)) : 60;
		int alpha = (int) Math.round((darkness / 100.0) * 255.0);
		guiGraphics.fill(0, 0, this.width, this.height, (alpha << 24));

		int x0 = panelX - 6;
		int y0 = panelY - 6;
		int x1 = panelX + panelW + 6;
		int y1 = panelY + panelH + 6;
		guiGraphics.fill(x0, y0, x1, y1, GlassyTheme.PANEL_BG);
		guiGraphics.renderOutline(x0, y0, x1 - x0, y1 - y0, GlassyTheme.PANEL_BORDER);
		guiGraphics.fill(x0, y0, x1, panelY + HEADER_H, GlassyTheme.PANEL_HEADER_BG);
		guiGraphics.drawCenteredString(this.font, this.title, panelX + panelW / 2, panelY + 8, GlassyTheme.TEXT);

		int x = panelX + PAD;
		int y = panelY + HEADER_H + PAD;
		int w = panelW - PAD * 2;
		int labelW = Math.max(1, w - 132);

		drawSettingText(
			guiGraphics,
			x,
			y,
			labelW,
			"Sneak Keybind Overrides",
			"While Toggle Sneak is enabled, tapping Sneak will cancel Toggle Sneak when you release it."
		);
		y += ROW_H + GAP + 16;

		drawSettingText(
			guiGraphics,
			x,
			y,
			labelW,
			"Crawl Toggle Sneak Indicator",
			"While crawling, show a persistent \"Toggle Sneak Enabled\" indicator above the hotbar."
		);
		y += ROW_H + GAP + 16;

		drawSettingText(
			guiGraphics,
			x,
			y,
			labelW,
			"Toggle Sneak Keybind",
			"Changes the key used to toggle sneak on or off. Press Esc while rebinding to clear it."
		);

		super.render(guiGraphics, mouseX, mouseY, delta);
		guiGraphics.pose().popMatrix();
	}

	private void drawSettingText(GuiGraphics g, int x, int y, int w, String title, String desc) {
		g.drawString(this.font, Component.literal(title), x, y + 6, GlassyTheme.TEXT, false);
		if (desc != null && !desc.isBlank()) {
			int dy = y + 20;
			var lines = this.font.split(Component.literal(desc), w);
			for (var line : lines) {
				g.drawString(this.font, line, x, dy, GlassyTheme.TEXT_SUBTLE, false);
				dy += 10;
			}
		}
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (capturingToggleSneakKeybind) {
			if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
				wWaypointsClient.rebindKeyMapping(wWaypointsClient.getToggleSneakKey(), null);
				stopToggleSneakKeybindCapture();
				return true;
			}
			var key = wWaypointsClient.resolveInputKey(event);
			if (key != null) {
				wWaypointsClient.rebindKeyMapping(wWaypointsClient.getToggleSneakKey(), key);
				stopToggleSneakKeybindCapture();
				return true;
			}
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			closeScreen();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(net.minecraft.client.input.KeyEvent event) {
		if (capturingToggleSneakKeybind) {
			var key = wWaypointsClient.resolveInputKey(event);
			if (key != null) {
				wWaypointsClient.rebindKeyMapping(wWaypointsClient.getToggleSneakKey(), key);
				stopToggleSneakKeybindCapture();
				return true;
			}
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null) {
			event = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		}
		if (capturingToggleSneakKeybind && event != null) {
			wWaypointsClient.rebindKeyMapping(wWaypointsClient.getToggleSneakKey(), com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(event.button()));
			stopToggleSneakKeybindCapture();
			return true;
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
	public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
		return super.mouseScrolled(mouseX / screenScale, mouseY / screenScale, deltaX, deltaY);
	}

	@Override
	public void onClose() {
		closeScreen();
	}

	private void closeScreen() {
		Minecraft mc = Minecraft.getInstance();
		if (mc != null) {
			mc.setScreen(parent);
		}
	}

	private void beginToggleSneakKeybindCapture() {
		this.setFocused(null);
		capturingToggleSneakKeybind = true;
		if (toggleSneakKeybindButton != null) {
			toggleSneakKeybindButton.setMessage(toggleSneakKeybindLabel());
		}
	}

	private void stopToggleSneakKeybindCapture() {
		capturingToggleSneakKeybind = false;
		if (toggleSneakKeybindButton != null) {
			toggleSneakKeybindButton.setMessage(toggleSneakKeybindLabel());
		}
	}

	private Component toggleSneakKeybindLabel() {
		if (capturingToggleSneakKeybind) {
			return Component.literal("> Press key <");
		}
		return wWaypointsClient.getKeybindDisplayLabel(wWaypointsClient.getToggleSneakKey());
	}
}
