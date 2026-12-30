package com.wwaypoints.legacy.util;

/** 1.8.9 stand-in for Mojang's {@code net.minecraft.util.Mth}: the helpers wWaypoints uses, with Mojang's behaviour. */
public final class Mth {
	private Mth() {
	}

	public static int clamp(int value, int min, int max) {
		return Math.min(Math.max(value, min), max);
	}

	public static long clamp(long value, long min, long max) {
		return Math.min(Math.max(value, min), max);
	}

	public static float clamp(float value, float min, float max) {
		return value < min ? min : Math.min(value, max);
	}

	public static double clamp(double value, double min, double max) {
		return value < min ? min : Math.min(value, max);
	}

	public static float lerp(float delta, float start, float end) {
		return start + delta * (end - start);
	}

	public static double lerp(double delta, double start, double end) {
		return start + delta * (end - start);
	}

	public static int floor(float value) {
		int truncated = (int) value;
		return value < truncated ? truncated - 1 : truncated;
	}

	public static int floor(double value) {
		int truncated = (int) value;
		return value < truncated ? truncated - 1 : truncated;
	}

	public static int ceil(double value) {
		int truncated = (int) value;
		return value > truncated ? truncated + 1 : truncated;
	}

	public static int positiveModulo(int value, int divisor) {
		return Math.floorMod(value, divisor);
	}

	public static float positiveModulo(float value, float divisor) {
		return (value % divisor + divisor) % divisor;
	}

	public static double positiveModulo(double value, double divisor) {
		return (value % divisor + divisor) % divisor;
	}

	public static double invSqrt(double value) {
		return 1.0 / Math.sqrt(value);
	}

	public static float invSqrt(float value) {
		return (float) (1.0 / Math.sqrt(value));
	}

	public static float sqrt(float value) {
		return (float) Math.sqrt(value);
	}

	public static float abs(float value) {
		return Math.abs(value);
	}

	public static int abs(int value) {
		return Math.abs(value);
	}

	public static float wrapDegrees(float degrees) {
		float wrapped = degrees % 360.0F;
		if (wrapped >= 180.0F) wrapped -= 360.0F;
		if (wrapped < -180.0F) wrapped += 360.0F;
		return wrapped;
	}

	public static double wrapDegrees(double degrees) {
		double wrapped = degrees % 360.0;
		if (wrapped >= 180.0) wrapped -= 360.0;
		if (wrapped < -180.0) wrapped += 360.0;
		return wrapped;
	}

	public static int hsvToRgb(float hue, float saturation, float value) {
		int sector = (int) (hue * 6.0F) % 6;
		float fraction = hue * 6.0F - (float) sector;
		float p = value * (1.0F - saturation);
		float q = value * (1.0F - fraction * saturation);
		float t = value * (1.0F - (1.0F - fraction) * saturation);
		float r;
		float g;
		float b;
		switch (sector) {
			case 0 -> { r = value; g = t; b = p; }
			case 1 -> { r = q; g = value; b = p; }
			case 2 -> { r = p; g = value; b = t; }
			case 3 -> { r = p; g = q; b = value; }
			case 4 -> { r = t; g = p; b = value; }
			default -> { r = value; g = p; b = q; }
		}
		return clamp((int) (r * 255.0F), 0, 255) << 16 | clamp((int) (g * 255.0F), 0, 255) << 8 | clamp((int) (b * 255.0F), 0, 255);
	}
}
