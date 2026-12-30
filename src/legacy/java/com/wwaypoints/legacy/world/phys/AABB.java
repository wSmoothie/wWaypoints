package com.wwaypoints.legacy.world.phys;

import com.wwaypoints.legacy.core.BlockPos;

/** 1.8.9 stand-in for Mojang's immutable axis-aligned box {@code AABB}. */
public class AABB {
	public final double minX;
	public final double minY;
	public final double minZ;
	public final double maxX;
	public final double maxY;
	public final double maxZ;

	public AABB(double x1, double y1, double z1, double x2, double y2, double z2) {
		this.minX = Math.min(x1, x2);
		this.minY = Math.min(y1, y2);
		this.minZ = Math.min(z1, z2);
		this.maxX = Math.max(x1, x2);
		this.maxY = Math.max(y1, y2);
		this.maxZ = Math.max(z1, z2);
	}

	public AABB(BlockPos pos) {
		this(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
	}

	public AABB(Vec3 from, Vec3 to) {
		this(from.x, from.y, from.z, to.x, to.y, to.z);
	}

	public static AABB unitCubeFromLowerCorner(Vec3 corner) {
		return new AABB(corner.x, corner.y, corner.z, corner.x + 1, corner.y + 1, corner.z + 1);
	}

	public AABB move(double dx, double dy, double dz) {
		return new AABB(minX + dx, minY + dy, minZ + dz, maxX + dx, maxY + dy, maxZ + dz);
	}

	public AABB move(BlockPos pos) {
		return move(pos.getX(), pos.getY(), pos.getZ());
	}

	public AABB move(Vec3 offset) {
		return move(offset.x, offset.y, offset.z);
	}

	public AABB inflate(double amount) {
		return inflate(amount, amount, amount);
	}

	public AABB inflate(double x, double y, double z) {
		return new AABB(minX - x, minY - y, minZ - z, maxX + x, maxY + y, maxZ + z);
	}

	public AABB deflate(double amount) {
		return inflate(-amount);
	}

	public AABB expandTowards(double x, double y, double z) {
		return new AABB(x < 0 ? minX + x : minX, y < 0 ? minY + y : minY, z < 0 ? minZ + z : minZ,
			x > 0 ? maxX + x : maxX, y > 0 ? maxY + y : maxY, z > 0 ? maxZ + z : maxZ);
	}

	public AABB minmax(AABB other) {
		return new AABB(Math.min(minX, other.minX), Math.min(minY, other.minY), Math.min(minZ, other.minZ),
			Math.max(maxX, other.maxX), Math.max(maxY, other.maxY), Math.max(maxZ, other.maxZ));
	}

	public AABB intersect(AABB other) {
		return new AABB(Math.max(minX, other.minX), Math.max(minY, other.minY), Math.max(minZ, other.minZ),
			Math.min(maxX, other.maxX), Math.min(maxY, other.maxY), Math.min(maxZ, other.maxZ));
	}

	public boolean intersects(AABB other) {
		return intersects(other.minX, other.minY, other.minZ, other.maxX, other.maxY, other.maxZ);
	}

	public boolean intersects(double x1, double y1, double z1, double x2, double y2, double z2) {
		return minX < x2 && maxX > x1 && minY < y2 && maxY > y1 && minZ < z2 && maxZ > z1;
	}

	public boolean contains(double x, double y, double z) {
		return x >= minX && x < maxX && y >= minY && y < maxY && z >= minZ && z < maxZ;
	}

	public boolean contains(Vec3 point) {
		return contains(point.x, point.y, point.z);
	}

	/** Where the segment from {@code from} to {@code to} first enters this box, if it does (slab method). */
	public java.util.Optional<Vec3> clip(Vec3 from, Vec3 to) {
		double enter = 0.0;
		double exit = 1.0;
		double[] origin = {from.x, from.y, from.z};
		double[] delta = {to.x - from.x, to.y - from.y, to.z - from.z};
		double[] min = {minX, minY, minZ};
		double[] max = {maxX, maxY, maxZ};
		for (int axis = 0; axis < 3; axis++) {
			if (Math.abs(delta[axis]) < 1.0E-12) {
				if (origin[axis] < min[axis] || origin[axis] > max[axis]) return java.util.Optional.empty();
				continue;
			}
			double t1 = (min[axis] - origin[axis]) / delta[axis];
			double t2 = (max[axis] - origin[axis]) / delta[axis];
			enter = Math.max(enter, Math.min(t1, t2));
			exit = Math.min(exit, Math.max(t1, t2));
			if (enter > exit) return java.util.Optional.empty();
		}
		return java.util.Optional.of(new Vec3(from.x + delta[0] * enter, from.y + delta[1] * enter, from.z + delta[2] * enter));
	}

	public double getXsize() {
		return maxX - minX;
	}

	public double getYsize() {
		return maxY - minY;
	}

	public double getZsize() {
		return maxZ - minZ;
	}

	public double getSize() {
		return (getXsize() + getYsize() + getZsize()) / 3.0;
	}

	public Vec3 getCenter() {
		return new Vec3((minX + maxX) / 2.0, (minY + maxY) / 2.0, (minZ + maxZ) / 2.0);
	}

	public Vec3 getMinPosition() {
		return new Vec3(minX, minY, minZ);
	}

	public Vec3 getMaxPosition() {
		return new Vec3(maxX, maxY, maxZ);
	}

	public boolean hasNaN() {
		return Double.isNaN(minX) || Double.isNaN(minY) || Double.isNaN(minZ) || Double.isNaN(maxX) || Double.isNaN(maxY) || Double.isNaN(maxZ);
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof AABB box)) return false;
		return Double.compare(box.minX, minX) == 0 && Double.compare(box.minY, minY) == 0 && Double.compare(box.minZ, minZ) == 0
			&& Double.compare(box.maxX, maxX) == 0 && Double.compare(box.maxY, maxY) == 0 && Double.compare(box.maxZ, maxZ) == 0;
	}

	@Override
	public int hashCode() {
		return java.util.Objects.hash(minX, minY, minZ, maxX, maxY, maxZ);
	}

	@Override
	public String toString() {
		return "AABB[" + minX + ", " + minY + ", " + minZ + "] -> [" + maxX + ", " + maxY + ", " + maxZ + "]";
	}
}
