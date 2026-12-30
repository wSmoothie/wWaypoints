package com.wwaypoints.legacy.client;

/** 1.8.9 stand-in for Mojang's {@code Window}, from 1.8.9's display size and GUI scale. */
public final class Window {
	private final net.minecraft.client.Minecraft minecraft;
	private net.minecraft.client.render.Window scaled;
	private int scaledFromWidth;
	private int scaledFromHeight;
	private int scaledFromOption;
	private boolean scaledFromUnicode;

	Window(net.minecraft.client.Minecraft minecraft) {
		this.minecraft = minecraft;
	}

	private net.minecraft.client.render.Window scaled() {
		int option = minecraft.options.guiScale;
		boolean unicode = minecraft.isUnicode();
		if (scaled == null || scaledFromWidth != minecraft.width || scaledFromHeight != minecraft.height
			|| scaledFromOption != option || scaledFromUnicode != unicode) {
			scaled = new net.minecraft.client.render.Window(minecraft);
			scaledFromWidth = minecraft.width;
			scaledFromHeight = minecraft.height;
			scaledFromOption = option;
			scaledFromUnicode = unicode;
		}
		return scaled;
	}

	public int getGuiScaledWidth() {
		return scaled().getWidth();
	}

	public int getGuiScaledHeight() {
		return scaled().getHeight();
	}

	public double getGuiScale() {
		return scaled().getScale();
	}

	public int getScreenWidth() {
		return minecraft.width;
	}

	public int getScreenHeight() {
		return minecraft.height;
	}

	public int getWidth() {
		return minecraft.width;
	}

	public int getHeight() {
		return minecraft.height;
	}

	/** LWJGL 2 has no window handle; the shared code only passes it back to GLFW calls, which ignore it. */
	public long getWindow() {
		return 0L;
	}

	public long handle() {
		return 0L;
	}
}
