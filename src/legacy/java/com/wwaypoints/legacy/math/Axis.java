package com.wwaypoints.legacy.math;

/** 1.8.9 stand-in for Mojang's {@code Axis}: rotations about the positive and negative x, y and z axes. */
public enum Axis {
	XN(-1, 0, 0),
	XP(1, 0, 0),
	YN(0, -1, 0),
	YP(0, 1, 0),
	ZN(0, 0, -1),
	ZP(0, 0, 1);

	private final float x;
	private final float y;
	private final float z;

	Axis(float x, float y, float z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}

	public Rotation rotation(float radians) {
		return new Rotation(x, y, z, radians);
	}

	public Rotation rotationDegrees(float degrees) {
		return rotation((float) Math.toRadians(degrees));
	}

	/** A rotation, as {@code PoseStack.mulPose} takes it. */
	public record Rotation(float x, float y, float z, float radians) {
	}
}
