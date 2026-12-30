package com.wwaypoints.legacy.core;

import java.util.Locale;

/** 1.8.9 stand-in for Mojang's {@code net.minecraft.core.Direction}, in the same order. */
public enum Direction {
	DOWN(0, -1, 0),
	UP(0, 1, 0),
	NORTH(0, 0, -1),
	SOUTH(0, 0, 1),
	WEST(-1, 0, 0),
	EAST(1, 0, 0);

	private final int stepX;
	private final int stepY;
	private final int stepZ;

	Direction(int stepX, int stepY, int stepZ) {
		this.stepX = stepX;
		this.stepY = stepY;
		this.stepZ = stepZ;
	}

	public int getStepX() {
		return stepX;
	}

	public int getStepY() {
		return stepY;
	}

	public int getStepZ() {
		return stepZ;
	}

	public Axis getAxis() {
		return stepX != 0 ? Axis.X : stepY != 0 ? Axis.Y : Axis.Z;
	}

	public Direction getOpposite() {
		return switch (this) {
			case DOWN -> UP;
			case UP -> DOWN;
			case NORTH -> SOUTH;
			case SOUTH -> NORTH;
			case WEST -> EAST;
			case EAST -> WEST;
		};
	}

	public String getName() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String getSerializedName() {
		return getName();
	}

	public enum Axis {
		X, Y, Z
	}
}
