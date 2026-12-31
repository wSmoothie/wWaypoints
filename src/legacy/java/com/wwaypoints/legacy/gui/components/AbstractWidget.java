package com.wwaypoints.legacy.gui.components;

import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.gui.components.events.GuiEventListener;
import com.wwaypoints.legacy.gui.narration.NarratableEntry;
import com.wwaypoints.legacy.gui.narration.NarrationElementOutput;
import com.wwaypoints.legacy.network.chat.Component;

/** 1.8.9 stand-in for Mojang's 1.20.1 {@code AbstractWidget}, with the same click, hover and focus rules. */
public abstract class AbstractWidget implements Renderable, GuiEventListener, NarratableEntry, com.wwaypoints.client.mixin.AbstractWidgetAccessor {
	protected int width;
	protected int height;
	private int x;
	private int y;
	private Component message;
	protected boolean isHovered;
	public boolean active = true;
	public boolean visible = true;
	protected float alpha = 1.0F;
	private boolean focused;
	private Tooltip tooltip;

	protected AbstractWidget(int x, int y, int width, int height, Component message) {
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
		this.message = message;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (!visible) return;
		// The part of a list row that is scrolled out of sight doesn't light up
		isHovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height && graphics.showsPoint(mouseX, mouseY);
		renderWidget(graphics, mouseX, mouseY, partialTick);
		if (tooltip != null && isHovered) graphics.setTooltipForNextFrame(tooltip.lines(), mouseX, mouseY);
	}

	protected abstract void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick);

	protected abstract void updateWidgetNarration(NarrationElementOutput output);

	@Override
	public final void updateNarration(NarrationElementOutput output) {
		updateWidgetNarration(output);
	}

	protected void defaultButtonNarrationText(NarrationElementOutput output) {
	}

	public void onClick(double mouseX, double mouseY) {
	}

	public void onRelease(double mouseX, double mouseY) {
	}

	protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (active && visible && isValidClickButton(button) && clicked(mouseX, mouseY)) {
			playDownSound();
			onClick(mouseX, mouseY);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		if (isValidClickButton(button)) {
			onRelease(mouseX, mouseY);
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (isValidClickButton(button)) {
			onDrag(mouseX, mouseY, dragX, dragY);
			return true;
		}
		return false;
	}

	protected boolean isValidClickButton(int button) {
		return button == 0;
	}

	protected boolean clicked(double mouseX, double mouseY) {
		return active && visible && within(mouseX, mouseY);
	}

	@Override
	public boolean isMouseOver(double mouseX, double mouseY) {
		return active && visible && within(mouseX, mouseY);
	}

	private boolean within(double mouseX, double mouseY) {
		return mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
	}

	/** Mojang's overload taking the sound manager. */
	public void playDownSound(com.wwaypoints.legacy.client.SoundManager sounds) {
		playDownSound();
	}

	@Override
	public void wwaypoints$setHeight(int height) {
		this.height = height;
	}

	/** The 1.8.9 button click. */
	public void playDownSound() {
		com.wwaypoints.legacy.client.LegacySounds.playClick();
	}

	@Override
	public NarrationPriority narrationPriority() {
		if (isFocused()) return NarrationPriority.FOCUSED;
		return isHovered ? NarrationPriority.HOVERED : NarrationPriority.NONE;
	}

	@Override
	public boolean isActive() {
		return visible && active;
	}

	public boolean isHovered() {
		return isHovered;
	}

	public boolean isHoveredOrFocused() {
		return isHovered || isFocused();
	}

	@Override
	public void setFocused(boolean focused) {
		this.focused = focused;
	}

	@Override
	public boolean isFocused() {
		return focused;
	}

	public int getX() {
		return x;
	}

	public int getY() {
		return y;
	}

	public void setX(int x) {
		this.x = x;
	}

	public void setY(int y) {
		this.y = y;
	}

	public void setPosition(int x, int y) {
		this.x = x;
		this.y = y;
	}

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	public void setWidth(int width) {
		this.width = width;
	}

	public void setHeight(int height) {
		this.height = height;
	}

	public void setSize(int width, int height) {
		this.width = width;
		this.height = height;
	}

	public int getRight() {
		return x + width;
	}

	public int getBottom() {
		return y + height;
	}

	public Component getMessage() {
		return message;
	}

	public void setMessage(Component message) {
		this.message = message;
	}

	public void setAlpha(float alpha) {
		this.alpha = alpha;
	}

	public void setTooltip(Tooltip tooltip) {
		this.tooltip = tooltip;
	}

	public Tooltip getTooltip() {
		return tooltip;
	}
}
