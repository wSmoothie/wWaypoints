package com.wwaypoints.legacy.client;

/** 1.8.9 stand-in for Mojang's {@code KeyboardHandler}: the system clipboard. */
public final class KeyboardHandler {
	KeyboardHandler() {
	}

	public String getClipboard() {
		String text = net.minecraft.client.gui.screen.Screen.getClipboard();
		return text == null ? "" : text;
	}

	public void setClipboard(String text) {
		net.minecraft.client.gui.screen.Screen.setClipboard(text == null ? "" : text);
	}
}
