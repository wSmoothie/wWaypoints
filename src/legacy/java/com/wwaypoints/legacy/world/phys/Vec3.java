package com.wwaypoints.legacy.world.phys;

import com.wwaypoints.legacy.core.BlockPos;

/** 1.8.9 stand-in for Mojang's immutable {@code Vec3}. */
public class Vec3 {
	public static final Vec3 ZERO = new Vec3(0.0, 0.0, 0.0);

	public final double x;
	public final double y;
	public final double z;

	public Vec3(double x, double y, double z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}

	public static Vec3 atCenterOf(BlockPos pos) {
		return new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
	}

	public static Vec3 atBottomCenterOf(BlockPos pos) {
		return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
	}

	public static Vec3 atLowerCornerOf(BlockPos pos) {
		return new Vec3(pos.getX(), pos.getY(), pos.getZ());
	}

	/** Mojang's look vector for a pitch and yaw in degrees. */
	public static Vec3 directionFromRotation(float pitch, float yaw) {
		float yawCos = (float) Math.cos(-yaw * (Math.PI / 180.0) - Math.PI);
		float yawSin = (float) Math.sin(-yaw * (Math.PI / 180.0) - Math.PI);
		float pitchCos = (float) -Math.cos(-pitch * (Math.PI / 180.0));
		float pitchSin = (float) Math.sin(-pitch * (Math.PI / 180.0));
		return new Vec3(yawSin * pitchCos, pitchSin, yawCos * pitchCos);
	}

	public static Vec3 of(net.minecraft.util.math.Vec3d vector) {
		return new Vec3(vector.x, vector.y, vector.z);
	}

	public double x() {
		return x;
	}

	public double y() {
		return y;
	}

	public double z() {
		return z;
	}

	public Vec3 add(double dx, double dy, double dz) {
		return new Vec3(x + dx, y + dy, z + dz);
	}

	public Vec3 add(Vec3 other) {
		return add(other.x, other.y, other.z);
	}

	public Vec3 subtract(double dx, double dy, double dz) {
		return add(-dx, -dy, -dz);
	}

	public Vec3 subtract(Vec3 other) {
		return add(-other.x, -other.y, -other.z);
	}

	public Vec3 scale(double factor) {
		return new Vec3(x * factor, y * factor, z * factor);
	}

	public Vec3 multiply(double fx, double fy, double fz) {
		return new Vec3(x * fx, y * fy, z * fz);
	}

	public Vec3 reverse() {
		return scale(-1.0);
	}

	public double dot(Vec3 other) {
		return x * other.x + y * other.y + z * other.z;
	}

	public Vec3 cross(Vec3 other) {
		return new Vec3(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x);
	}

	public double length() {
		return Math.sqrt(lengthSqr());
	}

	public double lengthSqr() {
		return x * x + y * y + z * z;
	}

	public double horizontalDistance() {
		return Math.sqrt(x * x + z * z);
	}

	public double horizontalDistanceSqr() {
		return x * x + z * z;
	}

	public Vec3 normalize() {
		double length = length();
		return length < 1.0E-4 ? ZERO : new Vec3(x / length, y / length, z / length);
	}

	public double distanceTo(Vec3 other) {
		return Math.sqrt(distanceToSqr(other));
	}

	public double distanceToSqr(Vec3 other) {
		return distanceToSqr(other.x, other.y, other.z);
	}

	public double distanceToSqr(double ox, double oy, double oz) {
		double dx = ox - x;
		double dy = oy - y;
		double dz = oz - z;
		return dx * dx + dy * dy + dz * dz;
	}

	public Vec3 lerp(Vec3 to, double delta) {
		return new Vec3(x + (to.x - x) * delta, y + (to.y - y) * delta, z + (to.z - z) * delta);
	}

	public boolean closerThan(Vec3 other, double distance) {
		return distanceToSqr(other) < distance * distance;
	}

	public Vec3 with(char axis, double value) {
		return switch (axis) {
			case 'x' -> new Vec3(value, y, z);
			case 'y' -> new Vec3(x, value, z);
			default -> new Vec3(x, y, value);
		};
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Vec3 vec && Double.compare(vec.x, x) == 0 && Double.compare(vec.y, y) == 0 && Double.compare(vec.z, z) == 0;
	}

	@Override
	public int hashCode() {
		long bits = Double.doubleToLongBits(x);
		int hash = (int) (bits ^ bits >>> 32);
		bits = Double.doubleToLongBits(y);
		hash = 31 * hash + (int) (bits ^ bits >>> 32);
		bits = Double.doubleToLongBits(z);
		return 31 * hash + (int) (bits ^ bits >>> 32);
	}

	@Override
	public String toString() {
		return "(" + x + ", " + y + ", " + z + ")";
	}
}
