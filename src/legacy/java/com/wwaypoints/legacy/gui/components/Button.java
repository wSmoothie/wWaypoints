package com.wwaypoints.legacy.gui.components;

import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.gui.narration.NarrationElementOutput;
import com.wwaypoints.legacy.network.chat.Component;

/** 1.8.9 stand-in for Mojang's 1.20.1 {@code Button}, with its builder. */
public class Button extends AbstractWidget {
	public static final int DEFAULT_WIDTH = 150;
	public static final int DEFAULT_HEIGHT = 20;

	protected final OnPress onPress;

	protected Button(int x, int y, int width, int height, Component message, OnPress onPress) {
		super(x, y, width, height, message);
		this.onPress = onPress;
	}

	public static Builder builder(Component message, OnPress onPress) {
		return new Builder(message, onPress);
	}

	public void onPress() {
		onPress.onPress(this);
	}

	@Override
	public void onClick(double mouseX, double mouseY) {
		onPress();
	}

	@Override
	public boolean keyPressed(int key, int scancode, int modifiers) {
		if (!active || !visible) return false;
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_KP_ENTER) {
			playDownSound();
			onPress();
			return true;
		}
		return false;
	}

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		int background = !active ? 0xFF2A2A2A : isHoveredOrFocused() ? 0xFF6A6A9A : 0xFF4A4A4A;
		graphics.fill(x, y, x + width, y + height, background);
		graphics.renderOutline(x, y, width, height, isFocused() ? 0xFFFFFFFF : 0xFF000000);
		var font = com.wwaypoints.legacy.client.Minecraft.getInstance().font;
		graphics.drawCenteredString(font, getMessage(), x + width / 2, y + (height - 8) / 2, active ? 0xFFFFFFFF : 0xFFA0A0A0);
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
	}

	@FunctionalInterface
	public interface OnPress {
		void onPress(Button button);
	}

	public static final class Builder {
		private final Component message;
		private final OnPress onPress;
		private Tooltip tooltip;
		private int x;
		private int y;
		private int width = DEFAULT_WIDTH;
		private int height = DEFAULT_HEIGHT;

		Builder(Component message, OnPress onPress) {
			this.message = message;
			this.onPress = onPress;
		}

		public Builder pos(int x, int y) {
			this.x = x;
			this.y = y;
			return this;
		}

		public Builder width(int width) {
			this.width = width;
			return this;
		}

		public Builder size(int width, int height) {
			this.width = width;
			this.height = height;
			return this;
		}

		public Builder bounds(int x, int y, int width, int height) {
			return pos(x, y).size(width, height);
		}

		public Builder tooltip(Tooltip tooltip) {
			this.tooltip = tooltip;
			return this;
		}

		public Button build() {
			Button button = new Button(x, y, width, height, message, onPress);
			button.setTooltip(tooltip);
			return button;
		}
	}
}
