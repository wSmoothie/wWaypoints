package com.wwaypoints.client.screen;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
class OffsetEditBox extends com.wwaypoints.client.compat.CompatEditBox implements DefaultSetting {
	private final int textYOffset;
	boolean glassyChrome;
	boolean compactChrome;
	private boolean clearButton;
	private String defaultValue;
	private int chromePadLeft = 4;
	private int chromePadRight = 4;
	private Identifier leadingIcon;
	private int leadingIconSize = 16;
	private boolean renderingTextBounds;

	OffsetEditBox(Font font, int x, int y, int width, int height, Component message, int textYOffset) {
		super(font, x, y, width, height, message);
		this.textYOffset = textYOffset;
	}

	OffsetEditBox withUiChrome() {
		this.glassyChrome = true;
		return this;
	}

	OffsetEditBox withUiChrome(int padLeft, int padRight) {
		this.glassyChrome = true;
		this.chromePadLeft = Math.max(0, padLeft);
		this.chromePadRight = Math.max(0, padRight);
		return this;
	}

	OffsetEditBox withCompactChrome() {
		this.compactChrome = true;
		return this;
	}

	OffsetEditBox withDefault(String value) {
		this.defaultValue = value;
		return this;
	}

	@Override public boolean hasDefault() { return defaultValue != null; }
	@Override public boolean differsFromDefault() { return hasDefault() && !defaultValue.equals(getValue()); }
	@Override public void revertToDefault() {
		if (hasDefault()) {
			setValue(defaultValue);
			setCursorPosition(0);
			setHighlightPos(0);
		}
	}

	@Override public int getInnerWidth() {
		return Math.max(1, super.getInnerWidth() - (glassyChrome && compactChrome && !renderingTextBounds ? chromePadLeft + chromePadRight : 0));
	}

	OffsetEditBox withClearButton() {
		this.clearButton = true;
		return this;
	}

	OffsetEditBox withLeadingIcon(Identifier icon, int size) {
		this.leadingIcon = icon;
		this.leadingIconSize = Math.max(8, size);
		return this;
	}

	void setUiChromeBounds(int x, int y, int width, int height) {
		if (this.glassyChrome && !this.compactChrome) {
			this.setX(x + this.chromePadLeft);
			this.setWidth(Math.max(1, width - this.chromePadLeft - this.chromePadRight));
		} else {
			this.setX(x);
			this.setWidth(width);
		}
		this.setY(y);
		CompatWidget.setHeight(this, height);
	}

	public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		if (guiGraphics != null && this.glassyChrome) {
			this.setBordered(false);
			int x = this.compactChrome ? this.getX() : this.getX() - this.chromePadLeft;
			int y = this.compactChrome ? this.getY() : this.getY() - 2;
			int w = this.compactChrome ? this.getWidth() : this.getWidth() + this.chromePadLeft + this.chromePadRight;
			int h = this.compactChrome ? this.getHeight() : this.getHeight() + 4;
			boolean searchChrome = this.leadingIcon != null;
			guiGraphics.fill(x, y, x + w, y + h, this.isFocused() && !searchChrome ? UiTheme.INPUT_BG_FOCUSED : UiTheme.INPUT_BG);
			int activeBorder = searchChrome ? UiTheme.CONTROL_BORDER_HOVER : UiTheme.CONTROL_BORDER_STRONG_HOVER;
			com.wwaypoints.client.compat.GuiCompat.renderOutline(guiGraphics, x, y, w, h, (this.isFocused() || this.isMouseOver(mouseX, mouseY)) ? activeBorder : UiTheme.CONTROL_BORDER);
			if (this.leadingIcon != null) {
				int iconX = x + Math.max(5, (this.chromePadLeft - this.leadingIconSize) / 2);
				int iconY = y + Math.max(0, (h - this.leadingIconSize) / 2);
				com.wwaypoints.client.compat.GuiCompat.blit(guiGraphics, this.leadingIcon, iconX, iconY, 0.0F, 0.0F, this.leadingIconSize, this.leadingIconSize, 16, 16, 16, 16, 0xFFB8C6D8);
			}
		}
		int yOffset = this.compactChrome ? UiRenderUtil.centeredTextY(0, this.getHeight(), Minecraft.getInstance().font.lineHeight) : this.textYOffset;
		int xOffset = this.compactChrome ? this.chromePadLeft : 0;
		if (guiGraphics != null && this.glassyChrome && this.compactChrome) {
			// Vanilla clips text/selection against widget bounds. Move those bounds rather
			// than only the pose, which leaves its clipping and cursor origin behind.
			int x = getX();
			int y = getY();
			int width = getWidth();
			int innerWidth = getInnerWidth();
			renderingTextBounds = true;
			try {
				setWidth(innerWidth);
				setX(x + xOffset);
				setY(y + yOffset);
				super.renderWidget(guiGraphics, mouseX, mouseY, delta);
			} finally {
				renderingTextBounds = false;
				setWidth(width);
				setX(x);
				setY(y);
			}
		} else if (guiGraphics != null && (xOffset != 0 || yOffset != 0)) {
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).pushMatrix();
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).translate(xOffset, yOffset);
			super.renderWidget(guiGraphics, mouseX, mouseY, delta);
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
		} else {
			super.renderWidget(guiGraphics, mouseX, mouseY, delta);
		}
		if (guiGraphics != null && this.clearButton && !this.getValue().isEmpty()) {
			int cx = clearButtonX();
			int cy = clearButtonY();
			int color = mouseX >= cx - 5 && mouseX <= cx + 6 && mouseY >= cy - 5 && mouseY <= cy + 6 ? 0xFFEAEAEA : 0xFF9EA8B5;
			guiGraphics.drawString(Minecraft.getInstance().font, Component.literal("x"), cx - 2, cy - 4, color, false);
		}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		if (event != null && this.clearButton && !this.getValue().isEmpty() && event.button() == 0 && overClearButton(event.x(), event.y())) {
			this.setValue("");
			this.setFocused(true);
			return true;
		}
		if (event != null && this.glassyChrome && this.compactChrome && isMouseOver(event.x(), event.y())) {
			// Preserve the full chrome hit target while mapping clicks to the text origin.
			event = new net.minecraft.client.input.MouseButtonEvent(
				Math.max(getX(), event.x() - chromePadLeft), event.y(), event.buttonInfo());
		}
		return super.mouseClicked(event, doubleClick);
	}

	/** Clicks map to the text origin above; without the same shift, the slightest drag selected letters further right. */
	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event != null && this.glassyChrome && this.compactChrome) {
			event = new net.minecraft.client.input.MouseButtonEvent(
				Math.max(getX(), event.x() - chromePadLeft), event.y(), event.buttonInfo());
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	private boolean overClearButton(double mouseX, double mouseY) {
		int cx = clearButtonX();
		int cy = clearButtonY();
		return mouseX >= cx - 6 && mouseX <= cx + 7 && mouseY >= cy - 6 && mouseY <= cy + 7;
	}

	private int clearButtonX() {
		int chromeRight = this.compactChrome ? this.getX() + this.getWidth() : this.getX() + this.getWidth() + this.chromePadRight;
		return chromeRight - 10;
	}

	private int clearButtonY() {
		int chromeTop = this.compactChrome ? this.getY() : this.getY() - 2;
		int chromeH = this.compactChrome ? this.getHeight() : this.getHeight() + 4;
		return chromeTop + chromeH / 2;
	}
}
