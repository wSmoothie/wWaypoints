package com.wwaypoints.legacy.core;

import java.util.Locale;

/**
 * 1.8.9 stand-in for Mojang's {@code net.minecraft.core.BlockPos}: the shared code is written against Mojang's API, and
 * Stonecutter points the 1.8.9 build here. Only what wWaypoints uses is provided; conversion to the game's own block
 * position lives in the 1.8.9 glue code.
 */
public class BlockPos implements Comparable<BlockPos> {
	public static final BlockPos ZERO = new BlockPos(0, 0, 0);

	// same packing as Mojang's: 26 bits x, 12 bits y, 26 bits z
	private static final int XZ_BITS = 26;
	private static final int Y_BITS = 12;
	private static final long XZ_MASK = (1L << XZ_BITS) - 1L;
	private static final long Y_MASK = (1L << Y_BITS) - 1L;
	private static final int Z_OFFSET = Y_BITS;
	private static final int X_OFFSET = Y_BITS + XZ_BITS;

	protected int x;
	protected int y;
	protected int z;

	public BlockPos(int x, int y, int z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}

	public static BlockPos containing(double x, double y, double z) {
		return new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
	}

	public int getX() {
		return x;
	}

	public int getY() {
		return y;
	}

	public int getZ() {
		return z;
	}

	public int x() {
		return x;
	}

	public int y() {
		return y;
	}

	public int z() {
		return z;
	}

	public BlockPos offset(int dx, int dy, int dz) {
		return dx == 0 && dy == 0 && dz == 0 ? this : new BlockPos(x + dx, y + dy, z + dz);
	}

	public BlockPos offset(BlockPos other) {
		return offset(other.getX(), other.getY(), other.getZ());
	}

	public BlockPos subtract(BlockPos other) {
		return offset(-other.getX(), -other.getY(), -other.getZ());
	}

	public BlockPos multiply(int factor) {
		return factor == 1 ? this : new BlockPos(x * factor, y * factor, z * factor);
	}

	public BlockPos above() {
		return relative(Direction.UP, 1);
	}

	public BlockPos above(int distance) {
		return relative(Direction.UP, distance);
	}

	public BlockPos below() {
		return relative(Direction.DOWN, 1);
	}

	public BlockPos below(int distance) {
		return relative(Direction.DOWN, distance);
	}

	public BlockPos north() {
		return relative(Direction.NORTH, 1);
	}

	public BlockPos north(int distance) {
		return relative(Direction.NORTH, distance);
	}

	public BlockPos south() {
		return relative(Direction.SOUTH, 1);
	}

	public BlockPos south(int distance) {
		return relative(Direction.SOUTH, distance);
	}

	public BlockPos east() {
		return relative(Direction.EAST, 1);
	}

	public BlockPos east(int distance) {
		return relative(Direction.EAST, distance);
	}

	public BlockPos west() {
		return relative(Direction.WEST, 1);
	}

	public BlockPos west(int distance) {
		return relative(Direction.WEST, distance);
	}

	public BlockPos relative(Direction direction) {
		return relative(direction, 1);
	}

	public BlockPos relative(Direction direction, int distance) {
		return distance == 0 ? this
			: new BlockPos(x + direction.getStepX() * distance, y + direction.getStepY() * distance, z + direction.getStepZ() * distance);
	}

	public BlockPos atY(int newY) {
		return new BlockPos(x, newY, z);
	}

	public double distSqr(BlockPos other) {
		double dx = x - other.getX();
		double dy = y - other.getY();
		double dz = z - other.getZ();
		return dx * dx + dy * dy + dz * dz;
	}

	public double distToCenterSqr(double px, double py, double pz) {
		double dx = x + 0.5 - px;
		double dy = y + 0.5 - py;
		double dz = z + 0.5 - pz;
		return dx * dx + dy * dy + dz * dz;
	}

	public int distManhattan(BlockPos other) {
		return Math.abs(other.getX() - x) + Math.abs(other.getY() - y) + Math.abs(other.getZ() - z);
	}

	public boolean closerThan(BlockPos other, double distance) {
		return distSqr(other) < distance * distance;
	}

	public BlockPos immutable() {
		return this;
	}

	public MutableBlockPos mutable() {
		return new MutableBlockPos(x, y, z);
	}

	public long asLong() {
		return asLong(x, y, z);
	}

	public static long asLong(int x, int y, int z) {
		return ((long) x & XZ_MASK) << X_OFFSET | ((long) y & Y_MASK) | ((long) z & XZ_MASK) << Z_OFFSET;
	}

	public static BlockPos of(long packed) {
		return new BlockPos(getX(packed), getY(packed), getZ(packed));
	}

	public static int getX(long packed) {
		return (int) (packed << 64 - X_OFFSET - XZ_BITS >> 64 - XZ_BITS);
	}

	public static int getY(long packed) {
		return (int) (packed << 64 - Y_BITS >> 64 - Y_BITS);
	}

	public static int getZ(long packed) {
		return (int) (packed << 64 - Z_OFFSET - XZ_BITS >> 64 - XZ_BITS);
	}

	public String toShortString() {
		return x + ", " + y + ", " + z;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof BlockPos pos)) return false;
		return x == pos.getX() && y == pos.getY() && z == pos.getZ();
	}

	@Override
	public int hashCode() {
		return (y + z * 31) * 31 + x;
	}

	@Override
	public int compareTo(BlockPos other) {
		if (y != other.getY()) return y - other.getY();
		if (z != other.getZ()) return z - other.getZ();
		return x - other.getX();
	}

	@Override
	public String toString() {
		return String.format(Locale.ROOT, "BlockPos{x=%d, y=%d, z=%d}", x, y, z);
	}

	/** Mojang's reusable position. */
	public static class MutableBlockPos extends BlockPos {
		public MutableBlockPos() {
			super(0, 0, 0);
		}

		public MutableBlockPos(int x, int y, int z) {
			super(x, y, z);
		}

		public MutableBlockPos(double x, double y, double z) {
			super((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
		}

		public MutableBlockPos set(int x, int y, int z) {
			this.x = x;
			this.y = y;
			this.z = z;
			return this;
		}

		public MutableBlockPos set(double x, double y, double z) {
			return set((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
		}

		public MutableBlockPos set(BlockPos pos) {
			return set(pos.getX(), pos.getY(), pos.getZ());
		}

		public MutableBlockPos setX(int x) {
			this.x = x;
			return this;
		}

		public MutableBlockPos setY(int y) {
			this.y = y;
			return this;
		}

		public MutableBlockPos setZ(int z) {
			this.z = z;
			return this;
		}

		public MutableBlockPos move(Direction direction) {
			return move(direction, 1);
		}

		public MutableBlockPos move(Direction direction, int distance) {
			return set(x + direction.getStepX() * distance, y + direction.getStepY() * distance, z + direction.getStepZ() * distance);
		}

		public MutableBlockPos move(int dx, int dy, int dz) {
			return set(x + dx, y + dy, z + dz);
		}

		@Override
		public BlockPos immutable() {
			return new BlockPos(x, y, z);
		}
	}
}
