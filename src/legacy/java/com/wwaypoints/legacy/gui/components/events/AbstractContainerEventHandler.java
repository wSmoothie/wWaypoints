package com.wwaypoints.legacy.gui.components.events;

/** 1.8.9 stand-in for Mojang's {@code AbstractContainerEventHandler}: keeps the focused child and moves focus flags. */
public abstract class AbstractContainerEventHandler implements ContainerEventHandler {
	private GuiEventListener focused;
	private boolean dragging;

	@Override
	public GuiEventListener getFocused() {
		return focused;
	}

	@Override
	public void setFocused(GuiEventListener focused) {
		if (this.focused == focused) return;
		if (this.focused != null) this.focused.setFocused(false);
		if (focused != null) focused.setFocused(true);
		this.focused = focused;
	}

	@Override
	public void setFocused(boolean focused) {
	}

	@Override
	public boolean isFocused() {
		return focused != null;
	}

	public boolean isDragging() {
		return dragging;
	}

	public void setDragging(boolean dragging) {
		this.dragging = dragging;
	}
}
