package com.wwaypoints.legacy.world.phys.shapes;

import com.wwaypoints.legacy.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** 1.8.9 stand-in for Mojang's {@code Shapes}, over box-list {@link VoxelShape}s. */
public final class Shapes {
	private static final VoxelShape BLOCK = new VoxelShape(List.of(new AABB(0, 0, 0, 1, 1, 1)));

	private Shapes() {
	}

	public static VoxelShape empty() {
		return VoxelShape.EMPTY;
	}

	public static VoxelShape block() {
		return BLOCK;
	}

	public static VoxelShape box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		if (minX > maxX || minY > maxY || minZ > maxZ) throw new IllegalArgumentException("The min values need to be smaller or equals to the max values");
		return create(minX, minY, minZ, maxX, maxY, maxZ);
	}

	public static VoxelShape create(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		if (maxX - minX < 1.0E-7 || maxY - minY < 1.0E-7 || maxZ - minZ < 1.0E-7) return empty();
		return new VoxelShape(List.of(new AABB(minX, minY, minZ, maxX, maxY, maxZ)));
	}

	public static VoxelShape create(AABB box) {
		return create(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
	}

	public static VoxelShape or(VoxelShape first, VoxelShape second) {
		return join(first, second, BooleanOp.OR);
	}

	public static VoxelShape or(VoxelShape first, VoxelShape... others) {
		VoxelShape shape = first;
		for (VoxelShape other : others) shape = or(shape, other);
		return shape;
	}

	public static VoxelShape join(VoxelShape first, VoxelShape second, BooleanOp op) {
		return joinUnoptimized(first, second, op);
	}

	/**
	 * Combines two shapes. Union keeps every box; the other operations work box by box, which is exact for the
	 * axis-aligned, non-overlapping boxes block shapes are made of.
	 */
	public static VoxelShape joinUnoptimized(VoxelShape first, VoxelShape second, BooleanOp op) {
		List<AABB> out = new ArrayList<>();
		if (op == BooleanOp.OR) {
			out.addAll(first.toAabbs());
			out.addAll(second.toAabbs());
		} else if (op == BooleanOp.AND) {
			for (AABB a : first.toAabbs()) {
				for (AABB b : second.toAabbs()) {
					if (a.intersects(b)) out.add(a.intersect(b));
				}
			}
		} else if (op == BooleanOp.ONLY_FIRST) {
			for (AABB a : first.toAabbs()) {
				boolean covered = false;
				for (AABB b : second.toAabbs()) covered |= b.minX <= a.minX && b.minY <= a.minY && b.minZ <= a.minZ && b.maxX >= a.maxX && b.maxY >= a.maxY && b.maxZ >= a.maxZ;
				if (!covered) out.add(a);
			}
		} else if (op == BooleanOp.ONLY_SECOND) {
			return joinUnoptimized(second, first, BooleanOp.ONLY_FIRST);
		} else if (op == BooleanOp.FIRST) {
			return first;
		} else if (op == BooleanOp.SECOND) {
			return second;
		}
		return out.isEmpty() ? empty() : new VoxelShape(out);
	}
}
