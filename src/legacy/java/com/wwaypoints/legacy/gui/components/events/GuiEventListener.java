package com.wwaypoints.legacy.gui.components.events;

/** 1.8.9 stand-in for Mojang's 1.20.1 {@code GuiEventListener}. Keys are GLFW numbers; mouse buttons 0/1/2. */
public interface GuiEventListener {
	default void mouseMoved(double mouseX, double mouseY) {
	}

	default boolean mouseClicked(double mouseX, double mouseY, int button) {
		return false;
	}

	default boolean mouseReleased(double mouseX, double mouseY, int button) {
		return false;
	}

	default boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		return false;
	}

	default boolean mouseScrolled(double mouseX, double mouseY, double delta) {
		return false;
	}

	default boolean keyPressed(int key, int scancode, int modifiers) {
		return false;
	}

	default boolean keyReleased(int key, int scancode, int modifiers) {
		return false;
	}

	default boolean charTyped(char codepoint, int modifiers) {
		return false;
	}

	default boolean isMouseOver(double mouseX, double mouseY) {
		return false;
	}

	void setFocused(boolean focused);

	boolean isFocused();
}
