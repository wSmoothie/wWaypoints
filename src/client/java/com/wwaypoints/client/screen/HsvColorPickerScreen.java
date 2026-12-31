package com.wwaypoints.client.screen;

import com.wwaypoints.client.ColorUtil;
import com.wwaypoints.client.HsvPickerMath;
import com.wwaypoints.client.UiScale;
import com.wwaypoints.WaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;

public final class HsvColorPickerScreen extends com.wwaypoints.client.compat.CompatScreen {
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
		screenScale = UiScale.menuScaleFactor(mc, WaypointsClient.getConfig());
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
		hexBox.setMaxLength(64);
		com.wwaypoints.client.compat.EditBoxCompat.setFilter(hexBox, HexColorText::isValidEdit);
		hexBox.setValue(HexColorText.format(rgb));
		hexBox.setHint(CompatEditBox.hint("#RRGGBB"));
		hexBox.setResponder(v -> {
			if (updatingHex) {
				return;
			}
			Integer parsed = HexColorText.parseFlexible(v);
			if (parsed != null) {
				setRgb(parsed);
			} else if (v != null && !v.isBlank() && !HexColorText.looksLikeIncompleteHex(v)) {
				setRgb(0x000000);
			}
		});
		addRenderableWidget(hexBox);

		int bw = 88;
		int groupW = bw * 2 + gap;
		int groupX = panelX + (panelW - groupW) / 2;
		UiButton cancel = new UiButton(groupX, bottomY, bw, btnH, Component.literal("Cancel"), () -> close(false));
		addRenderableWidget(cancel);

		UiButton done = new UiButton(groupX + bw + gap, bottomY, bw, btnH, Component.literal("Done"), () -> close(true));
		addRenderableWidget(done);
	}

	private void close(boolean apply) {
		if (apply && onPicked != null) {
			onPicked.accept(rgb & 0xFFFFFF);
		}
		if (this.minecraft != null) {
			ScreenPopupHost.closeTo(parent);
		}
	}

	private void setRgb(int rgb) {
		this.rgb = rgb & 0xFFFFFF;
		float[] hsv = ColorUtil.rgbToHsv(this.rgb);
		this.hueDeg = hsv[0];
		this.saturation = hsv[1];
		this.value = hsv[2];
		showRgbInHexField(false);
	}

	private void showRgbInHexField(boolean pickedWithMouse) {
		updatingHex = true;
		syncHexField(hexBox, rgb, pickedWithMouse);
		updatingHex = false;
	}

	/** Typing keeps its own text. A color picked with the mouse replaces it, so the field shows what Done saves. */
	static void syncHexField(EditBox field, int rgb, boolean pickedWithMouse) {
		if (field != null && (pickedWithMouse || !field.isFocused())) field.setValue(HexColorText.format(rgb));
	}

	/** Only the color square and the hue bar call this. */
	private void setHsv(float hueDeg, float saturation, float value) {
		this.hueDeg = hueDeg;
		this.saturation = saturation;
		this.value = value;
		this.rgb = ColorUtil.hsvToRgb(this.hueDeg, this.saturation, this.value) & 0xFFFFFF;
		showRgbInHexField(true);
	}

	@Override
	public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		ScaledPanelFrame.Mouse mouse = ScaledPanelFrame.render(
			guiGraphics, this.font, this.title, mouseX, mouseY, this.width, this.height, screenScale, panelX, panelY, panelW, panelH
		);
		int mx = mouse.x();
		int my = mouse.y();

		renderPicker(guiGraphics, mx, my);
		renderPreview(guiGraphics);

		super.render(guiGraphics, mx, my, delta);
		com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
	}

	private void renderPreview(GuiGraphics guiGraphics) {
		int x = squareX;
		int y = squareY + squareSize + 10;
		int sw = 16;
		guiGraphics.fill(x, y, x + sw, y + sw, 0xFF000000 | (rgb & 0xFFFFFF));
		com.wwaypoints.client.compat.GuiCompat.renderOutline(guiGraphics, x, y, sw, sw, 0x90FFFFFF);
	}

	private void renderPicker(GuiGraphics guiGraphics, int mouseX, int mouseY) {
		int x = squareX;
		int y = squareY;
		int size = squareSize;

		HsvPickerRenderer.render(guiGraphics, x, y, size, hueX, hueY, hueW, hueDeg, saturation, value);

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
		HsvPickerMath.SaturationValue point = HsvPickerMath.saturationValue(
			mouseX,
			mouseY,
			squareX,
			squareY,
			squareSize
		);
		setHsv(hueDeg, point.saturation(), point.value());
	}

	private void updateFromHue(double mouseY) {
		setHsv(HsvPickerMath.hueDegrees(mouseY, hueY, squareSize), saturation, value);
	}
	/** Native front ends: the starting color and the Done callback, without classic navigation. */
	public int nativeInitialRgb() { return rgb & 0xFFFFFF; }
	public void nativeAccept(int pickedRgb) {
		if (onPicked != null) onPicked.accept(pickedRgb & 0xFFFFFF);
	}
}
