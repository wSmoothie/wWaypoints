package com.wwaypoints.api;

import java.util.Objects;

/**
 * A waypoint the connected server asked to show, handed to {@link ServerWaypoints}.
 *
 * <p>{@code key} identifies the waypoint for later updates and removals. Optional style values are {@code null} when
 * the player's own wWaypoints settings should apply. Values are clamped to the ranges wWaypoints can draw.
 */
public record ServerWaypoint(
	String key,
	String name,
	int x,
	int y,
	int z,
	int rgb,
	boolean preventRemoval,
	boolean hidden,
	boolean highlightBlock,
	boolean showLabel,
	Float outlineThickness,
	Boolean showDistance,
	Float iconScale
) {
	public static final int MAX_KEY_LENGTH = 256;
	public static final int MAX_NAME_LENGTH = 256;
	public static final float MIN_OUTLINE_THICKNESS = 0.5f;
	public static final float MAX_OUTLINE_THICKNESS = 10.0f;
	public static final float MIN_ICON_SCALE = 0.1f;
	public static final float MAX_ICON_SCALE = 3.0f;
	private static final int MAX_HORIZONTAL = 30_000_000;
	private static final int MIN_Y = -2048;
	private static final int MAX_Y = 4096;

	public ServerWaypoint {
		Objects.requireNonNull(key, "key");
		if (key.isBlank() || key.length() > MAX_KEY_LENGTH) {
			throw new IllegalArgumentException("Server waypoint key must be 1-" + MAX_KEY_LENGTH + " characters");
		}
		name = name == null ? "" : name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
		x = clamp(x, -MAX_HORIZONTAL, MAX_HORIZONTAL);
		y = clamp(y, MIN_Y, MAX_Y);
		z = clamp(z, -MAX_HORIZONTAL, MAX_HORIZONTAL);
		rgb &= 0xFFFFFF;
		outlineThickness = clampOrNull(outlineThickness, MIN_OUTLINE_THICKNESS, MAX_OUTLINE_THICKNESS);
		iconScale = clampOrNull(iconScale, MIN_ICON_SCALE, MAX_ICON_SCALE);
	}

	/** A waypoint with the default look: label and block highlight shown, player style settings. */
	public static ServerWaypoint of(String key, String name, int x, int y, int z, int rgb) {
		return new ServerWaypoint(key, name, x, y, z, rgb, false, false, true, true, null, null, null);
	}

	public ServerWaypoint withHidden(boolean hidden) {
		return new ServerWaypoint(key, name, x, y, z, rgb, preventRemoval, hidden, highlightBlock, showLabel,
			outlineThickness, showDistance, iconScale);
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static Float clampOrNull(Float value, float min, float max) {
		if (value == null || value.isNaN()) return null;
		return Math.max(min, Math.min(max, value));
	}
}
