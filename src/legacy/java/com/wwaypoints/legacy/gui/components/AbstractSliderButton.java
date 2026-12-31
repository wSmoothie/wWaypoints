package com.wwaypoints.legacy.gui.components;

import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.gui.narration.NarrationElementOutput;
import com.wwaypoints.legacy.network.chat.Component;

/** 1.8.9 stand-in for Mojang's 1.20.1 {@code AbstractSliderButton}: a 0..1 value set by clicking, dragging or arrow keys. */
public abstract class AbstractSliderButton extends AbstractWidget {
	protected double value;
	private boolean canChangeValue;

	protected AbstractSliderButton(int x, int y, int width, int height, Component message, double value) {
		super(x, y, width, height, message);
		this.value = value;
	}

	protected abstract void updateMessage();

	protected abstract void applyValue();

	@Override
	protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		int x = getX();
		int y = getY();
		graphics.fill(x, y, x + width, y + height, isHoveredOrFocused() ? 0xFF505050 : 0xFF303030);
		graphics.renderOutline(x, y, width, height, 0xFF000000);
		int handle = x + (int) (value * (width - 8));
		graphics.fill(handle, y, handle + 8, y + height, active ? 0xFFC0C0C0 : 0xFF707070);
		graphics.renderOutline(handle, y, 8, height, 0xFF000000);
		Component message = getMessage();
		if (message != null) {
			var font = com.wwaypoints.legacy.client.Minecraft.getInstance().font;
			graphics.drawCenteredString(font, message, x + width / 2, y + (height - 8) / 2, active ? 0xFFFFFFFF : 0xFFA0A0A0);
		}
	}

	@Override
	public void onClick(double mouseX, double mouseY) {
		setValueFromMouse(mouseX);
	}

	@Override
	protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
		setValueFromMouse(mouseX);
	}

	/** Sliders click when let go, not when grabbed. */
	@Override
	public void playDownSound() {
	}

	@Override
	public void onRelease(double mouseX, double mouseY) {
		super.playDownSound();
	}

	@Override
	public void setFocused(boolean focused) {
		super.setFocused(focused);
		canChangeValue = focused;
	}

	@Override
	public boolean keyPressed(int key, int scancode, int modifiers) {
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_KP_ENTER) {
			canChangeValue = !canChangeValue;
			return true;
		}
		if (canChangeValue && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
			float step = key == GLFW.GLFW_KEY_LEFT ? -1.0F : 1.0F;
			setValue(value + step / (width - 8));
			return true;
		}
		return false;
	}

	private void setValueFromMouse(double mouseX) {
		setValue((mouseX - (getX() + 4)) / (width - 8));
	}

	private void setValue(double next) {
		double old = value;
		value = Math.max(0.0, Math.min(1.0, next));
		if (old != value) applyValue();
		updateMessage();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
	}
}
