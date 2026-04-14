package com.wwaypoints.client.screen;

import com.wwaypoints.client.ColorUtil;
import com.wwaypoints.client.WwUiScale;
import com.wwaypoints.wWaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.function.IntConsumer;

public final class HsvColorPickerScreen extends CompatScreen {
	private final Screen parent;
	private final IntConsumer onPicked;

	private int rgb;
	private float hueDeg;
	private float saturation;
	private float value;

	private boolean dragSv;
	private boolean dragHue;

	private float screenScale = 1.0f;

	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;

	private int squareX;
	private int squareY;
	private int squareSize;
	private int hueX;
	private int hueY;
	private int hueW;

	private EditBox hexBox;
	private boolean updatingHex;

	public HsvColorPickerScreen(Screen parent, Component title, int initialRgb, IntConsumer onPicked) {
		super(title != null ? title : Component.literal("Pick Color"));
		this.parent = parent;
		this.rgb = initialRgb & 0xFFFFFF;
		this.onPicked = onPicked;
		float[] hsv = ColorUtil.rgbToHsv(this.rgb);
		this.hueDeg = hsv[0];
		this.saturation = hsv[1];
		this.value = hsv[2];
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

		int pad = 10;
		int btnH = 20;
		int gap = 6;

		panelW = Math.min(360, Math.max(240, this.width - 24));
		panelH = Math.min(230, Math.max(190, this.height - 24));
		panelX = (this.width - panelW) / 2;
		panelY = (this.height - panelH) / 2;

		int contentX = panelX + pad;
		int contentY = panelY + 34;
		int contentW = panelW - pad * 2;

		int bottomY = panelY + panelH - pad - btnH;

		squareSize = Math.min(140, Math.max(90, contentW - 20));
		squareY = contentY;
		// Ensure the hex row doesn't overlap the bottom buttons on smaller UI scales.
		int maxSquareSizeByHeight = Math.max(60, bottomY - gap - btnH - squareY - 8);
		squareSize = Math.min(squareSize, maxSquareSizeByHeight);
		hueW = 14;
		int pickerW = squareSize + 6 + hueW;
		int baseX = contentX + Math.max(0, (contentW - pickerW) / 2);
		squareX = baseX;
		hueX = squareX + squareSize + 6;
		hueY = squareY;

		int rowY = squareY + squareSize + 8;
		int swatchSize = 16;
		hexBox = new EditBox(this.font, baseX + swatchSize + 6, rowY, Math.max(60, pickerW - swatchSize - 6), btnH, Component.literal("Hex"));
		hexBox.setValue(String.format(Locale.ROOT, "#%06X", rgb));
		hexBox.setHint(Component.literal("#RRGGBB"));
		hexBox.setResponder(v -> {
			if (updatingHex) {
				return;
			}
			Integer parsed = parseRgb(v);
			if (parsed != null) {
				setRgb(parsed);
			}
		});
		addRenderableWidget(hexBox);

		int bw = 88;
		int groupW = bw * 2 + gap;
		int groupX = panelX + (panelW - groupW) / 2;
		GlassyButton cancel = new GlassyButton(groupX, bottomY, bw, btnH, Component.literal("Cancel"), () -> close(false));
		addRenderableWidget(cancel);

		GlassyButton done = new GlassyButton(groupX + bw + gap, bottomY, bw, btnH, Component.literal("Done"), () -> close(true));
		addRenderableWidget(done);
	}

	private void close(boolean apply) {
		if (apply && onPicked != null) {
			onPicked.accept(rgb & 0xFFFFFF);
		}
		if (this.minecraft != null) {
			this.minecraft.setScreen(parent);
		}
	}

	private void setRgb(int rgb) {
		this.rgb = rgb & 0xFFFFFF;
		float[] hsv = ColorUtil.rgbToHsv(this.rgb);
		this.hueDeg = hsv[0];
		this.saturation = hsv[1];
		this.value = hsv[2];
		if (hexBox != null && !hexBox.isFocused()) {
			updatingHex = true;
			hexBox.setValue(String.format(Locale.ROOT, "#%06X", this.rgb));
			updatingHex = false;
		}
	}

	private void setHsv(float hueDeg, float saturation, float value) {
		this.hueDeg = hueDeg;
		this.saturation = saturation;
		this.value = value;
		this.rgb = ColorUtil.hsvToRgb(this.hueDeg, this.saturation, this.value) & 0xFFFFFF;
		if (hexBox != null && !hexBox.isFocused()) {
			updatingHex = true;
			hexBox.setValue(String.format(Locale.ROOT, "#%06X", this.rgb));
			updatingHex = false;
		}
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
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

		renderPicker(guiGraphics, mx, my);
		renderPreview(guiGraphics);

		super.render(guiGraphics, mx, my, delta);
		guiGraphics.pose().popMatrix();
	}

	private void renderPreview(GuiGraphics guiGraphics) {
		int x = squareX;
		int y = squareY + squareSize + 10;
		int sw = 16;
		guiGraphics.fill(x, y, x + sw, y + sw, 0xFF000000 | (rgb & 0xFFFFFF));
		guiGraphics.renderOutline(x, y, sw, sw, 0x90FFFFFF);
	}

	private void renderPicker(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		int x = squareX;
		int y = squareY;
		int size = squareSize;

		int hueRgb = ColorUtil.hsvToRgb(hueDeg, 1.0f, 1.0f) & 0xFFFFFF;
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

		int[] hueStops = new int[] {
			0xFFFF0000,
			0xFFFFFF00,
			0xFF00FF00,
			0xFF00FFFF,
			0xFF0000FF,
			0xFFFF00FF,
			0xFFFF0000
		};
		int segH = Math.max(1, size / 6);
		for (int i = 0; i < 6; i++) {
			int y0 = hueY + i * segH;
			int y1 = (i == 5) ? (hueY + size) : Math.min(hueY + size, y0 + segH);
			guiGraphics.fillGradient(hueX, y0, hueX + hueW, y1, hueStops[i], hueStops[i + 1]);
		}
		guiGraphics.renderOutline(hueX, hueY, hueW, size, 0x80FFFFFF);

		int selX = x + Math.round(Mth.clamp(saturation, 0.0f, 1.0f) * (size - 1));
		int selY = y + Math.round(Mth.clamp(1.0f - value, 0.0f, 1.0f) * (size - 1));
		guiGraphics.fill(selX - 3, selY - 3, selX + 4, selY + 4, 0xFFFFFFFF);
		guiGraphics.fill(selX - 2, selY - 2, selX + 3, selY + 3, 0xFF000000);

		float hueNorm = (hueDeg % 360.0f) / 360.0f;
		if (hueNorm < 0.0f) hueNorm += 1.0f;
		int markerY = hueY + Math.round(hueNorm * (size - 1));
		guiGraphics.fill(hueX - 2, markerY - 1, hueX + hueW + 2, markerY + 2, 0xFFFFFFFF);

		if (isMouseOverSquare(mouseX, mouseY)) {
			guiGraphics.drawString(this.font, Component.literal("Pick S/V"), x, y - 10, 0xFF8FA0B3, false);
		} else if (isMouseOverHue(mouseX, mouseY)) {
			guiGraphics.drawString(this.font, Component.literal("Pick Hue"), hueX, hueY - 10, 0xFF8FA0B3, false);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (e.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			if (isMouseOverSquare(e.x(), e.y())) {
				dragSv = true;
				updateFromSquare(e.x(), e.y());
				return true;
			}
			if (isMouseOverHue(e.x(), e.y())) {
				dragHue = true;
				updateFromHue(e.y());
				return true;
			}
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (e.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			if (dragSv) {
				updateFromSquare(e.x(), e.y());
				return true;
			}
			if (dragHue) {
				updateFromHue(e.y());
				return true;
			}
		}
		return super.mouseDragged(e, deltaX / screenScale, deltaY / screenScale);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event == null) return false;
		net.minecraft.client.input.MouseButtonEvent e = new net.minecraft.client.input.MouseButtonEvent(event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
		if (e.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			dragSv = false;
			dragHue = false;
		}
		return super.mouseReleased(e);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (super.keyPressed(event)) {
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			close(false);
			return true;
		}
		return false;
	}

	private boolean isMouseOverSquare(double mouseX, double mouseY) {
		return mouseX >= squareX && mouseX <= squareX + squareSize
			&& mouseY >= squareY && mouseY <= squareY + squareSize;
	}

	private boolean isMouseOverHue(double mouseX, double mouseY) {
		return mouseX >= hueX && mouseX <= hueX + hueW
			&& mouseY >= hueY && mouseY <= hueY + squareSize;
	}

	private void updateFromSquare(double mouseX, double mouseY) {
		float s = (float) ((mouseX - squareX) / Math.max(1.0, squareSize));
		float v = 1.0f - (float) ((mouseY - squareY) / Math.max(1.0, squareSize));
		setHsv(hueDeg, Mth.clamp(s, 0.0f, 1.0f), Mth.clamp(v, 0.0f, 1.0f));
	}

	private void updateFromHue(double mouseY) {
		float t = (float) ((mouseY - hueY) / Math.max(1.0, squareSize));
		t = Mth.clamp(t, 0.0f, 1.0f);
		setHsv(t * 360.0f, saturation, value);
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
}
