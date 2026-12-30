package com.wwaypoints.legacy.world.phys;

import com.wwaypoints.legacy.core.Direction;

/** Converts 1.8.9's direction enum to the stand-in. */
public final class LegacyDirections {
	private LegacyDirections() {
	}

	public static Direction of(net.minecraft.util.math.Direction direction) {
		if (direction == null) return Direction.UP;
		return switch (direction) {
			case DOWN -> Direction.DOWN;
			case UP -> Direction.UP;
			case NORTH -> Direction.NORTH;
			case SOUTH -> Direction.SOUTH;
			case WEST -> Direction.WEST;
			case EAST -> Direction.EAST;
		};
	}
}
