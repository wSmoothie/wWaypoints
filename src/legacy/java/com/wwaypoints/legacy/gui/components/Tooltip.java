package com.wwaypoints.legacy.gui.components;

import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.util.FormattedCharSequence;

import java.util.List;

/** 1.8.9 stand-in for Mojang's widget {@code Tooltip}: the text, shown while the widget is hovered. */
public final class Tooltip {
	private static final int MAX_WIDTH = 170;

	private final Component message;

	private Tooltip(Component message) {
		this.message = message;
	}

	public static Tooltip create(Component message) {
		return new Tooltip(message);
	}

	public static Tooltip create(Component message, Component narration) {
		return new Tooltip(message);
	}

	public Component message() {
		return message;
	}

	List<FormattedCharSequence> lines() {
		com.wwaypoints.legacy.client.Minecraft minecraft = com.wwaypoints.legacy.client.Minecraft.getInstance();
		return minecraft.font.split(message, MAX_WIDTH);
	}
}
